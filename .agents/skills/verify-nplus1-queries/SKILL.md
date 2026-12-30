---
name: verify-nplus1-queries
description: Validate JPA queries, Specifications, count-query fetch guards, and batch sizing to prevent N+1 query regressions.
---

# Verify N+1 Queries Skill

Use this skill when introducing or modifying repository queries, card filters, pagination, or dynamic `Specification<Card>` predicates.

## 1. Data Fetching & Specification Invariants

1. **Explicit Fetch Joins in Repositories:**
   - Provide dedicated repository methods using `LEFT JOIN FETCH` (such as `findAllWithDetails()`) when details and relations are required for rendering or serialization.
2. **Count Query Guarding in Dynamic Specifications:**
   - In dynamic `Specification<Card>`, filter to-many relations using `EXISTS` subqueries (avoiding duplicate rows and `DISTINCT`), and execute to-one fetch joins ONLY on entity selects — never on pagination count queries.
   - Guard root fetch operations with:
     ```kotlin
     if (Card::class.java.isAssignableFrom(query.resultType)) {
         root.fetch<Card, CollectionBucket>("collection", JoinType.LEFT)
         root.fetch<Card, Season>("season", JoinType.LEFT)
         root.fetch<Card, Variant>("variant", JoinType.LEFT)
         root.fetch<Card, CardTheme>("theme", JoinType.LEFT)
         root.fetch<Card, CardBrand>("brand", JoinType.LEFT)
         root.fetch<Card, CardManufacturer>("manufacturer", JoinType.LEFT)
         root.fetch<Card, Grading>("grading", JoinType.LEFT)
     }
     ```
   - To avoid in-memory pagination on `cardPlayers`, `CardService` initializes players, sports, and teams for each page via chunked `cardRepository.fetchPeopleByIds(ids)`.
3. **Batch Sizing on Collections:**
   - Annotate `@OneToMany` relationships (such as `cardPlayers` in `Card`) with Hibernate `@BatchSize(size = 100)` to eliminate N+1 queries if lazy associations are traversed.
4. **Transactional Read Boundary:**
   - Never trigger lazy loading outside transactional boundaries. Always annotate read operations with `@Transactional(readOnly = true)`.

## 2. Verification Protocol

1. **Run Repository, Specification & Filter Tests:**
   ```bash
   ./mvnw test -Dtest=CardRepositoryTest,CardSpecificationTest,FilterDataControllerTest
   ```
2. **Check Hibernate SQL Logs:**
   - Verify that querying cards with relationships (`manufacturer`, `brand`, `theme`, `variant`, `grading`, `cardPlayers`) uses `LEFT JOIN FETCH` or batch loading rather than secondary per-entity `SELECT` statements.
