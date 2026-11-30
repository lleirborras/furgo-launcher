# [system] Detect crash loops and decide what safe mode suspends

Labels: type:feature, area:system, size:S, risk:low, overnight

```agent-meta
id: T-018
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-050, REQ-SYS-051]
depends_on: [T-001, T-002, T-250]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/system/safemode/**
  - app/src/test/**/core/system/safemode/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*CrashLoop*'
```

## Goal
A launcher that keeps crashing at start recovers by itself into a usable home instead of leaving the driver with a "keeps stopping" loop.

## Acceptance criteria
- [ ] N crashes within the window after start trigger safe mode on the next start; crashes outside the window do not; a run stable past the window resets the count (REQ-SYS-050).
- [ ] When crashes carry a component id, the decision suspends only that component; without attribution it suspends all third-party items, the autostart chain and return-to-home (REQ-SYS-050, REQ-SYS-051).
- [ ] N and the window are injected; defaults are the architect's proposal (3 crashes within 60 s, architecture.md section 15).

## Out of scope
Persisting the counter across process death (behind an interface with an in-memory fake here). Safe-mode UI (T-072).

## Notes
Evidence: `docs/research/user-pain-points.md` Rank 5; `docs/research/stradaos.md` 2.14.0. Safe-mode shape is a hypothesis.
