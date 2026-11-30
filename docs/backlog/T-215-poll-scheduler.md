# [vehicle] Schedule polling by subscription and rate class

Labels: type:feature, area:vehicle, size:M, risk:med, overnight

```agent-meta
id: T-215
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-112, REQ-VEH-115]
depends_on: [T-211, T-212]
area: vehicle
size: M
risk: med
overnight: true
files_hint:
  - vehicle-obd/src/main/**/schedule/**
  - vehicle-obd/src/test/**/schedule/**
verify:
  - ./gradlew :vehicle-obd:test --tests '*PollScheduler*'
```

## Goal
Visible gauges refresh as fast as the adapter allows, and slow values do not waste the budget.

## Acceptance criteria
- [ ] At 10 requests per second with 2 fast and 4 slow subscriptions over 60 s: each fast signal at least 3 updates per second; each slow signal once per slow interval (REQ-VEH-112).
- [ ] Unsubscribed and unsupported signals are never requested (REQ-VEH-112).
- [ ] Measured request rate and active subscription count are published as a status within 10% (REQ-VEH-115).

## Out of scope
Response-count optimisation (T-216).

## Notes
Rates are inferences (`docs/research/obd2.md` 3.6); real figures come from T-226.
