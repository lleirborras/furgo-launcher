# [vehicle] Model the warning-light tile and its parked-only code list

Labels: type:feature, area:vehicle, size:S, risk:low, overnight

```agent-meta
id: T-204
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-026]
depends_on: [T-024, T-123, T-194]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/vehicle/warning/**
  - app/src/test/**/core/vehicle/warning/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*WarningLightTile*'
```

## Goal
The driver sees at a glance whether the engine warning light is on and how many codes are stored.

## Acceptance criteria
- [ ] Tile state shows on or off and the count from the warning-light scenario (REQ-VEH-026).
- [ ] Tap opens the code list in Parked and shows the count only in Moving (REQ-VEH-026).

## Out of scope
Rendering (T-205). Code descriptions (OBD spec open question 3).

## Notes
None.
