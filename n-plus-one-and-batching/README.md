# n-plus-one-and-batching

Hibernate `Customer` and `Order` entities where a test counts the SQL statements Hibernate prepares.

## Goal
Make the N+1 query problem measurable and show two fixes: `join fetch` and `@BatchSize`.

## Run it
Needs Java 21, Maven and Docker (Testcontainers starts `postgres:16.6-alpine`).

```
mvn test
```
Expected: `NPlusOneTest` passes with 3 tests and `BUILD SUCCESS`.

Run a single test: `mvn test -Dtest=NPlusOneTest#joinFetchIsOneStatement`.

## Where to look
- `src/test/java/lab/NPlusOneTest.java`: the whole experiment.
- `pom.xml`: standalone Maven project; persistence stack is Hibernate ORM.

## What it proves
- With 5 customers of 3 orders each, a plain query plus touching each lazy collection prepares 6 statements (1 + 5).
- `select distinct c from Customer c join fetch c.orders` prepares 1 statement.
- `@BatchSize(size = 10)` on the collection (the `BatchedCustomer` entity) prepares 2 statements, because 5 parents fit in one batch.
- Counts come from `hibernate.generate_statistics` and `getPrepareStatementCount()`.

## Trade-offs
- `join fetch` of a collection duplicates parent rows and cannot be combined with pagination safely.
- `@BatchSize` keeps queries simple but still issues extra statements, one per batch.
- The dataset is tiny; it shows statement counts, not timings.

## When not to use it
- To tune real query latency; use a profiler and `EXPLAIN` on production-sized data.
- When a DTO projection returns exactly the columns needed, which avoids the problem.

Back to the [repository overview](../README.md).
