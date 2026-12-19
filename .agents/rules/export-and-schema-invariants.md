---
trigger: glob
globs: "**/CardJsonDto.kt,**/CardExport*.kt,**/Slug*.kt,**/DatabaseChangeDetector*.kt,**/db/migration/**"
description: "Backward-compatibility contract for card-collectionJava (CardJsonDto, deterministic slugs, 11-table change signature) and Flyway migration immutability."
---

# Export Contract & Flyway Schema Invariants

- **Flyway Immutability:** Never modify or delete already-merged migration files in `src/main/resources/db/migration/`. Add new `V<timestamp>__<description>.sql` files only and keep `src/main/resources/sql/dump/Dump.sql` synchronized.
- **`CardJsonDto` Stability:** Preserve all 18 exported fields consumed by downstream `card-collectionJava`. Any new property must be nullable with a backward-compatible default.
- **Deterministic Slugs (`toSlug()`):** Preserve Unicode NFD normalization, kebab-case sanitization, omission of default `Base Set` / `Base`, and deterministic `-card<id>` / `-card<id>-<index>` collision resolution.
- **Change Detection Signature:** Keep `DatabaseChangeDetectorService.SIGNATURE_TABLES` covering all 11 exported tables (row count + CRC32 checksum over exported columns) so external edits reliably evict Caffeine caches and trigger `cards.json` sync.
- **Verification:** Run `./mvnw test -Dtest=*Export*Test,*Slug*Test,DatabaseChangeDetectorServiceTest,DatabaseChangeEventListenerTest` before opening a PR.
