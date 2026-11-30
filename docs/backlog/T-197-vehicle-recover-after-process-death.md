# [vehicle] Verify vehicle signals recover after process death without a boot broadcast

Labels: type:chore, area:vehicle, size:S, risk:med, needs-human

```agent-meta
id: T-197
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-014]
depends_on: [T-032, T-193, T-194]
area: vehicle
size: S
risk: med
overnight: false
files_hint:
  - app/src/androidTest/**/vehicle/**
verify:
  - ./gradlew :app:connectedDebugAndroidTest
```

## Goal
After a sleep kill or fast wake, vehicle tiles come back live on their own.

## Acceptance criteria
- [ ] Emulator: `tools/wake/scenario.sh process-death`, then home without a boot broadcast; scenario signals return to live with no input (REQ-VEH-014).

## Out of scope
Real-unit wake outcomes (T-226).

## Notes
needs-human: instrumented verify needs an emulator.
