# [system] Export layout-only and theme-only share files

Labels: type:feature, area:system, size:S, risk:low, overnight

```agent-meta
id: T-185
spec: docs/specs/shell-backup-and-sharing.md
requirements: [REQ-CORE-066]
depends_on: [T-180]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/state/backup/share/**
  - app/src/test/**/core/state/backup/share/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*ShareFile*'
```

## Goal
Owners can share a layout or a theme with others without sharing their settings or app choices.

## Acceptance criteria
- [ ] Layout share and theme share files use the v1 schema with a share type marker and only the allowed sections (REQ-CORE-066).
- [ ] Importing a layout share file leaves settings, hidden apps and default apps unchanged (REQ-CORE-066).
- [ ] A JVM test asserts the forbidden sections are absent from both share types (REQ-CORE-066).

## Out of scope
Theme file format (design and plugin domains).

## Notes
Evidence: CarWebGuru shares themes and layouts as `.cwg` files (`docs/research/carwebguru.md` section 2).
