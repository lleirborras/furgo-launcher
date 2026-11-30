# [media] Render the now-playing card and player picker from the presenter state

Labels: type:feature, area:media, size:M, risk:med, needs-human

```agent-meta
id: T-095
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-003, REQ-MEDIA-004, REQ-MEDIA-006, REQ-MEDIA-008]
depends_on: [T-055, T-089, T-094]
area: media
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/ui/media/**
  - app/src/main/res/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*NowPlayingCard*'
  - ./gradlew :app:assembleDebug
```

## Goal
The driver sees the card on home with large controls and a visible player-picker control.

## Acceptance criteria
- [ ] The card draws every presenter state from T-089, including the four access states (REQ-MEDIA-003, REQ-MEDIA-004).
- [ ] The player picker opens from a visible control, not a long-press (REQ-MEDIA-006).
- [ ] The first frame shows persisted state without waiting for the listener (REQ-MEDIA-008).

## Out of scope
Home layout placement.

## Notes
needs-human: rendered UI needing designer review against the now-playing screen in `docs/specs/design/screens.md`.
