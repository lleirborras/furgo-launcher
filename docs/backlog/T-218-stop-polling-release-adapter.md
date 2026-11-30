# [vehicle] Stop polling on sleep or engine off, and release the adapter on request

Labels: type:feature, area:vehicle, size:S, risk:med, overnight

```agent-meta
id: T-218
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-117, REQ-VEH-102]
depends_on: [T-217]
area: vehicle
size: S
risk: med
overnight: true
files_hint:
  - vehicle-obd/src/main/**/link/**
  - vehicle-obd/src/test/**/link/**
verify:
  - ./gradlew :vehicle-obd:test --tests '*ShutdownPolicy*' --tests '*ReleaseAdapter*'
```

## Goal
The launcher does not keep the adapter or the car awake, and steps aside for other OBD apps.

## Acceptance criteria
- [ ] A sleep input or the engine-off condition stops polling, sends one `AT LP` (none for an adapter recorded as unsupported), records a `?` reply as unsupported, and closes the link (REQ-VEH-117).
- [ ] Release closes the link and holds off reconnects for the configured period (REQ-VEH-102).

## Out of scope
Battery-drain measurement (T-226). How the provider receives the sleep input (T-222).

## Notes
Engine-off timing values are injected placeholders until T-226.
