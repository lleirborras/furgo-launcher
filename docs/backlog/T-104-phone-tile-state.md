# [media] Resolve the phone tile state and its launch target

Labels: type:feature, area:media, size:S, risk:low, overnight

```agent-meta
id: T-104
spec: docs/specs/media-phone-navigation-calls-voice.md
requirements: [REQ-MEDIA-040]
depends_on: [T-093]
area: media
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/phone/**
  - app/src/test/**/core/phone/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*PhoneTile*'
```

## Goal
The phone is one tap from home on any unit where the vendor Bluetooth app is found or assigned.

## Acceptance criteria
- [ ] Resolved slot: the tile state carries a launch target for that package (REQ-MEDIA-040).
- [ ] Unresolved slot: the tile state is dimmed with an assign action (REQ-MEDIA-040).

## Out of scope
Tile rendering (home domain). Call state (T-105).

## Notes
None.
