# [vehicle] Initialise, probe and classify the adapter

Labels: type:feature, area:vehicle, size:M, risk:low, overnight

```agent-meta
id: T-213
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-108, REQ-VEH-109]
depends_on: [T-212, T-257]
area: vehicle
size: M
risk: low
overnight: true
files_hint:
  - vehicle-obd/src/main/**/init/**
  - vehicle-obd/src/test/**/init/**
verify:
  - ./gradlew :vehicle-obd:test --tests '*ElmInit*' --tests '*AdapterClass*'
```

## Goal
Cheap clones connect, and the user gets one honest sentence about the adapter.

## Acceptance criteria
- [ ] Init with `ATZ`, `ATE0`, `ATL0`, `ATH0`, `ATSP0` completes on every fake profile; optional commands are used only after `OK` (REQ-VEH-108).
- [ ] Full and v2.1-class profiles give `full`; v1.5-class gives `limited`; each maps to a sentence key (REQ-VEH-109).
- [ ] No `AT LP` is sent during initialisation (REQ-VEH-108).

## Out of scope
Sentence wording.

## Notes
Evidence: `docs/research/obd2.md` 3.1 (clone command subsets).
