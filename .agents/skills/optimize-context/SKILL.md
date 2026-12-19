---
name: optimize-context
description: Audit agent context budgets, eliminate rule bloat, run recursive self-improvement (/learn), and align setup with Antigravity Orchestrator, hooks, and cross-repo skill sharing. Trigger when auditing token usage or optimizing agent setup.
---

# Context Optimization & Recursive Self-Improvement Skill

Routine for keeping prompt overhead minimal, removing unused configs, ingesting learned patterns (`/learn`), and staying aligned with current Antigravity capabilities.

## 1. Context Budget & Hygiene Invariants
- **Root `AGENTS.md` Budget:** Keep `AGENTS.md` strictly **<= 35 lines** (~400 tokens) with universal invariants only — zero duplicated skill router tables.
- **Scoped Rules (`.agents/rules/*.md`):** Every rule file must carry YAML frontmatter (`trigger: glob` or `trigger: model_decision`) so it loads only when relevant.
- **Progressive Skills (`.agents/skills/*/SKILL.md`):** Keep concise YAML frontmatter (`name`, `description` <= 50 tokens) and non-overlapping runbooks.
- **Deterministic Hooks (`.agents/hooks.json`):**
  - `SessionStart` (`./scripts/session-start.sh`): Inject live git branch and dirty-file summary once per session.
  - `PreToolUse` (`./scripts/pre-tool-guard.sh`): Enforce `main` edit/commit blocks, secret read/write/staging blocks, `git add .` blocks, and bounded reads on `Dump.sql`, `cards.json`, `backups/`, `*.zip`, and `*.sql.gz`.
- **Dataset & Secret Isolation:** Keep `.geminiignore` aligned with `.gitignore` and never read `Dump.sql` (~173 KB), `cards.json` (~770 KB), or export archives in full.

## 2. Recursive Self-Improvement Loop (`/learn`)
Trigger on user corrections, repeated command friction, or scheduled audits:
1. **Observe & Diagnose:** Identify the smallest delta preventing wasted tokens or errors.
2. **Guardrail Check:** Route 1-line absolute invariants to `AGENTS.md`, glob-scoped contracts to `.agents/rules/`, procedures to `.agents/skills/`, and hard blocks to `.agents/hooks.json`.
3. **Surgical Adaptation:** Apply minimal `edit_file` diffs and remove superseded rules at the same time. Never weaken branch protection, secret guards, Flyway immutability, or `CardJsonDto` compatibility.
4. **Verify & PR:** Validate hook JSON/scripts, run `./mvnw test-compile`, and open a PR on an isolated `chore/*` branch.

## 3. Current Antigravity Execution Patterns
- **Orchestrator (Plan / Execute Split):** Use **Orchestrator** (Gemini 4 Neon / Carbon planner paired with Gemini 4 Hydrogen executor) for multi-step features, query refactors, and schema migrations.
- **Subagent Offloading (`invoke_subagent`):** Offload verbose Maven builds (`./mvnw clean verify`) so only a concise **Executive Memo** enters main context.
- **Parallel Workflows (`run_workflow`):** Use Python workflow scripts to fan out independent audits across modules or migrations.
- **Cross-Project Reuse (`.agents/skills.json`):** Share common Java/git/context skills across sibling repos (`card-collection` ↔ `card-collectionJava`) via `.agents/skills.json` `inherits` instead of copying scripts.
