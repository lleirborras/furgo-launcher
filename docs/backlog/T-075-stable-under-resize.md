# [system] Keep home stable under system resize and split screen

Labels: type:feature, area:system, size:M, risk:med, needs-human

```agent-meta
id: T-075
spec: docs/specs/boot-resume-and-system-behavior-display-and-driving.md
requirements: [REQ-SYS-130]
depends_on: [T-057]
area: system
size: M
risk: med
overnight: false
files_hint:
  - app/src/androidTest/**/home/**
  - app/src/main/**/ui/home/**
verify:
  - ./gradlew :app:connectedDebugAndroidTest
```

## Goal
On units with split screen, pressing Home never breaks or loops the launcher.

## Acceptance criteria
- [ ] Resize sequence (full, one third width, full) settles within a bounded number of layout passes, no crash (REQ-SYS-130).
- [ ] Content at the minimum size defined by the designer is not cut off (REQ-SYS-130).

## Out of scope
"Open beside" action (T-115; REQ-SYS-131 not scheduled).

## Notes
needs-human: instrumented verify needs an emulator. Evidence: `docs/research/android-platform-headunits.md` 8.1; `docs/research/stradaos.md` 2.9.7.
