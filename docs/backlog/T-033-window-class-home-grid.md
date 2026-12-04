# [core] Compute window class and home grid geometry

Labels: type:feature, area:core, size:S, risk:low, overnight

```agent-meta
id: T-033
spec: docs/specs/design-language-screens.md
requirements: [REQ-UX-100, REQ-UX-101, REQ-UX-145]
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
A pure function turns a window size in dp into the home regime (three zones or one column), the widget rows per column, the widget cell sizes, the centre slot size and the region bounds (strip, main zone, dock bar) of home grid option A.

## Acceptance criteria
- [ ] Formula (`docs/specs/design/screens.md` section 2): `av = W - 48`, `mh = H - 200`, `k = clamp(floor((mh + 24) / 160), 1, 2)`; `av >= 1500` gives two columns of `floor8(0.24 * (av - 48))` and a slot of the rest, otherwise one column of `floor8(0.30 * (av - 24))` and a slot of the rest; cell height `floor8((mh - 24 * (k - 1)) / k)`, last cell takes the remainder; `floor8` rounds down to a multiple of 8 (REQ-UX-100).
- [ ] 1024x600 returns one column of 280, slot 672 x 400, cells 280 x 184 and 280 x 192; 1280x720 returns column 360, slot 848 x 520, cells 360 x 248 twice (REQ-UX-100).
- [ ] 1920x720 returns two columns of 432, slot 960 x 520, four cells 432 x 248; 2400x900 returns two columns of 552, slot 1200 x 700, cells 552 x 336 and 552 x 340 per column; 1600x600 returns two columns of 360, slot 784 x 400, cells 360 x 184 and 360 x 192 per column (REQ-UX-100).
- [ ] 683x400 returns column 176, slot 435 x 200, one cell 176 x 200; 853x480 returns column 232, slot 549 x 280, one cell 232 x 280; 1280x480 returns column 360, slot 848 x 280, one cell 360 x 280; 1200x450 returns column 336, slot 792 x 250, one cell 336 x 250; 800x480 returns column 216, slot 512 x 280, one cell 216 x 280 (REQ-UX-100). The 683x400, 853x480 and 800x480 numbers are formula values only: those sizes are unsupported for now (owner decision 2026-12-04).
- [ ] Region bounds at every size: strip 56 dp tall from y = 0; main zone x 24 to W - 24, y 56 to H - 144; dock bar x = 24, y = H - 120, width W - 48, height 96; no rail and no height class; regions do not overlap and stay inside the window (REQ-UX-100, REQ-UX-101).
- [ ] Slot sizes: three-zone sizes return normal, over left and over right (`col + 24 + slot`: 1416 at 1920x720, 1776 at 2400x900, 1168 at 1600x600) and full width (`av`); the one-column regime returns normal and full width only (REQ-UX-145).
- [ ] Over a sweep of heights from 400 dp and widths from 640 dp no returned cell is under 136 dp tall (REQ-UX-100). The minimum cell width from 1024 dp wide is open; the test does not assert a width floor until the owner decides it (`design-language-screens.md` open item 12 E).
- [ ] A window under 400 dp tall returns an explicit "unsupported" result (REQ-UX-101).

## Out of scope
Rendering; slot data model and templates (T-036).

## Notes
Window sizes and density are assumptions; the real density of units is unverified (`docs/research/driver-ux-and-safety.md` 3.7). T-036 and T-057 consume this function. Numbers follow the approved option A mock (2026-12-04, issue #299). The 1500 dp content-width switch (`av >= 1500`, window width 1548 dp) is the single rule for REQ-UX-100 and REQ-UX-149, closed by the owner on 2026-12-04 (open item 12 A); keep it as a named constant.

Input guard: widths below 99 dp or above 16384 dp, and heights above 16384 dp, return Unsupported (no overflow, no zero-width column); 99 is a geometry bound, not a minimum cell width.

Unsupported sizes: windows under 1024 dp wide (683x400, 800x480 and 853x480) are unsupported for now (owner decision 2026-12-04, open item 12 I closed in `docs/specs/design-language-screens.md`). Their numbers above stay asserted as formula values only; no test or doc claims support for them. Supported sizes start at 1024 dp wide.

Open in part: the minimum cell width from 1024 dp wide (open item 12 E) is not asserted.
