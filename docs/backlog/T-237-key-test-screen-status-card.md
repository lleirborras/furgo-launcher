# [vehicle] Add the adapter status card and adapter sources to the key test screen

Labels: type:feature, area:vehicle, size:M, risk:low, needs-human

```agent-meta
id: T-237
spec: docs/specs/vehicle-data-obd-can-headunit.md
requirements: [REQ-VEH-221, REQ-VEH-202]
depends_on: [T-233, T-255]
area: vehicle
size: M
risk: low
overnight: false
files_hint:
  - app/src/main/**/ui/settings/headunit/**
  - app/src/test/**/ui/settings/headunit/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*AdapterStatusCard*' --tests '*KeyTestScreenAdapter*'
  - ./gradlew :app:assembleDebug
```

## Goal
The user sees what the unit supports and which adapter delivered each key, without logcat.

## Acceptance criteria
- [ ] Three keys from the fake adapter appear on the T-255 screen in order with their source adapter and raw code (REQ-VEH-221).
- [ ] Card text matches the T-233 status model for each state combination (REQ-VEH-202).

## Out of scope
Mapping editor. The raw-code list itself (T-255).

## Notes
needs-human: rendered UI needing designer screens. Raw-code part split out to T-255 on 2026-11-30.
