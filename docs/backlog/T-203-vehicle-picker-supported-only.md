# [vehicle] Offer only supported vehicle signals in the widget picker

Labels: type:feature, area:vehicle, size:S, risk:low, overnight

```agent-meta
id: T-203
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-023, REQ-VEH-024]
depends_on: [T-123, T-137]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/vehicle/picker/**
  - app/src/test/**/core/vehicle/picker/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*VehiclePicker*'
```

## Goal
The picker shows what this car can show, with the useful few first.

## Acceptance criteria
- [ ] Default set as in the spec; signals a source does not report are absent (REQ-VEH-023).
- [ ] rpm under "more"; trims, load and throttle only on the detail list (REQ-VEH-024).

## Out of scope
Picker UI.

## Notes
The default set and its order come from the spec; no research ranks which signals drivers use, so the order is a hypothesis.
