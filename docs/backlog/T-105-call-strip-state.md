# [media] Present the call strip from a call-state source

Labels: type:feature, area:media, size:S, risk:low, overnight

```agent-meta
id: T-105
spec: docs/specs/media-phone-navigation-calls-voice.md
requirements: [REQ-MEDIA-041, REQ-MEDIA-042]
depends_on: [T-100]
area: media
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/phone/**
  - app/src/test/**/core/phone/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*CallStrip*'
```

## Goal
A ringing or active call is visible on home in one line without hiding the next turn or the music controls.

## Acceptance criteria
- [ ] Ringing and active states from a fake source produce a strip state with caller and an "open call" action; idle removes it within 1 s (REQ-MEDIA-041).
- [ ] Answer and hang-up appear only when the source exposes them, and each sends one action (REQ-MEDIA-042).
- [ ] The strip state declares it must not overlap the guidance widget or transport buttons, as a layout constraint for the home domain (REQ-MEDIA-041).

## Out of scope
Overlay over other apps. Rendering.

## Notes
Implements the interface named by the T-100 spike note. If the spike cuts REQ-MEDIA-041, close this issue as not planned.
