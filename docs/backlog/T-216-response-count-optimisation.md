# [vehicle] Learn expected response counts and disable them on anomaly

Labels: type:feature, area:vehicle, size:S, risk:med, overnight

```agent-meta
id: T-216
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-114]
depends_on: [T-214, T-215]
area: vehicle
size: S
risk: med
overnight: true
files_hint:
  - vehicle-obd/src/main/**/schedule/**
  - vehicle-obd/src/test/**/schedule/**
verify:
  - ./gradlew :vehicle-obd:test --tests '*ResponseCount*'
```

## Goal
Faster refresh on cars that tolerate it, without resend storms.

## Acceptance criteria
- [ ] A two-ECU fake never receives count 1; an injected `BUS BUSY` disables the optimisation and the vehicle profile records it (REQ-VEH-114).

## Out of scope
Multi-PID requests (mechanism unverified).

## Notes
None.
