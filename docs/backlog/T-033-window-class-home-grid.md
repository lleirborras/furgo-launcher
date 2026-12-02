# [core] Compute window class and home grid geometry

Labels: type:feature, area:core, size:S, risk:low, overnight

```agent-meta
id: T-033
spec: docs/specs/design-language-screens.md
requirements: [REQ-UX-100, REQ-UX-101]
depends_on: [T-001, T-002]
area: core
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/state/geometry/**
  - app/src/test/**/core/state/geometry/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*HomeGrid*'
```

## Goal
A pure function turns a window size in dp into the height class, column count, cell size and region bounds for home.

## Acceptance criteria
- [ ] For 1024x600, 1280x720, 1920x720 and 2400x900 at 160 dpi it returns the columns and cells of `docs/specs/design/screens.md` section 2 (4, 5, 6, 6 columns; 226 x 176, 227 x 236, 292 x 236, 372 x 326) (REQ-UX-100).
- [ ] For 683x400, 853x480 and 1280x480 dp it returns 2, 3, 5 columns and the compact class with a side rail (REQ-UX-100, REQ-UX-101).
- [ ] Over a sweep of heights from 400 dp and widths from 640 dp no returned cell is under 200 x 136 dp (REQ-UX-100).
- [ ] A window under 400 dp tall returns an explicit "unsupported" result (REQ-UX-101).

## Out of scope
Rendering; slot data model and templates (T-036).

## Notes
Window sizes and density are assumptions; the real density of units is unverified (`docs/research/driver-ux-and-safety.md` 3.7). T-036 and T-057 consume this function.
