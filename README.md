# java-persistence-patterns

Eight small, runnable Java persistence experiments on real Postgres (Testcontainers): isolation anomalies, locking, N+1, caching, audit, soft delete, replica routing and sharding. Each one shows the behaviour in a test, using a tiny Orders-style domain.

## What is inside

| Folder | What it shows | Run |
| --- | --- | --- |
| [`isolation-levels-demo`](./isolation-levels-demo) | Dirty read, non-repeatable read, phantom and write skew with two JDBC connections | `mvn -q test` |
| [`optimistic-vs-pessimistic-lock`](./optimistic-vs-pessimistic-lock) | Hibernate `@Version` conflict with retry, and `PESSIMISTIC_WRITE` with NOWAIT | `mvn -q test` |
| [`n-plus-one-and-batching`](./n-plus-one-and-batching) | Statement counts for a naive loop, `join fetch` and `@BatchSize` | `mvn -q test` |
| [`second-level-cache`](./second-level-cache) | Hibernate second-level cache miss, hit and evict via Ehcache (JCache) | `mvn -q test` |
| [`envers-audit`](./envers-audit) | Hibernate Envers revisions for add, modify and delete, with time-travel reads | `mvn -q test` |
| [`soft-delete`](./soft-delete) | Hibernate `@SoftDelete` and the unique-constraint gotcha | `mvn -q test` |
| [`read-replica-routing`](./read-replica-routing) | A thread-bound primary/replica `DataSource` router and stale reads | `mvn -q test` |
| [`sharding-citus`](./sharding-citus) | A Citus distributed table, router queries versus scatter-gather | `mvn -q test` |

## Prerequisites

- Java 21
- Maven 3.8 or newer
- Docker (Testcontainers starts `postgres:16.6-alpine`, and `citusdata/citus:12.1` for `sharding-citus`)

## How to read it

Start with `isolation-levels-demo`, which uses plain JDBC, then move to the Hibernate folders. Run each folder on its own from inside its directory.
