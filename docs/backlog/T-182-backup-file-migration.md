# [system] Migrate older file schemas and reject newer ones

Labels: type:feature, area:system, size:S, risk:med, overnight

```agent-meta
id: T-182
spec: docs/specs/shell-backup-and-sharing.md
requirements: [REQ-CORE-063]
depends_on: [T-014, T-180]
area: system
size: S
risk: med
overnight: true
files_hint:
  - app/src/main/**/core/state/backup/migrate/**
  - app/src/test/**/core/state/backup/migrate/**
  - app/src/test/resources/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*ConfigMigration*'
```

## Goal
Backups made months ago still import after the launcher has been updated.

## Acceptance criteria
- [ ] File migration reuses the T-014 step chain through an interface; one fixture file per released schema version is kept in test resources (REQ-CORE-063).
- [ ] A file with a schema version newer than supported is rejected with a message naming the version needed (REQ-CORE-063).

## Out of scope
On-unit migration at update time (T-014). Any schema v2 content.

## Notes
With only v1 the chain is the identity; the tests still cover the newer-version rejection and the fixture mechanism.
