# Design tokens

Owner: designer. Reviewer: architect (token and NFR-UX review). Status: draft, 2026-11-30.
Requirements: REQ-UX-001..017, 028, 029, 033..036 in `docs/specs/design-language.md` (and 011, 012, 016, 032 for theme, motion policy and override); REQ-UX-200..224 for type and format. Reasoning for tiers: `docs/specs/design/language.md` section 2.

These are the only values screens may use (REQ-UX-001). Names are toolkit-neutral. The source format (JSON, XML, or code) and the generator are decided in D-UX-01 and D-UX-02 (toolkit is the architect's decision). Values marked "hypothesis" have no source and may change after the first unit test. Contrast figures in this file were computed by hand from the sRGB formula and are approximate; the token contrast test (REQ-UX-007, issue D-UX-03) is the authority and replaces these numbers when it exists.

## 1. Color roles

One accent hue (blue). Neutral surfaces. Day and night share role names; only values differ. Text always sits on a surface role, never directly on a wallpaper or album art. At the Solid glass level the surface is opaque, so contrast holds for any wallpaper; at the Blur and Translucent levels the panel keeps at least `glass.opacity.min` (section 9) so primary and secondary text hold contrast over the worst-case backdrop, and tertiary text, outlines and icons sit on an opaque backing (REQ-UX-007, REQ-UX-035; driver-ux DS-06).

| Role | Use | Night | Day | Approx. contrast (night, day) |
|---|---|---|---|---|
| `color.bg` | Window background; wallpaper shows only in gutters if enabled | `#000000` | `#E8E8E8` | n/a |
| `color.surface.1` | Cards, tiles, dock | `#161616` | `#F4F4F4` | n/a |
| `color.surface.2` | Panels, sheets, dialogs, search field | `#242424` | `#FFFFFF` | n/a |
| `color.surface.pressed` | Pressed state of a surface, set in the first frame | `#333333` | `#D9D9D9` | primary text on it about 11.6 and 13 |
| `color.text.primary` | Primary text, numerals, informational icons | `#F5F5F5` (96% white) | `#121212` | on surface.2: about 14 and 17 (surface.1 for day) |
| `color.text.secondary` | Secondary text, captions | `#B8B8B8` | `#4A4A4A` | on surface.2: about 7.8 and 8 |
| `color.text.tertiary` | Blocked controls, hints; still readable | `#8F8F8F` | `#666666` | on surface.2: about 4.8; day on bg about 4.7 |
| `color.accent` | Interactive and selected elements only (REQ-UX-009) | `#4DA3FF` | `#0B63CE` | night on surface.2 about 5.9; day on bg about 4.6, on surface.1 about 5.2 |
| `color.on-accent` | Text and icons on an accent fill | `#000000` | `#FFFFFF` | about 8.0 and 5.7 |
| `color.outline` | Dividers and input boundaries (search field), needed to identify a shape | `#6B6B6B` | `#767676` | at least 3:1 on its surfaces (night about 3.4 on surface.1; day about 3.7 on bg) |
| `color.focus` | Focus ring, 2 dp, only for key navigation (REQ-UX-202) | same as accent | same as accent | at least 3:1 |
| `color.state.warn` | Warning state, always with icon and text (REQ-UX-201) | `#FFC247` | `#8A5A00` | night about 13 on black; day about 5.4 |
| `color.state.error` | Error state, always with icon and text | `#FF6B6B` | `#B3261E` | night about 7.6 on black, 5.6 on surface.2; day about 5.3 on bg |

Rules:

- The accent has one hue in both themes. Day and night values differ only because one value cannot pass contrast on both backgrounds.
- A selected control uses a 3 dp accent outline plus a check or selected glyph, not a new fill color. Pressed uses `color.surface.pressed`. Blocked controls use `color.text.tertiary` plus a lock glyph and are not given a pressed state (tertiary on pressed is below 4.5:1).
- No gradient, no tint from album art in v1. Translucent fills exist only as the glass panels of section 9 (REQ-UX-033); at the Solid level they are the opaque roles above. Sheets and dialogs are opaque `surface.2` with a 1 dp `outline` where they overlap other content, at every glass level. The night backdrop dim (section 8) is the only scrim and the second allowed translucent fill (REQ-UX-013).
- Night text is never `#FFFFFF`; 96% white is the Google value (driver-ux 3.3). Hierarchy steps on black are the 88%, 72% and 56% steps; the three text roles are the closest on the 8-bit grid (hypothesis), `#F5F5F5`, `#B8B8B8` (72%), `#8F8F8F` (56%).
- Theme plugins may override color roles, the wallpaper, and the icon pack. They are validated by the contrast test before apply and cannot change anything in sections 3 to 7 (NFR-UX-008).
- Day palette is a hypothesis pending a sunlight test (language.md section 7).

## 2. Window classes and reference sizes

dp values assume the unit reports density correctly; `unverified` per unit. Layout rules use dp window size, not pixel size.

| Name | Pixels | Density | Window in dp | Height class | Note |
|---|---|---|---|---|---|
| R-1024 | 1024x600 | 160 dpi | 1024x600 | regular | nominal; density assumption is `unverified` |
| R-1280 | 1280x720 | 160 dpi | 1280x720 | regular | nominal |
| R-1920 | 1920x720 | 160 dpi | 1920x720 | regular | nominal |
| R-2400 | 2400x900 | 160 dpi | 2400x900 | regular | nominal; hypothetical class, no known unit has this panel (the vendor-table 2400x900 was wrong for the owner unit, measured 2026-12-03) |
| S-683 | 1024x600 | 240 dpi | 683x400 | compact | stress; derived; unsupported for now (owner decision 2026-12-04) |
| S-853 | 1280x720 | 240 dpi | 853x480 | compact | stress; derived; unsupported for now (owner decision 2026-12-04) |
| S-1280 | 1920x720 | 240 dpi | 1280x480 | compact | reference (measured). Matches the owner unit, measured 2026-12-03 (1920x720 at 240 dpi): the only real unit sits in this compact row, not a nominal one |
| S-1600 | 2400x900 | 240 dpi | 1600x600 | regular | stress; derived hypothesis, no known unit |
| S-1200 | 2400x900 | 320 dpi | 1200x450 | compact | stress; derived hypothesis, no known unit |

dp = pixels x 160 / dpi. 2400x900 at 300 dpi is 1280x480 dp (compact, same window as S-1280), so it adds no row.

The regular and compact labels in the table are descriptive only; Home layout does not use a height class (the dock is a bottom bar at every size, REQ-UX-101, and the regime follows window width, REQ-UX-100). Every screen must pass the REQ-UX-003 test at the supported reference sizes (the rows of this section not marked unsupported). Windows under 400 dp tall are not supported (the main zone would be under 200 dp tall; example: 1920x720 at 320 dpi is 960x360 dp).

## 3. Spacing and sizes

Grid unit 8 dp (REQ-UX-002). Exceptions, the complete list: the 76 dp hit area, the 44 dp and 36 dp icon sizes, 1 dp outline, 2 dp focus ring, 3 dp selected outline, and the line heights in section 4.

| Token | Value | Use |
|---|---|---|
| `space.1` | 8 dp | Inside a compact control, icon to label |
| `space.2` | 16 dp | Card padding |
| `space.3` | 24 dp | Gutter between cards, minimum gap between targets, screen edge margin |
| `space.4` | 32 dp | Section spacing |
| `space.6` | 48 dp | Large separation |
| `space.8` | 64 dp | Hero spacing |
| `size.target.drive` | 76 dp | Minimum hit area, Tier D |
| `size.component.drive` | 80 dp | Default component size, Tier D |
| `size.target.parked` | 64 dp | Minimum hit area, Tier P |
| `size.target.floor` | 48 dp | Absolute floor in tests, never a design value |
| `size.row.settings` | 80 dp | Settings and list row height |
| `size.strip` | 56 dp | Status strip height |
| `size.dock` | 96 dp | Bottom dock bar height at every window size: 80 dp component + 16 dp inner padding (the 24 dp bottom margin lies below the bar) |
| `size.pitch` | 104 dp | Component 80 dp + gap 24 dp |
| `size.cell.min` | 136 dp tall; width open from 1024 dp wide (item 12 E) | Smallest Home cell (REQ-UX-100) |
| `size.tile.drawer` | 160 x 120 dp | Drawer tile (REQ-UX-110) |

Icons (driver-ux 3.3 for the first three): primary 44 dp, secondary 36 dp, tertiary 24 dp; app icon 64 dp (hypothesis, derived from the tile); status icons in the strip 24 dp. An icon sits centred in its target. App icons are decoded and cached at their display size only (performance 3.4).

Corner radius (shapes are filled round rectangles; no clipping of children; performance 3.2 item 3): `radius.1` 8 dp (chips), `radius.2` 16 dp (cards, tiles, buttons), `radius.3` 24 dp (sheets). Hosted RemoteViews are never clipped to the card radius; they get 16 dp inner padding instead.

## 4. Type scale

System font only (REQ-UX-212). Minimum size 24 sp, minimum weight 400 (REQ-UX-005). Weights: Regular 400, Medium 500. Line height is a multiple of 8.

| Token | Size | Line height | Weight | Use |
|---|---|---|---|---|
| `type.display.xl` | 72 sp | 80 dp | Medium | Speed numeral (hypothesis) |
| `type.display` | 48 sp | 56 dp | Medium | Home clock, media title on a large card |
| `type.headline` | 32 sp | 40 dp | Medium | Primary text: card titles, text-only button labels, drawer headings (Google 32) |
| `type.body` | 24 sp | 32 dp | Regular | Secondary text: labels under or beside an icon (drawer tiles, pinned apps, dock quick links, the centre slot's app name), widget captions and state text, notices, settings explanations (Google 24; minimum on every screen; REQ-UX-005) |

There is no caption or small style. Numerals for changing values use tabular figures where the system font provides them (REQ-UX-212). Text longer than 120 characters is truncated (REQ-UX-006). The sp scale follows the system font scale; layouts must hold at 1.3 (REQ-UX-203).

## 5. Elevation

Depth by tonal step, no shadow (REQ-UX-013). Glass panels (section 9) use the same level roles with a partly transparent fill; they add no elevation level.

| Level | Role | Use |
|---|---|---|
| 0 | `color.bg` | Window |
| 1 | `color.surface.1` | Cards, tiles, dock |
| 2 | `color.surface.2` | Panels, sheets, dialogs, fields |
| overlay | `color.surface.pressed` | Pressed state only |

## 6. Motion

All durations at most 200 ms. Draw properties only (REQ-UX-014).

| Token | Duration | Use |
|---|---|---|
| `motion.none` | 0 ms | Press state change, restricted state, Reduce motion, level Low |
| `motion.fast` | 120 ms | Fade for panel open and close, toggle state, banner appear (hypothesis) |
| `motion.standard` | 200 ms | Page settle after a flick; maximum |

One easing curve, a decelerating ease-out (hypothesis; no source). No spring, bounce, or overshoot. Touch feedback is `motion.none`: the pressed color appears in the first frame after the touch (REQ-UX-017).

## 7. Touch rules summary

| Tier | Hit area | Gap | Edge distance | Applies to |
|---|---|---|---|---|
| D | 76 dp (component 80) | 24 dp | 24 dp | Home, dock, quick settings, drawer, notices |
| P | 64 dp (rows 80) | 24 dp between separate controls | 24 dp | Edit mode, picker, settings, onboarding, third-party config |
| Floor | 48 dp | n/a | n/a | Any launcher-owned node, test failure below |

Contiguous list rows are one list: separate rows need no 24 dp gap, but any two controls inside or beside rows keep it (hypothesis: Google's 24 dp rule is stated for separate targets and the research does not say how lists are counted).

## 8. Day and night

- Token sets: night and day (section 1). Auto resolves to one of them (REQ-UX-010, 011, 012). The switch is instant (`motion.none`) or a 120 ms fade; never a slide.
- A third set (black in daytime, Google's Android Auto choice) is deferred until a sunlight test.
- Backdrop dim (REQ-UX-152): the night set carries `dim.backdrop`, a black overlay alpha applied at every glass level over the wallpaper and the centre slot backdrop, using only launcher-owned pixels (never the system wallpaper bitmap or another app's window); the day set carries 0. Value is a hypothesis (0.35) until a night test. It changes colors only, never layout, and switches with the theme (REQ-UX-012). It is not applied over panels or text.
- Wallpaper: a static image is optional. At the Solid level it shows only in gutters and margins; at Blur and Translucent it also shows through the panels. At every level the night dim is `dim.backdrop`. Text contrast never depends on the wallpaper (section 1). Wallpaper is stored at screen size: 3.5 MB at 1280x720, 2.3 MB at 1024x600 (derived, performance 3.4).

## 9. Performance-level degradation of effects

Mechanism (REQ-UX-028): every effect below is declared as a capability with a cost class in the level registry of REQ-CORE-082; the registry assigns the lowest level (provisional until measured) and no screen compares the level directly. Levels are cumulative (REQ-CORE-081). With every capability off, every screen still passes REQ-UX-003, 005, 007 and looks finished. The Performance screen lists capabilities from the registry (REQ-UX-132; screen build is draft D-CORE-37) so the text cannot drift from the code.

What each level enables is not decided; it is set from measurements on real units (NFR-PERF-010). The table is a candidate list with evidence. The last column stays "to be measured" until then.

| Effect | Behavior when off (Low) | Behavior when on | Cost evidence | Lowest level |
|---|---|---|---|---|
| Wallpaper image | Solid `color.bg` | Static image at screen size, gutters only | 2.3 to 3.5 MB per image (derived; performance 3.4); GPU upload cost "several ms" first time (performance 3.2) | to be measured |
| Screen and panel fades | `motion.none` | `motion.fast` fade | Draw properties are cheap (performance 3.2); actual cost unmeasured | to be measured |
| Page settle animation | Instant | `motion.standard` | as above | to be measured |
| Cover art on media card | Source icon only | Art decoded at card size | Bitmap decode and upload (performance 3.2, 3.4) | to be measured |
| Cover-art tint | Off | Accent unchanged; extraction is not in v1 | Color extraction named as GPU and CPU cost (other-launchers risks); cut for v1 | not offered |
| Live widget count and update rate | Fewer widgets, lower update rate | Higher caps | Binder calls and per-frame allocation are documented stall causes (performance 3.2, idea 10); caps unsourced | to be measured |
| Live map or other heavy card | Static shortcut | Live | StradaOS gates its live map (other-launchers idea 20); belongs to the nav spec and registers itself here | to be measured |
| Glass panels: translucent fill | Solid panels (opaque `surface.1` and `surface.2`) | Panel fill alpha at or above `glass.opacity.min` | `unverified` GPU cost (performance 3.3 item 4) | set by the glass level, not the performance level (REQ-UX-033, REQ-CORE-090) |
| Glass panels: blur of the backdrop | Not drawn (Translucent or Solid; Blur falls back to Translucent below API 31) | Launcher-owned backdrop blurred behind a Home panel; quick settings, sheets and dialogs stay opaque | `unverified` GPU cost (performance 3.3 item 4) | set by the glass level (Blur) |
| Shadow, glow | Never | Never | REQ-UX-013 | not offered |

Glass tokens (hypothesis values; the contrast test decides):

| Token | Value | Use |
|---|---|---|
| `glass.opacity.min` | 0.80 | Lowest panel fill alpha at Blur and Translucent; hypothesis the contrast test confirms. Computed for primary and secondary text only (about 0.78 for secondary night text over white, REQ-UX-035); tertiary text, outlines and icons use an opaque backing |
| `glass.opacity.default` | 0.85 | Panel fill alpha at Blur and Translucent unless the owner changes it (REQ-UX-036) |
| `glass.blur.radius` | 24 dp | Backdrop blur radius at the Blur level; a candidate to lower after measurement |
| `dim.backdrop` | night 0.35, day 0 | Section 8 |

The glass level is not a performance level: Solid is the no-effect state that REQ-UX-028 requires to look finished.

Rules independent of the level (not effects): Tier D sizes, contrast, the 24 sp minimum, the restricted-state motion cut-off (REQ-UX-015), and the 200 ms ceiling.

Thermal reduction and automatic downgrade are system-spec topics: the registry is the mechanism they would use. Suggest-only, never silent (performance idea 9).

## 10. Evidence and open decisions

- Sources: driver-ux 3.3 (sizes, text, contrast, night polarity, 96% white), performance 3.2 to 3.4 (costs), NFR-UX-001..008.
- Hypotheses: all hex values except the 96% white, the 8-grid component sizes, radius values, motion values below 200 ms, 64 dp app icon.
- Open for the architect: token source format; whether the toolkit can enforce REQ-UX-001 by lint; whether the hand-computed contrast needs different values (the test decides).
- Open for the owner: accent hue (blue is a placeholder; any hue that passes the test can replace it).
