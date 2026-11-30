# [vehicle] Cache the vehicle profile: protocol and supported PIDs

Labels: type:feature, area:vehicle, size:S, risk:low, overnight

```agent-meta
id: T-214
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-110]
depends_on: [T-211, T-213]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - vehicle-obd/src/main/**/profile/**
  - vehicle-obd/src/test/**/profile/**
verify:
  - ./gradlew :vehicle-obd:test --tests '*VehicleProfile*'
```

## Goal
Second and later connects are fast: no protocol search, no support-mask scan.

## Acceptance criteria
- [ ] A second connect to the same fake vehicle sends no `ATSP0` and no support-mask requests; a different vehicle triggers a fresh read (REQ-VEH-110).
- [ ] The vehicle key is the VIN where available, else adapter address plus protocol (REQ-VEH-110).

## Out of scope
Manufacturer profiles.

## Notes
Storage behind an interface with an in-memory test double; the on-device store is wired in T-222.
