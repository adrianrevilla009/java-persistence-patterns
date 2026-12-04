# envers-audit

An `@Audited` Hibernate `Order` entity whose add, modify and delete history is read back with Envers.

## Goal
Show that Envers records every change as a revision and lets you read the entity as it was at any revision.

## Run it
Needs Java 21, Maven and Docker (Testcontainers starts `postgres:16.6-alpine`).

```
mvn test
```
Expected: `EnversAuditTest` passes with 1 test and `BUILD SUCCESS`.

Run a single test: `mvn test -Dtest=EnversAuditTest#everyChangeIsAVersionedRow`.

## Where to look
- `src/test/java/lab/EnversAuditTest.java`: the whole experiment.
- `pom.xml`: standalone Maven project; persistence stack is Hibernate ORM + Envers.

## What it proves
- Persisting, updating and removing order 1 in three transactions gives exactly 3 revisions.
- `reader.find` at each revision returns status `NEW`, then `PAID`, then `null` for the deleted state.
- `forRevisionsOfEntity` lists the revision types in order: `ADD`, `MOD`, `DEL`.
- The audit tables are created by `hibernate.hbm2ddl.auto=create-drop` in `EnversAuditTest.boot`.

## Trade-offs
- Every write also inserts audit rows, which adds storage and write cost.
- The default revision entity records no user; who made the change needs a custom revision entity.
- Schema changes to audited tables must be mirrored in the `_aud` tables.

## When not to use it
- For high-volume tables where full history is not needed.
- When you need event-sourcing semantics rather than a change log.

Back to the [repository overview](../README.md).
