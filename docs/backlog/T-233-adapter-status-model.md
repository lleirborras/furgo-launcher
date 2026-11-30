# [vehicle] Build the adapter status model, including key ownership

Labels: type:feature, area:vehicle, size:S, risk:low, overnight

```agent-meta
id: T-233
spec: docs/specs/vehicle-data-obd-can-headunit.md
requirements: [REQ-VEH-202, REQ-VEH-225]
depends_on: [T-047, T-229, T-231]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/hu/status/**
  - app/src/test/**/core/hu/status/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*AdapterStatus*'
```

## Goal
Installers see at a glance what this unit gives the launcher.

## Acceptance criteria
- [ ] The status model holds family, link state, keys-received flag and capability states, with a string key per combination, and contributes a section to the T-047 report (REQ-VEH-202).
- [ ] Key ownership lost is shown and triggers no re-take attempt (REQ-VEH-225).

## Out of scope
Card UI (T-237).

## Notes
None.
