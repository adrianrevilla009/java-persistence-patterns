# soft-delete

A Hibernate `Customer` entity annotated with `@SoftDelete`, tested on Postgres.

## Goal
Show that `@SoftDelete` turns a delete into a flag update and hides the row, and show the unique-constraint gotcha.

## Run it
Needs Java 21, Maven and Docker (Testcontainers starts `postgres:16.6-alpine`).

```
mvn test
```
Expected: `SoftDeleteTest` passes with 2 tests and `BUILD SUCCESS`. The log shows one expected `duplicate key value violates unique constraint "email_addr_key"` error.

Run a single test: `mvn test -Dtest=SoftDeleteTest#removeHidesTheRowButKeepsIt`.

## Where to look
- `src/test/java/lab/SoftDeleteTest.java`: the whole experiment.
- `pom.xml`: standalone Maven project; persistence stack is Hibernate ORM.

## What it proves
- After `em.remove`, `find` returns `null` and a JPQL query returns only the other customer.
- The row is still in the table: a native query counts 1 row with `deleted = true`.
- A unique column still blocks reuse of a soft-deleted value: inserting `a@x` again fails with a `PersistenceException` (`uniqueConstraintsStillSeeDeletedRows`, which uses a plain `email` table).

## Trade-offs
- Deleted rows stay forever unless you purge them, and they still count towards table size and indexes.
- Unique constraints need a partial index or a composite key to allow reuse.
- Native queries and other tools do not apply the `deleted` filter.

## When not to use it
- When data must really be erased, for example for privacy requests.
- For tables with unique business keys that users re-create often.

Back to the [repository overview](../README.md).
