# [nav] Gate "open navigation beside" behind a per-unit capability check

Labels: type:feature, area:nav, size:S, risk:low, overnight

```agent-meta
id: T-115
spec: docs/specs/media-phone-navigation-guidance.md
requirements: [REQ-NAV-021]
depends_on: [T-047, T-109]
area: nav
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/nav/split/**
  - app/src/test/**/core/nav/split/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*AdjacentLaunchCapability*'
```

## Goal
The split-view action appears only on units where it works.

## Acceptance criteria
- [ ] The action is offered only when the T-047 "multi-window usable" flag is true (REQ-NAV-021).
- [ ] A failed first check hides the action and persists the result; "test again" clears it (REQ-NAV-021).
- [ ] A successful check keeps the action visible (REQ-NAV-021).

## Out of scope
The real multi-window check on hardware (T-116).

## Notes
The check result is an input from a fake in tests; how the check is done on a device is the architect's choice. Evidence: `docs/research/android-platform-headunits.md` 8.5.
