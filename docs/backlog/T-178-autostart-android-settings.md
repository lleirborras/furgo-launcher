# [system] Wire the autostart chain to Android and add its settings screen

Labels: type:feature, area:system, size:M, risk:med, needs-human

```agent-meta
id: T-178
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-020, REQ-SYS-021, REQ-SYS-022]
depends_on: [T-020, T-025, T-070, T-177]
area: system
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/platform/autostart/**
  - app/src/main/**/ui/settings/autostart/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Autostart*'
  - ./gradlew :app:assembleDebug
```

## Goal
The user builds the autostart list in settings while parked, and the chain actually starts apps on the unit.

## Acceptance criteria
- [ ] Settings screen to add, order, set delay, mark "needs storage" and choose the end state; it is a setup action in the T-025 policy and does not open while Moving (REQ-SYS-020).
- [ ] The Android `ActivityStarter` reports "refused" when the platform does not bring the app to front, using the method T-177 found (REQ-SYS-021).
- [ ] "Blocked by this unit" shown per entry (REQ-SYS-021).
- [ ] The storage-mounted signal comes from the platform and feeds T-020 (REQ-SYS-022).

## Out of scope
Scheduler logic (T-020).

## Notes
needs-human: rendered UI; the start method depends on T-177. Evidence: `docs/research/agama.md` manual 4.14; `docs/research/user-pain-points.md` rank 1 (USB mount delay).
