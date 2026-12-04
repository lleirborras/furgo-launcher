# Screens

Owner: designer. Reviewer: architect. Status: draft, 2026-12-04 (sections 2 to 4 redrawn for home grid option A).
Requirements: `docs/specs/design-language.md` (REQ-UX-001..036), `design-language-screens.md` (REQ-UX-100..153), `design-language-inclusive.md` (REQ-UX-200..224). Tokens: `docs/specs/design/tokens.md`. Reasoning: `docs/specs/design/language.md`.

Landscape only. All sizes in dp; pixel-to-dp mapping assumes the density in tokens.md section 2, which is `unverified` per unit. Everything here is a design on paper: nothing was rendered or tested on a unit.

## 1. Navigation map

```
Home (L0) --tap Apps--> Drawer (L1) --tap tile--> launched app
  |--tap Quick settings--> Quick settings panel (L1, overlay) --tap Close-->
  |--tap card--> its app (media app, navigation app)
  |--tap Settings gear in Quick settings--> Settings list (L1, parked only) --> Category screen (L2, parked only)
  |--long-press slot (parked) or Settings > Home layout > Edit--> Edit mode (L1, parked only)
  |--first run--> Onboarding steps 1..6 (parked only, linear)
```

- Maximum depth from Home: 2 (Settings category). Driving tasks (REQ-UX-020) never go deeper than the drawer or quick settings: depth 1.
- Home and Back: every screen except Home shows a Home or Back target (REQ-UX-019). The dock shows on Home, Drawer and Quick settings so mute stays one tap away (driver-ux DS-30). Settings, Edit mode and Onboarding are parked-only and omit the dock (hypothesis: parked, so mute is not safety-critical; the unit's hardware volume key remains).
- Parked-only entries are visible but dimmed with a lock glyph in the restricted state (REQ-UX-023).

## 2. Layout arithmetic (home grid option A)

Source: owner approval of option A on 2026-12-04. Every number below comes from the layout formulas of the approved mock (`home-grid-publish.html`, function `layA` with the bottom dock, `dcalc` and `dgrid`); nothing is tuned by hand. Where the mock does not determine a value it is marked open.

Fixed values in dp (they do not depend on density): margin M = 24, gutter G = 24, status strip 56, dock bar 96, touch target 80 (76 minimum), widget cell at least 136 tall, drawer tile 160 x 120 with a 184 x 144 pitch.

Rules (REQ-UX-100, 101, 106, 110). `floor8(x)` means round down to a multiple of 8. All other divisions round down.

1. Dock: one bar at the bottom at every window size, x = 24, y = H - 120, width W - 48, height 96 (the bottom margin of 24 stays below it). There is no side rail (owner decision 2026-12-04, open item B closed).
2. Main zone (everything between strip and dock): x from 24 to W - 24, so width `av = W - 48`; y from 56 to H - 144, so height `mh = H - 200`. The gap of 24 between main zone and dock is already inside H - 144. Widgets start directly under the strip (no extra top margin).
3. Rows per widget column: `k = clamp(floor((mh + 24) / 160), 1, 2)`.
4. Three zones when `av >= 1500` (window width 1548 dp or more): `a = av - 48`; each widget column `col = floor8(0.24 * a)`; centre slot `slot = a - 2 * col` (about 52 %); left column x = 24, slot x = 24 + col + 24, right column x = slot x + slot + 24.
5. One column below that: `col = floor8(0.30 * (av - 24))`; `slot = av - 24 - col`; column at the start edge, slot after it (the mock's threshold; owner decision 2026-12-04, open item A closed; REQ-UX-149 uses the same one).
6. Cells in a column: k cells stacked with 24 dp between; each cell height `floor8((mh - 24 * (k - 1)) / k)`, the last cell takes the remainder. Cell width = column width. Slot height = mh.
7. Slot size states: normal (the centre column only), over left, over right (three zones only; width `col + 24 + slot`) and full width (width av). In the one-column regime the slot is normal or full width; over left and over right do not exist there.
8. Dock quick-link capacity at target size t (80 or 76): `free = (W - 80) - 160 - (160 + t + 24) - 48` where 160 is the left cluster item (climate in the mock), 160 + t + 24 is the right cluster (volume item, gap, Apps button), 48 is two gutters; `capacity = max(0, floor((free + 24) / (t + 24)))`. The mock draws at most 6 quick links outside edit mode: `shown = min(capacity, 6)`; edit mode shows every slot that fits.
9. All-apps drawer: covers the whole main zone (widgets and slot), dock stays visible so its Apps button closes it. Header row 80 plus gap 24 (104) only when the zone is 560 dp tall or more. Grid area: width `r.w - 48`, height `r.h - 48 - header`. `columns = floor((gridW + 24) / 184)`, `rows = floor((gridH + 24) / 144)`.

Option A has no height class and no side rail (REQ-UX-101); the 520 dp threshold of earlier drafts is gone. The number of widget rows k is the only height-dependent switch.

### Geometry per size

Sizes are the nine rows of tokens.md section 2 plus 800x480. Supported sizes start at R-1024 (1024 dp wide). S-683, S-853 and 800x480 are unsupported for now (owner decision 2026-12-04, open item 12 I closed); their rows stay so the numbers stay checkable, as formula values only. Reference unit measured 2026-12-03: 1920x720 px at 240 dpi = S-1280. Rows marked hypothetical use densities that are unverified.

| Size | W x H dp | Regime | Main zone av x mh | Column(s) | Centre slot (ratio) | Widget cells in normal state | Not on Home (reachable by REQ-UX-146) |
|---|---|---|---|---|---|---|---|
| R-1024 | 1024 x 600 | one column | 976 x 400 | 280 | 672 x 400 (1.7) | 2: 280 x 184, 280 x 192 | user-picked cells |
| R-1280 | 1280 x 720 | one column | 1232 x 520 | 360 | 848 x 520 (1.6) | 2: 360 x 248, 360 x 248 | user-picked cells |
| R-1920 | 1920 x 720 | three zones | 1872 x 520 | 432 and 432 | 960 x 520 (1.8) | 4: 432 x 248 (two per column) | none |
| R-2400 (hypothetical) | 2400 x 900 | three zones | 2352 x 700 | 552 and 552 | 1200 x 700 (1.7) | 4: 552 x 336 and 552 x 340 (two per column) | none |
| S-683 (unsupported) | 683 x 400 | one column | 635 x 200 | 176 | 435 x 200 (2.2) | 1: 176 x 200 | Vehicle, user-picked cells |
| S-853 (unsupported) | 853 x 480 | one column | 805 x 280 | 232 | 549 x 280 (2.0) | 1: 232 x 280 | Vehicle, user-picked cells |
| S-1280 (reference unit) | 1280 x 480 | one column | 1232 x 280 | 360 | 848 x 280 (3.0) | 1: 360 x 280 | Vehicle, user-picked cells |
| S-1600 (hypothetical) | 1600 x 600 | three zones | 1552 x 400 | 360 and 360 | 784 x 400 (2.0) | 4: 360 x 184 and 360 x 192 (two per column) | none |
| S-1200 (hypothetical) | 1200 x 450 | one column | 1152 x 250 | 336 | 792 x 250 (3.2) | 1: 336 x 250 | Vehicle, user-picked cells |
| 800x480 (unsupported, hypothetical, 160 dpi) | 800 x 480 | one column | 752 x 280 | 216 | 512 x 280 (1.8) | 1: 216 x 280 | Vehicle, user-picked cells |

Cell names: left column Now playing then a user-picked cell, right column Vehicle then a user-picked cell (section 3; the user-picked cells are empty by default). In the one-column regime the order of cells is Now playing, Vehicle, then the two user-picked cells, and only the first k show. The 2-column cells in R-2400 and S-1600 and R-1024 differ by a few dp between the first and the last cell because the last takes the remainder.

### Dock, wide slot and drawer per size

| Size | Quick-link capacity at 80 / 76 | Quick links shown (cap 6) | Slot over one column (three zones) | Slot full width | Drawer grid (columns x rows) |
|---|---|---|---|---|---|
| R-1024 | 4 / 5 | 4 | not available (one column) | 976 x 400 | 5 x 2 = 10 |
| R-1280 | 7 / 7 | 6 | not available | 1232 x 520 | 6 x 3 = 18 |
| R-1920 | 13 / 13 | 6 | 1416 x 520 | 1872 x 520 | 10 x 3 = 30 |
| R-2400 | 18 / 18 | 6 | 1776 x 700 | 2352 x 700 | 12 x 3 = 36 (header 80 shown) |
| S-683 (unsupported) | 1 / 1 | 1 | not available | 635 x 200 | 3 x 1 = 3 |
| S-853 (unsupported) | 3 / 3 | 3 | not available | 805 x 280 | 4 x 1 = 4 |
| S-1280 | 7 / 7 | 6 | not available | 1232 x 280 | 6 x 1 = 6 |
| S-1600 | 10 / 10 | 6 | 1168 x 400 | 1552 x 400 | 8 x 2 = 16 |
| S-1200 | 6 / 6 | 6 | not available | 1152 x 250 | 6 x 1 = 6 |
| 800x480 (unsupported) | 2 / 2 | 2 | not available | 752 x 280 | 3 x 1 = 3 |

Drawer rows are limited by height: drawers at 250 to 280 dp zone height show one row, so they scroll (parked) or page (restricted, REQ-UX-110) after 3 to 6 tiles. Dock capacity depends on width only.

### Findings

- Every widget cell is at least 136 dp tall; the smallest is 184 dp (R-1024, S-1600 first cell). Cell width is not set by the mock beyond the formulas; the minimum width from 1024 dp wide is open (open item E). S-683 gives 176 dp, but that size is unsupported.
- On the measured reference unit (S-1280) option A as drawn by the mock gives one widget column with one visible cell (Now playing, 360 x 280), a centre slot of 848 x 280 (3.0:1; a 16:9 video would be 498 dp wide with side bars of 175 each, hypothetical until spike #296 reports), 6 quick links and a one-row drawer. The three-zone composition appears only from 1548 dp window width, which the reference unit (1280 dp) does not reach. The owner confirmed this on 2026-12-04 (open item A, closed).
- Sizes under 1024 dp wide (S-683, S-853, 800x480) are unsupported for now (owner decision 2026-12-04, open item I closed). Nothing in this file claims support for them.
- The mock's own flags: slot under 300 dp tall at S-683, S-853, S-1280, S-1200 and 800x480; drawer under 2 rows at the same five sizes. No slot is flatter than 3.2:1 and every size has capacity for at least 1 quick link.
- One threshold decides the regime: `av >= 1500` (window width 1548 dp), in REQ-UX-100 and REQ-UX-149. The earlier 1000 dp collapse is dropped (owner decision 2026-12-04, open item A, closed).
- Windows under 400 dp tall are not supported (tokens.md section 2). With the bottom bar the main zone is 200 dp tall at 400 dp window height, one row of widgets and a 200 dp slot. This is a stated limit, not a tested one.
- The densities of all rows except the measured unit are unverified. Dp values hold only if the density holds.

## 3. Default Home templates (REQ-UX-103)

Option A has no template by column count; the template depends on the regime and the row count k of section 2. Cells are widgets, not slot grid cells. Quick links and the all-apps button are in the dock (REQ-UX-106), not in cells.

| Regime | Cells | Left column | Right column |
|---|---|---|---|
| Three zones, k = 2 | 4 | L1 Media (Now playing), L2 empty, user-picked | R1 Vehicle (speed and OBD values), R2 empty, user-picked |
| Three zones, k = 1 (window under about 496 dp tall) | 2 | L1 Media | R1 Vehicle |
| One column, k = 2 | 2 | Media, Vehicle (stacked) | none |
| One column, k = 1 | 1 | Media | none |

- The centre slot sits between the columns (three zones) or after the column (one column). It shows the app the user picked (REQ-UX-144, 150).
- Media goes in the column on the driver side (REQ-UX-109). Right-hand drive mirrors the columns and the slot; sizes stay the same. In the one-column regime the kept column is the driver-side one (REQ-UX-149).
- The mock shows Weather as L2 and a user-defined Custom widget as R2. Weather widget WID-07 was cut (`feature-catalog.md`). The second cell of each column is picked by the user and is empty by default, a "+" target in edit mode (owner decision 2026-12-04, open item D closed); there is no Weather default. Cells that do not fit (the one-column regime) stay reachable through the Widgets control of REQ-UX-146.
- Navigation shortcut, Clock and Pinned app are no longer default cells. The clock is in the status strip (REQ-UX-101). Navigation lives in the centre slot (REQ-UX-150). Pinned apps are the dock quick links. These cards stay in the widget picker (WID-01).
- With no speed or vehicle signal the Vehicle widget shows the no-data state of REQ-UX-148.

Not in the template: compass, trip, other OBD gauges (added by the user in edit mode from provider widgets).

## 4. Home

Satisfies: REQ-UX-001..025, 033..036, 100..109, 144..153, 200, 201, 210..215, 220..224.

Glass home option A (owner decision 2026-12-04, issue #299; composition REQ-UX-144 to 149): status strip on top; below it the left widget column, the centre slot (normal, over left, over right, full width), the right widget column; one dock bar at the bottom. Panels follow the glass level (Blur, Translucent, Solid; default Solid until measured). Options B and C of the mock were rejected.

### Layout, S-1280 (reference unit, one column)

```
+------------------------------------------------------------------------------------+
| 12:34  Fri 30 Nov                                        LTE   BT   12.6 V   14 C   | 56
+------------------------------------------------------------------------------------+
| +-----------------+ (24) +----------------------------------------------------------+|
| | NOW PLAYING     |      | CENTRE SLOT  848 x 280                                   ||
| | 360 x 280       |      | the app the user picked (map, video, player)             ||
| | title    (32 sp)|      | [App name]                                               || 280
| | artist   (24 sp)|      |                                                          ||
| | [|<] [> / ||] [>|]|    |                                                          ||
| +-----------------+      +----------------------------------------------------------+|
|                                                                                      | 24
| +----------------------------------------------------------------------------------+ |
| | [climate]  [ql][ql][ql][ql][ql][ql]                             [volume]  [Apps] | | 96
| +----------------------------------------------------------------------------------+ |
+------------------------------------------------------------------------------------+ 24
```

### Layout, R-1920 (three zones)

```
+------------------------------------------------------------------------------------+
| 12:34  Fri 30 Nov                                        LTE   BT   12.6 V   14 C   | 56
+------------------------------------------------------------------------------------+
| +-----------+ (24) +------------------------------------+ (24) +-----------+         |
| | MEDIA     |      | CENTRE SLOT  960 x 520             |      | VEHICLE   |         |
| | 432 x 248 |      |                                    |      | 432 x 248 |         |
| +-----------+      |                                    |      +-----------+         |
| (24)               |                                    |      (24)                  | 520
| +-----------+      |                                    |      +-----------+         |
| | L2 (+)    |      |                                    |      | R2 (+)    |         |
| | 432 x 248 |      |                                    |      | 432 x 248 |         |
| +-----------+      +------------------------------------+      +-----------+         |
|                                                                                      | 24
| +----------------------------------------------------------------------------------+ |
| | [climate]  [ql][ql][ql][ql][ql][ql]                             [volume]  [Apps] | | 96
| +----------------------------------------------------------------------------------+ |
+------------------------------------------------------------------------------------+ 24
```

The drawings are schematic; sizes are in section 2. The dock item set and order shown follow the mock (climate item at the start, volume item and Apps at the end, quick links between); the climate and volume items are the required Mute and Quick settings buttons (owner decision 2026-12-04; which is which, and the positions of the other items, are open, item C). Driver side left; right-hand drive mirrors the columns and the slot.

### Regions and sizes

| Region | Rule | Notes |
|---|---|---|
| Status strip | 56 dp, clock `type.headline`, 24 dp icons, non-interactive | all sizes |
| Widget column(s) | section 2 rules 4 to 6; cell at least 136 tall | glass panel per glass level; one column below 1548 dp window width, two from it (REQ-UX-149) |
| Centre slot | section 2 rules 4, 5, 7; four sizes (two in the one-column regime: normal and full width) | slot frame carries the app name; the Change and Expand targets (each at least 76 dp) appear only in edit mode (parked), never in normal Home |
| Dock bar | 96 dp, bottom, all sizes; 80 dp targets, 24 dp gaps | quick-link capacity by width (section 2 rule 8); Apps is the only control that opens the drawer (REQ-UX-144) |
| Drawer | covers the main zone; tiles 160 x 120, pitch 184 x 144 | counts per size in section 2; the dock stays and its Apps button closes it |

### Slot sizes

| Slot size | Covers | Widgets shown |
|---|---|---|
| Normal | the centre column | all cells of both columns (three zones) or the one column |
| Over left | left column and centre | right column only (three zones) |
| Over right | centre and right column | left column only (three zones) |
| Full width | the whole main zone | none; reachable through the Widgets control (REQ-UX-146) |

Slot size is set in edit mode, parked only (REQ-UX-145). In the one-column regime the slot is normal or full width. The compact transport of REQ-UX-145 shows when a wide slot hides the media widget; it sits in the dock bar where there is room and its position there is open (open item C). Sizes under 1024 dp wide are unsupported (open item I, closed). The mock draws "drag / resize" hints in edit mode; they are not adopted, REQ-UX-121 (no drag) stands (owner decision 2026-12-04, open item H closed).

### Media card

Fields in drop-out order (REQ-UX-104): title (`type.display` on a tall cell, `type.headline` smaller), artist (`type.body`), transport controls (three 80 dp targets, 24 dp apart, 288 dp wide in all; at R-1024 the column is 280 dp, so the fit is open: open item 12 E; the narrower widths belong to unsupported sizes), cover art, progress bar, source name. Controls are never dropped before art. A cell under about 200 dp tall shows title and controls only (the 200 dp figure is a hypothesis).

| State | Shows | Action target |
|---|---|---|
| Playing, full metadata | all fields | transport buttons; tap card background opens the media app |
| Playing, Bluetooth or radio (no art, no progress) | source icon in the art area, title or station, controls | same |
| Paused | as playing, play icon, progress frozen | same |
| No active session | source icon, "Nothing playing" | "Open music app" (76 dp) |
| No notification access | source icon, "Media controls need access" | "Enable media access" opens the explanation (REQ-UX-142) |
| Provider timeout (500 ms) | last known metadata if any, else "No data" | tap opens the media app |
| Restricted | same card; progress display-only; no drag | same |

### Other cards (widget picker catalogue, not default cells)

| Card | Default content | Empty or error state | Note |
|---|---|---|---|
| Vehicle (speed and OBD values) | speed numeral and unit, values per widget size | "--" with unit and "No data" when stale, no fix, or unsupported; never 0 for missing (REQ-UX-148, 222) | default right column cell R1 |
| Clock | hh:mm 48 sp, date 24 sp, no seconds (REQ-UX-223) | never empty | tap opens the unit's clock or alarm app if one resolves, else no action |
| Navigation shortcut | app icon (64 dp), app name | "Choose navigation app" opens parked-only picker; restricted shows the notice | No turn guidance (NAV-02 is COULD and needs notification access) |
| Pinned app | icon 64 dp, label 24 sp | app missing: dimmed with name, tap opens the Apps setting parked | The unit's missing factory apps dim instead of crashing (other-launchers idea 7) |
| Hosted widget | provider content | restricted without drive-safe declaration: cover tile (REQ-UX-027) | Provider timeout 500 ms: placeholder with widget name |

Text roles on cards (REQ-UX-005): a card title and a text-only button label are primary (32 sp or a larger display size). App names, the clock date, the speed unit, widget captions and state text are secondary (24 sp).
### States

| State | Behavior |
|---|---|
| Cold start | First frame at final cell and slot sizes from cached layout with placeholders (REQ-UX-102); no spinner before 2 s; no modal |
| Parked | Everything available. Long-press on a slot starts edit mode. Default-home banner appears if needed (REQ-UX-143) |
| Restricted | Same layout and bounds (REQ-UX-025, 147). Long-press shows "Available when parked". Hosted widgets covered; slot shows a static card with no video (REQ-UX-153). No motion beyond touch feedback; content refresh at most once per second |
| Unknown driving state | Follows the single mapping setting (REQ-SYS-121); decided in T-023, which lists both recommendations (designer: parked; system and media: moving) |
| Stopped | Decided in T-023; until then restricted for setup, as REQ-SYS-123 and driver-ux DS-51 state (REQ-UX-024) |
| Night, Day | Token sets of tokens.md section 1; no layout difference |
| Low performance level | No wallpaper image, no fades, cover art as source icon; sizes unchanged |

### Touch sizes

All targets in the dock, media controls, slot controls: at least 76 dp (80 dp drawn), 24 dp gaps and edges. Cards are targets only where they have an action; their hit area is the whole card (at least 136 dp tall).

## 5. Drawer and search

Satisfies: REQ-UX-003, 004, 018..022, 025, 110, 111, 112, 210..215.

```
+-------------------------------------------------------------------------------------+
| 12:34                                                             BT  Wi-Fi  GPS      | 56
+-------------------------------------------------------------------------------------+
| [ Search apps ......................]  parked    |   [Voice]  [< Prev]  [Next >]       | 80
|                                                  (restricted: search removed)        |
| +-------+ +-------+ +-------+ +-------+ +-------+                                   |
| | icon  | | icon  | | icon  | | icon  | | icon  |   tiles 160 x 120, 24 dp gaps     |
| | label | | label | | label | | label | | label |   (alphabetical; REQ-CORE-030)    |
| +-------+ +-------+ +-------+ +-------+ +-------+                                   |
| ... second row ...                                                                  |
+-------------------------------------------------------------------------------------+
| [quick links] ...                                                  [volume] [Apps]  | 96
+-------------------------------------------------------------------------------------+
```

The drawer covers the main zone of section 2; the 80 dp header row with search and the voice and paging controls is drawn only when the zone is 560 dp tall or more, which is R-2400 among the sizes in section 2. Below that height the mock draws no header and no search field, so where the parked search and the restricted-state Voice and paging controls go is open (open item G). The drawing above shows the header case.

| State | Behavior |
|---|---|
| Parked | Search field (`color.surface.2`, 1 dp `outline`), vertical scroll, no paging controls. Typing filters tiles live from a local list |
| Restricted | Search removed; Voice button if an assistant resolves; Previous and Next paging; flicks also page; no keyboard anywhere |
| Empty search | "No apps match" with a Clear target; the search text is kept |
| Loading | Tiles appear with a name label and a neutral icon until the icon cache answers (icon decode off the main thread, performance 3.4); size never changes |
| Hidden apps | Hidden only while parked via a per-tile action sheet; listed in Settings > Apps |
| Factory apps | Listed like any other app; never hidden by default (REQ-UX-112) |

Tiles per page by size: see section 2. Tile: icon 64 dp, label 24 sp one line, ellipsis; hit area is the whole tile (160 x 120).

## 6. Quick settings panel

Satisfies: REQ-UX-003, 010, 011, 018, 023, 024, 108 (and the page controls of REQ-UX-106).

One panel from the dock, opaque `surface.2`, anchored above the dock on the end side. Content in a 2-column grid of Tier D controls (each at least 200 dp wide):

| Control | Behavior | Hidden when |
|---|---|---|
| Volume down, level, up | steps; level shown as a number and a bar (display only) | the unit's volume cannot be set |
| Mute | toggles; shows the muted state with icon and text | never hidden; if mute is impossible the dock item is hidden and the gap noted in the spec's open questions |
| Brightness down, up | steps | no brightness API or adapter |
| Day / Night / Auto | three-way choice, selected = accent outline plus check | never |
| Previous page, Next page | steps through Home pages; only when Home has more than one page and the dock has no page switcher (REQ-UX-106) | one page, or a window whose dock shows the page switcher |
| Driving | manual switch forcing the restricted state | never |
| Wi-Fi, Bluetooth | toggles | the unit does not allow it |
| Settings | opens Settings (parked); in the restricted state dimmed with the notice | never |
| Close | visible target; a tap outside also closes | never |

No sliders (REQ-UX-018). The panel opens with `motion.fast` fade. Nothing times out. The panel is one level; its toggles never open a deeper menu.

## 7. Edit mode and widget picker

Satisfies: REQ-UX-018, 023, 026, 027, 120..123, 202.

Entry: parked only, by long-press on a slot or empty cell, or Settings > Home layout > Edit (REQ-UX-120). The dock is replaced by an action bar with Done and Cancel; the selected slot shows Move, Resize, Settings, Remove (each at least 76 dp). Empty cells show a "+" target that opens the picker. Resize on the centre slot steps through its sizes: four in three zones, two (normal and full width) in the one-column regime (REQ-UX-145). Change and Expand are shown here, in edit mode only.

Move: select a slot, tap Move, valid cells are outlined in accent, tap one to place. Resize: Resize steps through the sizes the widget allows. No drag, no wiggle (REQ-UX-121).

| State | Behavior |
|---|---|
| Entering while restricted | Not entered; notice "Available when parked" |
| Motion becomes restricted during edit | Session ends; changes made so far are saved; notice explains (REQ-UX-026) |
| Cancel | Discards the session after a confirmation if anything changed |
| Undo | One level (REQ-UX-122) |
| Reset layout | Confirmation, then the template of section 3 |

Widget picker (Tier P screen, 64 dp minimum, rows 80 dp): list by name with preview and cells needed; a "Shown as a tile while driving" label on widgets that do not declare drive-safe use; oversized widgets are not offered (REQ-UX-123). Third-party widget configuration activities are phone designs and are outside the launcher's control (language.md section 2).

## 8. Settings

Satisfies: REQ-UX-003, 004, 005, 023, 028, 029, 109, 130..133, 215, 220, 223.

Entry only from Quick settings or the drawer's Settings tile, parked only. Two levels: categories (L1), category screen (L2). Rows are 80 dp tall with a label (`type.headline`) and a one-line explanation (`type.body`) (REQ-UX-131). A category list is two columns of 80 dp rows at 1024 dp width and above, one column below.

| Category | Contains | Notes |
|---|---|---|
| Display and theme | Day, Night, Auto; Auto trigger (time, sunrise and sunset, illumination if available); Display size; calibration card; wallpaper; reduce motion; glass level (Blur, Translucent, Solid) and panel opacity | REQ-UX-010..012, 016, 029, 033..036 |
| Home layout | Edit home; reset; driver side | REQ-UX-109, 120, 122 |
| Apps | Hidden apps; pinned apps; navigation app choice | REQ-UX-112 |
| Performance | Level selector, Recommend | REQ-UX-132 |
| Vehicle and units | Speed, temperature, pressure, consumption units; speed source choice (from the vehicle spec) | REQ-UX-220 |
| Language and region | Language; time format; date order | REQ-UX-215, 223 |
| Permissions | List of grants with state and a one-tap explanation each; "restricted settings" help | REQ-UX-142 |
| About and diagnostics | Version; reported device values labelled "reported by device"; frame statistics; export | REQ-UX-133 |

### Performance screen

```
+--------------------------------------------------------------------------------+
| Performance                                                        [< Back]    |
| [ Low ]  [ Medium ]  [ High ]        selected = accent outline + check         |
| What High turns on: (generated list of effects from the registry)              |
| [ Recommend ]  Result: "Suggested: Medium. 8% of frames were slow in a 10 s    |
|                 scroll test." [ Apply ]  [ Keep current ]                       |
+--------------------------------------------------------------------------------+
```

Recommend runs only when parked, shows a working indicator after 2 s, and never changes the level itself. The test length, figures shown, and thresholds come from the system spec; the 10 s and 8 percent above are placeholders. If the level change needs a restart, the screen says so before Apply.

### Display size and calibration card

Three choices: 100%, 115%, 130%. The card draws a box that is 76 dp at 100% with the text "This box should measure 12 mm. Does it?" and Yes and "It is smaller" (offers the next size). Hypothesis (REQ-UX-029); cut if the first reference units report density correctly.

## 9. Onboarding

Satisfies: REQ-UX-003, 004, 023, 140..142, 210, 215, 220.

The step list, order and logic belong to REQ-CORE-040..049 (`docs/specs/shell-and-first-run.md`); this section lays them out. Resumable from Settings; every step shows "step n of N", Skip and Next at 80 dp (Tier P screen). One decision per screen. Setup is allowed in the first-run exemption of REQ-CORE-054; afterwards it follows the restricted-state notice ("Continue when parked").

| Step | Owner requirement | Layout |
|---|---|---|
| 1 Default home | REQ-CORE-042 | One sentence on why; button opens the system chooser; after return shows done or "not yet" and the retry steps; always shows "Your stock launcher stays installed. How to go back: ..." (REQ-UX-141) |
| 2 Basics | REQ-CORE-008, REQ-UX-220 | Driver side as two large choices with a picture; units (speed first); theme Night, Day, Auto. Language removed 2026-11-30 (REQ-UX-215 deferred) |
| 3 Apps | REQ-CORE-044 | Navigation app and media app pick from installed candidates, as 160 x 120 tiles |
| 4 Media access | REQ-CORE-045 | One sentence: "Without this, the media card cannot show or control your music." Four distinct states: granted; open system screen; unavailable on this unit (permanent "not supported", no action); restricted settings (steps shown) (REQ-UX-142) |
| 5 Location | REQ-CORE-041 | "Used for speed and sunrise and sunset. Stays on this unit." (must be true when written; check against the privacy decision); Skip allowed |
| 6 Unit check | REQ-CORE-046 | Plain-words result: what works, what is unavailable and why |
| 7 Recommend | REQ-CORE-048 | Same layout as the Performance screen; applies only if the user accepts |
| 8 Layout preview | REQ-CORE-004, REQ-UX-103 | Preview of the template for this window; Done lands on Home |

Eight steps is the CORE list; each is skippable. A shorter first run, such as merging 6 and 7 into 8, is a decision for the shell owner. Empty and error: any denial leaves a working Home, with the affected card in its "no permission" state (REQ-UX-142). Detection of the default launcher on Android 8 and 9 is unsourced and owned by the system spec (REQ-SYS-011).

## 10. Driving versus parked summary

See language.md section 6 for the full table. Screen availability:

| Screen | Parked | Restricted |
|---|---|---|
| Home | yes | yes, same layout |
| Drawer | scroll, search | paged, voice, no search |
| Quick settings | all | all except opening Settings |
| Settings | yes | blocked, notice |
| Edit mode, widget picker | yes | blocked, notice |
| Onboarding | yes | blocked, notice |
| Performance Recommend | yes | blocked, notice |
| Third-party widget content | shown | covered unless drive-safe |

## 11. Driver side and reading direction (REQ-UX-109, 213)

| Locale direction | Driver side | Media widget column | Dock order |
|---|---|---|---|
| LTR | left-hand drive | left | Apps at the end (right), quick links from the start |
| LTR | right-hand drive | right | same |
| RTL | left-hand drive | left | mirrored |
| RTL | right-hand drive | right | mirrored |

Driver side moves only the Media widget's column and, in the one-column regime, the column and the centre slot (sizes unchanged); reading direction decides every other order, including the dock. The dock order of the mock is climate, quick links, volume, Apps in left-to-right reading; the RTL mirror of it is a hypothesis until the dock mapping is decided (open item C). Transport controls keep left-to-right order (REQ-UX-214).

## 12. Per-screen requirement index

| Screen | Requirement IDs |
|---|---|
| Home | REQ-UX-001..025, 033..036, 100..109, 144..153, 200, 201, 210..215, 220..224 |
| Drawer and search | REQ-UX-003, 004, 018..022, 025, 110..112 |
| Quick settings | REQ-UX-003, 010, 018, 023, 024, 108 |
| Edit mode and picker | REQ-UX-018, 023, 026, 027, 120..123, 202 |
| Settings and Performance | REQ-UX-023, 028, 029, 130..133 |
| Onboarding | REQ-UX-140..143 |
| Blocked-when-restricted notice and passenger override | REQ-UX-018, 023, 024, 032 |
| All screens | REQ-UX-001..009, 030, 031, 200..203, 210..212 |
