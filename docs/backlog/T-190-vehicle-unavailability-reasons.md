# [vehicle] Map vehicle source states to unavailability reasons

Labels: type:feature, area:vehicle, size:S, risk:low, overnight

```agent-meta
id: T-190
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-003]
depends_on: [T-123, T-127]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/vehicle/status/**
  - app/src/test/**/core/vehicle/status/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*VehicleUnavailableReason*'
```

## Goal
An empty vehicle tile always says why: no adapter, adapter offline, unit asleep, not in this car, or not on this unit.

## Acceptance criteria
- [ ] Each of the five reasons is produced from the matching simulated-provider status (REQ-PLUG-234) or capability case and reaches a bound widget as its reason key (REQ-VEH-003).

## Out of scope
Reason wording and widget visuals.

## Notes
None.
