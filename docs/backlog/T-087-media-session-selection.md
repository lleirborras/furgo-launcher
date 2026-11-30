# [media] Select the controlled session and keep last-known state across player death

Labels: type:feature, area:media, size:M, risk:low, overnight

```agent-meta
id: T-087
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-005, REQ-MEDIA-007]
depends_on: [T-085]
area: media
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/media/session/**
  - app/src/test/**/core/media/session/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SessionSelection*'
  - ./gradlew :app:testDebugUnitTest --tests '*MediaRegression*'
```

## Goal
The card always controls the player the driver expects, and still shows the last track when the player was killed during sleep.

## Acceptance criteria
- [ ] Selection rule: pinned player first, then the playing session, then the session that played most recently (REQ-MEDIA-005).
- [ ] The most-recent choice is a value that T-088 can save and restore; a test restores it after a simulated restart (REQ-MEDIA-005).
- [ ] When the selected session is destroyed, the state keeps title, artist and art reference and marks the player as not running (REQ-MEDIA-007).
- [ ] In "not running", the play action resolves to a launch of the player's package (REQ-MEDIA-007).
- [ ] The "session destroyed and recreated" and "two players at once" regression scenarios pass.

## Out of scope
Disk persistence (T-088). Pin UI (T-094, T-095).

## Notes
Evidence: `docs/research/user-pain-points.md` rank 1; `docs/research/agama.md` section 3.
