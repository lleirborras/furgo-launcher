# [system] Commit sunrise and sunset reference values from a published almanac

Labels: type:spike, area:system, size:S, risk:low, needs-human

```agent-meta
id: T-251
spec: docs/specs/boot-resume-and-system-behavior-display-and-driving.md
requirements: [REQ-SYS-101]
depends_on: []
area: system
size: S
risk: low
overnight: false
files_hint:
  - fixtures/sun/reference.json
verify:
  - test -s fixtures/sun/reference.json
  - grep -q 'recorded' fixtures/sun/reference.json
```

## Goal
The offline sunrise and sunset calculation is checked against published values, not against numbers a builder wrote from memory.

## Acceptance criteria
- [ ] At least six locations and dates, including one high-latitude polar-day date and one polar-night date, with sunrise and sunset in UTC (REQ-SYS-101).
- [ ] A provenance header of type `recorded` names the almanac source (publisher and URL or edition) and the date of retrieval (REQ-SYS-101; header fields per REQ-ENG-013).

## Out of scope
The calculation (T-160).

## Notes
needs-human: the builder has no web access (`scripts/overnight/lib/claude.mjs` tool list). A researcher or the owner fills it. Added 2026-11-30 (critique).
