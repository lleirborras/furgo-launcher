# [core] Edit the home layout in place, parked only

Labels: type:feature, area:core, size:M, risk:med, needs-human

```agent-meta
id: T-062
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-020, REQ-CORE-021, REQ-CORE-022, REQ-CORE-023]
depends_on: [T-037, T-043, T-057]
area: core
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/ui/home/edit/**
  - app/src/test/**/ui/home/edit/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*HomeEdit*'
  - ./gradlew :app:assembleDebug
```

## Goal
The owner arranges home where they see it, while parked, and a bump on the road never changes the layout.

## Acceptance criteria
- [ ] Visible Edit control and long-press both enter edit mode; add, replace, remove, reorder; Done commits through T-037; Cancel restores exactly (REQ-CORE-020, REQ-CORE-023).
- [ ] Outside edit mode no gesture changes the stored layout (REQ-CORE-021).
- [ ] When the gate blocks editing, the Edit control is dimmed with the parked message; a block during edit closes edit mode keeping completed edits (REQ-CORE-022).

## Out of scope
Widget picker (T-138, T-153). Tap-to-place design (T-063).

## Notes
needs-human: rendered UI needing designer review.
