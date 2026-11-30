# [vehicle] Accept ADR-0007 and ADR-0010: vehicle state sources and head-unit adapter contract

Labels: type:adr, area:vehicle, size:S, risk:med, needs-human

```agent-meta
id: T-189
spec: docs/specs/vehicle-data-obd-can-headunit.md
requirements: [REQ-VEH-200, REQ-VEH-203]
depends_on: []
area: vehicle
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/adr/0007-vehicle-state-signal-sources.md
  - docs/specs/adr/0010-head-unit-adapter-contract.md
verify:
  - grep -q '^Status:.accepted' docs/specs/adr/0007-vehicle-state-signal-sources.md
  - grep -q '^Status:.accepted' docs/specs/adr/0010-head-unit-adapter-contract.md
```

## Goal
The owner accepts which signal sources supply ignition, reverse, handbrake and illumination on stock units, and the read-only head-unit adapter interface, so vehicle-state and key work can start.

## Acceptance criteria
- [ ] ADR-0007 has `Status: accepted`: no ACC, reverse, handbrake or illumination on stock units, `unit.awake` as proxy, a fallback per consumer.
- [ ] ADR-0010 has `Status: accepted`: `HeadUnitAdapter` in `core.hu`, the read-only extension contract in `:plugin-sdk`, family detection from data (REQ-VEH-200, REQ-VEH-203).

## Out of scope
Code. Privileged paths (T-238).

## Notes
needs-human: owner acceptance of two ADRs. Resolves `_gap-check.md` contradiction "Wheel-key and ACC handling".
