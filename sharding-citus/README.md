# sharding-citus

A test that distributes an `orders` table across 8 shards on a single-node Citus 12.1 container.

## Goal
Show how a distributed table is spread over shards and how the shard key decides whether a query hits one shard or all.

## Run it
Needs Java 21, Maven and Docker (Testcontainers starts `citusdata/citus:12.1`).

```
mvn test
```
Expected: `CitusTest` passes with 2 tests and `BUILD SUCCESS`.

Run a single test: `mvn test -Dtest=CitusTest#shardKeyFilterTouchesOneShardOthersFanOut`.

## Where to look
- `src/test/java/lab/CitusTest.java`: the whole experiment.
- `pom.xml`: standalone Maven project; persistence stack is PostgreSQL JDBC driver (no ORM).

## What it proves
- `create_distributed_table('orders', 'customer_id')` with `citus.shard_count = 8` creates 8 shards in `citus_shards`.
- All 1000 inserted rows are still visible through one `count(*)`.
- `explain` of a query filtered on `customer_id = 7` reports `Task Count: 1` (router query).
- A filter on `total > 10` reports `Task Count: 8` (scatter-gather).

## Trade-offs
- The shard key must be in every primary and unique key, and in most queries, to avoid fan-out.
- Cross-shard joins and transactions cost more than single-node ones.
- Rebalancing and choosing a key need design up front.

## When not to use it
- For a multi-node cluster: this is one node, so network cost, rebalancing and failover were not exercised.
- For data that fits comfortably on a single Postgres.

Back to the [repository overview](../README.md).
