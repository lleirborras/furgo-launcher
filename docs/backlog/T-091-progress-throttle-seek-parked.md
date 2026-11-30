# [media] Throttle progress and allow seek only while parked

Labels: type:feature, area:media, size:S, risk:low, overnight

```agent-meta
id: T-091
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-010]
depends_on: [T-024, T-089]
area: media
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/media/card/**
  - app/src/test/**/core/media/card/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*ProgressSeek*'
```

## Goal
Progress is visible without animating faster than once a second, and seeking is not offered while moving.

## Acceptance criteria
- [ ] Progress values in the UI state change at most once per second over a 10 s window (REQ-MEDIA-010).
- [ ] Seek is enabled only when the session supports it and the driving state is parked; moving disables it (REQ-MEDIA-010).

## Out of scope
The driving-state machine itself (T-024).

## Notes
Consume the T-024 driving state through its interface, with a fake in tests.
