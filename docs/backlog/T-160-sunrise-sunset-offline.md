# [system] Compute sunrise and sunset offline

Labels: type:feature, area:system, size:S, risk:low, overnight

```agent-meta
id: T-160
spec: docs/specs/boot-resume-and-system-behavior-display-and-driving.md
requirements: [REQ-SYS-101]
depends_on: [T-001, T-002, T-250, T-251]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/system/daynight/sun/**
  - app/src/test/**/core/system/daynight/sun/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SunTimes*'
```

## Goal
Night mode switches at the right time with no network and no GPS fix.

## Acceptance criteria
- [ ] Results for every location and date in `fixtures/sun/reference.json` (committed by T-251) match within the tolerance constant (default 2 minutes, architecture.md section 15) (REQ-SYS-101).
- [ ] The test reads the reference values only from that fixture; the builder adds no reference value of its own (REQ-SYS-101).
- [ ] Polar day and polar night return explicit "always day" and "always night" values, not exceptions (REQ-SYS-101).
- [ ] Pure Kotlin, no library.

## Out of scope
Location acquisition and persistence (T-162).

## Notes
Reference values come from T-251, because the builder has no web access and would otherwise write values from memory or from the same algorithm. Evidence: `docs/research/user-pain-points.md` Rank 9 (day and night mode follow the wrong signal).
