# Architectural Blueprint: Card Collection Engine

## 1. System Overview & Context

`card-collection` is a high-performance, domain-driven Spring Boot application written in Kotlin (running on Java 27) backed by a relational MySQL database. It serves as the **Single Source of Truth (SSOT)** for sports trading card inventory, advanced relational querying, and data syndication.

The application feeds structured data to the downstream static site generator **`card-collectionJava`**, which generates static collection catalogs, SEO-optimized landing pages, and interactive showcase portals.

```mermaid
graph TD
    subgraph Storage & Migration Layer
        FW[Flyway Migrations] -->|DDL & Baseline Data| DB[(MySQL 8.x/9.x/26.x Database)]
        DUMP[Dump.sql Baseline] -.->|Sync Reference| DB
    end

    subgraph Core Spring Boot Application
        DB <-->|Hibernate 7 / Spring Data JPA| REPO[Repository & JPA Layer]
        REPO <-->|EXISTS Specifications & To-One Fetch| SRV[CardService, CardMutationService, ReferenceDataService & CardExportService]
        CACHE[(Caffeine Multi-Tier Cache)] <-->|TTLs 30m - 24h| SRV
        CLI[CLI Runners: SecondaryCollectionImportRunner & CollectionExportRunner] --> SRV
        DETECTOR[DatabaseChangeDetectorService] -->|30s Polling Signature - 12 Tables| DB
        DETECTOR -->|Publish DatabaseChangedEvent| BUS[Spring ApplicationEventPublisher]
        BUS -->|DatabaseChangedEvent| LISTENER[DatabaseChangeEventListener]
        LISTENER -->|Evict All Caches Sync| CACHE
        LISTENER -->|db-change-sync Thread: 5-File JSON Sync| EXP[CardExportService]
        LISTENER -->|db-change-sync Thread: Dump & Backup| DUMPSRV[DatabaseDumpService]
        DUMPSRV -->|Refresh Dump.sql & backups/| DUMP
        SRV --> CTRL[CardController / CardManagementController / FilterDataController / ExportController]
        LIMITER[ExportRateLimiter & SecurityHeadersFilter] --> CTRL
        HEALTH[DatabaseSyncHealthIndicator & CardCollectionInfoContributor] --> ACT[Actuator /health & /info]
    end

    subgraph Export & Syndication Layer
        CTRL -->|JSON API /export/json & /export/json/sync| SSG["Static Site Generator (card-collectionJava: 5 JSON files)"]
        EXP -->|Atomic 5-File Bucket Sync| SSG
        CTRL -->|CSV Export /export/csv| CSV[Spreadsheets & External Ingestion]
        CTRL -->|Virtual Thread ZIP /export/html| HTML[Static HTML Season Archives]
        CTRL -->|Scan Downloader /export/grading-scans/download| SCANS[Grading Slab Scans]
    end
```

---

## 2. Database Topology & Entity Schema

The database schema is fully normalized (Third Normal Form) with explicit domain constraints, index coverage for all foreign keys, and dedicated functional indexes for complex string matching.

### 2.1 Entity Relationship Diagram

```mermaid
erDiagram
    SPORT ||--o{ PLAYER : "categorizes"
    PLAYER ||--o{ CARD_PLAYER : "features in"
    TEAM ||--o{ CARD_PLAYER : "represents (optional)"
    CARD ||--o{ CARD_PLAYER : "contains"
    
    COLLECTION_BUCKET ||--o{ CARD : "groups"
    CARD_MANUFACTURER ||--o{ CARD : "manufactures"
    CARD_BRAND ||--o{ CARD : "brands"
    CARD_THEME ||--o{ CARD : "themes"
    VARIANT ||--o{ CARD : "sub-types"
    SEASON ||--o{ CARD : "released in"
    GRADING ||--o| CARD : "grades (1:1 optional)"

    COLLECTION_BUCKET {
        bigint id PK
        varchar(64) code UK
        varchar(128) display_name
        varchar(128) export_filename UK
        bit is_wantlist
        int sort_order
    }

    SPORT {
        bigint id PK
        varchar(100) name UK
    }

    PLAYER {
        bigint id PK
        varchar(255) name
        varchar(255) surname
        bigint sport_id FK
    }

    TEAM {
        bigint id PK
        varchar(100) name UK
    }

    CARD_MANUFACTURER {
        bigint id PK
        varchar(255) name UK
    }

    CARD_BRAND {
        bigint id PK
        varchar(255) name UK
    }

    CARD_THEME {
        bigint id PK
        varchar(255) name UK
    }

    VARIANT {
        bigint id PK
        varchar(255) name UK
    }

    SEASON {
        bigint id PK
        varchar(255) name UK
    }

    GRADING {
        bigint id PK
        float grade "CHECK 6.0 - 10.0"
        varchar(255) grading_company
    }

    CARD {
        bigint id PK
        int print_run "NULL or >0"
        varchar(50) pack_odds "Nullable"
        int serial_number "0 = unnumbered/wantlist"
        varchar(255) number
        bit rookie_card
        bit game_used_material
        bit autograph
        bigint collection_id FK "NOT NULL DEFAULT 1"
        bigint manufacturer_id FK
        bigint brand_id FK
        bigint theme_id FK
        bigint variant_id FK
        bigint season_id FK
        bigint grading_id FK "Nullable"
        varchar(64) grading_cert_number "Nullable"
    }

    CARD_PLAYER {
        bigint card_id PK,FK "CASCADE"
        bigint player_id PK,FK "CASCADE"
        bigint team_id FK "SET NULL"
    }
```

### 2.2 Relational Integrity & Cascading Semantics

| Relationship | Cardinality | FK Constraint Action | Rationale |
| :--- | :--- | :--- | :--- |
| `card_player` $\rightarrow$ `card` | $N:1$ | `ON DELETE CASCADE ON UPDATE CASCADE` | Removing a card cascades to player associations; updating card ID propagates to card_player. |
| `card_player` $\rightarrow$ `player` | $N:1$ | `ON DELETE CASCADE` | Removing a player removes their links in card collections. |
| `card_player` $\rightarrow$ `team` | $N:1$ | `ON DELETE SET NULL` | Card link remains intact if a team entry is cleared. |
| `card` $\rightarrow$ `grading` | $1:1$ | `ON DELETE SET NULL` | Deleting a grading record keeps the physical card record (JPA `Card.grading` uses `orphanRemoval = true` when detached from a card). |
| `card` $\rightarrow$ `collection_bucket` | $N:1$ | `ON DELETE RESTRICT` | MySQL default `NO ACTION` (`NOT NULL DEFAULT 1`); prevents removing a bucket still referenced by cards. |
| `player` $\rightarrow$ `sport` | $N:1$ | `ON DELETE RESTRICT` | Prevents accidental deletion of a sport category in use. |
| `card` $\rightarrow$ `manufacturer/brand/theme/variant/season` | $N:1$ | `ON DELETE RESTRICT` | Preserves referential integrity for master domain lookups. |

### 2.3 Index Topology

```sql
-- Card Search & Dynamic Filter Indexes (post-V3 & V4)
KEY `idx_card_collection_season` (`collection_id`, `season_id`)
KEY `idx_card_mfg_brand_theme_variant` (`manufacturer_id`, `brand_id`, `theme_id`, `variant_id`)
KEY `idx_card_brand_theme` (`brand_id`, `theme_id`)
KEY `idx_card_theme_variant` (`theme_id`, `variant_id`)
KEY `idx_card_attributes` (`rookie_card`, `game_used_material`, `autograph`)
KEY `idx_card_print_run` (`print_run`)
KEY `idx_card_pack_odds` (`pack_odds`)
KEY `idx_card_serial_number` (`serial_number`)
KEY `idx_card_grading_cert_number` (`grading_cert_number`)
KEY `idx_card_number` (`number`)

-- Bridge & Functional Player Lookups
KEY `idx_player_full_name` ((concat(`surname`, ' ', `name`)))
KEY `idx_player_surname_name` (`surname`, `name`)
KEY `idx_card_player_player_card` (`player_id`, `card_id`)
KEY `idx_card_player_team_card` (`team_id`, `card_id`)
```

---

## 3. Data Processing & Export Pipelines

### 3.1 Synchronous Ingestion & Filter Flow

```mermaid
sequenceDiagram
    autonumber
    actor Client as Web Browser / API Consumer
    participant Ctrl as CardController / FilterDataController
    participant Cache as Caffeine CacheManager
    participant Srv as CardService / ReferenceDataService
    participant Repo as CardRepository (JPA Specification)
    participant DB as MySQL 8.x/9.x/26.x

    Client->>Ctrl: GET /cards?collection=JUWAN_HOWARD&manufacturerId=1&brandId=2&page=0
    Ctrl->>Srv: getCardsFiltered(filter, pageable)
    Srv->>Cache: Check "filteredCards" key(filter, pageNumber, pageSize, sort)
    alt Cache Hit
        Cache-->>Srv: Return Cached Page<CardListItem>
    else Cache Miss
        Srv->>Repo: findAll(CardSpecifications.fromFilter(filter), pageable)
        Repo->>DB: SELECT c ... LEFT JOIN FETCH to-one relations WHERE EXISTS(...)
        DB-->>Repo: Page<Card> (No DISTINCT needed)
        Srv->>Repo: fetchPeopleByIds(ids) (chunked by 1000)
        Repo->>DB: Fetch cardPlayers, players, sports & teams for current page
        Srv->>Srv: Map to immutable Page<CardListItem>
        Srv->>Cache: Store in Caffeine (30m TTL, maxWeight 20,000 cards)
    end
    Srv-->>Ctrl: Page<CardListItem>
    Ctrl-->>Client: Rendered View / HTML Payload
```

### 3.2 Automated Database Change Detection & Sync Engine

When external tools (Sequel Ace, DataGrip, MySQL Workbench, or direct SQL scripts) insert, update, or delete records in the MySQL database, `DatabaseChangeDetectorService` automatically senses state divergence without requiring manual cache purging or server restarts:

```mermaid
sequenceDiagram
    autonumber
    actor Admin as External DBA / Sequel Ace / SQL Script
    participant DB as MySQL Database
    participant Det as DatabaseChangeDetectorService
    participant Bus as Spring ApplicationEventPublisher
    participant Lis as DatabaseChangeEventListener
    participant Cache as Caffeine Caches
    participant Exp as CardExportService
    participant Dump as DatabaseDumpService
    participant SSG as Static Site Generator (card-collectionJava)

    Admin->>DB: Direct INSERT / UPDATE / DELETE
    loop Every 30000ms
        Det->>DB: Execute Content-Checksum Signature Query (12 tables / 24 values)
        DB-->>Det: Return Aggregated Signature Hash
        alt Signature Mismatch
            Det->>Bus: publishEvent(DatabaseChangedEvent)
            Bus->>Lis: onDatabaseChanged(event)
            Lis->>Cache: evictAllCaches() (sync on publisher thread)
            Lis->>Lis: scheduleSyncAndDump() (db-change-sync thread, coalesced re-runs)
            Lis->>Exp: syncAllCollectionsToStaticSite()
            Exp->>SSG: Atomically write all 5 bucket JSON files
            Lis->>Dump: dumpAndBackup()
            Det->>Det: Update lastStateSignature & lastSyncTimestamp
        else Signature Matches
            Det->>Det: No-op
        end
    end
```

The change signature query runs in a single round trip and returns, for each of the 12 exported tables (`card` incl. `collection_id`, `pack_odds`, `grading_cert_number`, `collection_bucket`, `card_player`, `player`, `grading`, `sport`, `team`, `season`, `card_brand`, `card_theme`, `variant`, `card_manufacturer`), the row count and the sum of per-row CRC32 checksums over every exported column (24 values in total). Inserts, deletes and edits such as renames, bucket moves, or re-assignments therefore all change the signature. The table and column list lives in `DatabaseChangeDetectorService.SIGNATURE_TABLES`.

---

## 4. Export Interface Specification (SSG: card-collectionJava)

The static site generator `card-collectionJava` consumes all 5 exported bucket JSON files (`cards.json`, `wantlist.json`, `baseball.json`, `flawless.json`, `panini.json`). Export and synchronization operations can be invoked on demand:

| Endpoint | Method | Action | Target / Response |
| :--- | :--- | :--- | :--- |
| `/export/json[?collection=CODE]` | `GET` | Generates & streams bucket JSON (`cards.json` default; `all-cards.json` for `ALL`) and atomically syncs individual buckets to the sync directory | `application/json` download + File sync |
| `/export/json/sync` | `GET`, `POST` | Atomically syncs all 5 `collection_bucket` JSON files via a single `findAllWithDetails()` query grouped by `collection.id` | `application/json` (`SyncStatusResponse` with per-file `files`) |
| `/export/csv[?collection=CODE]` | `GET` | RFC 4180 compliant CSV export with quoted fields and double-quote escapes (supports `collection=ALL` or bucket code) | `text/csv;charset=UTF-8` download |
| `/export/html[?collection=CODE]` | `GET` | Virtual-thread parallel season archive generation (supports `collection=ALL` or bucket code) | `application/zip` download |
| `/export/grading-scans/download[?overwrite=false]` | `GET`, `POST` | Downloads grading slab scan images | `application/json` (`GradingScanDownloadSummary`) |

### 4.1 JSON Contract (`/export/json` $\rightarrow$ 21-field `CardJsonDto`)

```json
[
  {
    "id": "1994-95-finest-refractors-230",
    "player": "Juwan Howard",
    "season": "1994-95",
    "team": "Washington Bullets",
    "company": "Topps",
    "brand": "Finest",
    "theme": "Base Set",
    "variant": "Refractors",
    "cardNumber": "230",
    "serialNumber": null,
    "printRun": null,
    "packOdds": null,
    "gradingCompany": "PSA",
    "grade": "10",
    "gradingCertNumber": null,
    "gradingUrl": null,
    "isAutograph": false,
    "isPatch": false,
    "isRookie": true,
    "collection": "Juwan Howard",
    "notes": null
  }
]
```

*(Database `serial_number == 0` exports as JSON `null`.)*

### 4.2 Deterministic Slug Formula

The unique identifier (`id`) in `CardJsonDto` is generated deterministically via `CardSlugGenerator`:

1. **Extraction (Dual Convention):**
   - **Standard buckets (`JUWAN_HOWARD`, `WANTLIST`):** `[season]-[brand]-[theme (omit "Base Set")]-[variant (omit "Base")]-[number]-sn[serial]`.
   - **Multi-player buckets (`BASEBALL`, `FLAWLESS`, `PANINI`):** `[season]-[brand]-[theme == "Base Set" ? "base" : theme]-[player]-[number]-sn[serial]` (`variant` omitted so downstream `market-data-cache.json` keys stay linked).
   - `serialNumber == 0` is omitted (exported as `null` in JSON); non-zero serials append `sn<serial>`.
2. **Unicode Normalization:** Strip diacritics via `Normalizer.normalize(input, Normalizer.Form.NFD)`.
3. **Kebab-Case Sanitization:** Lowercase, replace all non-alphanumerics with `-`, collapse consecutive dashes.
4. **Deterministic Collision Handling:**
   - First collision: appends `-card<id>`.
   - Subsequent collisions for the same base slug: appends `-card<id>-<index>` (e.g., `-card10-2`, `-card10-3`).

---

## 5. Performance, Concurrency & Caching Architecture

### 5.1 Caffeine Cache Tiers

```mermaid
graph TD
    subgraph LongTermCaches ["Long-Term Reference Caches (TTL: 24 Hours, Max Size: 500)"]
        C0[collections]
        C1[sports]
        C2[seasons]
        C3[manufacturers]
        C4[teams]
        C5[brands]
        C6[themes]
        C7[variants]
    end

    subgraph EntityCache ["Entity Cache (TTL: 12 Hours, Max Size: 1,000)"]
        C8[players]
    end

    subgraph DynamicQueryCache ["Dynamic Query Cache (TTL: 30 Minutes, Max Weight: 20,000 cards)"]
        C9[filteredCards]
    end

    subgraph DefaultFallback ["Default Fallback (TTL: 1 Hour, Max Size: 1,000)"]
        C10[Any other registered cache]
    end
```

* **Composite Cache Key & Weighting:** Dynamic queries in `filteredCards` compute compound keys based on `{#filter, #pageable.pageNumber, #pageable.pageSize, #pageable.sort}` and are bounded by `maximumWeight(20_000)` weighed by `page.numberOfElements` (so large `size=all` pages cannot exhaust memory).
* **Global Eviction:** `DatabaseChangeEventListener.evictAllCaches()` purges all cache tiers synchronously upon external DB changes, and `CardMutationService` evicts affected caches on in-app mutations.

### 5.2 Virtual Thread Export Parallelization

When exporting the entire collection partitioned by season (`/export/html`), `HtmlExportService.writeSeasonsZip(...)` splits processing across Java 27 Virtual Threads:

```kotlin
Executors.newVirtualThreadPerTaskExecutor().use { executor ->
    cardsBySeason.entries.map { (seasonName, cards) ->
        executor.submit(Callable {
            seasonName to buildSeasonHtml(cards, collectionTitle)
        })
    }.map { it.get() }
}
```

This ensures maximum CPU/IO utilization while streaming the resulting ZIP archive directly to the HTTP response stream with minimal memory overhead.

---

## 6. Security & Operational Governance

### 6.1 Security Invariants & Defensive Controls
* **SQL Injection Immunity:** All dynamic queries use Spring Data `JpaSpecificationExecutor` and CriteriaBuilder. No string concatenation for queries.
* **Count-Safe JPA Specification:** Fetch specifications check `query.resultType` before attaching entity joins to preserve compatibility with pagination count queries.
* **Rate Limiting:** `ExportRateLimiter` enforces a dual-protection mechanism:
  - Max 20 export requests per minute per IP.
  - Max 10 concurrent heavy export processes via `Semaphore`.
* **Security Headers:** `SecurityHeadersFilter` applies OWASP-recommended headers:
  - `Content-Security-Policy: default-src 'self'; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; font-src 'self' data:; connect-src 'self'; frame-ancestors 'self'; form-action 'self';`
  - `X-Content-Type-Options: nosniff`
  - `X-Frame-Options: SAMEORIGIN`
  - `Referrer-Policy: strict-origin-when-cross-origin`
  - `Permissions-Policy: camera=(), microphone=(), geolocation=(), payment=()`
  - `Strict-Transport-Security: max-age=31536000; includeSubDomains`

### 6.2 Agent Governance, Token Economics & Lifecycle Guards
Repository workflows are governed by deterministic Antigravity controls keeping token usage lean and protecting invariants:
* **Lean Governance Kernel:** [`AGENTS.md`](AGENTS.md) holds universal invariants (`<= 35` lines), while [`.agents/rules/export-and-schema-invariants.md`](.agents/rules/export-and-schema-invariants.md) auto-activates via `trigger: glob` only on `CardJsonDto`, export, slug, change-detector, and Flyway migration files.
* **Deterministic Lifecycle Hooks:** `.agents/hooks.json` wires `SessionStart` (`session-start.sh`, live branch/dirty-file injection) and `PreToolUse` (`pre-tool-guard.sh`, enforcing `main` edit/commit blocks, secret read/write/staging blocks, `git add .` blocks, and bounded reads on `src/main/resources/sql/dump/Dump.sql` [226 KB], `cards.json` [770 KB], and `backups/`).
* **Execution Strategy:** Use Antigravity **Orchestrator** (plan/execute split across Gemini 4 Neon/Carbon & Hydrogen) for multi-step features, and offload full `./mvnw clean verify` runs to `invoke_subagent`.

### 6.3 Dual-Loop Execution Strategy & Developer Shortcuts
Iteration is separated into two distinct loops:
```bash
# === Fast Inner Loop (Active Development & TDD) ===
# 1. Incremental syntax and type compilation
./mvnw test-compile

# 2. Targeted test execution (sub-second feedback)
./mvnw test -Dtest=TargetClassTest

# 3. Export contract and slug generation validation
./mvnw test -Dtest=*Export*Test,*Slug*Test

# 4. JPA query and N+1 prevention verification
./mvnw test -Dtest=CardRepositoryTest,CardSpecificationTest

# === Comprehensive Outer Gate (Pre-Commit & CI) ===
# Run full JUnit 5 suite and verification lifecycle
./mvnw clean verify
```
