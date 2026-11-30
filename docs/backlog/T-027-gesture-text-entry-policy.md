# [core] Define the gesture and text-entry policy for the restricted state

Labels: type:feature, area:core, size:S, risk:low, overnight

```agent-meta
id: T-027
spec: docs/specs/design-language.md
requirements: [REQ-UX-018, REQ-UX-022]
depends_on: [T-026]
area: core
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/driving/restriction/**
  - app/src/test/**/core/driving/restriction/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*GesturePolicy*'
```

## Goal
A pure policy table says which gestures are accepted and which entry points are removed in the restricted state.

## Acceptance criteria
- [ ] Tap and flick are accepted when restricted; long-press, drag, slider drag, double-tap, multi-touch, edge swipe and swipe-to-dismiss are rejected, and a rejected long-press on a slot returns the "Available when parked" notice (REQ-UX-018).
- [ ] Text entry, search and list filtering are removed when restricted; a voice entry is offered only when an assistant resolves (REQ-UX-022).
- [ ] An unlisted gesture defaults to rejected when restricted, shown by a test (REQ-UX-018).

## Out of scope
Feature blocking (T-025, T-043); gesture-injection tests (in the screen issues).

## Notes
Evidence: `docs/research/driver-ux-and-safety.md` DS-32 (no swipe-only navigation) and DS-43 (no long-press or swipe-length gestures on car notifications); the same file finds no source that quantifies the cost of other gestures, so the full rejected set is a hypothesis. Each screen issue consumes this table.
