# [media] Register the notification listener and re-check access on resume and disconnect

Labels: type:feature, area:media, size:M, risk:med, needs-human

```agent-meta
id: T-086
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-001, REQ-MEDIA-002]
depends_on: [T-016, T-045, T-084]
area: media
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/AndroidManifest.xml
  - app/src/main/**/platform/notifications/**
  - app/src/test/**/platform/notifications/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*NotificationListener*'
  - ./gradlew :app:assembleDebug
```

## Goal
The launcher holds notification access, notices when it is lost, and recovers from listener disconnects without the user doing anything.

## Acceptance criteria
- [ ] The listener service is declared and reports its enabled and connected state to the T-045 feature-status resolver (REQ-MEDIA-001).
- [ ] The re-check is registered with the T-016 coordinator, so it runs after the first frame on every visible event (REQ-MEDIA-002).
- [ ] Revoking access while backgrounded and then resuming moves the state to "not granted" within 1 s of resume in a Robolectric test (REQ-MEDIA-002).
- [ ] A simulated disconnect triggers exactly one rebind request (REQ-MEDIA-002).

## Out of scope
Notification classification (T-107, T-111). Card UI.

## Notes
needs-human: adds an exported, permission-protected service to the manifest; the security-reviewer must pass it before merge. Listener behaviour: `docs/research/android-platform-headunits.md` 6.5.
