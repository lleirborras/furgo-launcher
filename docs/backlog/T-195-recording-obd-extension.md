# [vehicle] Extend recordings with raw OBD lines and adapter events

Labels: type:feature, area:vehicle, size:S, risk:low, overnight

```agent-meta
id: T-195
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-016]
depends_on: [T-128]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/signals/sim/**
  - app/src/test/**/core/signals/sim/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*VehicleRecording*'
```

## Goal
One recording from a real drive reproduces both the values and the adapter traffic behind them.

## Acceptance criteria
- [ ] A recording with signal samples, raw OBD lines and adapter events round-trips without loss in the ADR-0015 format (REQ-VEH-016).
- [ ] An unknown major version is rejected with a clear error (REQ-VEH-016).

## Out of scope
Replay engine (T-128). Driving the fake ELM327 from raw lines (T-209).

## Notes
None.
