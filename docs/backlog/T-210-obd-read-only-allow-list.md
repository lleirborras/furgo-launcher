# [vehicle] Enforce the read-only command allow-list

Labels: type:feature, area:vehicle, size:S, risk:med, overnight

```agent-meta
id: T-210
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-103, REQ-VEH-104]
depends_on: [T-207]
area: vehicle
size: S
risk: med
overnight: true
files_hint:
  - vehicle-obd/src/main/**/gate/**
  - vehicle-obd/src/test/**/gate/**
verify:
  - ./gradlew :vehicle-obd:test --tests '*CommandGate*'
```

## Goal
The launcher can never clear codes, actuate anything or write adapter parameters.

## Acceptance criteria
- [ ] Allowed services and AT commands per REQ-VEH-103 pass; `04`, `08`, `22 xx xx`, `AT PP ...` and unknown AT commands are refused before the transport (REQ-VEH-103).
- [ ] A contract test fails if a free-form command method is added to the provider API (REQ-VEH-104).

## Out of scope
The test-side audit (T-221).

## Notes
Security-reviewer reviews this slice. The allow-list differs from REQ-ENG-011 (services 02 and 22); see OBD spec open question 7. Implement REQ-VEH-103 as written. Evidence: `docs/research/obd2.md` risk 5.
