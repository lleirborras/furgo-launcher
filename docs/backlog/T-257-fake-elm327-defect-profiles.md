# [vehicle] Add clone defect profiles and recording replay to the fake ELM327

Labels: type:feature, area:vehicle, size:S, risk:low, overnight

```agent-meta
id: T-257
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-017]
depends_on: [T-209]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - vehicle-obd/src/testFixtures/**/profiles/**
  - vehicle-obd/src/test/**/fake/profiles/**
verify:
  - ./gradlew :vehicle-obd:test --tests '*FakeElmDefectProfile*'
```

## Goal
The OBD provider is tested against the ways cheap clone adapters misbehave, so drivers do not blame the launcher for a bad adapter.

## Acceptance criteria
- [ ] Profiles: v1.5-class (`?` to the AT commands in obd2 3.1 item 4); v2.1-class (2-byte request truncation); freeze on large response; `LV RESET`; `ERR94` (REQ-VEH-017).
- [ ] Each defect profile carries a `synthetic` provenance header naming the `obd2.md` finding it imitates (REQ-VEH-017).
- [ ] Replays raw lines from a T-195 recording once that issue has merged; until then the replay test uses an inline fixture (REQ-VEH-017).

## Out of scope
The core fake (T-209). TCP listener (T-220).

## Notes
Split from T-209 on 2026-11-30. Needed by T-213 (adapter classification) and T-217 (recovery).
