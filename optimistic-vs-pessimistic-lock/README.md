# optimistic-vs-pessimistic-lock

A Hibernate `Account` entity with a `@Version` column, tested with two competing sessions on Postgres.

## Goal
Show how optimistic locking detects a lost update and how pessimistic locking blocks a second writer, each with a retry.

## Run it
Needs Java 21, Maven and Docker (Testcontainers starts `postgres:16.6-alpine`).

```
mvn test
```
Expected: `LockingTest` passes with 2 tests and `BUILD SUCCESS`. The log also shows a Postgres error `could not obtain lock on row in relation "account"`; that is the expected NOWAIT failure.

Run a single test: `mvn test -Dtest=LockingTest#optimisticConflictThenRetry`.

## Where to look
- `src/test/java/lab/LockingTest.java`: the whole experiment.
- `pom.xml`: standalone Maven project; persistence stack is Hibernate ORM.

## What it proves
- In `optimisticConflictThenRetry`, two sessions read version 0; the second commit throws `OptimisticLockException`, and a retried unit of work leaves the balance at 130.
- In `pessimisticWriteBlocksSecondWriter`, `PESSIMISTIC_WRITE` (`SELECT ... FOR UPDATE`) in one session makes the second session fail at once with lock timeout 0.
- After the first session commits, a new `PESSIMISTIC_WRITE` succeeds and the balance is 105.

## Trade-offs
- Optimistic locking costs nothing when there is no contention, but conflicting writers must retry whole units of work.
- Pessimistic locks hold a row and a connection, and can deadlock or queue under load.
- The test uses `hibernate.hbm2ddl.auto=create-drop` and a plain `Configuration`, not a framework.

## When not to use it
- For hot rows with constant contention, where optimistic retries storm; consider a pessimistic lock or an atomic `UPDATE`.
- For long user "think time", where a database lock would be held far too long.

Back to the [repository overview](../README.md).
