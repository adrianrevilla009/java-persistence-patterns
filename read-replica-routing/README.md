# read-replica-routing

`RoutingDataSource`, a small framework-free router that sends connections to a primary or a replica, tested with two Postgres containers.

## Goal
Show read/write routing with a thread-bound flag, and the stale-read problem that replicas bring.

## Run it
Needs Java 21, Maven and Docker (Testcontainers starts two `postgres:16.6-alpine` containers).

```
mvn test
```
Expected: `RoutingTest` passes with 3 tests and `BUILD SUCCESS`.

Run a single test: `mvn test -Dtest=RoutingTest#writeOnReplicaPathFails`.

## Where to look
- `src/test/java/lab/RoutingTest.java`: the whole experiment.
- `src/main/java/lab/RoutingDataSource.java`: the router under test.
- `pom.xml`: standalone Maven project; persistence stack is PostgreSQL JDBC driver (no ORM, no framework).

## What it proves
- `RoutingDataSource.on(REPLICA, ...)` reads from the replica, `on(PRIMARY, ...)` and the default read from the primary.
- A write on the replica path fails with SQLState `25006` (read-only transaction), because the replica `DataSource` uses `setReadOnlyMode("always")`.
- A row written to the primary is missing on the replica, so reads there are stale until pinned to the primary.
- There is no real replication: the two containers are seeded by hand, so the lag is deterministic. Real streaming replication was not run.

## Trade-offs
- Replica reads are eventually consistent; read-your-writes needs pinning after a write.
- The thread-local flag does not follow work onto other threads or reactive pipelines.
- `asDataSource()` delegates every call except `getConnection()` to the primary.

## When not to use it
- When all reads must see the latest write.
- As a production router; use a framework or a proxy with health checks and failover.

Back to the [repository overview](../README.md).
