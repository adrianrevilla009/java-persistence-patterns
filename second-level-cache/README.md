# second-level-cache

A cacheable Hibernate `Product` entity backed by Ehcache through JCache, tested against Postgres.

## Goal
Show a second-level cache miss, hit and eviction by counting cache statistics and SQL statements.

## Run it
Needs Java 21, Maven and Docker (Testcontainers starts `postgres:16.6-alpine`).

```
mvn test
```
Expected: `SecondLevelCacheTest` passes with 1 test and `BUILD SUCCESS`.

Run a single test: `mvn test -Dtest=SecondLevelCacheTest#missThenHitThenMissAfterEvict`.

## Where to look
- `src/test/java/lab/SecondLevelCacheTest.java`: the whole experiment.
- `pom.xml`: standalone Maven project; persistence stack is Hibernate ORM + hibernate-jcache + Ehcache.

## What it proves
- The first load in a fresh session is a cache miss and prepares 1 SQL statement.
- The second load in another fresh session is a cache hit and prepares no new statement.
- After `sf.getCache().evict(Product.class, 1L)` the next load is a miss again and the statement count is 2.
- The entity uses `@Cacheable` and `@Cache(usage = READ_WRITE)`; the cache is configured in `SecondLevelCacheTest.boot`.

## Trade-offs
- Cached entities can be stale if rows change outside Hibernate or on other nodes.
- The Ehcache region is local to the JVM; a cluster needs a distributed provider.
- Memory use and eviction policy must be sized per region.

## When not to use it
- For frequently updated entities, where invalidation outweighs the saved reads.
- When the database is shared with writers that bypass Hibernate.

Back to the [repository overview](../README.md).
