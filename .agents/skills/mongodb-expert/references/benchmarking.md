# Benchmarking, Monitoring & Performance Measurement

Baseline MongoDB 8.0, WiredTiger. **IA** = *MongoDB 8.0 in Action*; **DG** = *MongoDB: The Definitive Guide, 3rd ed.* Version-gated features tagged `(≥X.Y)`.

## Benchmarking methodology

- **Use production-like data volume.** Indexes help most on realistically-sized collections; a query fast on 100 docs can blow up at 10M. A COLLSCAN can even beat an index when returning a large fraction of a collection.
- **Warm vs cold cache.** First access pages data in from disk (a *page fault*); after "preheating," repeat access is fast. A cold first run and a warm steady-state run measure different things — warm the cache before quoting steady-state numbers.
- **Isolate the variable.** Compare plans with `hint()`, but `explain()` the hinted query first — a forced index can be slower than none. Use `explain("allPlansExecution")` to see every candidate.
- **`executionTimeMillis` is contaminated by plan selection** — on a cold/multi-plan run it reflects *all* trial plans, not the winner. Re-run once the plan is cached, and trust the winning plan's per-stage `executionTimeMillisEstimate` and the examined/returned ratios.
- **Measure the tail, not the mean.** The books don't say "p95/p99" literally, but push the same discipline: capture *slow* ops via the profiler's `slowms` threshold and Atlas Query Profiler execution-time distributions. A good average hides the queries that hurt users.
- **Repeat runs / establish a baseline.** Page faults, lag, and queues must be tracked over time; a single sample lies.
- **Benchmark on production-like hardware.** Disk load is non-linear — there's a tipping point where performance degrades quickly. Know your current bottleneck (CPU vs I/O) before tuning: "no point reducing CPU use if you're using all the I/O throughput."

## The database profiler (`system.profile`)

Records ops into a per-DB capped collection. Slows mongod — profile only a slice of traffic (DG Ch18).

```
db.setProfilingLevel(2)            // profile everything (heavy: extra write + write-lock per read)
db.setProfilingLevel(1, 500)       // profile only ops slower than 500 ms
db.setProfilingLevel(0)            // off (default)
db.getProfilingLevel()
db.system.profile.find().pretty()
```

| Level | Meaning |
|---|---|
| 0 | off (default) |
| 1 | slow ops only (slower than `slowms`, default 100 ms) |
| 2 | everything (heavy penalty) |

- `slowms` also controls the **slow-op log threshold even when profiling is off** — don't leave it low (floods the log). Profiling level is **not persistent** (cleared on restart).
- Key `system.profile` fields: `op`, `ns`, `millis` (primary slow-query signal), `keysExamined`, `docsExamined`, `nreturned`, `planSummary` (`COLLSCAN` = red flag), `execStats`, `client`/`appName`, and `queryHash`/`planCacheKey` `(≥4.2)` (group entries by query shape).

## explain("executionStats") for single-query benchmarking

Ideal is the **golden ratio** `totalKeysExamined == totalDocsExamined == nReturned`.

- **Efficient** (IA 7.3): `find({runtime:100})` → IXSCAN, nReturned 719 / keys 719 / docs 719, 3 ms.
- **Inefficient** (IA 7.7): `find({"imdb.rating":{$gte:7.6}})` no index → COLLSCAN, nReturned 3472 / keys 0 / **docs 21349**, 20 ms.

Atlas formalizes this as the **query-targeting score** = docs read / docs returned (1 = perfect). See metrics table in performance.md for full field meanings.

## Live monitoring tools & signals

### `db.currentOp()` / `db.killOp(opid)`
Snapshot of running ops. Filter for problems:
```
db.currentOp({ active:true, secs_running:{$gt:3}, ns:/^db1\./ })
```
Only yielding ops (finds/updates/removes) can be killed; killing mid-write can leave partial writes — use on noncritical/long ops. Ignore normal long-running internal ops (`local.oplog.rs`, `writebacklistener`).

### `mongostat` — server-wide, one line per interval
Key fields: op counts (`insert/query/update/delete/command`), `res` (resident memory — should be near machine RAM), **`qr|qw`** (read/write queue = contention signal), `ar|aw` (active clients), `conn`, `netIn/netOut`. `--discover` finds all cluster members. Snapshot tool — for long-term use Atlas/Ops Manager.

### `mongotop` — busiest collections
`mongotop --locks` = per-DB locking stats.

### `serverStatus` — master metrics doc
`db.serverStatus()`. Pull:
- **Page faults:** `.extra_info.page_faults` (cumulative since startup).
- **WiredTiger tickets:** `.wiredTiger.concurrentTransactions` — reads & writes each default to **128**; hitting 0 queues new ops. **`(≥7.0)` tickets adjust dynamically** so prolonged 0 is NOT necessarily overload; on **≤6.0** tickets are static so prolonged 0 = overload.
- **Queues:** `.globalLock.currentQueue` — consistently > 100 = contention.

### `dbStats` / `collStats` — sizing
```
db.stats(1024*1024)                    // MB scale
db.collection.stats()
```
`collStats`: `count`, `size` (uncompressed), `avgObjSize`, `storageSize` (compressed on disk), `totalIndexSize`, `indexSizes`. `Object.bsonsize(doc)` = one doc's byte size. Indexes are often larger than the data.

### `top`
`db.runCommand({top:1})` — cumulative read/write time **per collection**; reveals hot collections.

## Working set & "does it fit in RAM?"

**Working set** = the data + indexes the app actually uses (often ~90% of requests hit a core subset).

Performance tiers (fastest → slowest): (1) whole dataset in RAM; (2) **working set in RAM — the common target**; (3) indexes in RAM; (4) working-set of indexes in RAM; (5) nothing useful in RAM (avoid).

Estimate: plot data-access-by-age, pick the cutoff covering ~90% of requests; data+indexes inside that window = working set (+ fudge factor). **Symptom of too little RAM:** the working set can't stay resident → "constant churn back and forth from disk" and performance becomes unpredictable. Cross-check: on a dedicated box, resident memory should be a little less than total RAM.

## System-level signals (DG Ch22)

- **Page faults:** absolute number is meaningless alone — track over time vs a baseline; alert when faults rise *and* performance degrades.
- **I/O wait:** danger is when it's increasing / near 100% → disk overloaded.
- **CPU:** near 100% (× cores) most commonly means **a missing index on a frequent query**. Watch after each deploy.
- **Queues (qr/qw):** empty is best; a large, ever-present queue = mongod can't keep up — shed load fast.
- **Free disk:** monitor ahead; remedies: add a shard, drop unused indexes, compact on a secondary, migrate to larger disks member-by-member.

## Monitoring replication (DG Ch22)

- **Replication lag** = last-op-on-primary − last-op-applied-on-secondary; want ≈ 0. Growing "one second per second" = stuck (network, or a missing `_id` index).
- MongoDB prioritizes writes over reads, so secondaries fall behind on overloaded systems; throttle via write concern `w`, or offload reads.
- **Phantom lag trap:** on a near-idle system, lag can *spike* from sampling variation, not real lag — single samples on idle systems are unreliable.
- **Oplog window = your maintenance window.** Inspect: `rs.printReplicationInfo()` (size & time window), `rs.printSecondaryReplicationInfo()` (per-secondary lag).

## Atlas monitoring (generic guidance, IA Ch21)

- **Performance Advisor** (M10+): suggests indexes per query shape, each with a query-targeting score.
- **Query Profiler / Real-Time Performance Panel / Namespace Insights**: slow queries, live CPU/mem/disk/net, per-collection latency. Analyze **per node** (`--processName`), not the whole cluster.
- **Recommended alert thresholds:** CPU steal > 10%; queues > 100; query targeting (scanned:returned) ≥ 50; connections at 80–90% of capacity.

## Common measurement traps

1. Cold vs warm cache — report which you measured.
2. Tiny datasets mislead.
3. `executionTimeMillis` on a cold/multi-plan run includes all trial plans.
4. Benchmarking mid index-build (index not counted/usable until built).
5. Single-run noise — track over time; "phantom lag" on idle systems is an artifact.
6. Sharded explain is a per-shard conglomerate — read per-shard; in Atlas analyze per node.
7. The profiler perturbs what it measures (level 2 especially).
8. Phantom writes: killing ops during a bulk load may not stop buffered unacknowledged writes — use acknowledged writes.
9. Forcing the wrong index with `hint()` — explain first.
10. Dynamic tickets `(≥7.0)`: prolonged 0 available tickets is not an overload signal (is on ≤6.0).
