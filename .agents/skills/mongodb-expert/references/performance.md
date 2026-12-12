# Performance Optimization (Indexes, explain(), Aggregation)

Baseline MongoDB 8.0. **IA** = *MongoDB 8.0 in Action*; **DG** = *MongoDB: The Definitive Guide, 3rd ed.* Version-gated features tagged `(≥X.Y)`.

## Index fundamentals

- An index is an ordered WiredTiger B-tree storing a search key + a pointer to the document, letting MongoDB avoid a full **collection scan**.
- Trade-off: reads get orders of magnitude faster, but **every write touching an indexed field must update the index** — costly on write-heavy collections.
- `_id` index is automatic, unique, and cannot be dropped.
- Limits: **64 indexes/collection**; **compound index max 32 fields**. (The pre-4.2 1024-byte key cap was removed `(≥4.2)`, but oversized keys silently aren't indexed.)
- Create: `db.coll.createIndex({field: 1})` (1 asc, -1 desc). Idempotent.

## The ESR rule (compound index field order)

**Order keys: Equality → Sort → Range.** (IA Ch7; DG Ch5 states the same in words.)

```js
// Query:
db.movies.find({ year: 1914, "imdb.rating": { $gte: 7 } }).sort({ title: 1 })
// Optimal index — Equality(year), Sort(title), Range(imdb.rating):
db.movies.createIndex({ year: 1, title: 1, "imdb.rating": 1 })
```

- **Equality first** — narrows the key range most; put the **most selective** equality field first.
- **Sort next** — an ordered index enables a **non-blocking sort** (index supports the sort only if all keys before the sort keys have equality conditions).
- **Range last** — a range filter on a field placed *before* the sort key prevents the index from serving the sort.
- Goal metric: `nReturned ≈ totalKeysExamined ≈ totalDocsExamined`. DG's empirical example: a range-first index examined 850k keys for 9,903 results in 4.3 s; the ESR-correct index examined 9,903 keys in 37 ms.

## Index types

| Type | Create | Use for | Pitfalls |
|---|---|---|---|
| Single-field | `{f:1}` | equality/range on one field | direction irrelevant for single-key sort |
| Compound | `{a:1,b:1,c:1}` | multi-field queries/sorts (ESR) | only a **prefix** is usable (see below) |
| Multikey (arrays) | `{arr:1}` (auto) | query/sort array elements | **only ONE array field per index**; 1 entry per element; can't cover a query returning an array; can't index by position |
| Text | `{title:"text",body:"text"}` | keyword search (stemming) | **one text index/collection**; write-heavy; no regex/partial; weights immutable. **Atlas Search preferred** |
| 2dsphere | `{loc:"2dsphere"}` | earth geometry (GeoJSON, WGS84) | always sparse |
| 2d | `{loc:"2d"}` | flat plane / legacy pairs | distorts near poles; no GeoJSON |
| Hashed | `{f:"hashed"}` | hashed shard key for monotonic fields | no arrays; no unique; floats rounded before hashing |
| TTL | `{dateField:1},{expireAfterSeconds:N}` | auto-expire sessions/logs | **single-field only**; not `_id`; swept ~1×/min; capped-collection TTL `(≥7.1)`; change only via `collMod` |
| Unique | `{f:1},{unique:true}` | no duplicates | missing field indexed as `null` (2nd fails) → combine with partial; can't build on existing dups |
| Partial | `{f:1},{partialFilterExpression:{...}}` | index a subset → smaller/cheaper; "unique when present" | results can differ by whether the partial index is used. **Superset of sparse — prefer partial** |
| Sparse | `{f:1},{sparse:true}` | entries only for docs with the field | prefer partial |
| Wildcard | `{"field.$**":1}` | unknown/varying field names | targeted indexes perform better; compound wildcard `(≥7.0)` |
| Hidden | `hideIndex({f:1})` | test dropping without removing | still maintained/consumes RAM/enforces unique |

**Covered queries:** when the index contains *all* fields the query filters and returns, MongoDB answers from the index alone — no `FETCH`. Signature: `IXSCAN` not under a `FETCH`, `totalDocsExamined: 0` (IA shows `PROJECTION_COVERED`). Exclude `_id` in the projection unless indexed. Multikey indexes can't cover a query returning an array.

**Prefix (implicit) indexes:** `{a,b,c}` gives free indexes on every prefix (`{a}`, `{a,b}`, `{a,b,c}`) — **not** on `{b}` or `{a,c}`. So if you have `{a,b}` you can drop a redundant `{a}`.

## Query planner

- Planner finds candidate indexes for the query shape, races them in parallel during a trial period; winner (first to finish / return trial results in sort order) is **cached per query shape**.
- Cache states: Missing → Inactive → Active. Purged on: restart, index add/drop, collection drop, `PlanCache.clear()`, LRU eviction. `(≥5.0)` full plan-cache entries stored only while total cache < 0.5 GB.
- Two engines (auto-selected): **classic** and **slot-based (SBE)** — SBE used e.g. for `$group`/`$lookup`; logs show `queryFramework: "classic"|"sbe"`.
- **EXPRESS stages `(≥8.0)`**: `EXPRESS_IXSCAN`, `EXPRESS_CLUSTERED_IXSCAN`, `EXPRESS_UPDATE`, `EXPRESS_DELETE` — bypass traditional planning for targeted index scans.
- **One index per query**, except `$or` (one index per clause; all clauses must be indexed or the whole thing is a COLLSCAN). Prefer `$in` over `$or`.
- `hint({...})` / `hint("name")` forces an index. **Always `explain()` a hinted query first** — forcing a bad index can be slower than none.
- Negation is inefficient: `$ne` scans nearly all entries; `$nin` always does a table scan. Put exact-match fields first, ranges last; two ranges force a worse plan.

## Reading explain()

`db.coll.find({...}).explain("executionStats")` (must be last). Verbosity: `"queryPlanner"` (default, no run) | `"executionStats"` (real stats) | `"allPlansExecution"` (all candidates).

Key stages: **COLLSCAN** (full scan — bad), **IXSCAN** (good), **FETCH**, **SORT** (blocking in-memory sort — avoid), **PROJECTION_COVERED**, EXPRESS_*.

| executionStats field | Meaning | Target |
|---|---|---|
| `nReturned` | docs returned | your result size |
| `totalKeysExamined` | index entries walked | ≈ nReturned |
| `totalDocsExamined` | docs fetched from disk | ≈ nReturned (0 = covered) |
| `executionTimeMillis` | total; includes ALL trial plans on a cold run | lower |
| `stage` | IXSCAN good, COLLSCAN = no usable index | avoid COLLSCAN |
| `indexBounds` | ranges traversed (`[47,47]` exact, `(500000, inf]` range, `[MinKey,MaxKey]` unbounded) | |

**Golden ratio:** `totalKeysExamined == totalDocsExamined == nReturned` = optimal. `docsExamined >> nReturned` = missing/poor index.

**Blocking sort:** a `SORT` stage means no index served the sort. **A `find()` sort using > 32 MB of RAM errors out** ("Sort operation used more than the maximum 33554432 bytes"). Fix: add a supporting index, or `sort`+`limit`. (This 32 MB `find`-sort limit differs from the 100 MB per-stage aggregation limit below.)

## When NOT to index; selectivity

- An index read = two lookups (entry + document); a COLLSCAN = one. Returning a **large fraction (> ~30%)** of a collection → index can be slower than a scan.

| Indexes win | Scans win |
|---|---|
| Large collections | Small collections |
| Large documents | Small documents |
| Selective queries | Non-selective queries |

- **Cardinality:** index high-cardinality fields (`email`); low-cardinality (`gender`, boolean) indexes are weak. Put high-cardinality keys first in compound indexes.

## Index build & administration

- Builds are resource-intensive. **Hybrid build `(≥4.2)`** replaced foreground/background: exclusive lock only at start/end, yields in between.
- **Rolling builds** for perf-sensitive prod: take one member offline at a time, build standalone, rejoin.
- `(≥7.1)`: index errors reported immediately during scan phase; secondary can halt the primary instead of crashing; `indexBuildMinAvailableDiskSpaceMB` halts on low disk.
- Monitor with `db.currentOp()`; terminate via `dropIndex` (not `killOp` on replica sets/sharded clusters).
- `$indexStats` shows `accesses.ops` + `since` per index → find & drop unused indexes (resets on restart).
- Modify a non-TTL index = drop + recreate (TTL uses `collMod`). Random-access indexes should **fit in RAM** (`db.coll.totalIndexSize()`).

## Aggregation pipeline optimization

Pipeline = array of stages, each streaming into the next. Docs unchanged unless `$out`/`$merge`.

**SQL map:** WHERE→`$match`, GROUP BY→`$group`, HAVING→`$match`, SELECT→`$project`/`$set`/`$unset`, ORDER BY→`$sort`, JOIN→`$lookup`, SELECT INTO→`$out`, MERGE→`$merge`.

**Best practices:**
1. **`$match` as early as possible** — a leading `$match`/`$sort` can use collection indexes and cuts docs flowing downstream. (`$unwind` before `$match` forces a full scan.)
2. **`$sort`/`$limit` early**; `$sort` before `$limit` if order matters; index the `$sort` fields to avoid a blocking sort.
3. **Shrink docs early** — prefer `$set`/`$addFields`+`$unset` over `$project` for a few fields; put a reshaping `$project` last.
4. **Filter before `$unwind`** — `$unwind` multiplies doc count (1 per array element); filter the array first, or add a 2nd `$match` after.
5. **Keep `$lookup` index-backed** — index the **`foreignField`** in the joined collection. `$lookup` = left outer join, same DB (sharded `(≥5.1)`). Joins are expensive on large data — prefer denormalization. `$search` in a `$lookup` sub-pipeline `(≥6.0)`.
6. Remove unnecessary stages; monitor with `explain()`.

**Memory:** each stage is limited to **100 MB RAM**; `(≥6.0)` MongoDB auto-spills to disk unless `{allowDiskUse:false}` (older behavior needed `allowDiskUse:true`).

**Writing results (last stage only):**
- **`$out`** — same DB, atomically replaces the target collection; can't write to a sharded collection.
- **`$merge` `(≥4.2)`, preferred** — any DB/collection, sharded or not; `whenMatched`/`whenNotMatched`; enables incrementally-updated on-demand materialized views.

**Array expressions:** `$filter`, `$arrayElemAt`, `$slice`, `$size`. **Accumulators** (`$sum`/`$avg`/`$min`/`$max`/`$push`/`$addToSet`) work in `$group`; a subset in `$project` `(≥3.2)` on a single doc's array. `$push`/`$first`/`$last` are `$group`-only.

## Other collection types

- **Capped collection**: fixed-size circular queue, insertion-order, auto age-out. Can't shard. **TTL indexes preferred** for expiry; **change streams preferred** over tailable cursors.
- **GridFS**: large files as 255 KB chunks + metadata; slower than filesystem; whole-file rewrite only.

## Quick checklist

- Compound indexes by **ESR**, most-selective equality first.
- One index per query (except `$or`) — no index intersection.
- `explain`: aim `nReturned ≈ totalKeysExamined`, `totalDocsExamined:0` when covered; a `COLLSCAN`/`SORT` stage = fix the index.
- Aggregation: `$match`/`$sort`/`$limit` early; index `$lookup.foreignField`; filter before `$unwind`.
- Don't index if returning > ~30% of the collection; index high-cardinality fields.
- Prefer: partial > sparse; `$merge` > `$out`; Atlas Search > native text; TTL > capped; change streams > tailable cursors.
