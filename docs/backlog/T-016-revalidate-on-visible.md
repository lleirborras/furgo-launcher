# [system] Re-check dependent services each time home becomes visible

Labels: type:feature, area:system, size:S, risk:low, overnight

```agent-meta
id: T-016
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-003]
depends_on: [T-001, T-002, T-250]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/system/revalidate/**
  - app/src/test/**/core/system/revalidate/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Revalidat*'
```

## Goal
After every wake, the launcher notices a disconnected listener or lost permission and repairs it or shows why a card is empty, instead of showing a dead card.

## Acceptance criteria
- [ ] On a "visible" event the coordinator runs each registered check after a "first frame drawn" signal, never before (REQ-SYS-003).
- [ ] A check that reports "repairable" triggers its repair once per visible event; a failed repair publishes a reason state for the owning card (REQ-SYS-003).
- [ ] A "hidden" event cancels pending checks (REQ-SYS-003).
- [ ] Pure Kotlin with fake checks and a fake clock.

## Out of scope
The concrete Android checks (notification listener, widget host); their owners register them (T-086, T-140).

## Notes
Evidence: `docs/research/android-platform-headunits.md` 6.5; `docs/research/carwebguru.md` feature idea 8.
