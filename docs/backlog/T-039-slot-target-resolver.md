# [core] Resolve slot targets to available, disabled or missing

Labels: type:feature, area:core, size:S, risk:low, overnight

```agent-meta
id: T-039
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-003]
depends_on: [T-036, T-038]
area: core
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/state/layout/**
  - app/src/test/**/core/state/layout/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SlotResolver*'
```

## Goal
A shortcut to an app that has been removed stays in place and explains itself instead of crashing or disappearing.

## Acceptance criteria
- [ ] For each slot the resolver returns Available, Disabled or Missing from the catalog (REQ-CORE-003).
- [ ] A Missing slot becomes Available again when the app is reinstalled (catalog event), with no layout change (REQ-CORE-003).
- [ ] Resolution never throws for any slot content; fuzz test with 1,000 random package strings (REQ-CORE-003).

## Out of scope
Unavailable-slot visuals and the reassign dialog (T-057).

## Notes
Evidence: CleanDash and Dash Car Launcher dim missing tiles (`docs/research/other-launchers-and-oem-uis.md` section 2).
