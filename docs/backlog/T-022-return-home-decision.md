# [system] Decide when to bring home back to front after power-on

Labels: type:feature, area:system, size:S, risk:med, overnight

```agent-meta
id: T-022
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-012]
depends_on: [T-015]
area: system
size: S
risk: med
overnight: true
files_hint:
  - app/src/main/**/core/system/returnhome/**
  - app/src/test/**/core/system/returnhome/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*ReturnHome*'
```

## Goal
On units where the stock launcher comes up first, the launcher can take its place once after start, without ever fighting the driver.

## Acceptance criteria
- [ ] Off by default (REQ-SYS-012).
- [ ] Acts at most once per boot or wake start path, only inside the window (injected, default 30 s), never after a user touch or a user app launch (REQ-SYS-012).
- [ ] When a capability flag reports the start is not allowed, the decision is "not available on this unit" (REQ-SYS-012).

## Out of scope
The Android start itself (T-179).

## Notes
Safety: the feature can cover the reverse camera on units without a reverse signal; T-179 carries the head-unit check. Evidence: `docs/research/agama.md` manual 4.10.
