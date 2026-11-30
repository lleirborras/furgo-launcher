# [vehicle] Decide on privileged opt-ins and reverse-engineered vendor interfaces

Labels: type:adr, area:vehicle, size:S, risk:med, needs-human

```agent-meta
id: T-238
spec: docs/specs/vehicle-data-obd-can-headunit.md
requirements: [REQ-VEH-205, REQ-VEH-212]
depends_on: []
area: vehicle
size: S
risk: med
overnight: false
files_hint:
  - PLAN.md
  - docs/specs/vehicle-data-obd-can-headunit.md
verify:
  - grep -q 'HD-13' PLAN.md
```

## Goal
Decide, before any family adapter ships, whether shell or root opt-ins and reverse-engineered vendor interfaces are acceptable.

## Acceptance criteria
- [ ] Decision on Shizuku or root opt-in capabilities recorded (REQ-VEH-205; HD-12).
- [ ] Decision on shipping adapters built on reverse-engineered vendor identifiers, with any legal check the owner requires (REQ-VEH-212; HD-13).
- [ ] Both recorded in `PLAN.md` Decisions with their HD tags.

## Out of scope
Code.

## Notes
needs-human: owner decision (`docs/specs/decisions-needed.md` HD-12, HD-13); `docs/research/radio-integrations.md` open question 2 and its reverse-engineering risk.
