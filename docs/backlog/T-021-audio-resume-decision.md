# [system] Decide when to resume the last audio session after start

Labels: type:feature, area:system, size:S, risk:low, overnight

```agent-meta
id: T-021
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-023]
depends_on: [T-015]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/system/resume/**
  - app/src/test/**/core/system/resume/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*AudioResume*'
```

## Goal
Music comes back after the engine starts, once, without fighting a source that is already playing.

## Acceptance criteria
- [ ] With the option on, a known last session and a boot or wake start path, the decision is "send play" exactly once (REQ-SYS-023).
- [ ] No play when another session reports playing, when the start path is resume or process restart, or when the option is off (REQ-SYS-023).
- [ ] With session access unavailable and the low-RAM flag set on API 29 or lower, the decision is "unavailable: notification access blocked on this unit" with the autostart alternative (REQ-SYS-023).

## Out of scope
Media-session plumbing (T-099). Audio-focus arbitration between other apps.

## Notes
"No other session playing" is a hypothesis; audio-conflict research did not run (`docs/research/user-pain-points.md` Gaps).
