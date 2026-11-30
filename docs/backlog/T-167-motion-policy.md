# [system] Combine level, reduce motion and the moving stop into one motion policy

Labels: type:feature, area:system, size:S, risk:low, overnight

```agent-meta
id: T-167
spec: docs/specs/shell-performance-level.md
requirements: [REQ-CORE-086]
depends_on: [T-166]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/perf/**
  - app/src/test/**/core/perf/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*MotionPolicy*'
```

## Goal
Every animation in the launcher asks one place whether it may run, so reduce motion and the moving rule can never be bypassed by a high performance level.

## Acceptance criteria
- [ ] `MotionPolicy` answers `transitionsAllowed` and `ambientMotionAllowed` from level, reduce-motion switch and a "moving stop" input (REQ-CORE-086).
- [ ] JVM table test over all combinations: ambient motion is never allowed while the moving stop is set; transitions are never allowed with reduce motion on (REQ-CORE-086).
- [ ] With the restricted value set, the policy allows only touch feedback and driver-requested state changes, and caps self-updating content at one change per second (verifies REQ-UX-015 of `docs/specs/design-language.md`).
- [ ] Every motion token resolves through this one policy; "no motion" resolves all durations to 0 (verifies REQ-UX-016 of `docs/specs/design-language.md`).
- [ ] Visual effects are looked up as capabilities with a cost class in the level registry, never by comparing the level; with an empty capability set every effect lookup returns "off" and no lookup fails (verifies the policy part of REQ-UX-028 of `docs/specs/design-language.md`; legibility with every effect off is checked by the UI tests of T-055 and T-059).

## Out of scope
Setting the moving stop from the driving state and applying it on home (T-176).

## Notes
This issue owns the policy; T-176 owns the input from the driving state and the home side.
