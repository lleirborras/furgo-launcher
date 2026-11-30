# [infra] Write the head-unit performance checklist and results template

Labels: type:spike, area:infra, size:S, risk:low, needs-human

```agent-meta
id: T-082
spec: docs/specs/engineering-enablement-performance.md
requirements: [REQ-ENG-026, REQ-ENG-027]
depends_on: [T-010]
area: infra
size: S
risk: low
overnight: false
files_hint:
  - docs/specs/test-plans/head-unit-performance.md
verify:
  - grep -q "dexopt" docs/specs/test-plans/head-unit-performance.md
```

## Goal
The user can run the real-unit measurements in one sitting and record results the architect can trust when setting budgets and Recommend thresholds.

## Acceptance criteria
- [ ] The checklist lists every device-only item of REQ-ENG-026 with the command or steps, using T-010 (REQ-ENG-026).
- [ ] The results template has required columns for unit model, firmware family, real API level, real RAM, version and variant, compilation state, conditions, runs and median (REQ-ENG-027).

## Out of scope
Running it (user, on real units). Setting thresholds (T-175).

## Notes
needs-human: owner is the tester (test plans), not the overnight builder; results need a real unit. Feeds T-175 and T-225.
