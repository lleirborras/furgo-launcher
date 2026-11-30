# [media] Route hardware media commands to the displayed session

Labels: type:feature, area:media, size:S, risk:low, overnight

```agent-meta
id: T-102
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-015]
depends_on: [T-090]
area: media
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/media/session/**
  - app/src/test/**/core/media/session/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*HardwareMediaCommand*'
```

## Goal
When the unit's keys reach the launcher, next and previous act on the player the driver sees.

## Acceptance criteria
- [ ] Play/pause, next and previous from a fake key source reach the displayed session and no other (REQ-MEDIA-015).
- [ ] The entry point is one function that the key pipeline (T-231) calls.

## Out of scope
Capturing keys from any vendor (HW-01, T-231 to T-236).

## Notes
Key delivery is unverified per family (`PLAN.md` open question 1a; spike T-236). Hardware check in T-108.
