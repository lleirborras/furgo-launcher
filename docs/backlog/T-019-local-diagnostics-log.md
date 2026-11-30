# [system] Keep a capped local log of crashes, freezes and start events with file export

Labels: type:feature, area:system, size:M, risk:low, overnight

```agent-meta
id: T-019
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-052]
depends_on: [T-015]
area: system
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/system/log/**
  - app/src/test/**/core/system/log/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*LocalLog*'
```

## Goal
When something goes wrong on a unit without adb, the user can export one file that shows what happened.

## Acceptance criteria
- [ ] Entry types: crash, freeze over threshold, start-path classification, autostart refusal, state fallback (REQ-SYS-052).
- [ ] The log never exceeds its size cap; oldest entries are dropped first (REQ-SYS-052).
- [ ] Export writes all entries to a caller-supplied stream only when called; the module has no network code (REQ-SYS-052; also REQ-SYS-222 in the privacy spec).
- [ ] A main-thread freeze watchdog reports a freeze when a fake clock passes the threshold without a heartbeat; the threshold is injected, default 5 s per architecture.md section 15 (REQ-SYS-052).
- [ ] Pure Kotlin and `java.io` only; the Android uncaught-exception hook and file picker are not in this issue.

## Out of scope
Log viewer UI. Upload of any kind.

## Notes
Evidence: `docs/research/stradaos.md` 2.9.7, 2.38.0 (StradaOS uses 8 s).
