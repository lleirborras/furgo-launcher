# [infra] Decide the project licence, SDK licence and monetization model

Labels: type:adr, area:infra, size:S, risk:high, needs-human

```agent-meta
id: T-243
spec: docs/specs/engineering-enablement-distribution.md
requirements: [REQ-ENG-044, REQ-ENG-045, REQ-ENG-046, REQ-ENG-047, REQ-ENG-048]
depends_on: []
area: infra
size: S
risk: high
overnight: false
files_hint:
  - docs/specs/adr/0019-licence.md
verify:
  - grep -q '^Status:.accepted' docs/specs/adr/0019-licence.md
```

## Goal
The owner chooses how the launcher and its SDK are licensed and whether anything is paid, knowing the consequences recorded in the spec.

## Acceptance criteria
- [ ] ADR `0019-licence.md` (number reserved) records the project licence, the SDK licence and the monetization option from the spec tables (REQ-ENG-048; HD-08, HD-17).
- [ ] The ADR states whether REQ-ENG-044 to REQ-ENG-047 apply (paid or unlockable option chosen) (REQ-ENG-044).
- [ ] The ADR lists the dependency-licence allow-list that follows from the choice (REQ-ENG-048).

## Out of scope
Implementing any licence check.

## Notes
needs-human: product and legal decision; record the outcome in `PLAN.md` Decisions. Licensing was not researched beyond competitor schemes (`_gap-check.md`).
