# [vehicle] Record sessions on the unit with VIN masking

Labels: type:feature, area:vehicle, size:S, risk:med, overnight

```agent-meta
id: T-196
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-019]
depends_on: [T-195]
area: vehicle
size: S
risk: med
overnight: true
files_hint:
  - app/src/main/**/core/vehicle/record/**
  - app/src/test/**/core/vehicle/record/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SessionRecorder*'
```

## Goal
A field problem can be captured on the unit and turned into a test fixture without leaking the VIN.

## Acceptance criteria
- [ ] Recording on writes the ADR-0015 format with the VIN masked and a `recorded` provenance header; recording off writes nothing (REQ-VEH-019).

## Out of scope
Sharing or uploading recordings. Settings UI.

## Notes
Masking is on by default per the spec; whether to allow unmasked recordings is an open privacy question, not decided here. Security-reviewer sees this slice.
