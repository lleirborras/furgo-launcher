# [media] Pin a player and list picker candidates

Labels: type:feature, area:media, size:S, risk:low, overnight

```agent-meta
id: T-094
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-006]
depends_on: [T-087, T-093]
area: media
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/media/session/**
  - app/src/test/**/core/media/session/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*PlayerPicker*'
```

## Goal
The driver can choose which player the card controls, including the radio and Bluetooth apps.

## Acceptance criteria
- [ ] Candidates are apps with a current session plus resolved Radio and Bluetooth-music slots, without duplicates (REQ-MEDIA-006).
- [ ] Choosing a candidate pins it; unpinning returns to the automatic rule (REQ-MEDIA-006).

## Out of scope
Picker rendering (T-095).

## Notes
None.
