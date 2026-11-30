# [vehicle] Show trip fuel only where the vehicle supports a valid method

Labels: type:feature, area:vehicle, size:S, risk:low, overnight

```agent-meta
id: T-202
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-043]
depends_on: [T-200]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/vehicle/trip/**
  - app/src/test/**/core/vehicle/trip/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*TripFuel*'
```

## Goal
Drivers never see a wrong fuel figure; a diesel without fuel rate shows none.

## Acceptance criteria
- [ ] Fixtures with fuel rate, MAF on petrol, MAF on diesel and neither give value, estimate, hidden, hidden (REQ-VEH-043).
- [ ] An estimate always carries the estimate label.

## Out of scope
Range estimation.

## Notes
The MAF formula source is thin (`docs/research/obd2.md` section 7 gap 14).
