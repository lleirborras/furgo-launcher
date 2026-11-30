# [system] Classify each launcher start as boot, wake, process restart or resume

Labels: type:feature, area:system, size:S, risk:low, overnight

```agent-meta
id: T-015
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-002, REQ-SYS-020, REQ-SYS-052]
depends_on: [T-001, T-002, T-250]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/system/start/**
  - app/src/test/**/core/system/start/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*StartPath*'
```

## Goal
One pure function turns the signals available at start into a start-path value that the autostart chain, media resume and the local log use.

## Acceptance criteria
- [ ] A fresh process with boot seen classifies as boot; a fresh process without boot and a gap above the threshold classifies as wake; a fresh process below the threshold classifies as process restart; an existing process classifies as resume (REQ-SYS-002).
- [ ] Only boot and wake make the autostart chain eligible; resume and process restart do not (REQ-SYS-020).
- [ ] The classification and the inputs behind it are exposed as a value the log can record (REQ-SYS-052).
- [ ] Inputs come through an interface with a fake clock; no Android classes in the logic.

## Out of scope
Android receivers and lifecycle wiring. Choosing the threshold value (a named constant marked as a proposal pending T-031).

## Notes
The mapping from signals to wake outcomes is a hypothesis until T-031 reports; the interface is stable, the mapping may change.
