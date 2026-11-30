# [media] Build the now-playing card state presenter

Labels: type:feature, area:media, size:M, risk:low, overnight

```agent-meta
id: T-089
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-001, REQ-MEDIA-003, REQ-MEDIA-004]
depends_on: [T-045, T-087]
area: media
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/media/card/**
  - app/src/test/**/core/media/card/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*NowPlayingPresenter*'
  - ./gradlew :app:testDebugUnitTest --tests '*MediaRegression*'
```

## Goal
One toolkit-neutral UI state decides what the card shows in every case, so the rendering issue only draws it.

## Acceptance criteria
- [ ] Buttons in the UI state are exactly the actions the session advertises (REQ-MEDIA-003).
- [ ] No art gives the app-icon fallback; no title gives the app name; no metadata still gives a non-empty line (REQ-MEDIA-004).
- [ ] Each non-granted notification-access case from the T-045 resolver gives its own message and action in the UI state; the presenter does not derive the case itself (REQ-MEDIA-001).
- [ ] The "no metadata" and "no art" regression scenarios pass.

## Out of scope
Rendering (T-095). Progress and seek (T-091). Field drop-out by card size (T-135).

## Notes
UI state must not reference any toolkit type.
