# [media] Present the radio and Bluetooth-music cards in session or shortcut mode

Labels: type:feature, area:media, size:S, risk:low, overnight

```agent-meta
id: T-097
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-023, REQ-MEDIA-024]
depends_on: [T-089, T-093]
area: media
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/media/card/**
  - app/src/test/**/core/media/card/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SourceCard*'
```

## Goal
The radio card shows the station when the vendor app exposes it and is an honest shortcut when it does not.

## Acceptance criteria
- [ ] With a fake radio session, the state shows station text and only the advertised actions (REQ-MEDIA-023).
- [ ] Without a session, the state is a labelled shortcut with one open action and no transport buttons (REQ-MEDIA-023).
- [ ] The Bluetooth-music slot follows the same two modes (REQ-MEDIA-024).

## Out of scope
Direct tuner control (no vendor tuner API found, `docs/research/radio-integrations.md`).

## Notes
Whether stock apps publish sessions is checked in T-108.
