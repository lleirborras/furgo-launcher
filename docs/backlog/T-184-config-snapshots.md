# [system] Keep automatic configuration snapshots

Labels: type:feature, area:system, size:S, risk:low, overnight

```agent-meta
id: T-184
spec: docs/specs/shell-backup-and-sharing.md
requirements: [REQ-CORE-065]
depends_on: [T-181]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/state/backup/snapshot/**
  - app/src/test/**/core/state/backup/snapshot/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*ConfigSnapshot*'
```

## Goal
A wrong import or reset can be undone on the unit without a computer.

## Acceptance criteria
- [ ] A snapshot is written before every import and every reset to defaults (REQ-CORE-065).
- [ ] Only the newest three are kept (REQ-CORE-065).
- [ ] Restoring uses the T-181 apply path; JVM test: import then restore gives the pre-import configuration (REQ-CORE-065).

## Out of scope
UI (T-186).

## Notes
None.
