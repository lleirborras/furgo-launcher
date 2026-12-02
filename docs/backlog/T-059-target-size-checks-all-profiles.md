# [infra] Check touch-target and label sizes at every profile and driver side

Labels: type:chore, area:infra, size:S, risk:low, overnight

```agent-meta
id: T-059
spec: docs/specs/engineering-enablement.md
requirements: [REQ-ENG-006]
depends_on: [T-058]
area: infra
size: S
risk: low
overnight: true
files_hint:
  - app/src/test/**/screenshot/size/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*TargetSizeCheck*'
```

## Goal
A screen with a touch target or primary label too small to hit or read at a glance, or a clipped label, fails the build at every profile and for both driver sides.

## Acceptance criteria
- [ ] The check reads the minimum target size, spacing and text size per role (primary 32 sp on driving-reachable screens, any text 24 sp) from one constant documented as following NFR-UX-003 and NFR-UX-004 (REQ-ENG-006).
- [ ] The node walk uses the toolkit chosen in ADR-0002 (View hierarchy or Compose semantics) and is exposed as one reusable assertion that later screen issues call (REQ-ENG-006).
- [ ] A fixture screen with a target 8 dp below the minimum fails and names the element (REQ-ENG-006).
- [ ] Every clickable node on the seeded home meets the tier minimum and no two overlap, at 1024x600, 1280x720, 1920x720, 2400x900 and 1280x480, for left and right driver side (REQ-ENG-006; covers the REQ-CORE-005 and REQ-CORE-008 acceptance of `shell-and-first-run.md`).

## Out of scope
Screens other than the fixture and the seeded home: each screen issue calls the assertion for its own screen. Physical size check on real units (T-083).

## Notes
Merges draft D-CORE-38, which ran the same check on the emulator; the JVM run covers the same profiles without an AVD. Scope fixed on 2026-11-30 (critique): "all shipped screens" became a rule for each screen issue.
