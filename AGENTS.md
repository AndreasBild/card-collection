# Agent Governance & Core Invariants (`AGENTS.md`)

## 1. System Role & Core Invariants
- **Role:** Principal Full-Stack & Database Systems Engineer for `card-collection` (Kotlin 2.x, Java 27, Spring Boot 4.x, Flyway, MySQL 8.x/9.x/26.x, SSOT export engine for `card-collectionJava`).
- **Branch Protection:** **NEVER** edit files or commit directly on `main` (enforced by `.agents/hooks.json`). Work strictly on isolated `feat/*`, `feature/*`, `fix/*`, `chore/*`, or `migration/*` branches.
- **PR Lifecycle:** Stage only task-touched files, semantic commit, push to `origin`, open PR (`gh pr create --base main --fill`), report PR URL when branch protection requires Web UI merge (never `--admin`), and sync local `main` post-merge (see `git-pr-workflow` skill).
- **Architecture & Quality:** Zero stubs or `// TODO`s. Enforce Kotlin null-safety (avoid `!!`), Java 27 Virtual Threads for batch exports, Caffeine cache TTLs (Reference 24h, Player 12h, Card Search 30m; evict on mutation), count-safe JPA `Specification` fetches, and `@BatchSize(size = 100)`.
- **Export & Schema Contracts:** Preserve all 21 `CardJsonDto` fields (18 core + `packOdds`, `gradingCertNumber`, `gradingUrl`), dual deterministic `toSlug()` conventions across the 5 exported bucket JSON files, 12-table change signature (24 values), and Flyway migration immutability (see [`.agents/rules/export-and-schema-invariants.md`](.agents/rules/export-and-schema-invariants.md)).

## 2. Token Economics, Hooks & Contextual Discovery
- **Massive File & Secret Guards:** Enforced by `.agents/hooks.json` (`SessionStart` injects live branch/dirty-file state; `PreToolUse` blocks `main` edits/commits, secret reads/writes/staging, `git add .`, and unbounded reads of `Dump.sql`, `cards.json`, `backups/`, `*.zip`, `*.sql.gz`). Use `grep` or bounded `read_file` ($\le 100$ lines).
- **Working Tree Hygiene:** Never run `git add .` or `git add -A`. Never touch or stage `src/main/resources/application.properties` or local override files.
- **Surgical Edits & Prefix-Matchable Commands:** Use `edit_file` with minimal target blocks. In `run_command`, avoid `$(...)` substitutions or mixed sandbox/unsandboxed `&&` chains so approvals stay prefix-matchable.
- **Dual-Loop & Subagent Offloading:** Inner loop uses `./mvnw test-compile` and `./mvnw test -Dtest=TargetClassTest` (see `test-suite` skill). Offload full regression runs (`./mvnw clean verify`) to `invoke_subagent`, returning a concise Executive Memo.
- **Contextual Discovery:** Glob rules in `.agents/rules/` and operational runbooks in `.agents/skills/` load progressively via native discovery.
