---
trigger: glob
globs: "**/CardJsonDto.kt,**/CardExport*.kt,**/Slug*.kt,**/DatabaseChangeDetector*.kt,**/db/migration/**"
description: "Backward-compatibility contract for card-collectionJava (CardJsonDto, deterministic slugs, 12-table change signature, 5-file bucket export) and Flyway migration immutability."
---

# Export Contract & Flyway Schema Invariants

- **Flyway Immutability:** Never modify or delete already-merged migration files in `src/main/resources/db/migration/`. Add new `V<version>__<description>.sql` or `V<timestamp>__<description>.sql` files only and keep `src/main/resources/sql/dump/Dump.sql` synchronized.
- **`CardJsonDto` Stability:** Preserve all 21 exported fields (18 core + `packOdds`, `gradingCertNumber`, `gradingUrl`) consumed by downstream `card-collectionJava`. Any new property must be nullable with a backward-compatible default.
- **Multi-File Bucket Export:** All 5 `collection_bucket` rows export atomically to their configured `export_filename` (`cards.json`, `wantlist.json`, `baseball.json`, `flawless.json`, `panini.json`) in a single DB query (`findAllWithDetails()` grouped by `collection.id`). Export `serial_number == 0` as `null`.
- **Deterministic Slugs (`toSlug()`):** Preserve Unicode NFD normalization, kebab-case sanitization, and deterministic `-card<id>` / `-card<id>-<index>` collision resolution:
  - `JUWAN_HOWARD` / `WANTLIST`: `[season]-[brand]-[theme]-[variant]-[number]-sn[serial]`, omitting default `Base Set` / `Base`.
  - `BASEBALL` / `FLAWLESS` / `PANINI`: `[season]-[brand]-[theme|"base"]-[player]-[number]-sn[serial]`, omitting `variant` so `market-data-cache.json` keys stay linked.
- **Change Detection Signature:** Keep `DatabaseChangeDetectorService.SIGNATURE_TABLES` covering all 12 exported tables (`card` incl. `collection_id`, `collection_bucket`, `card_player`, `player`, `grading`, `sport`, `team`, `season`, `card_brand`, `card_theme`, `variant`, `card_manufacturer` — 24 values) so external edits reliably evict Caffeine caches and trigger 5-file JSON sync.
- **Verification:** Run `./mvnw test -Dtest=*Export*Test,*Slug*Test,DatabaseChangeDetectorServiceTest,DatabaseChangeEventListenerTest` before opening a PR.
