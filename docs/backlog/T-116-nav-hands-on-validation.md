# [nav] Validate navigation handoff, guidance and split view hands-on

Labels: type:spike, area:nav, size:S, risk:med, needs-human

```agent-meta
id: T-116
spec: docs/specs/media-phone-navigation-guidance.md
requirements: [REQ-NAV-002, REQ-NAV-010, REQ-NAV-021]
depends_on: [T-112, T-114, T-115]
area: nav
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/test-plans/nav-hands-on.md
verify:
  - test -s docs/specs/test-plans/nav-hands-on.md
```

## Goal
Confirm on the reference unit that the route survives the handoff, guidance appears, and split view works or is hidden.

## Acceptance criteria
- [ ] Recorded: route preserved after home and tile tap (REQ-NAV-002).
- [ ] Recorded: guidance widget output for each navigation app installed on the unit (REQ-NAV-010).
- [ ] Recorded: adjacent-launch result and Android version (REQ-NAV-021).

## Out of scope
Fixes.

## Notes
needs-human: real head unit. The tester writes the checklist; the user runs it.
