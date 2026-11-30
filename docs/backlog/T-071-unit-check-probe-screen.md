# [system] Probe Android capabilities and show the unit check screen

Labels: type:feature, area:system, size:M, risk:low, needs-human

```agent-meta
id: T-071
spec: docs/specs/boot-resume-and-system-behavior-update-privacy-diagnostics.md
requirements: [REQ-SYS-230]
depends_on: [T-047, T-070]
area: system
size: M
risk: low
overnight: false
files_hint:
  - app/src/main/**/platform/unitprobe/**
  - app/src/main/**/ui/settings/unitcheck/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*UnitCheck*'
  - ./gradlew :app:assembleDebug
```

## Goal
The report of T-047 is filled from the real platform and shown in settings and safe mode.

## Acceptance criteria
- [ ] Probe fills API level, low-RAM flag, reported total memory, app-widget feature, notification access, overlay state, multi-window, window size and density, home-role state (REQ-SYS-230).
- [ ] Robolectric at API 26 and API 34: every field filled or "unknown" (REQ-SYS-230).
- [ ] The screen shows the report and exports the plain text through the system file picker (REQ-SYS-230).

## Out of scope
Performance Recommend logic (T-168).

## Notes
needs-human: rendered UI needing designer review.
