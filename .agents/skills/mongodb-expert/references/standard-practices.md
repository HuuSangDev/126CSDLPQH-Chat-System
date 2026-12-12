# Standard Practices (Durability, Transactions, Replication, Sharding, Security, Ops)

Baseline MongoDB 8.0. **IA** = *MongoDB 8.0 in Action* (authoritative for 8.0 defaults); **DG** = *MongoDB: The Definitive Guide, 3rd ed.* (4.2-era). Version-gated features tagged `(≥X.Y)`.

## Write concern, read concern, read preference

### Write concern `{ w, j, wtimeout }`
How many members must acknowledge a write before success is confirmed.

| `w` | Guarantee | Notes |
|---|---|---|
| `0` | none (fire-and-forget) | max speed, no durability; only for lossy data; not allowed in transactions |
| `1` | primary only | fast; **can be rolled back** on failover |
| `"majority"` | majority of voting members | durable, survives failover, **cannot be rolled back**. **Default `(≥5.0)`** |
| `n` | n members (primary counts) | breaks if set size changes |
| tag set | ≥1 member per named group | e.g. one-per-datacenter |

- **`j:true`** — ack only after the write is on the on-disk journal (without it, a ~100 ms crash window per member).
- **`wtimeout`** (ms) — max wait for the `w` ack; on timeout returns `WriteConcernError` (code 64) but **does NOT undo the write**.
- Set per-op, per-connection, or globally via `setDefaultRWConcern`. NB: on 8.0 omitting `w` uses the **cluster default (`majority`)**, not `w:1` as older DG text says.

```js
db.routes.insertOne({src:'MUC'}, { writeConcern:{ w:"majority", j:true, wtimeout:5000 } })
db.adminCommand({ setDefaultRWConcern:1, defaultWriteConcern:{w:2}, defaultReadConcern:{level:"majority"} })
```

### Read concern (consistency of reads)

| Level | Guarantee | Use when |
|---|---|---|
| `local` (default) | most recent instance data; **may be rolled back** | low-latency, tolerant apps |
| `available` | lowest latency, minimal consistency | sharded reads favoring availability |
| `majority` | only majority-durable data; no rollback | strong consistency (e-commerce) |
| `linearizable` | all majority-acked writes before read start; may wait | strictest single-doc; perf overhead |
| `snapshot` | point-in-time majority-committed | multi-doc transactions |

Read concern = *how consistent*; read preference = *where from*. To read your own writes on the primary, pair `readConcern:"majority"` + `writeConcern:{w:"majority"}`.

### Read preference (which member serves reads)

| Mode | Behavior | When |
|---|---|---|
| `primary` (default) | all reads from primary | strong consistency; errors during failover |
| `primaryPreferred` | primary, else secondary | read-only mode during primary loss |
| `secondary` | secondaries only (errors if none) | reporting/analytics; stale risk |
| `secondaryPreferred` | secondary, else primary | offload reads |
| `nearest` | lowest latency (either) | geo low-latency; may be stale |

**Pitfalls:** secondaries lag unpredictably — don't read from them if you need current data or read-your-writes. **Scaling read load via secondaries is dangerous** (one failure death-spirals the rest) — **use sharding to scale, not secondary reads.** Analytical pipelines are good `secondary` candidates.

## Multi-document ACID transactions

- **Single-document ops are already atomic.** Good schema design (embedding, arrays) removes most transaction needs. **Use multi-doc transactions sparingly.**
- Version gate: replica-set transactions `(≥4.0)`; **sharded/distributed transactions `(≥4.2)`**; callback API `(≥4.2)`.
- **Two APIs:** Core (explicit `startTransaction`/`commit`, you code retries) vs **Callback (recommended)** — auto-runs, commits/aborts, and retries `TransientTransactionError` / `UnknownTransactionCommitResult`. Both need an explicit logical **session** on every op.
- **Limits & best practices:** default max runtime **60 s** (`transactionLifetimeLimitSeconds`; set on all shard members); lock-acquisition timeout default 5 ms (`maxTransactionLockRequestTimeoutMillis`); each oplog entry ≤ 16 MB. Keep txns short, **ensure all ops use indexes**, **≤ ~1,000 docs/txn**, expect cross-shard overhead. **Write concern is set at the transaction level** (per-op WC ignored); use `w:"majority"` + `readConcern:"snapshot"`.
- **Not allowed inside a txn:** create/drop collection or index; `listCollections`/`listIndexes`; `count`; informational/admin commands. CRUD must target existing collections.

## Replica sets

- Identical copies across servers; **required for all production**. One primary (writes) + secondaries; on failure, secondaries elect a new primary.
- **Majority rule:** need a majority of *configured* members to elect/keep a primary. **Minimum production = 3 data-bearing members**; prefer odd counts; **avoid arbiters**.
- Clients: write only to primary; can't read secondaries unless opted in.

| Role / option | Meaning |
|---|---|
| primary / secondary | writable / replicating |
| arbiter (`arbiterOnly`) | votes only, no data, can't be primary — at most one; "deployments without arbiters are preferable" |
| `priority` 0–100 (default 1) | election preference; `0` = passive (never primary) |
| `hidden:true` (priority 0) | invisible to clients; backups/analytics |
| `secondaryDelaySecs` (hidden) | keeps data N seconds behind → protects against human error |
| `buildIndexes:false` (priority 0) | backup-only member skips index builds |
| `votes` | usually 1; **max 7 voting, max 50 members** |

- **Elections:** protocol PV1 (RAFT-like); heartbeats every 2 s; member unreachable 10 s (`electionTimeoutMillis`) marked down; most up-to-date secondary elected; typical failover ~12 s. No writes during an election. Drivers (SDAM) auto-reroute.
- **Oplog:** capped collection `local.oplog.rs`; ordered, **idempotent**. Multi-doc ops explode into one entry per affected doc → can fill faster than data growth. **Oplog window = maintenance window; size for 2–3 days (up to a week).** A secondary that falls off the end goes **stale** → resync/restore. Resize online (secondaries first): `db.adminCommand({replSetResizeOplog:1, size:<MB>})`.
- **Rollback:** if a primary takes a write, dies before replicating, and another is elected, the old primary rolls back the un-replicated ops (written to `rollback/*.bson`, reapplied manually). **Prevent with `w:"majority"`.** No size limit since `(≥4.0)`.
- Connect via **DNS seedlist** (`mongodb+srv://…`) so members can rotate. **Retryable writes `(≥3.6)`:** driver retries once; server dedups.

## Sharding

- Shard to gain RAM/disk/throughput beyond one mongod. **Don't shard too early** (complexity, hard-to-reverse choices) or **too late** (hard to shard an overloaded system). Keep each shard ≤ ~1 TB for faster builds/sync/backup.
- **Components:** shards (each a replica set; a *primary shard* per DB holds its unsharded collections); **mongos** routers (run ≥2 for HA, small pool near shards); **config servers** (a replica set / CSRS, ≥3 members, journaled, store all metadata — **back up before any maintenance**). `(≥8.0)` config servers can be **embedded** in a shard; dedicated CSRS still recommended for > 3 shards.

### Choosing a shard key (immutable choice — get it right)
- **Cardinality** — many distinct values; low-cardinality keys cap chunk count.
- **Frequency** — even distribution; a dominant value → data skew + hot shard.
- **Monotonicity** — **AVOID monotonically increasing/decreasing keys (ObjectId, timestamp, autoincrement)**: all inserts hit the "max chunk" → a single **hot shard** takes all writes. `(≥4.2)` top-chunk optimization mitigates but still avoid as the sole key.
- Match common **query patterns** to minimize scatter-gather.
- Key index must be ascending single/prefix or hashed — **not** descending/partial/geo/multikey/text/wildcard. `(≥4.4)` docs may omit key fields + refine key by suffix; `(≥5.0)` reshard; `(≥7.0)` `analyzeShardKey` gives data-driven metrics.

### Hashed vs ranged
| | Ranged | Hashed |
|---|---|---|
| Range queries | targeted | not targeted |
| Write distribution | skewed if monotonic | even, even for ascending keys |
| Best for | query locality, zones/geo | fast even loading |
Hashed: no unique, no arrays, floats rounded before hashing.

### Chunks & balancer
- **Chunk** = contiguous key range on one shard. **Default size 128 MB `(≥5.2)`** (was 64 MB). `(≥6.1)` chunks split only on migration (no autosplit).
- **Jumbo chunk** = too big to split (all docs share one key value) → balancer can't move it → one shard grows. Fix by choosing a finer-grained key; `clearJumboFlag`; `(≥7.0)` AutoMerger merges contiguous eligible chunks.
- **Balancer:** runs on the config-server primary; **`(≥6.0.3)` balances by data size** (triggers at > 3× range size difference). Schedule an `activeWindow` off-peak. Control: `sh.startBalancer()`/`sh.stopBalancer()`. **Zone sharding** pins key ranges to shards (geo/compliance).
- `(≥8.0)`: `moveCollection`, faster resharding (~4×, can reshard to same key with `forceRedistribution:true`), `unshardCollection`.

## Security & hardening (defense in depth)

- **Auth is NOT on by default** in self-managed MongoDB — enable with `--auth` / `security.authorization: enabled`; **no default admin user** (create it before enabling). *Atlas enables auth by default.*
- **Mechanisms:** SCRAM (default, salted challenge-response) and x.509 (mutual PKI). Enterprise/Atlas: LDAP (**deprecated `(≥8.0)`**), Kerberos, **OIDC/OAuth 2.0** (SSO+MFA), AWS IAM (passwordless). Enforce MFA for console access.
- **RBAC / least privilege:** grant the minimum; most-permissive role wins if multiple. Built-in: `read`, `readWrite`, `dbAdmin`, `userAdmin`, `dbOwner`, cluster roles, `backup`/`restore`, `*AnyDatabase`, `root`. Prefer **custom roles** scoped to precise actions/resources. **One unique user per app/service** — no shared accounts.
- **Encryption:** in transit → TLS everywhere (**TLS 1.2 min**; on by default in Atlas). At rest → WiredTiger AES-256; BYOK via AWS/GCP/Azure KMS or KMIP. In use → **CSFLE** (equality queries on deterministically-encrypted fields) and **Queryable Encryption** (equality + range/prefix/suffix on encrypted data).
- **Network isolation:** `(≥3.6)` mongod binds to localhost only by default — add reachable IPs via `--bind_ip` (enable auth first). Clients should reach only mongos, never shards/config servers directly. Atlas: IP access list (prefer `/32`), VPC peering, private endpoints.
- **Auditing:** logs `authenticate`/`authCheck`; only failures by default (`auditAuthorizationSuccess` logs successes — high volume, enable only when needed).

## Connection management, naming, limits

- Each connection = a server **thread + file descriptor**. Set thread/FD `ulimit`s high (≥20,000; ≥4,096 even for small deployments), both hard and soft. `maxConns` on mongos caps inbound.
- **mongos amplifies connections:** a non-targeted query fans out one connection **per shard** (100 clients × 100 shards = 10,000) — another reason to include the shard key in queries.
- Drivers use **connection pools**; reads across a pool can hit different connections → "read your write" may briefly miss.
- **Naming:** fields — UTF-8, no `\0`, avoid `.`/`$`, no dup keys, case/type sensitive. Collections — not empty, no `\0`, don't start with `system.`, avoid `$`. Databases — ≤ 64 bytes, case-insensitive, no `/ \ . " * < > : | ? $` space `\0`; reserved `admin`/`local`/`config`.
- **Limits:** BSON doc & each oplog/transaction entry ≤ **16 MB**; namespace ≤ 120 bytes.

## Operational hygiene

- **Backups:** frequent; **always back up config servers before cluster maintenance**; restoring from backup is often faster than initial sync (and avoids evicting the working set).
- **Durability:** WiredTiger write-ahead journal + checkpoints every 60 s; journal flushed ~every 50 ms (tunable via `--journalCommitInterval`). On `kill -9`, journal replays since the last checkpoint; worst-case loss ≈ last 100 ms (or use `j:true`). MongoDB is only as durable as the hardware — use replication. `db.<coll>.validate({full:true})` checks corruption.
- **Upgrades:** rolling upgrades for zero downtime; use Ops Manager / Kubernetes Operator / Atlas for large clusters.
- **Index builds in prod:** prefer building **one member at a time** (shut down secondary → standalone → build → rejoin → repeat → then primary). **Stop writes when building a `unique` index.**
- **Config-server health:** keep all up (required for splits/migrations); `flushRouterConfig` clears stale mongos caches. Keep system **clocks within ~1 s**.
