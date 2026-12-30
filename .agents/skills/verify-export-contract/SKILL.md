---
name: verify-export-contract
description: Validate CardJsonDto serialization, deterministic slug generation, change detection signatures, and 5-file export compatibility with card-collectionJava.
---

# Verify Export Contract Skill

Use this skill when modifying export DTOs (`CardJsonDto`), JSON/CSV/HTML serialization, slug generation (`toSlug()`), `ExportRateLimiter`, or `DatabaseChangeDetectorService`.

## 1. SSOT & Export Pipeline Invariants

1. **Single Source of Truth (SSOT):**
   - This application (`card-collection`) is the master transactional database for all 5 `collection_bucket`s.
   - The static site generator (`card-collectionJava`) consumes all 5 exported JSON files (`cards.json`, `wantlist.json`, `baseball.json`, `flawless.json`, `panini.json`).
2. **DTO Contract Compatibility (`CardJsonDto`):**
   - Properties in `CardJsonDto` (`id`, `player`, `season`, `team`, `company`, `brand`, `theme`, `variant`, `cardNumber`, `serialNumber`, `printRun`, `packOdds`, `gradingCompany`, `grade`, `gradingCertNumber`, `gradingUrl`, `isAutograph`, `isPatch`, `isRookie`, `collection`, `notes` — 21 fields) must remain stable.
   - Any new property must be backward-compatible (nullable default).
   - Export `serial_number == 0` as `null`.
3. **Deterministic Slug Generation (`toSlug()`):**
   - Normalization: Unicode NFD normalization, ASCII transliteration, lowercasing, non-alphanumeric replacement.
   - Standard buckets (`JUWAN_HOWARD`, `WANTLIST`): `[season]-[brand]-[theme]-[variant]-[number]-sn[serialNumber]`, omitting default themes (`Base Set`) and variants (`Base`).
   - Multi-player buckets (`BASEBALL`, `FLAWLESS`, `PANINI`): `[season]-[brand]-[theme|"base"]-[player]-[number]-sn[serialNumber]`, omitting `variant` so `market-data-cache.json` stays linked.
   - Collision resolution: append `-card<id>` on first collision, and `-card<id>-<index>` for subsequent collisions.
4. **Change Detection & Cache Eviction:**
   - `DatabaseChangeDetectorService` tracks a content signature over all 12 exported tables (`card` incl. `collection_id`, `collection_bucket`, `card_player`, `player`, `grading`, `sport`, `team`, `season`, `card_brand`, `card_theme`, `variant`, `card_manufacturer` — row count + CRC32 checksum per table, 24 values).
   - When external or internal changes are detected, Caffeine caches are evicted and all 5 JSON files are atomically synced to the directory of `export.json.sync-path` via a single `findAllWithDetails()` query.
5. **CSV & HTML Export Standards:**
   - **RFC 4180 CSV Conformance:** Enclose fields containing commas, quotes, or newlines in double quotes with internal quotes escaped as `""`.
   - **Virtual Threads for Parallelism:** Use Java Virtual Threads (`Executors.newVirtualThreadPerTaskExecutor()`) for CPU/IO-bound zip batch exports (`/export/html`).
   - **XSS Sanitization:** Escape all user/entity strings embedded in HTML exports via `HtmlUtils.htmlEscape()`.
   - **Rate Limiting:** Protect heavy export endpoints using `ExportRateLimiter` (IP rate limiting + concurrency Semaphore).

## 2. Verification Steps

1. **Run Export, Slug & Change Detector Tests:**
   ```bash
   ./mvnw test -Dtest=*Export*Test,*Slug*Test,DatabaseChangeDetectorServiceTest,DatabaseChangeEventListenerTest
   ```
2. **Verify JSON, Slugs & Downstream Stability:**
   - Confirm all 21 `CardJsonDto` fields serialize accurately and `serial_number == 0` exports as `null`.
   - Confirm dual slug conventions and deterministic `-card<id>` collision resolution across all 5 files.
   - Confirm `CardUrlStabilityTest` passes in `card-collectionJava`.
