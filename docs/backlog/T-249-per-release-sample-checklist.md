# [plugins] Add the per-release sample checklist and the previous-SDK compatibility job spec

Labels: type:spike, area:plugins, size:S, risk:low, needs-human

```agent-meta
id: T-249
spec: docs/specs/engineering-enablement-distribution.md
requirements: [REQ-ENG-055, REQ-ENG-056]
depends_on: [T-158]
area: plugins
size: S
risk: low
overnight: false
files_hint:
  - docs/specs/test-plans/plugins-release-checklist.md
verify:
  - test -s docs/specs/test-plans/plugins-release-checklist.md
```

## Goal
Each release's samples are checked on a real unit, and plugins built against the previous SDK keep working.

## Acceptance criteria
- [ ] The head-unit checklist has one row per sample per release with unit model and pass or fail (REQ-ENG-056).
- [ ] A previous-SDK compatibility job is specified for a human to add to CI after the second SDK release (REQ-ENG-055).

## Out of scope
Writing the CI job (protected path).

## Notes
needs-human: owner is the tester; the device run is the user's. Split from draft D-ENG-35.
