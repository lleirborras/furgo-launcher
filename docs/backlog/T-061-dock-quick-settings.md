# [core] Build the dock and quick settings panel

Labels: type:feature, area:core, size:M, risk:med, needs-human

```agent-meta
id: T-061
spec: docs/specs/design-language-screens.md
requirements: [REQ-UX-106, REQ-UX-107, REQ-UX-108]
depends_on: [T-027, T-034, T-036, T-041, T-055]
area: core
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/ui/dock/**
  - app/src/test/**/ui/dock/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Dock*' --tests '*QuickSettings*'
  - ./gradlew :app:assembleDebug
```

## Goal
The dock and the one-level quick settings panel, with steps instead of sliders, so the controls a driver needs are one tap from home.

## Acceptance criteria
- [ ] The dock shows the T-034 composition at the reference sizes (REQ-UX-106).
- [ ] The Recent slot shows the latest non-pinned launched app, does not change while restricted, and no string claims system recents (REQ-UX-107).
- [ ] The panel opens with one tap, has no slider, hides controls the unit cannot perform, and every control is at least 76 dp with 24 dp gaps (REQ-UX-108).
- [ ] The Day/Night override is a quick-settings control and the dock has no Day/Night item; from Home it takes two taps while restricted (verifies REQ-UX-011 of `docs/specs/design-language.md`).
- [ ] On a compact window with two pages the page control is on Home outside the rail and not in the panel (REQ-UX-106).
- [ ] Open navigation, play or pause, next, previous, Apps, Mute and Quick settings are each one tap from home (REQ-UX-106; rule REQ-UX-021).

## Out of scope
Real volume and brightness integration (T-163; HW-04 unverified); settings screens.

## Notes
needs-human: rendered UI needing designer review. Volume and brightness use fakes; day/night uses T-161 through a fake.
