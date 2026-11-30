# [vehicle] Decode PID support masks and trouble codes

Labels: type:feature, area:vehicle, size:S, risk:low, overnight

```agent-meta
id: T-211
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-111, REQ-VEH-124]
depends_on: [T-207]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - vehicle-obd/src/main/**/support/**
  - vehicle-obd/src/test/**/support/**
verify:
  - ./gradlew :vehicle-obd:test --tests '*SupportMask*' --tests '*Dtc*'
```

## Goal
The provider knows which signals this car has, and reads the warning light and codes.

## Acceptance criteria
- [ ] Support masks 00 to C0 decode to a PID set; absent PIDs are unsupported and never requested (REQ-VEH-111).
- [ ] 01 01 decodes warning light and stored count; 03 and 07 replies decode to P, C, B and U codes (REQ-VEH-124).

## Out of scope
Code descriptions (OBD spec open question 3).

## Notes
None.
