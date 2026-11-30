# [vehicle] Make vendor-service binding resilient

Labels: type:feature, area:vehicle, size:S, risk:low, overnight

```agent-meta
id: T-230
spec: docs/specs/vehicle-data-obd-can-headunit.md
requirements: [REQ-VEH-204]
depends_on: [T-131, T-228]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/hu/bind/**
  - app/src/test/**/core/hu/bind/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*ResilientBinder*'
```

## Goal
A vendor service that is late, silent or dies does not leave the launcher stuck.

## Acceptance criteria
- [ ] Not ready, bind without connect, null binder and binder death each time out, retry with the T-131 back-off and recover when the fake becomes available; offline status meanwhile; no main-thread wait (REQ-VEH-204).

## Out of scope
Specific vendor services.

## Notes
Failure modes from `docs/research/canbus-and-mcu.md` F4 item 11.
