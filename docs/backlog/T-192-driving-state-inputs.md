# [vehicle] Feed speed, gear and handbrake into the driving state

Labels: type:feature, area:vehicle, size:S, risk:med, overnight

```agent-meta
id: T-192
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-010, REQ-VEH-011, REQ-VEH-012]
depends_on: [T-024, T-123, T-125]
area: vehicle
size: S
risk: med
overnight: true
files_hint:
  - app/src/main/**/core/vehicle/driving/**
  - app/src/test/**/core/vehicle/driving/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*DrivingInputs*'
```

## Goal
The driving state gets honest inputs: absent when unknown, never a fake zero.

## Acceptance criteria
- [ ] Speed that is stale, offline or unsupported reaches the driving state as absent (REQ-VEH-010).
- [ ] `vehicle.gear_park` and `vehicle.handbrake` from a fake provider reach the driving state; unsupported means absent (REQ-VEH-011).
- [ ] With no source at all, the driving state reports Unknown and the vehicle layer contains no Parked or Moving fallback (REQ-VEH-012).

## Out of scope
The state machine and Unknown policy (T-024, T-023).

## Notes
None.
