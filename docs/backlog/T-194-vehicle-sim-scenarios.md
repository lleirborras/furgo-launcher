# [vehicle] Add vehicle scenarios to the simulated provider

Labels: type:feature, area:vehicle, size:M, risk:low, overnight

```agent-meta
id: T-194
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-015]
depends_on: [T-123, T-127]
area: vehicle
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/signals/sim/vehicle/**
  - app/src/test/**/core/signals/sim/vehicle/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*VehicleScenario*'
```

## Goal
Every vehicle tile, alert and the trip log can be seen and tested without a car.

## Acceptance criteria
- [ ] Scenarios: idle, urban drive with stops, motorway, engine-off voltage only, coolant ramp, low voltage, warning light with codes, adapter drop and recovery, car without fuel level and oil temperature (REQ-VEH-015).
- [ ] Same seed gives identical sequences; every v1 vehicle signal is live in at least one scenario (REQ-VEH-015).

## Out of scope
The simulated provider itself (T-127).

## Notes
Later issues use these scenarios as fixtures.
