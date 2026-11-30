# [media] Persist last-known media state and render it before the listener connects

Labels: type:feature, area:media, size:S, risk:low, overnight

```agent-meta
id: T-088
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-008]
depends_on: [T-013, T-087]
area: media
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/media/session/**
  - app/src/test/**/core/media/session/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*LastKnownMedia*'
```

## Goal
After a cold start or a wake into a fresh process, the card shows the last track at once instead of an empty box.

## Acceptance criteria
- [ ] Last-known state is written through the T-013 store off the main thread when it changes and read off the main thread at start (REQ-MEDIA-008).
- [ ] With a listener that never connects, the state exposed to the card at start equals the persisted state (REQ-MEDIA-008).
- [ ] A corrupt or missing store yields an empty state, not a crash (REQ-MEDIA-008).

## Out of scope
First-frame measurement on hardware (NFR-PERF-001).

## Notes
No library in this issue.
