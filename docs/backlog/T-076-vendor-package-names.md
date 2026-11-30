# [core] Record vendor app package names on the owner's units

Labels: type:spike, area:core, size:S, risk:low, needs-human

```agent-meta
id: T-076
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-004, REQ-CORE-047]
depends_on: [T-040]
area: core
size: S
risk: low
overnight: false
files_hint:
  - docs/specs/test-plans/shell-hands-on.md
  - app/src/main/assets/**
verify:
  - test -s docs/specs/test-plans/shell-hands-on.md
  - ./gradlew :app:testDebugUnitTest --tests '*LayoutSeeder*'
```

## Goal
Default seeding finds the unit's radio, phone, camera, projection and settings apps on the units the owner actually has.

## Acceptance criteria
- [ ] For each owned unit: model, firmware string, and the package and activity names of its radio, Bluetooth phone, camera, projection receiver and settings apps are recorded in `docs/specs/test-plans/shell-hands-on.md` (REQ-CORE-004).
- [ ] The vendor table gets those entries labelled `hands-on` with the unit model as source; seeding tests still pass (REQ-CORE-004).
- [ ] Packages that would identify a vendor family for the COULD hint are noted, not yet used (REQ-CORE-047).

## Out of scope
Any behavior change other than table data.

## Notes
needs-human: requires the owner's head units and adb or a package-list app on each. Results go to the tester for recording and to the analyst for the spec assumptions.
