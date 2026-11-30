# [vehicle] Segment trips automatically from driving state and unit.awake

Labels: type:feature, area:vehicle, size:M, risk:low, overnight

```agent-meta
id: T-200
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-040, REQ-VEH-041]
depends_on: [T-024, T-193, T-194]
area: vehicle
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/vehicle/trip/**
  - app/src/test/**/core/vehicle/trip/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*TripSegment*'
```

## Goal
Every drive is recorded with no start button.

## Acceptance criteria
- [ ] Two drives with a 12-minute stop give two trips; an 8-minute stop gives one; split time is a setting (REQ-VEH-040).
- [ ] Start, end, distance, moving time, stationary time and average moving speed match the fixture within tolerance (REQ-VEH-041).

## Out of scope
Persistence (T-201), fuel (T-202), trip UI.

## Notes
Default split of 10 minutes follows CarWebGuru's automatic trip counter (`docs/research/carwebguru.md`).
