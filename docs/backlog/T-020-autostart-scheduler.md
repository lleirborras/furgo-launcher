# [system] Schedule the autostart chain with delays, storage wait and cancel on touch

Labels: type:feature, area:system, size:M, risk:low, overnight

```agent-meta
id: T-020
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-020, REQ-SYS-021, REQ-SYS-022, REQ-SYS-041]
depends_on: [T-015]
area: system
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/system/autostart/**
  - app/src/test/**/core/system/autostart/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Autostart*'
```

## Goal
The driver's apps start in the order and at the delays they chose after the unit wakes, and the chain ends where they chose, without them touching the screen.

## Acceptance criteria
- [ ] Entries start in order at their delays on a fake clock; the end state is requested last (REQ-SYS-020).
- [ ] The chain starts only for start paths classified as boot or wake (REQ-SYS-020).
- [ ] A user touch or user app launch at any time cancels all pending entries (REQ-SYS-021).
- [ ] A starter result "refused" records one event and marks that entry "blocked by this unit" (REQ-SYS-021).
- [ ] The chain does not start entries while a "covered" flag is set and resumes them when cleared, without losing entries (REQ-SYS-021, REQ-SYS-041).
- [ ] Entries marked "needs storage" wait for a fake "mounted" signal or a timeout, whichever comes first (REQ-SYS-022).

## Out of scope
Android activity starts and the settings UI (T-178).

## Notes
Evidence: `docs/research/agama.md` manual 4.14; `docs/research/android-platform-headunits.md` 2.4. List length and spacing limits are injected; defaults per architecture.md section 15 (5 entries, 3 s apart, 15 s mount wait).
