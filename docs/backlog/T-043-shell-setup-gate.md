# [core] Register shell setup actions with the driving policy and add the first-run exemption

Labels: type:feature, area:core, size:S, risk:med, overnight

```agent-meta
id: T-043
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-052, REQ-CORE-054, REQ-CORE-022]
depends_on: [T-023, T-025]
area: core
size: S
risk: med
overnight: true
files_hint:
  - app/src/main/**/core/driving/gate/**
  - app/src/test/**/core/driving/gate/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SetupGate*'
```

## Goal
Layout editing, search, settings, setup, import and performance changes follow the one driving restriction policy, and a fresh install can still be set up before any speed source exists.

## Acceptance criteria
- [ ] Every shell setup action in the spec Definitions, including import, export, restore, reset and performance-level changes, is an entry in the T-025 policy table (REQ-CORE-052).
- [ ] `SetupGate.isAllowed(action)` returns the policy answer, except that first-run setup and its permission steps are allowed while no speed source has ever reported a state on this install, if T-023 accepted the exemption (REQ-CORE-054).
- [ ] The "speed source seen" flag is set once, on the first non-Unknown state, and survives restarts through the store interface (REQ-CORE-054).
- [ ] The gate emits an event when an allowed action becomes blocked, so open screens (edit mode, backup, performance) can close (REQ-CORE-022).
- [ ] JVM tests with a fake policy cover every action, the exemption before and after the first state, and the event.
- [ ] Every setup function named in REQ-UX-023 (edit mode, settings categories, widget picker, onboarding, plugin management) is registered with the gate and returns "blocked" in the restricted state and "allowed" when parked (verifies REQ-UX-023 of `docs/specs/design-language.md`).

## Out of scope
Detecting driving state and the passenger override (T-024, T-025). UI.

## Notes
The same event serves REQ-CORE-067 (backup screens) and REQ-CORE-089 (performance screens); those issues consume it. If T-023 rejects the exemption, only the registration and the event remain.
