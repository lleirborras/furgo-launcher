# [core] Compute drawer pages

Labels: type:feature, area:core, size:S, risk:low, overnight

```agent-meta
id: T-035
spec: docs/specs/design-language-screens.md
requirements: [REQ-UX-110]
depends_on: [T-033]
area: core
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/state/geometry/**
  - app/src/test/**/core/state/geometry/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*DrawerPaging*'
```

## Goal
A pure function returns the drawer tile grid and tiles per page for a window, so the drawer pages with visible controls instead of free scrolling.

## Acceptance criteria
- [ ] It returns 10, 18, 30, 2, 6 and 12 tiles per page for the six sizes in screens.md section 2 (REQ-UX-110).
- [ ] Tile size is 160 x 120 dp with 24 dp gaps and the grid height is window height minus 304 (regular) or 184 (compact) (REQ-UX-110).
- [ ] With the frequent strip enabled the first page loses one row of tiles (REQ-UX-110).

## Out of scope
Rendering; search; hidden apps (T-038, T-042).

## Notes
The 2-tile page at 683x400 is a known weak case (screens.md section 2).

Blocked: the tile counts wait for open item 12 F (tile counts changed, REQ-UX-110 numbers not updated) and the restricted-state Previous and Next placement waits for open item 12 J, both in `docs/specs/design-language-screens.md`. Do not start until both are decided.
