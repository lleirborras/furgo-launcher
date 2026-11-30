# [widgets] Map broker quality and provider status to widget display states

Labels: type:feature, area:widgets, size:S, risk:low, overnight

```agent-meta
id: T-134
spec: docs/specs/widgets-and-plugin-platform.md
requirements: [REQ-PLUG-003, REQ-PLUG-042]
depends_on: [T-124, T-127]
area: widgets
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/widgets/state/**
  - app/src/test/**/core/widgets/state/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*WidgetState*'
```

## Goal
Every widget area is always live, stale with age, or unavailable with a reason, never blank.

## Acceptance criteria
- [ ] A pure mapping turns (sample quality, provider status, grant state, plugin state) into exactly one of live, stale (with age), or unavailable (with reason key and optional action key) (REQ-PLUG-003).
- [ ] Tests cover provider dead, permission missing, plugin removed, plugin quarantined, bind refused and source offline (REQ-PLUG-003).
- [ ] The mapping never yields a value that was not in a received sample (REQ-PLUG-042).

## Out of scope
Rendering and wording of reason strings (designer); placeholder timing (T-135).

## Notes
Reason and action are keys; text comes from the designer's string set.
