# [vehicle] Decide the vehicle defaults: speed source, alert limits, trip retention

Labels: type:adr, area:vehicle, size:S, risk:med, needs-human

```agent-meta
id: T-188
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-008, REQ-VEH-032, REQ-VEH-044]
depends_on: []
area: vehicle
size: S
risk: med
overnight: false
files_hint:
  - PLAN.md
  - docs/specs/vehicle-data-obd-can.md
verify:
  - grep -q 'HD-15' PLAN.md
```

## Goal
Settle the vehicle defaults the spec leaves open, so builders do not invent them.

## Acceptance criteria
- [ ] Default speed source order confirmed or changed (REQ-VEH-008).
- [ ] Default coolant-high and battery-voltage-low limits chosen with a source, or the alerts ship off until values exist (REQ-VEH-032).
- [ ] Trip retention default chosen (REQ-VEH-044).
- [ ] Decisions recorded in `PLAN.md` Decisions with the tag HD-15; the analyst closes vehicle spec open questions 1 to 3.

## Out of scope
Code.

## Notes
needs-human: owner decisions (`docs/specs/decisions-needed.md` HD-15). No research source gives alert limit values.
