# [vehicle] Apply the default coolant and voltage alert limits

Labels: type:feature, area:vehicle, size:S, risk:low, overnight

```agent-meta
id: T-199
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-032]
depends_on: [T-188, T-194, T-198]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/vehicle/alert/**
  - app/src/test/**/core/vehicle/alert/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*DefaultAlertLimits*'
```

## Goal
A fresh install warns about overheating and a weak battery without any setup.

## Acceptance criteria
- [ ] Limits are the values recorded in T-188; coolant-ramp and low-voltage scenarios raise the default alerts on a fresh install; turning one off suppresses it (REQ-VEH-032).
- [ ] If T-188 decided "ship off", the alerts exist but are off by default and the test covers that.

## Out of scope
Choosing limit values (T-188).

## Notes
None.
