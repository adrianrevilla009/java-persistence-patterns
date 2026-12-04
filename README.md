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

## Repository layout

Each folder is an independent Maven project (there is no parent POM). Almost all code lives in a single test class under `src/test/java/lab/`; `read-replica-routing` also has its router in `src/main/java/lab/RoutingDataSource.java`.

```
java-persistence-patterns/
├── isolation-levels-demo/            # plain JDBC + PostgreSQL driver
├── optimistic-vs-pessimistic-lock/   # Hibernate ORM
├── n-plus-one-and-batching/          # Hibernate ORM
├── second-level-cache/               # Hibernate ORM + hibernate-jcache + Ehcache
├── envers-audit/                     # Hibernate ORM + Envers
├── soft-delete/                      # Hibernate ORM (@SoftDelete)
├── read-replica-routing/             # plain JDBC, two Postgres containers
└── sharding-citus/                   # plain JDBC, Citus container
```

## Versions used

Taken from the `pom.xml` files: Hibernate ORM 6.6.4.Final, PostgreSQL JDBC driver 42.7.4, JUnit Jupiter 5.11.4, Testcontainers 1.20.4, `maven.compiler.release` 21.

## Quick start

```
git clone https://github.com/adrianrevilla009/java-persistence-patterns.git
cd java-persistence-patterns/isolation-levels-demo
mvn test
```

Docker must be running; the first run pulls the Postgres image, so it takes longer. To run a single test method: `mvn test -Dtest=IsolationTest#serializablePreventsWriteSkew`.

To run every folder in turn from the repository root:

```
for d in */; do (cd "$d" && mvn -q test) || break; done
```

## Troubleshooting

- `Could not find a valid Docker environment`: start Docker (or a compatible runtime) before running Maven.
- Some tests log Postgres errors on purpose (lock NOWAIT failure, duplicate key); these are expected and the build still ends in `BUILD SUCCESS`. Each folder README says which one to expect.
- Tests in `read-replica-routing` start two containers and `sharding-citus` pulls a larger image, so they are the slowest to start.

## How to read it

Start with `isolation-levels-demo`, which uses plain JDBC, then move to the Hibernate folders. Run each folder on its own from inside its directory.

Every folder README follows the same layout: Goal, Run it, What it proves, Trade-offs, When not to use it.

## License

See [`LICENSE`](./LICENSE).
