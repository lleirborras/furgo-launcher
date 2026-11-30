# [system] Show safe-mode home with suspended items and re-enable actions

Labels: type:feature, area:system, size:M, risk:med, needs-human

```agent-meta
id: T-072
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-050, REQ-SYS-051, REQ-SYS-013]
depends_on: [T-013, T-018, T-057, T-067]
area: system
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/platform/safemode/**
  - app/src/main/**/ui/safemode/**
  - app/src/androidTest/**/safemode/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SafeMode*'
  - ./gradlew :app:assembleDebug
```

## Goal
In safe mode the driver sees a working home, a banner naming what was suspended, a way to re-enable each item, and the Leave action.

## Acceptance criteria
- [ ] The crash counter persists through T-013; N crashes from a component that throws during start lead to safe mode with that component named (REQ-SYS-050, REQ-SYS-051).
- [ ] Each suspended item has a re-enable action (REQ-SYS-050).
- [ ] The Leave action is reachable from safe mode (REQ-SYS-013).

## Out of scope
Crash-loop logic (T-018). Plugin crash attribution (follows T-142).

## Notes
needs-human: rendered UI. Evidence: `docs/research/user-pain-points.md` Rank 5.
