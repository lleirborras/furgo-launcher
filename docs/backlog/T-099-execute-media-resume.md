# [media] Supply "was playing at sleep" and execute the resume decision

Labels: type:feature, area:media, size:S, risk:low, overnight

```agent-meta
id: T-099
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-016]
depends_on: [T-021, T-087, T-088]
area: media
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/media/resume/**
  - app/src/test/**/core/media/resume/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*MediaResume*'
```

## Goal
When the driver has opted in, music they were listening to comes back after the unit wakes, and a paused player is never started.

## Acceptance criteria
- [ ] The media module reports "was playing at sleep" and the last player's package to the T-021 decision; a paused player reports false (REQ-MEDIA-016).
- [ ] A "resume" decision while "was playing" is false sends no launch and no play (REQ-MEDIA-016).
- [ ] On a "resume" decision with no live session, the module issues a launch of the player and then exactly one play command after the fake session appears (REQ-MEDIA-016).
- [ ] Two "resume" decisions in quick succession produce one play command (REQ-MEDIA-016).

## Out of scope
The opt-in setting, start-path classification and the decision itself (T-015, T-021). Hardware validation (T-108).

## Notes
The storage wait (about 10 s USB mount after wake on an ATOTO S8, `docs/research/user-pain-points.md` rank 1) is handled by the autostart chain (REQ-SYS-022, T-020), not here.
