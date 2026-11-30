# [vehicle] Serialize requests on the adapter link

Labels: type:feature, area:vehicle, size:S, risk:low, overnight

```agent-meta
id: T-212
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-105, REQ-VEH-113]
depends_on: [T-209, T-210]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - vehicle-obd/src/main/**/link/**
  - vehicle-obd/src/test/**/link/**
verify:
  - ./gradlew :vehicle-obd:test --tests '*ElmLink*'
```

## Goal
No request is ever aborted by another, and old cars are not flooded.

## Acceptance criteria
- [ ] One request in flight; next only after `>` or timeout; no `STOPPED` over 1,000 scripted requests against T-209 (REQ-VEH-105).
- [ ] At least 100 ms between requests on protocols 1 and 2 (REQ-VEH-113).
- [ ] Every request passes the T-210 gate before the `ElmTransport` interface.

## Out of scope
Scheduling policy (T-215).

## Notes
None.
