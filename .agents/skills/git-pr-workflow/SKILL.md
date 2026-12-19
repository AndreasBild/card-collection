---
name: git-pr-workflow
description: Run the 6-stage git branching, quality gate verification, selective commit staging, and PR lifecycle. Trigger when committing code, opening a PR, or syncing main after merge.
---

# Git & PR Workflow Skill

## 1. The 6-Stage Lifecycle

```mermaid
flowchart LR
    S1["1. Analyse & Intent"] --> S2["2. Design & Contract"]
    S2 --> S3["3. Work Isolation"]
    S3 --> S4["4. TDD & Code"]
    S4 --> S5["5. Quality Gate"]
    S5 --> S6["6. PR & CI Review"]
```

### Stage 1: Analysis & Context Gathering
- Inspect Flyway migrations, JPA entities, repository specifications, and Caffeine cache TTLs.
- Evaluate downstream impact on `card-collectionJava` export contracts.

### Stage 2: Architecture & Interface Design
- Formalize Flyway DDL (`V...__...sql`), DTO mappings (`CardJsonDto`), and transactional boundaries (`@Transactional(readOnly = true)`).

### Stage 3: Branching & Work Isolation
- **Branch Protection:** Never edit or commit directly on `main` (enforced via `.agents/hooks.json`).
- **Branch Creation:** Create a dedicated topic branch before editing:
  - `feat/<description>` or `feature/<description>` for new capabilities
  - `fix/<description>` for defect fixes
  - `chore/<description>` for configuration, skills, documentation, and dependencies
  - `migration/<description>` for schema updates

### Stage 4: TDD & Fast Inner Loop
- Iterate rapidly with `./mvnw test-compile` and `./mvnw test -Dtest=TargetClassTest`.
- Zero stubs or TODOs permitted.

### Stage 5: Quality Gate & Local Verification
- Run full suite: `./mvnw clean verify` (or offload to `invoke_subagent`).
- Validate Flyway scripts, dump synchronization (`Dump.sql`), and DTO backward compatibility.

### Stage 6: Selective Commit, PR & Sync
- **Selective Staging:** Stage only files explicitly modified for the task (`git add <specific-file>`). **Never** run `git add .` or `git add -A` (enforced via `.agents/hooks.json`). Never stage `src/main/resources/application.properties` local edits, `application-local.properties`, `card_collection.spf`, or unrelated DB dumps.
- **Conventional Commit:** Use a semantic commit message (e.g., `feat(export): ...`, `fix(query): ...`, `chore(agent): ...`).
- **Push & Open PR:**
  ```bash
  git push -u origin <branch-name>
  gh pr create --base main --fill
  ```
- **Merge & Sync:** If branch protection allows CLI merge, run `gh pr merge --squash --delete-branch`. If GitHub base branch policy prohibits CLI merge, **never** bypass with `--admin` — report the PR URL for Web UI merge. Once merged, sync local `main` with separate prefix-matchable commands:
  ```bash
  git fetch origin main
  git checkout main
  git merge --ff-only origin/main
  git branch -d <branch-name>
  ```
