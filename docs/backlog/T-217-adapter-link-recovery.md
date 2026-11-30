# [vehicle] Recover the adapter link after resets and drops

Labels: type:feature, area:vehicle, size:M, risk:med, overnight

```agent-meta
id: T-217
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-116, REQ-VEH-118]
depends_on: [T-213, T-214, T-257]
area: vehicle
size: M
risk: med
overnight: true
files_hint:
  - vehicle-obd/src/main/**/link/**
  - vehicle-obd/src/test/**/link/**
verify:
  - ./gradlew :vehicle-obd:test --tests '*LinkRecovery*'
```

## Goal
The driver never reconnects the adapter by hand and never sees an error dialog.

## Acceptance criteria
- [ ] `LV RESET`, `ERR94`, warm start and link drop each return to connected with bounded exponential backoff (REQ-VEH-116).
- [ ] Subscribers see last value, then stale, then offline during recovery (REQ-VEH-116).
- [ ] A fake sleep and wake cycle reconnects with no `ATSP0` (REQ-VEH-118).

## Out of scope
Real head-unit sleep (T-226).

## Notes
How adapter links behave across sleep and wake is an open question needing a hands-on test (`docs/research/obd2.md` open question 5); automatic recovery is a hypothesis until T-226.
