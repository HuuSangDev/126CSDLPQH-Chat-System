# Schema & Collection Data-Structure Design

Baseline MongoDB 8.0. **IA** = *MongoDB 8.0 in Action*; **DG** = *MongoDB: The Definitive Guide, 3rd ed.* Version-gated features tagged `(≥X.Y)`.

## Core mental model

Unlike relational modeling (schema first, then queries), in MongoDB you **understand your queries and access patterns first, then model the data to match how the application reads and writes it** (DG Ch9; IA §5.1). Store data that's accessed together in the same document.

IA's 4-step process (§5.1): (1) determine the **workload** (list actions with query type, fields, frequency, priority); (2) **map relationships**; (3) apply **design patterns**; (4) create **indexes**.

### Building blocks
- **Document**: ordered key/value set (≈ row, but nested). Keys are UTF-8 strings; no `\0`; `.` and `$` are reserved; no duplicate keys; type- and case-sensitive (`{count:5}` ≠ `{count:"5"}` ≠ `{Count:5}`).
- **Collection**: group of documents with a **dynamic schema** (mixed shapes allowed). Prefer single-type collections — better data locality, faster listing, more efficient per-collection indexes.
- **Database**: groups collections. One DB per app is the rule of thumb. Names ≤ 64 bytes, case-insensitive; reserved: `admin`, `local`, `config`.
- **Namespace** = `db.collection`, ≤ 120 bytes (keep < 100).

## BSON data types

Max BSON document size = **16 MB**. Common types (DG Ch2):

| Type | Shell literal | Notes |
|---|---|---|
| Double (default number) | `3.14`, `3` | shell numbers default to 64-bit float |
| 32-bit int | `NumberInt("3")` | use for integer semantics |
| 64-bit int | `NumberLong("3")` | large integers/counters |
| String | `"foo"` | any UTF-8 |
| Boolean | `true` | |
| Null | `null` | represents null *and* absent field |
| Date | `new Date()` | stored as ms since epoch, **no time zone**. Always use `new Date()`, never `Date()` (returns a string) |
| Regex | `/foo/i` | |
| Array | `["a","b"]` | queryable & indexable (multikey); atomic updates |
| Embedded doc | `{x:{...}}` | indexable/queryable inside |
| ObjectId | `ObjectId()` | default `_id` |
| Binary / Code | — | bytes / JS |

### `_id` and ObjectId
- Every document has a unique-per-collection `_id`; defaults to ObjectId but you may supply your own on insert.
- **ObjectId = 12 bytes → 24 hex chars**: bytes 0–3 timestamp (seconds since epoch), 4–8 random, 9–11 counter. Timestamp-first ⇒ ObjectIds sort in rough insertion order and embed a creation time. Chosen over auto-increment because counters are hard to synchronize across a distributed/sharded cluster.

## Embedding vs Referencing (the central decision)

- **Normalization** (reference): each datum lives once; change = update one doc; joins via `$lookup`. **Faster writes.**
- **Denormalization** (embed): data copied into one doc; change updates many docs but reads fetch everything in one query. **Faster reads.**

### Decision table (DG Table 9-1)

| Embed when… | Reference when… |
|---|---|
| Small subdocuments | Large subdocuments |
| Data changes rarely | Volatile data |
| Eventual consistency OK | Immediate consistency required |
| Document grows by a small amount | Document grows a lot |
| Data you'd need a 2nd query to fetch | Data you'd often exclude from results |
| Fast reads | Fast writes |

**More guidance:** the more data you generate, the less you should embed. **Unbounded growth ⇒ reference** (comments, activity, followers). A field almost always excluded from results belongs in another collection.

### Cardinality drives the choice
- **one-to-few → embed** (author's few posts); **one-to-many / one-to-millions → reference** (post's comments; user's activity).
- **many-to-many → reference** (arrays of `_id`s on each side).
- Worked example (DG students/classes): full normalization = 3 round trips; embed references = 2; full denormalization = 1 query but hard to keep in sync. **Extended Reference** (embed a few hot fields + reference the rest) is the flexible middle.

### Reference mechanisms (IA §5.2)
- **Manual reference** — store the referenced `_id`, resolve with a 2nd query. Simple, preferred for most cases.
- **DBRef** — `{ $ref, $id, $db }`; for cross-collection/DB links. Still needs a resolving query.
- Join stages: **`$lookup`** (left outer join, same DB), **`$graphLookup`** (recursive/hierarchical).

### Social-graph pattern (Friends/Followers, DG Ch9)
Storing `following`/`followers` inside user docs bloats them and makes them volatile. Prefer a **separate subscription collection** (`{_id: followee, followers:[...]}`). For celebrities that overflow (the "Wil Wheaton effect"), use the **Outlier pattern** — a continuation (`tbc`) array of overflow-doc `_id`s.

### Update caveats
- Embed rarely-changing data (a user's address) rather than penalizing every read with a join.
- `$set` is **idempotent**; `$inc` is **not** — make non-idempotent multi-doc updates safe to retry (unique pending token; cron to propagate).

## Schema design patterns (catalog)

Both books enumerate these; IA §5.3 gives per-pattern pros/cons. Every pattern trades consistency ↔ performance ↔ complexity.

| Pattern | When to use | Technique | Trade-off |
|---|---|---|---|
| **Polymorphic** | similar-but-not-identical docs in one collection | common fields + a `type` field; app branches | one collection, simple queries |
| **Attribute** | many similar/rare fields (e.g. product specs → nulls) | reshape to array of `{key,value}`; index that array | fewer indexes |
| **Bucket** | time-series / event streams | group many readings into one doc per time range | fewer docs, better index perf. **Time-series collections auto-bucket** |
| **Outlier** | a few docs far outside the norm (celebrities) | flag doc + overflow into separate docs | good for typical queries, poor for ad-hoc |
| **Computed** | read-heavy, repeated calc (avg rating, totals) | compute at write/background; store result | cuts CPU; value may be slightly stale |
| **Subset** | working set > RAM; large docs mostly unused | keep hot subset (last N) in main doc, rest referenced | smaller working set; extra trips for the rest |
| **Extended Reference** | many joins to gather related entities | duplicate a few hot fields into the referrer | faster reads at cost of duplication; only if duplicated data rarely changes |
| **Approximation** | expensive calc, exact precision not needed (view counts) | update in batches (every N events) | big write reduction; imprecise |
| **Tree** | hierarchical data (categories, org chart) | store ancestor path array + parent field | avoids joins; app manages graph updates |
| **Preallocation** | structure known up front (reservation grid) | create empty structure, fill over time | legacy MMAP relevance |
| **Document Versioning** | retain old revisions (audit) | `version` field + revisions (separate coll or `previous_versions` array) | ~2× writes |
| **Schema Versioning** (IA) | schema evolves, old+new coexist, no downtime | `schema_version` field; app branches | no migration downtime; maybe 2 indexes during migration |
| **Archive** (IA) | separate active from historical data | move old data to another collection/cheap storage | active collections stay small/fast |

## Schema validation (`$jsonSchema`)

Validation introduced **(≥3.2)**; `$jsonSchema` **(≥3.6)**, now the recommended method (JSON Schema draft 4). Runs on inserts/updates, configured per collection; **does not check existing docs until they're modified** (DG "Managing Schemas"; IA §5.4).

- Set up: `db.createCollection(name, {validator})` for new; `collMod` for existing (needs `dbAdmin`).
- **`validationLevel`**: `strict` (default, all inserts/updates) | `moderate` (inserts + updates to already-compliant docs; lets you enforce gradually).
- **`validationAction`**: `error` (default, reject) | `warn` (allow + log).
- Per-op override: **`bypassDocumentValidation: true`** (for restores/migrations); supported by `findAndModify`, `insert`, `update`, and `$out`/`$merge`.

```javascript
db.runCommand({
  collMod: "routes",
  validator: { $jsonSchema: {
    bsonType: "object",
    required: ["flight_id", "airline"],
    properties: {
      flight_id: { bsonType: "string", pattern: "^FL\\d+$" },
      airline: { bsonType: "object", properties: {
        id: { bsonType: "int", minimum: 1 } } }
    }
  }},
  validationLevel: "moderate",
  validationAction: "error"
})
```
On failure: `MongoServerError: "Document failed validation"` with `schemaRulesNotSatisfied`.

## Anti-patterns (IA §5.5 — spot via Atlas Performance Advisor)

- **Massive/unbounded arrays** → break into a separate collection or paginate.
- **Bloated documents** (data not accessed together) → keep docs lean.
- **Massive number of collections** → consolidate.
- **Unnecessary indexes** → review & remove (waste RAM, slow writes).
- **Separating data accessed together** → embed co-accessed data.
- Plus (DG): exceeding 16 MB; relying on whole-embedded-doc exact match (field-order brittle — prefer **dot notation** / `$elemMatch`).

## Access mechanics

- Nested field: `db.c.find({"airline.name":"AA","airline.id":413})`.
- Into array of embedded docs: `db.c.find({"prices.price":{$lt:3000}})`; positional: `"prices.0.price"`.
- **`$elemMatch`** requires multiple criteria met by the *same* array element: `{prices:{$elemMatch:{class:'business',price:{$lt:3000}}}}`.
- Insert: `insertOne` / `insertMany([...])`; `insertMany` bulk = fewer round trips; `ordered:false` continues past failures (may reorder). Batch count capped by `maxWriteBatchSize` (100,000; drivers split).

## Migrating schemas (DG Ch9)

1. **Evolve in place** — app supports all versions (gets messy).
2. **`version` field** per doc — app branches (the Schema/Document Versioning pattern).
3. **Migrate all data on change** — discouraged; if done, wrap in a transaction so a crash keeps the old schema.

## Removing old data (DG Ch9)

- **Capped collection** (size cap, oldest falls off; op limits).
- **TTL index** (finer control; may lag under very high writes) — see performance.md.
- **Collection-per-period** (drop old ones; scales to any volume).
