# [system] Version the state schema and migrate older versions forward

Labels: type:feature, area:system, size:S, risk:med, overnight

```agent-meta
id: T-014
spec: docs/specs/boot-resume-and-system-behavior-update-privacy-diagnostics.md
requirements: [REQ-SYS-213]
depends_on: [T-013]
area: system
size: S
risk: med
overnight: true
files_hint:
  - app/src/main/**/core/state/migration/**
  - app/src/test/**/core/state/migration/**
  - app/src/test/resources/state-fixtures/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Migration*'
```

## Goal
An update never resets the driver's layout: each stored state carries a version, and every older version migrates to the current one or fails without touching the original.

## Acceptance criteria
- [ ] Migrations are pure functions chained by version; fixtures for each schema version migrate to current with no field lost (REQ-SYS-213).
- [ ] A migration that throws leaves the original file byte-identical and returns a "migration failed" result to the caller (REQ-SYS-213).
- [ ] Fixtures carry a `synthetic` provenance header (T-008).

## Out of scope
Opening safe mode on failure (T-072 consumes the result). Backup file migration (T-182 reuses this chain).

## Notes
Evidence: `docs/research/user-pain-points.md` Rank 7.
