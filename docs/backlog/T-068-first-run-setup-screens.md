# [core] Build the first-run setup screens

Labels: type:feature, area:core, size:M, risk:med, needs-human

```agent-meta
id: T-068
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-040, REQ-CORE-041, REQ-CORE-042, REQ-CORE-044, REQ-CORE-045, REQ-CORE-046, REQ-CORE-049, REQ-CORE-054]
depends_on: [T-040, T-043, T-046, T-048, T-055, T-067]
area: core
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/ui/setup/**
  - app/src/test/**/ui/setup/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Setup*'
  - ./gradlew :app:assembleDebug
```

## Goal
A first-time owner or installer gets the launcher working in a few parked minutes, understands each permission, and can skip anything.

## Acceptance criteria
- [ ] Screens for each T-046 step, each skippable (REQ-CORE-040).
- [ ] An explanation before each system prompt, generated from the feature registry; no prompt for disabled features (REQ-CORE-041).
- [ ] Default-home step runs the T-067 fix route, reports the result, and never touches the stock launcher (REQ-CORE-042).
- [ ] Navigation and media app pickers seed home through T-040 (REQ-CORE-044).
- [ ] Notification-access step shows the T-045 case and next step (REQ-CORE-045); unit step shows the T-048 summary (REQ-CORE-046).
- [ ] Fresh install with location denied completes setup without the passenger override (REQ-CORE-054).
- [ ] Works on an emulator image without Play services and with networking off (REQ-CORE-049).

## Out of scope
Recommend screen (T-173, reused as the last step).

## Notes
needs-human: rendered UI needing designer review. Evidence: `docs/research/other-launchers-and-oem-uis.md` (OpenLauncher, Dashline, CleanDash setup); onboarding itself was not researched (`_gap-check.md`).
