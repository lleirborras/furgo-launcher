# [system] Accept ADR-0013: performance level registry and Recommend inputs

Labels: type:adr, area:system, size:S, risk:med, needs-human

```agent-meta
id: T-165
spec: docs/specs/shell-performance-level.md
requirements: [REQ-CORE-082, REQ-CORE-085]
depends_on: []
area: system
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/adr/0013-performance-level-inputs.md
verify:
  - grep -q '^Status:.accepted' docs/specs/adr/0013-performance-level-inputs.md
```

## Goal
The owner accepts how the level registry works and which inputs Recommend may trust, so the level and Recommend logic can be built unattended.

## Acceptance criteria
- [ ] ADR-0013 has `Status: accepted`: one registry table, measured frames decide, reported specifications only cap (low-RAM caps at Low) or are recorded, thresholds in a versioned data file with provenance (REQ-CORE-082, REQ-CORE-085).
- [ ] The shell performance spec's open question 7 (low-RAM cap at Low or Medium) is closed to match the ADR.

## Out of scope
Level contents and threshold values (T-175, measured).

## Notes
needs-human: owner acceptance of an ADR. Resolves `_gap-check.md` contradiction "Recommend button versus spoofed specs". The drafts proposed a Medium cap; ADR-0013 says Low.
