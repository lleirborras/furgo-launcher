# [media] Apply the notification policy: no mirrored content, own messages deferred while moving

Labels: type:feature, area:media, size:S, risk:low, overnight

```agent-meta
id: T-107
spec: docs/specs/media-phone-navigation-calls-voice.md
requirements: [REQ-MEDIA-045, REQ-MEDIA-046]
depends_on: [T-024, T-084]
area: media
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/media/notify/**
  - app/src/test/**/core/media/notify/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*NotificationPolicy*'
```

## Goal
The launcher adds nothing to read while driving.

## Acceptance criteria
- [ ] A classifier routes fake notifications: guidance from the chosen navigation app to the guidance pipeline, call state to the call pipeline, everything else to nowhere (REQ-MEDIA-045).
- [ ] The launcher's own messages in moving state produce only an indicator; switching to parked shows each full message once; no message has sound or scrolling (REQ-MEDIA-046).

## Out of scope
Interruption filter (REQ-MEDIA-047, COULD, not scheduled). Listener registration (T-086).

## Notes
T-024 driving state through its interface, with a fake in tests. Evidence: `docs/research/driver-ux-and-safety.md` section 3.5 and DS-43 (car notification rules).
