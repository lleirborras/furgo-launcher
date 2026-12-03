# Screens

Owner: designer. Reviewer: architect. Status: draft, 2026-11-30.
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

## 2. Layout arithmetic

Rules: REQ-UX-100, 101, 106, 110. Margins and gutters 24 dp. Strip 56 dp. Dock 120 dp (bottom when height is 520 dp or more, side rail otherwise). Grid height = window height minus strip, dock (regular only), and 24 dp top and bottom margins. Rows = 2, cell height = (grid height minus 24) / 2. Columns = clamp(floor((span + 24) / 224), 2, 6), cell width = (span minus 24 x (columns minus 1)) / columns, where span = window width minus 48 (regular) or minus 168 (compact: rail 120 plus margins). All values are derived arithmetic and rounded down.

| Size (tokens.md section 2) | Class | Span | Columns | Cell (dp) | Dock slots | Drawer tiles per page (REQ-UX-110) |
|---|---|---|---|---|---|---|
| R-1024 (1024x600) | regular | 976 | 4 | 226 x 176 | 9 | 5 x 2 = 10 |
| R-1280 (1280x720) | regular | 1232 | 5 | 227 x 236 | 9 (cap) | 6 x 3 = 18 |
| R-1920 (1920x720) | regular | 1872 | 6 (cap) | 292 x 236 | 9 (cap) | 10 x 3 = 30 |
| R-2400 (2400x900) | regular | 2352 | 6 (cap; formula gives 10) | 372 x 326 | 9 (cap) | 12 x 4 = 48 |
| S-683 (683x400) | compact | 515 | 2 | 245 x 136 | 3 | 2 x 1 = 2 (poor) |
| S-853 (853x480) | compact | 685 | 3 | 212 x 176 | 3 | 3 x 2 = 6 |
| S-1280 (1280x480) | compact | 1112 | 5 | 203 x 176 | 3 | 6 x 2 = 12 |
| S-1600 (1600x600, derived hypothesis) | regular | 1552 | 6 (cap; formula gives 7) | 238 x 176 | 9 (cap) | 8 x 2 = 16 |
| S-1200 (1200x450, derived hypothesis) | compact | 1032 | 4 | 240 x 161 | 3 | 5 x 2 = 10 |

The 2400x900 rows are hypothetical: the vendor-table panel was wrong for the owner unit (measured 2026-12-03: 1920x720 at 240 dpi, which is the S-1280 row). Only R-2400 at 160 dpi uses the file's nominal density. The 6-column cap bites at R-2400 (formula gives 10) and S-1600 (7); the 9 dock cap applies to the regular rows. Cells stay above the 200 x 136 floor of REQ-UX-100 in all three rows (S-1200 is the tightest at 161 dp high). Drawer tiles use the 184 dp pitch of REQ-UX-110; R-2400 drawer grid height is 596 dp.

The 1000 dp collapse of the glass home (REQ-UX-149) is judged on dp width, so it depends on density: 2400 px wide stays at or above 1000 dp up to 384 dpi. All three 2400x900 rows (2400, 1600, 1200 dp) stay in the multi-column home. The measured owner unit is 1280 dp wide (S-1280), also above 1000 dp, so it stays in the multi-column home with margin of 280 dp.

Drawer vertical layout: strip 56, header row 80, gap 24, grid, gap 24, dock 120 (regular only). Drawer grid height is window height minus 304 (regular) or minus 184 (compact).

Findings:

- All four nominal sizes give a comfortable layout: cells at least 226 x 176 dp, so every card holds a 76 dp target and 24 sp text.
- S-683 is the worst case in the table: a 2-column Home and a 2-tile drawer page. It still satisfies every target rule. A unit at 1024x600 and 240 dpi would be usable on Home but slow to browse in the drawer. The owner should check the real density of the first units; Display size only grows targets (REQ-UX-029), so it cannot help here.
- Windows under 400 dp tall are not supported: the rail would hold fewer than 3 targets (Apps, Mute, Quick settings). Example: 1920x720 at 320 dpi is 960x360 dp. This is a stated limit, not a tested one.
- The 520 dp height threshold is a hypothesis: it puts 853x480 in the compact class (rail) and gives it a 176 dp cell height; with a bottom dock (regular class) its grid height would be 256 dp and the cell height 116 dp.

## 3. Default Home templates (REQ-UX-103)

Columns n, 2 rows. Media sits on the driver side (REQ-UX-109), the other cells fill the remainder in reading order. "Pinned" fills cells that remain free, in dock order.

| n | Media | Navigation shortcut | Speed (only if a speed signal exists) | Remaining cells |
|---|---|---|---|---|
| 2 | 2 x 1 (row 1) | 1 x 1 | 1 x 1 | Pinned instead of Speed if no speed signal |
| 3 | 2 x 2 | 1 x 1 | 1 x 1 | Pinned instead of Speed if no speed signal |
| 4 | 2 x 2 | 1 x 1 | 1 x 1 | 2 x Pinned (3 if no speed signal) |
| 5 | 2 x 2 | 1 x 1 | 1 x 1 | 4 x Pinned (5 if no speed signal) |
| 6 | 2 x 2 | 1 x 1 | 1 x 1 | 6 x Pinned (7 if no speed signal) |

Clock removed from the default templates on 2026-11-30 (critique): the status strip (REQ-UX-101) already shows the time, and two clocks on one screen cost up to a quarter of the cells. The clock widget stays available in the picker (WID-01). The freed cells go to Speed (now also at n = 2 and 3) and Pinned. Designer to confirm placement and redraw section 4.

Not in the template: weather (WID-07 cut, `feature-catalog.md`), compass, trip, OBD gauges (added by the user in edit mode from provider widgets).

## 4. Home

Satisfies: REQ-UX-001..025, 033..036, 100..109, 144..153, 200, 201, 210..215, 220..224.

Glass home (2026-12-01, issue #297, REQ-UX-033..036 and 144..153): Home is now left widget column, centre slot (normal, over left, over right, full width), right widget column, and the dock; panels follow the glass level (Blur, Translucent, Solid; default Solid until measured); one column below 1000 dp. Sections 2 to 4 below still show the older 2-row grid and are not redrawn yet (design-language-screens.md open item 5). Where they differ, the requirements win.

### Layout (R-1280, 5 columns, driver side left, default template)

Drawing not yet updated (2026-11-30): the CLOCK 2x1 cell below is two Pinned 1x1 cells under the section 3 template, and the dock no longer has a Day/Night slot (REQ-UX-106). Redraw: designer.

```
+--------------------------------------------------------------------------------------------+
| 12:34   Fri 30 Nov                                           BT   Wi-Fi   GPS   Net  (56) |
+--------------------------------------------------------------------------------------------+
| (24)                                                                                       |
| +----------------------------+  +------------------------------+  +----------------------+ |
| | MEDIA 2x2                  |  | CLOCK 2x1  12:34  (48 sp)    |  | NAV 1x1  [icon] Maps | |
| |  [art]  Title (48 sp)      |  +------------------------------+  +----------------------+ |
| |         Artist (24 sp)     |  +--------------+ +------------+ +-------------+            |
| |  [ |< ]  [ > / || ]  [ >| ] |  | SPEED 1x1    | | PIN 1x1    | | PIN 1x1     |            |
| |  progress (display only    |  | 72 sp km/h   | | [icon]     | | [icon]      |            |
| |  while restricted)         |  +--------------+ +------------+ +-------------+            |
| +----------------------------+                                                             |
| (24)                                                                                       |
+--------------------------------------------------------------------------------------------+
| [Apps] [Voice] [pin][pin][pin] [Recent]              [Day/Night]  [Mute]  [Quick settings] | 120
+--------------------------------------------------------------------------------------------+
```

Dock order follows reading direction (REQ-UX-213 start and end; mirroring REQ-UX-216); Mute and Quick settings sit at the end. A page switcher (REQ-CORE-007) sits before Mute when Home has more than one page. Day/Night is in Quick settings only (REQ-UX-106, REQ-UX-011; changed 2026-11-30).

### Regions and sizes

| Region | R-1024 | R-1280 | R-1920 | Compact (S-683, S-853, S-1280) |
|---|---|---|---|---|
| Status strip | 56 dp, clock `type.headline`, 24 dp icons, non-interactive | same | same | same |
| Grid | 4 x 2 cells of 226 x 176 | 5 x 2 of 227 x 236 | 6 x 2 of 292 x 236 | 2 x 2 (245 x 136), 3 x 2 (212 x 176), 5 x 2 (203 x 176) |
| Dock | bottom, 9 slots | bottom, 9 slots | bottom, 9 slots | side rail on the driver side, 3 slots: Apps, Mute, Quick settings; page control on Home outside the rail (placement: designer, open) |
| Pinned apps | up to 4 in dock (core items: Apps, Voice, Recent, Mute, Quick settings); 3 when the page switcher shows | up to 4 | up to 4 | no room in rail, shown as 1 x 1 cells if free |

### Media card

Fields in drop-out order (REQ-UX-104): title (`type.display` on a 2 x 2, `type.headline` smaller), artist (`type.body`), transport controls (three 80 dp targets, 24 dp apart), cover art, progress bar, source name. Controls are never dropped before art. At 2 x 1 (n = 2) the card shows title and controls only.

| State | Shows | Action target |
|---|---|---|
| Playing, full metadata | all fields | transport buttons; tap card background opens the media app |
| Playing, Bluetooth or radio (no art, no progress) | source icon in the art area, title or station, controls | same |
| Paused | as playing, play icon, progress frozen | same |
| No active session | source icon, "Nothing playing" | "Open music app" (76 dp) |
| No notification access | source icon, "Media controls need access" | "Enable media access" opens the explanation (REQ-UX-142) |
| Provider timeout (500 ms) | last known metadata if any, else "No data" | tap opens the media app |
| Restricted | same card; progress display-only; no drag | same |

### Other cards

| Card | Default content | Empty or error state | Note |
|---|---|---|---|
| Clock | hh:mm 48 sp, date 24 sp, no seconds (REQ-UX-223) | never empty | tap opens the unit's clock or alarm app if one resolves, else no action |
| Navigation shortcut | app icon (64 dp), app name | "Choose navigation app" opens parked-only picker; restricted shows the notice | No turn guidance (NAV-02 is COULD and needs notification access) |
| Speed | numeral 72 sp, unit 24 sp (REQ-UX-222) | "--" with unit when stale, no fix, or unsupported; never 0 for missing | Only when a speed signal exists; whether low speeds show 0 is the vehicle spec's smoothing rule |
| Pinned app | icon 64 dp, label 24 sp | app missing: dimmed with name, tap opens the Apps setting parked | The unit's missing factory apps dim instead of crashing (other-launchers idea 7) |
| Hosted widget | provider content | restricted without drive-safe declaration: cover tile (REQ-UX-027) | Provider timeout 500 ms: placeholder with widget name |

Text roles on cards (REQ-UX-005): a card title and a text-only button label are primary (32 sp or a larger display size). The pinned-app and navigation-shortcut app names, the clock date, the speed unit, widget captions and state text are secondary (24 sp).

### States

| State | Behavior |
|---|---|
| Cold start | First frame at final slot sizes from cached layout with placeholders (REQ-UX-102); no spinner before 2 s; no modal |
| Parked | Everything available. Long-press on a slot starts edit mode. Default-home banner appears if needed (REQ-UX-143) |
| Restricted | Same layout. Long-press shows "Available when parked". Hosted widgets covered unless drive-safe. No motion beyond touch feedback; content refresh at most once per second |
| Unknown driving state | Follows the single mapping setting (REQ-SYS-121); decided in T-023, which lists both recommendations (designer: parked; system and media: moving) |
| Stopped | Decided in T-023; until then restricted for setup, as REQ-SYS-123 and driver-ux DS-51 state (REQ-UX-024) |
| Night, Day | Token sets of tokens.md section 1; no layout difference |
| Low performance level | No wallpaper image, no fades, cover art as source icon; sizes unchanged |

### Touch sizes

All targets in the dock, media controls, shortcut cards: at least 76 dp, 24 dp gaps and edges. Cards are targets only where they have an action; their hit area is the whole card (at least 203 x 136).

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
| [Home] [Voice] ...                                                  [Mute] [Quick]   | 120
+-------------------------------------------------------------------------------------+
```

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

Satisfies: REQ-UX-003, 010, 011, 018, 023, 024, 108 (and the compact-window page controls of REQ-UX-106).

One panel from the dock, opaque `surface.2`, anchored above the dock on the end side (bottom dock) or beside the rail (compact). Content in a 2-column grid of Tier D controls (each at least 200 dp wide):

| Control | Behavior | Hidden when |
|---|---|---|
| Volume down, level, up | steps; level shown as a number and a bar (display only) | the unit's volume cannot be set |
| Mute | toggles; shows the muted state with icon and text | never hidden; if mute is impossible the dock item is hidden and the gap noted in the spec's open questions |
| Brightness down, up | steps | no brightness API or adapter |
| Day / Night / Auto | three-way choice, selected = accent outline plus check | never |
| Previous page, Next page | steps through Home pages; compact windows only, when Home has more than one page (REQ-UX-106) | one page, or a regular window (the dock has the page switcher) |
| Driving | manual switch forcing the restricted state | never |
| Wi-Fi, Bluetooth | toggles | the unit does not allow it |
| Settings | opens Settings (parked); in the restricted state dimmed with the notice | never |
| Close | visible target; a tap outside also closes | never |

No sliders (REQ-UX-018). The panel opens with `motion.fast` fade. Nothing times out. The panel is one level; its toggles never open a deeper menu.

## 7. Edit mode and widget picker

Satisfies: REQ-UX-018, 023, 026, 027, 120..123, 202.

Entry: parked only, by long-press on a slot or empty cell, or Settings > Home layout > Edit (REQ-UX-120). The dock is replaced by an action bar with Done and Cancel; the selected slot shows Move, Resize, Settings, Remove (each at least 76 dp). Empty cells show a "+" target that opens the picker.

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

Entry only from Quick settings or the drawer's Settings tile, parked only. Two levels: categories (L1), category screen (L2). Rows are 80 dp tall with a label (`type.headline`) and a one-line explanation (`type.body`) (REQ-UX-131). A category list is two columns of 80 dp rows at 1024 dp width and above, one column on compact windows.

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

| Locale direction | Driver side | Media slot (and side rail when compact) | Dock order |
|---|---|---|---|
| LTR | left-hand drive | left | Apps at left |
| LTR | right-hand drive | right | Apps at left |
| RTL | left-hand drive | left | Apps at right |
| RTL | right-hand drive | right | Apps at right |

Driver side moves only the Media slot and the rail; reading direction decides every other order. Transport controls keep left-to-right order (REQ-UX-214).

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
