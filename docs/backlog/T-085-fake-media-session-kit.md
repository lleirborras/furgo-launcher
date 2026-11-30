# [media] Add the fake media-session test kit and the seven regression scenarios

Labels: type:feature, area:media, size:M, risk:low, overnight

```agent-meta
id: T-085
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-013]
depends_on: [T-001, T-002, T-084]
area: media
size: M
risk: low
overnight: true
files_hint:
  - app/src/test/**/core/media/**
  - app/src/main/**/core/media/session/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*MediaRegression*'
```

## Goal
A reusable fake media-session kit lets every later media issue prove it does not regress known player behaviours.

## Acceptance criteria
- [ ] A fake `MediaSessionSource` can publish or omit metadata, art, position, and each transport action, and can be destroyed and recreated (REQ-MEDIA-013).
- [ ] Seven named scenarios exist: no metadata, no art, no seek support, session destroyed and recreated, two players at once, player switch mid-track, listener disconnected and rebound (REQ-MEDIA-013).
- [ ] Each scenario asserts the exact event sequence the fake emits (metadata, state, destroy, recreate); later issues add assertions against production code to the same scenarios. No scenario is empty, skipped or disabled (REQ-MEDIA-013).
- [ ] The test class name contains `MediaRegression` so the verify filter selects it.

## Out of scope
Production media code beyond the interfaces the kit needs.

## Notes
Approach per ADR-0006. Later issues extend these scenarios rather than adding parallel fakes. Evidence: `docs/research/user-pain-points.md` rank 1 (media card failures).
