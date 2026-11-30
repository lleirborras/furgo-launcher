# [system] Reflow an imported layout onto a different unit

Labels: type:feature, area:system, size:S, risk:low, overnight

```agent-meta
id: T-183
spec: docs/specs/shell-backup-and-sharing.md
requirements: [REQ-CORE-064]
depends_on: [T-039, T-180]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/state/backup/reflow/**
  - app/src/test/**/core/state/backup/reflow/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*LayoutReflow*'
```

## Goal
A backup from one screen size restores on another without losing items silently.

## Acceptance criteria
- [ ] Reflow from any template fixture to any other keeps every slot in its original order (REQ-CORE-064).
- [ ] Slots that do not fit go to an extra page and are listed in the import summary (REQ-CORE-064).
- [ ] References to apps not installed become Missing slots via T-039 (REQ-CORE-064).
- [ ] JVM test: 1920x720 to 1024x600 and back.

## Out of scope
Widget area sizing inside a slot (widget domain).

## Notes
None.
