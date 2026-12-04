# isolation-levels-demo

JUnit tests that run two concurrent transactions on Postgres 16 for each isolation anomaly.

## Goal
Show dirty read, non-repeatable read, phantom and write skew with two JDBC connections, and which isolation level prevents each one.

## Run it
Needs Java 21, Maven and Docker (Testcontainers starts `postgres:16.6-alpine`).

```
mvn -q test
```
Expected: `IsolationTest` passes with 6 tests (run without `-q` to see `Tests run: 6, Failures: 0`). With `-q` the only output is a few SLF4J warnings.

Run a single test: `mvn test -Dtest=IsolationTest#serializablePreventsWriteSkew`.

## Where to look
- `src/test/java/lab/IsolationTest.java`: the whole experiment.
- `pom.xml`: standalone Maven project; persistence stack is PostgreSQL JDBC driver (no ORM).

## What it proves
- READ UNCOMMITTED behaves as READ COMMITTED in Postgres, so a dirty read never happens (`dirtyReadNeverHappensInPostgres`).
- READ COMMITTED returns a different answer to the same query, and a new row appears (`nonRepeatableReadAtReadCommitted`, `phantomAtReadCommitted`).
- REPEATABLE READ keeps the snapshot (no changed status, no phantom) but still allows write skew: both doctors go off call and `onCall()` is 0.
- SERIALIZABLE makes the second commit fail with SQLState `40001`, and one doctor stays on call.

## Trade-offs
- Higher isolation means retries on `40001`, which the caller must implement.
- The results are specific to Postgres; other databases behave differently at the same level names.
- Statements are interleaved by hand in one thread, so this shows the anomalies, not real timing races.

## When not to use it
- As a guide to isolation on MySQL, Oracle or SQL Server.
- As a replacement for load tests of real contention.

Back to the [repository overview](../README.md).
