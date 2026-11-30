# [widgets] Add multi-state slot cycling and automatic priority switching

Labels: type:feature, area:widgets, size:S, risk:low, overnight

```agent-meta
id: T-136
spec: docs/specs/widgets-and-plugin-platform.md
requirements: [REQ-PLUG-030, REQ-PLUG-031, REQ-PLUG-032]
depends_on: [T-001, T-002, T-250]
area: widgets
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/widgets/slot/**
  - app/src/test/**/core/widgets/slot/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*MultiSlot*'
```

## Goal
One slot can show clock, speed, media or navigation, cycling on tap or switching on its own to what matters now, without flapping.

## Acceptance criteria
- [ ] A cycle action advances through an ordered member list and wraps (REQ-PLUG-030).
- [ ] In automatic mode the visible member is the highest-priority member whose activity flag is set, else the first member (REQ-PLUG-031).
- [ ] With the restricted flag set, only guidance start and guidance end switch the visible member; other activity changes apply when the flag clears (REQ-PLUG-031).
- [ ] With injected dwell and hold durations and a fake clock, no automatic switch happens within the dwell time, and none within the hold time after a manual cycle (REQ-PLUG-032).

## Out of scope
Rendering, the cycle affordance and production dwell and hold values (defaults 10 s and 60 s proposed, architecture.md section 15).

## Notes
The rule set is a hypothesis: neither CarWebGuru nor AGAMA documents theirs (`docs/research/carwebguru.md` section 3, `docs/research/agama.md` section 3).
