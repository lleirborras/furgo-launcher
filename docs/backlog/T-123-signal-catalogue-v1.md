# [plugins] Add the v1 signal catalogue with IDs, canonical units and ranges

Labels: type:feature, area:plugins, size:S, risk:med, overnight

```agent-meta
id: T-123
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-001, REQ-VEH-002, REQ-VEH-005]
depends_on: [T-117, T-120, T-121]
area: plugins
size: S
risk: med
overnight: true
files_hint:
  - app/src/main/**/core/signals/catalogue/**
  - app/src/test/**/core/signals/catalogue/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*VehicleSignalSet*'
```

## Goal
Every vehicle value the launcher can show has one name and one unit, whatever source supplies it, so later OBD and CAN plugins publish against a fixed list.

## Acceptance criteria
- [ ] Every signal in the main spec's v1 vehicle signal set, including `vehicle.speed`, `vehicle.heading`, `engine.rpm` and `engine.coolant_temp`, is in the catalogue with the unit, range and refresh class from ADR-0005; a test fails on any difference (REQ-VEH-002).
- [ ] Every entry passes the T-120 validator.
- [ ] A test asserts no vehicle signal id encodes a PID or vendor code (REQ-VEH-001).
- [ ] T-121 conversion tests cover every vehicle unit in the table (REQ-VEH-005).

## Out of scope
Schema code (T-120). OBD PID mapping. CAN signals.

## Notes
Signal IDs and units become public contract; ADR-0005 (accepted in T-117) fixes them. Merges drafts D-VEH-01 and D-PLUG-30.
