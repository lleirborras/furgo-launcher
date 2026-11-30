# [core] Render home slots with placeholders, missing-app state, recent slot and page control

Labels: type:feature, area:core, size:M, risk:med, needs-human

```agent-meta
id: T-057
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-001, REQ-CORE-002, REQ-CORE-003, REQ-CORE-006, REQ-CORE-007, REQ-CORE-009]
depends_on: [T-033, T-039, T-041, T-055]
area: core
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/ui/home/**
  - app/src/test/**/ui/home/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*HomeScreen*'
  - ./gradlew :app:assembleDebug
```

## Goal
Home shows the driver's shortcuts in stable positions, one tap from each app, and nothing jumps when slower content arrives.

## Acceptance criteria
- [ ] One tap starts the target app (REQ-CORE-001).
- [ ] Pending slots show a final-size placeholder; no slot moves when content arrives (REQ-CORE-002).
- [ ] Missing slots are drawn unavailable and offer reassign or remove on tap (REQ-CORE-003).
- [ ] Automatic dock slot from T-041 (REQ-CORE-006); visible, tappable page control (REQ-CORE-007); UI scale applies (REQ-CORE-009).
- [ ] The home activity forwards trim callbacks to the T-017 policy.

## Out of scope
First-frame start path (T-073), default-home notice (T-067), widget content, edit mode (T-062).

## Notes
needs-human: first home screen; designer review against `docs/specs/design/screens.md` before screenshot tests exist.
