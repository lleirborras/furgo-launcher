# [core] Apply the setup step layout

Labels: type:feature, area:core, size:M, risk:med, needs-human

```agent-meta
id: T-069
spec: docs/specs/design-language-screens.md
requirements: [REQ-UX-140, REQ-UX-141, REQ-UX-142, REQ-UX-143]
depends_on: [T-068]
area: core
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/ui/setup/**
  - app/src/test/**/ui/setup/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SetupDesign*'
  - ./gradlew :app:assembleDebug
```

## Goal
The setup screens of T-068 show one decision per screen, an "n of N" indicator, Skip and Next at 80 dp, and the distinct permission states.

## Acceptance criteria
- [ ] Every step screen has the indicator, Skip and Next at 80 dp and at most one decision control group; skipping all steps lands on a working home (REQ-UX-140).
- [ ] The default-home step and Settings show the stock-launcher instructions, and no code disables or hides other packages (REQ-UX-141).
- [ ] The four notification-access states render distinct screens, including a permanent "not supported on this unit" with no action (REQ-UX-142).
- [ ] The home default-home notice appears when not restricted, is absent when restricted, and its dismissal is remembered (REQ-UX-143).

## Out of scope
Step logic, the unit check and Recommend steps (T-046, T-048, T-168); default-home detection (T-029, T-067).

## Notes
needs-human: rendered UI needing designer review; step behaviour on real units is unverified.
