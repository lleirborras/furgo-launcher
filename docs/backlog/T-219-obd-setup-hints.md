# [vehicle] Rank paired devices and build the OBD setup hints

Labels: type:feature, area:vehicle, size:S, risk:low, overnight

```agent-meta
id: T-219
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-120]
depends_on: [T-207]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - vehicle-obd/src/main/**/setup/**
  - vehicle-obd/src/test/**/setup/**
verify:
  - ./gradlew :vehicle-obd:test --tests '*AdapterSetupHints*'
```

## Goal
The user finds the adapter in the paired list and knows which PIN to try.

## Acceptance criteria
- [ ] Adapter-like names (for example `OBDII`, `obd2`, known brand prefixes) rank first in a fake paired list (REQ-VEH-120).
- [ ] The hint model contains the common PINs and the fixed-PIN security note (REQ-VEH-120).

## Out of scope
Setup screens (in `:obd-provider`).

## Notes
Names and PINs from `docs/research/obd2.md` 3.2.
