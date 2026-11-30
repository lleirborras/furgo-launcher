# [system] Survive being covered at any moment and stop work while hidden

Labels: type:feature, area:system, size:M, risk:med, needs-human

```agent-meta
id: T-074
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-041, REQ-SYS-042]
depends_on: [T-020, T-073]
area: system
size: M
risk: med
overnight: false
files_hint:
  - app/src/androidTest/**/cover/**
  - app/src/main/**/ui/home/**
verify:
  - ./gradlew :app:connectedDebugAndroidTest
```

## Goal
When the reverse camera or another app takes the screen, even during start, the launcher loses nothing and adds no load.

## Acceptance criteria
- [ ] A fake full-screen activity started at 0 ms, 100 ms, 500 ms and 5 s after process start, held 1 s, 30 s and 5 min: no crash, no ANR, layout identical on uncover, autostart entries neither started while covered nor lost (REQ-SYS-041).
- [ ] While hidden, no launcher frame callbacks or scheduled refreshes run for 60 s; they resume on visible (REQ-SYS-042).

## Out of scope
Real reverse-camera test (head-unit checklist; device class "unit with rear camera on the reverse trigger").

## Notes
needs-human: instrumented verify needs an emulator; the real-camera part needs hardware.
