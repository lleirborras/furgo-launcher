# [plugins] Test plugin discovery, grant and removal end to end on the emulator

Labels: type:chore, area:plugins, size:M, risk:med, needs-human

```agent-meta
id: T-158
spec: docs/specs/engineering-enablement-distribution.md
requirements: [REQ-ENG-053]
depends_on: [T-141, T-147, T-152]
area: plugins
size: M
risk: med
overnight: false
files_hint:
  - app/src/androidTest/**/plugins/**
verify:
  - ./gradlew :app:connectedDebugAndroidTest
```

## Goal
Installing, enabling, disabling and removing a plugin never needs a launcher restart.

## Acceptance criteria
- [ ] With the launcher running, installing each sample makes it appear without a restart (REQ-ENG-053).
- [ ] The grant prompt appears and granting applies the sample's data or theme (REQ-ENG-053).
- [ ] Disable and uninstall work without a restart; the launcher process ID is unchanged throughout (REQ-ENG-053).

## Out of scope
Quarantine behaviour (T-155, T-131).

## Notes
needs-human: instrumented verify needs an emulator.
