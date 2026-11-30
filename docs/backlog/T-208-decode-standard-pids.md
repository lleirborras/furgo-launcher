# [vehicle] Decode standard PIDs and adapter voltage

Labels: type:feature, area:vehicle, size:S, risk:low, overnight

```agent-meta
id: T-208
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-107]
depends_on: [T-207]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - vehicle-obd/src/main/**/pid/**
  - vehicle-obd/src/test/**/pid/**
verify:
  - ./gradlew :vehicle-obd:test --tests '*PidDecoder*'
```

## Goal
Raw bytes become correct values in canonical units.

## Acceptance criteria
- [ ] Known inputs decode to expected values for PIDs 04, 05, 0B, 0C, 0D, 0F, 10, 11, 2F, 33, 42, 46, 5C, 5E and the adapter voltage read (REQ-VEH-107).
- [ ] The expected vectors live in a fixture file with a `synthetic` provenance header that names their source: worked examples quoted from `docs/research/obd2.md` or its cited PID table, not values computed with the formula under test. Where no worked example exists in the research, the vector is marked "formula-derived, unverified" and T-226 replaces it with a recorded one (REQ-VEH-107).
- [ ] Boost is 0B minus 33 (REQ-VEH-107).
- [ ] Output units match the T-123 catalogue.

## Out of scope
Manufacturer PIDs.

## Notes
Formulas are `web`-sourced (`docs/research/obd2.md`); real-vehicle vectors come from T-226.
