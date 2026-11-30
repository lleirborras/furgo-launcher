# [vehicle] Spike: OBD link behaviour on the owner's unit and car

Labels: type:spike, area:vehicle, size:M, risk:med, needs-human

```agent-meta
id: T-226
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-112, REQ-VEH-117, REQ-VEH-118, REQ-VEH-107]
depends_on: [T-196, T-223]
area: vehicle
size: M
risk: med
overnight: false
files_hint:
  - vehicle-obd/src/test/resources/sessions/**
verify:
  - ./gradlew :vehicle-obd:test --tests '*RecordedSession*'
```

## Goal
Replace planning figures with measurements and capture real sessions as fixtures.

## Acceptance criteria
- [ ] Requests per second for 1, 4 and 8 subscribed PIDs recorded (REQ-VEH-112).
- [ ] Behaviour across unit sleep and wake recorded for each wake outcome observed (REQ-VEH-118).
- [ ] On an Android 12+ unit: whether the provider's foreground service starts on reconnect after wake with no boot broadcast, or fails with a background-start error; the exemption used is recorded (REQ-VEH-118; ADR-0009 open point).
- [ ] Engine-off detection, `AT LP` support and battery voltage after engine off recorded (REQ-VEH-117).
- [ ] At least three recordings (idle, drive, engine off) committed as `recorded` fixtures; decoded values cross-checked against the dashboard (REQ-VEH-107).

## Out of scope
Code changes beyond fixtures.

## Notes
needs-human: requires the owner's head unit, adapter and vehicle (HD-20).
