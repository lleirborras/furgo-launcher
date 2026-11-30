# [system] Draw home from persisted state before any provider binds, on every start path

Labels: type:feature, area:system, size:M, risk:med, needs-human

```agent-meta
id: T-073
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-001, REQ-SYS-002, REQ-SYS-030]
depends_on: [T-013, T-032, T-057]
area: system
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/ui/home/**
  - app/src/androidTest/**/start/**
verify:
  - ./gradlew :app:connectedDebugAndroidTest
```

## Goal
Whatever the unit did while parked, the driver gets a usable home at once, with the same layout as before.

## Acceptance criteria
- [ ] The start path follows architecture.md section 8: no disk or binder work on the main thread before the first frame (REQ-SYS-001).
- [ ] With all widget providers, plugins, listeners and location replaced by fakes that never answer, home becomes interactive and no provider bind completes before the first frame (REQ-SYS-001).
- [ ] After `tools/wake/scenario.sh process-death` and after an emulator reboot, the layout and selected page are unchanged (REQ-SYS-002).
- [ ] The start sequence makes no audio-focus request (REQ-SYS-030).

## Out of scope
Timing against NFR-PERF-001 and -002 on hardware (T-082 checklist).

## Notes
needs-human: instrumented verify needs an emulator (preflight item 2).
