# [media] Load album art off the main thread, downscaled and cached

Labels: type:feature, area:media, size:S, risk:low, overnight

```agent-meta
id: T-092
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-012]
depends_on: [T-001, T-002, T-084]
area: media
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/platform/media/art/**
  - app/src/test/**/platform/media/art/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*AlbumArt*'
```

## Goal
Album art never stalls home or blows the memory budget on a 1 GB unit.

## Acceptance criteria
- [ ] A 3000x3000 source yields a bitmap no larger than the requested card size (REQ-MEDIA-012).
- [ ] Decoding runs on the image-decode threads of architecture.md section 11, never the main thread (REQ-MEDIA-012).
- [ ] The cache never exceeds its configured entry count and registers with the T-017 trim policy (REQ-MEDIA-012).

## Out of scope
Performance-level behaviour (NFR-PERF-010). No image-loading library.

## Notes
Plain platform decoding under Robolectric; a library needs its own ADR.
