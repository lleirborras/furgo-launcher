# [vehicle] Detect the firmware family from rule data

Labels: type:feature, area:vehicle, size:S, risk:low, overnight

```agent-meta
id: T-229
spec: docs/specs/vehicle-data-obd-can-headunit.md
requirements: [REQ-VEH-201]
depends_on: [T-227]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/hu/detect/**
  - app/src/test/**/core/hu/detect/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*FamilyDetector*'
```

## Goal
The launcher identifies the firmware family from firmware markers, not from the chipset.

## Acceptance criteria
- [ ] The detector evaluates rule data over synthetic snapshots (packages, properties, binder names) and returns a family or `generic` (REQ-VEH-201).
- [ ] A snapshot with a chipset string but no markers returns `generic` (REQ-VEH-201).
- [ ] The shipped rule file has no enabled vendor rules; real rules come from the T-236 recording in T-254 (REQ-VEH-201).

## Out of scope
Real marker strings.

## Notes
Vendor markers in `docs/research/canbus-and-mcu.md` F3 to F7 are reverse-engineered and unconfirmed.
