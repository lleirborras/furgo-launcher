# [infra] Measure the toolkit prototypes on the weakest unit and accept ADR-0002

Labels: type:adr, area:infra, size:S, risk:high, needs-human

```agent-meta
id: T-050
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-002, REQ-CORE-030]
depends_on: [T-010, T-049]
area: infra
size: S
risk: high
overnight: false
files_hint:
  - docs/specs/adr/0002-ui-toolkit.md
verify:
  - grep -q '^Status:.accepted' docs/specs/adr/0002-ui-toolkit.md
```

## Goal
Pick the UI toolkit for home and drawer from measured cold start and frame times on the weakest real unit, so home is ready at once and the drawer moves smoothly on weak hardware.

## Acceptance criteria
- [ ] On R1 (`non-functional.md` selection rule), per prototype: TTID and TTFD medians of 10 cold starts with no compiled profile and with a compiled profile; frame percentiles for 10 page swipes and 5 drawer flings; PSS after 2 minutes idle; APK size; measured with T-010 or Macrobenchmark (ADR-0002 point 3) (REQ-CORE-002, REQ-CORE-030).
- [ ] The ADR-0002 point 4 rule is applied to the numbers and the result is written into the ADR with unit model, firmware and compilation state.
- [ ] The owner sets `Status: accepted`; the toolkit artifacts are added to ADR-0012.

## Out of scope
Production UI.

## Notes
needs-human: real head unit (HD-07 names R1), human-supervised benchmark, owner acceptance (HD-09). Replaces draft D-CORE-01 (part 2). Every UI issue depends on this one.
