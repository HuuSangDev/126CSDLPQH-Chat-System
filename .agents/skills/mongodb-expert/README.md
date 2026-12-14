# mongodb-expert

A [Claude Code](https://claude.com/claude-code) **Agent Skill** for working with MongoDB: schema/collection design, performance optimization, benchmarking & monitoring, and standard operational practices.

It gives Claude book-backed, version-aware MongoDB guidance instead of guessing — covering embed-vs-reference decisions, the ESR index rule, `explain()` interpretation, aggregation tuning, the profiler and working-set sizing, write/read concerns, replication, sharding & shard-key choice, security, and more.

**Baseline: MongoDB 8.0**, with version-gated notes back to 4.x (every release-specific claim is tagged `(≥X.Y)`).

## Structure

```
mongodb-expert/
├── SKILL.md                      # routing + quick-reference + version-maintenance guide
└── references/
    ├── schema-design.md          # embed vs reference, BSON types, 13 schema patterns, $jsonSchema, anti-patterns
    ├── performance.md            # indexes, ESR rule, explain(), covered queries, aggregation optimization
    ├── benchmarking.md           # methodology, profiler, mongostat, working set, monitoring, alert thresholds
    └── standard-practices.md     # write/read concern, transactions, replication, sharding, security, ops hygiene
```

The lean `SKILL.md` loads on trigger and routes to the relevant reference file for the task, keeping context cheap.

## Install

Copy the `mongodb-expert/` directory into your Claude Code skills directory:

```bash
# personal (all projects)
cp -r mongodb-expert ~/.claude/skills/

# or clone and symlink
git clone https://github.com/sayed-moin-ahmed/mongodb-expert-skill.git
ln -s "$PWD/mongodb-expert-skill" ~/.claude/skills/mongodb-expert
```

Claude will discover it automatically via the `description` in `SKILL.md`.

## Keeping it current

MongoDB ships a major release roughly yearly. `SKILL.md` includes a **"Keeping this skill current"** procedure. In short: bump the baseline, `grep -rn '(≥'` to review version-gated claims, add new features tagged with their release, and re-verify defaults that silently change (write concern, chunk size, WiredTiger tickets).

## Sources & attribution

The guidance is distilled and synthesized (with inline chapter citations) from:

- **MongoDB: The Definitive Guide, 3rd ed.** — Bradshaw, Brazil, Chodorow (O'Reilly)
- **MongoDB 8.0 in Action** — Arek Borucki (Manning)
- [MongoDB Manual](https://www.mongodb.com/docs/manual/)

This repo contains original synthesized reference notes, not reproductions of the books. Please support the authors by buying the originals.
