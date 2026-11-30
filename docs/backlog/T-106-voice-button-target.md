# [media] Resolve the voice button target and the policy-gated chooser

Labels: type:feature, area:media, size:S, risk:low, overnight

```agent-meta
id: T-106
spec: docs/specs/media-phone-navigation-calls-voice.md
requirements: [REQ-MEDIA-043, REQ-MEDIA-044]
depends_on: [T-025, T-101]
area: media
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/voice/**
  - app/src/test/**/core/voice/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*VoiceTarget*'
```

## Goal
The voice button opens the driver's assistant, or is absent when the unit has none.

## Acceptance criteria
- [ ] With a fake handler the button state is visible with a launch target; with none it is hidden (REQ-MEDIA-043).
- [ ] The chooser lists all fake handlers, allows any installed app, persists the choice, and does not open when the T-025 policy blocks setup (REQ-MEDIA-044).

## Out of scope
Steering-wheel voice key (HW-01).

## Notes
Use the intents named in the T-101 spike note; do not choose intents in this issue.
