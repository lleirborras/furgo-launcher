# [system] Bring home to front after power-on on units that allow it

Labels: type:feature, area:system, size:S, risk:high, needs-human

```agent-meta
id: T-179
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-012]
depends_on: [T-022, T-177]
area: system
size: S
risk: high
overnight: false
files_hint:
  - app/src/main/**/platform/returnhome/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*ReturnHome*'
  - ./gradlew :app:assembleDebug
```

## Goal
On units where the stock launcher comes up first, this launcher takes its place once, if the unit permits it.

## Acceptance criteria
- [ ] Uses the start method T-177 found; reports "not available on this unit" when the platform refuses (REQ-SYS-012).
- [ ] The head-unit checklist confirms it never covers the reverse camera view (REQ-SYS-012).

## Out of scope
Decision logic (T-022).

## Notes
needs-human: device test and the overlay-permission decision (HD-12). Risk high: can cover a safety view. Hardware: rear camera on the reverse trigger.
