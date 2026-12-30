# 🃏 Trading Card Collection Engine

A high-performance **Spring Boot 4 / Kotlin 2 / MySQL** domain engine and inventory system for sports trading cards across 5 `collection_bucket` collections (`JUWAN_HOWARD`, `WANTLIST`, `BASEBALL`, `FLAWLESS`, and `PANINI`). This repository serves as the **Single Source of Truth (SSOT)** and multi-file export engine for downstream static catalog generators (such as [`card-collectionJava`](https://github.com/AndreasBild/card-collectionJava)).

---

## 🏗️ Architecture & Governance

* **[ARCHITECTURE.md](ARCHITECTURE.md):** Complete architectural blueprint covering normalized 3NF schema, index topology, multi-tier Caffeine caching, automated DB change detection engine, and export contracts.
* **[AGENTS.md](AGENTS.md):** AI agent instructions, database standards, count-safe JPA specifications, N+1 prevention, and the 6-stage development lifecycle for IntelliJ IDEA and Antigravity.
* **[Pull Request Template](.github/pull_request_template.md):** Standardized PR checklist ensuring branch protection, Flyway immutability, and contract stability.

---

## 🚀 Quickstart & Local Setup

### 1. Requirements
* **Java 27** SDK
* **MySQL 8.x / 9.x / 26.x** (Ver 26.10+) running locally on port `3306` (or use `docker compose up -d`)

### 2. Database Initialization (Flyway)
The application automatically executes all versioned migrations (`src/main/resources/db/migration`) on startup.

1. Start MySQL locally or with Docker Compose:
   ```bash
   docker compose up -d
   ```
   *(Or create `CREATE DATABASE card_collection;` manually).*
2. Configure local credentials in `src/main/resources/application.properties` (or via environment variables).
3. Connect instantly with **Sequel Ace**:
   ```bash
   open card_collection.spf
   ```

### 3. Running the Application
```bash
./mvnw spring-boot:run
```
Access the application web UI at `http://localhost:8080/cards`.

> **IntelliJ IDEA Tip:** `CardCollectionApplication` and `Sync Database Dump` automatically verify whether MySQL is listening on port `3306` (via `scripts/ensure-mysql-running.sh`) and start it on demand before launch. Stopping `CardCollectionApplication` in IntelliJ IDEA also sets `MYSQL_SHUTDOWN_ON_EXIT=true`, shutting down local MySQL gracefully via `scripts/stop-mysql.sh` once the Spring context has closed cleanly (also available standalone as **Stop MySQL**). `All Tests` runs fast and isolated against in-memory H2, and `Maven Verify` mirrors the GitHub Actions CI gate (`clean verify`).

---

## 🗂️ Collections, Card Management & CLI Runners

### Web UI & API
* **Browse & Filter:** `GET /cards` includes a collection selector defaulting to `JUWAN_HOWARD` (plus `WANTLIST`, `BASEBALL`, `FLAWLESS`, `PANINI`, and `ALL`), with collection-scoped `brands`, `themes`, and `variants` dropdowns.
* **Create & Edit Cards:** `GET /cards/new`, `POST /cards`, `GET /cards/{id}/edit`, and `POST /cards/{id}/edit` manage cards in any collection bucket with cross-field grading validation and automatic Caffeine cache eviction.
* **Acquire from Wantlist:** `POST /cards/{id}/acquire` (UI redirect) and `POST /api/cards/{id}/acquire` (JSON response) move a `WANTLIST` card into `JUWAN_HOWARD`.

### Profile-Gated CLI Runners
* **Secondary Collection Import (`@Profile("import")`):** `SecondaryCollectionImportRunner` idempotently imports `wantlist.json`, `baseball.json`, `flawless.json`, and `panini.json` from `import.json.dir` (default: `../card-collectionJava/content/json`).
* **Multi-File Export (`@Profile("export")`):** `CollectionExportRunner` exports all 5 `collection_bucket` JSON files to the static site sync directory and exits.

```bash
# Example: run one-time idempotent import or multi-file export
./mvnw spring-boot:run -Dspring-boot.run.profiles=import
./mvnw spring-boot:run -Dspring-boot.run.profiles=export
```

---

## 📤 Export Pipelines & Static Site Sync

The backend serves as the Master Database and provides high-performance export pipelines (all 5 bucket files: `cards.json`, `wantlist.json`, `baseball.json`, `flawless.json`, `panini.json`):

| Endpoint | Content-Type | Format / Purpose |
| :--- | :--- | :--- |
| `GET /export/json[?collection=CODE]` | `application/json` | Browser download of the requested bucket JSON (defaults to `cards.json`, or `all-cards.json` for `ALL`) + **automatic atomic sync** for individual buckets to the directory of `export.json.sync-path`. |
| `GET/POST /export/json/sync` | `application/json` | Programmatic trigger to atomically sync **all 5 collection bucket JSON files** directly to the static site repository without triggering a browser download. |
| `GET /export/csv[?collection=CODE]` | `text/csv` | RFC 4180 compliant CSV export (defaults to `JUWAN_HOWARD`; supports `collection=ALL` or any bucket code). |
| `GET /export/html[?collection=CODE]` | `application/zip` | Season-partitioned HTML collection archives generated via Java 27 Virtual Threads. |
| `GET/POST /export/grading-scans/download[?overwrite=false]` | `application/json` | Downloads grading slab scan images and returns a JSON download summary. |

### How to trigger the Static Site Sync:

1. **Via Web UI or Browser:**
   * Open `http://localhost:8080/export/json` (downloads `cards.json` and updates the static site generator simultaneously; pass `?collection=BASEBALL`, etc. for other buckets).
   * Open `http://localhost:8080/export/json/sync` (atomically updates all 5 JSON files and returns a JSON `SyncStatusResponse` with per-file details).
2. **Via Terminal / Build Pipeline:**
   ```bash
   curl -X POST http://localhost:8080/export/json/sync
   ```
3. **Automatic External DB Change Detection & Live Backups:**
   * When modifying records in Sequel Ace, DataGrip, or MySQL CLI, the backend automatically detects changes within ~30 seconds (default, configurable), evicts stale Caffeine caches, atomically writes **all 5 bucket JSON files** (`cards.json`, `wantlist.json`, `baseball.json`, `flawless.json`, `panini.json`) to the directory of `export.json.sync-path`, and **automatically syncs `src/main/resources/sql/dump/Dump.sql` while creating a timestamped rolling backup in `backups/`**.
   ```properties
   export.db-sync.enabled=true
   export.db-sync.polling-interval-ms=30000
   export.json.sync-path=${EXPORT_JSON_SYNC_PATH:../card-collectionJava/content/json/cards.json}
   export.dump.enabled=true
   export.dump.max-backups=30
   ```
4. **Manual One-Click Dump Sync:**
   * Run `python3 scripts/sync_db_dump.py` from CLI, or use the pre-configured **Sync Database Dump** run action in IntelliJ IDEA.

---

## 🧪 Testing & Quality Gates

Run the comprehensive unit and integration test suite:
```bash
./mvnw clean verify
```
* Continuous Integration runs automatically via GitHub Actions on all pushes and PRs against `main`.
