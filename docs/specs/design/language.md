# Design language

Owner: designer. Reviewer: architect (tokens and NFR-UX). Status: draft, 2026-11-30.
Requirements: `docs/specs/design-language.md` (REQ-UX-001..036), `design-language-screens.md` (REQ-UX-100..153), `design-language-inclusive.md` (REQ-UX-200..224). This file explains the reasoning; it defines no requirement IDs.

Evidence labels follow the research files: `official` (platform or standards text read), `web`, `derived` (arithmetic), `hypothesis` (this design's reasoning, not a finding), `unverified`. Nothing here was tested on a head unit.

## 1. Principles

1. **Glance first.** Primary information is understood in 2 s or less (Google, NHTSA glance limit; driver-ux 3.1, 3.3). Fewer, larger items beat more items (Swedish button test: simple touch interfaces nearly matched physical buttons, dense ones were two to four times slower; driver-ux 3.8).
2. **One finger, one tap, visible path.** Every function has a visible tap path; gestures are shortcuts only (REQ-UX-019).
3. **Stable layout.** Positions do not change with speed or state. Muscle memory beats adaptive layouts, and Tier D sizes already fit driving (REQ-UX-025).
4. **Dark-first, one accent.** Night theme is default. The accent marks what can be touched and nothing else (REQ-UX-009).
5. **Tokens only.** No one-off value in any screen (REQ-UX-001).
6. **Nothing decorative that costs frames.** No shadow, glow, ambient motion. Depth by tonal surface. Glass (blur or translucent panels) is allowed as a three-level user setting whose default comes from a measured frame-time budget and is Solid on weak units; panel opacity has a contrast floor (REQ-UX-013, 033..035; owner decision 2026-12-01). Motion confirms an action or shows direction, 200 ms at most (REQ-UX-014).
7. **Never wait.** Home draws at final size from cache with placeholders; no screen waits on a widget, plugin, GPS, or network (REQ-UX-102; NFR-PERF-007, 009).
8. **Keep the factory path.** Factory radio, Bluetooth, camera and the stock launcher stay reachable (REQ-UX-112, 141).
9. **Say what is blocked and why.** A blocked control is visible, dimmed, with a lock glyph and a short non-modal notice (REQ-UX-023). No modal dialogs while moving (REQ-VEH-031).
10. **Be honest about evidence.** The design is "designed with reference to" the guidance, never "compliant" (REQ-UX-030).

## 2. Touch targets: resolving 48 dp versus 76 dp

### The contradiction

`docs/specs/non-functional.md` set targets at 48 dp with 8 dp gaps (NFR-UX-004) and primary labels at 18 sp (NFR-UX-003). The research cites Google's car guidance as 76 dp targets, 23 dp spacing, and 32 dp / 24 dp text. `_gap-check.md` listed this as unresolved. Resolved: NFR-UX-003 and NFR-UX-004 were updated to the tiers below on 2026-11-30 (non-functional.md change list); 48 dp remains the test floor.

### What is verified and what is assumed

| Claim | Status | Source |
|---|---|---|
| Android Auto and AAOS design guidance: targets at least 76 x 76 dp, gaps at least 23 dp where possible, primary text 32 dp, secondary 24 dp | Verified in official documents (read, not tested on a device) | driver-ux 3.3 |
| AOSP Car UI conformance: targets at least 76 dp wide; settings list rows and app bar at least 76 dp tall | Verified, official | driver-ux 3.3 (appendix B) |
| Car app quality checklist, parked-app tier (video, games, browser): targets at least 64 dp, 24 dp apart and from edges, fonts at least 24 sp | Verified, official | driver-ux 3.3 |
| 48 dp is the phone baseline | The research states it as the phone norm; no car source supports it for driving | driver-ux 7 |
| 1 dp is 1/160 inch, so 76 dp is 12.1 mm and 48 dp is 7.6 mm | Derived from the Android definition | driver-ux 3.7 |
| The unit reports the true panel density, so 76 dp really measures 12 mm | **Assumed, `unverified`.** Units may misreport density | driver-ux 3.7, 8 |
| Google's guidance applies to aftermarket units | **Assumed.** Written for Android Auto and AAOS. NHTSA's 2016 Phase 2 proposal applies the same glance criteria to aftermarket head units but is a proposal of unknown final status | driver-ux 3.2 |
| A larger target reduces eyes-off-road time on this launcher | **Not established.** The research found no study linking 76 dp to glance time. The guidance is the only evidence | driver-ux 9 |
| Touch quality (accuracy, latency) of cheap head-unit panels | `unverified` | _gap-check |

### Recommendation

Adopt two tiers by screen class, and keep 48 dp only as an absolute floor.

| Tier | Applies to | Hit area | Gap between targets | Distance to screen edge | Text |
|---|---|---|---|---|---|
| D (driving-reachable) | Home, dock, quick settings, drawer, Recent, notices, media card | at least 76 x 76 dp (component default 80 dp) | at least 24 dp | at least 24 dp | primary 32 sp, secondary 24 sp (labels under or beside an icon are secondary; REQ-UX-005) |
| P (blocked while moving) | Edit mode, widget picker, onboarding, settings screens, third-party widget configuration | at least 64 x 64 dp (settings rows default to 80 dp, matching the AOSP settings rows) | at least 24 dp between separate controls | at least 24 dp | 24 sp minimum |
| Floor | Any launcher-owned interactive node | 48 dp | n/a | n/a | n/a |

Reasoning:

1. **Tie size to the screen, not to the live driving state.** The driving signal is the weakest input in the project: no documented speed, handbrake, or ACC source exists on the units (driver-ux 8, REQ-SYS-121, canbus-and-mcu). If Tier D sizes applied only while moving, a wrong state would cost a mis-tap at speed. Applying Tier D to everything reachable while moving is wrong in neither state.
2. **Use the larger Google number for driving screens.** It is the only sourced car number, and it comes from the vendor whose launcher the driver sees on every phone-projection session. The cost (fewer items) is the point: dense screens were the slow ones in the button test (driver-ux 3.8).
3. **Use the parked-app tier for blocked screens.** Google's own parked-app tier (64 dp) accepts that screens used only when stopped can be denser. Settings rows use 80 dp by default because AOSP's own settings use 76 dp (official), so Tier P is a floor, not a design target. The tier exists mainly because third-party configuration screens (a hosted widget's setup activity) are phone designs the launcher cannot enforce (driver-ux 5).
4. **Keep 48 dp as a floor in tests.** It catches an accidental small target and matches the phone baseline NFR-UX-004 already set; it is never a design value.
5. **Do not trust dp to mean millimetres.** Provide a Display size setting and a calibration card (REQ-UX-029, hypothesis), and a ruler check on every reference unit (driver-ux DS-02, needs-human).

Effect on the grid. A 76 dp target with a 24 dp gap gives a 100 dp pitch (80 dp component and 24 dp gap gives 104 dp, used in the tokens). At 160 dpi, 1024x600 holds about 9 targets across and 5 down before bars and margins (derived). At 240 dpi the same panel is 683x400 dp and holds about 6 across and 3 down (derived); this is the stress case in `screens.md` section 2.

### Requested NFR changes (for the architect; `non-functional.md` is not edited here)

- NFR-UX-003: replace "primary labels 18 sp" with the text rule of REQ-UX-005 for launcher-owned screens.
- NFR-UX-004: replace "48 dp, 8 dp gaps" with the tiers of REQ-UX-003, keeping 48 dp as the floor.
- NFR-UX-005: add the 3-tap and depth-2 rules of REQ-UX-020.

## 3. Motion rules

| Rule | Value | Evidence |
|---|---|---|
| Maximum duration of any animation | 200 ms | NFR-UX-006 |
| Properties that may animate | translation, alpha, scale (draw properties) | performance 3.2 item 5 (animating layout drops frames) |
| Press feedback | pressed state visible in the first frame after the touch, at most 100 ms; no animation delays input | NFR-PERF-003; driver-ux 3.1 (0.25 s response) |
| Screen change | 120 ms fade or none; never a slide-over that blocks input | hypothesis |
| Page flick | follows the finger; settle at most 200 ms | hypothesis |
| Allowed motion | confirms an action (press, toggle, panel open or close), shows direction (page change) | NFR-UX-006; driver-ux 3.3 ("use animation only when it helps") |
| Banned motion everywhere | looping, auto-scrolling text, pulsing alerts, wiggle edit mode, parallax, animated wallpaper | driver-ux 3.3 (SA-1, ST-1), 4.2 DS-26 |
| Restricted state | nothing moves except touch feedback and requested state changes; content updates at most 1 per second | REQ-UX-015; driver-ux 3.4 (video is any animation above 1 fps) |
| Reduce motion, or any level whose capability set excludes motion | all durations 0, through the single motion policy | REQ-UX-016; REQ-CORE-086 |
| Slow work | working indicator only after 2 s of waiting; before that no spinner | driver-ux 3.1 |

The motion cut-off while restricted does not depend on the performance level: it is a safety rule, and the level is a cost rule.

## 4. Gestures

Rows say what is allowed in each state. "Restricted" is the single UI value of REQ-UX-024 (moving, or unknown if the fallback says so, or the manual Driving switch).

| Gesture | Parked | Restricted | Reason and evidence |
|---|---|---|---|
| Tap | yes | yes | Primary input. |
| Flick on a list or page | yes | yes, with visible Previous and Next targets on the drawer | One finger only. Swipe distraction cost is not quantified in any source read (driver-ux 3.8), so a flick is never the only path (hypothesis). |
| Long-press | edit mode, context actions | does nothing, shows the "available when parked" notice | Edit is blocked while moving (Rivian; driver-ux DS-28). |
| Drag and drop | not required (tap-to-place) | does nothing | Precise drag forbidden (driver-ux DS-24). |
| Slider drag | brightness and volume use steps; seek bar may be tapped or dragged | volume and brightness steps only; seek bar is display-only | DS-24; slider needs precision (hypothesis). |
| Double-tap | unused | does nothing | Ambiguous with single tap on slow panels (hypothesis). |
| Pinch, two-finger | unused | does nothing | DS-24; Google "one hand only". |
| Edge swipe, swipe-down panel | unused | does nothing | AAOS has no gesture navigation (driver-ux 3.4); REQ-UX-019. |
| Swipe to dismiss | unused (notices and banners have a Close target) | does nothing | Cannot be the only path. |
| Text entry | search, rename, location entry | not offered; voice button instead if available | NHTSA lock-out (driver-ux 3.1). |
| Hardware key and knob | focus move, enter, back, home | same | Steering-wheel key delivery is unverified (user-pain-points Rank 2); keys are never the only path. |

## 5. Glanceability rules

| Rule | Number | Source | Check |
|---|---|---|---|
| Content understood at a glance | 2 s | Google; NHTSA glance limit 2.0 s | 2-second flash test, at least 5 people (DS-20), needs-human |
| Single task total screen time | 12 s | NHTSA | Occlusion-style test, 1.5 s on and 1.5 s off (DS-22), needs-human |
| Response to input | 0.25 s (sourced); 100 ms for press feedback (project budget) | Google, NHTSA; NFR-PERF-003 | input latency trace on a unit |
| Steps for a driving task | 3 target, 5 maximum, counting first and last screen | Google | scripted UI test (REQ-UX-020) |
| Menu depth | 2 | NFR-UX-005 | navigation graph test |
| Text size | 32 sp primary (main text line of a card or text-only control), 24 sp secondary (icon labels, captions, state text) and minimum | Google; parked tier | token test |
| Characters per text item | 120 | Google | label test |
| Contrast | 4.5:1 text; 3:1 controls | Google; WCAG 2.1 | token test |
| Notice display time | 4 s for non-critical notices; none for drive-critical state (they persist) | hypothesis (Google: auto-advance content visible at least 8 s; heads-up 8 s for call, message, navigation) | timed test; the 8 s figure may be preferred for notices |
| Widget cells per Home | option A: one column below av 1500 and two from it, 1 or 2 rows per column (1 to 4 cells), plus the centre slot; no cell under 136 dp tall, width floor open from 1024 dp wide (item 12 E) | derived from REQ-UX-100 and REQ-UX-103 | layout test |
| Distance travelled in a 2 s glance | 28 m at 50 km/h, 50 m at 90 km/h, 67 m at 120 km/h | derived | motivates every row above |

None of these shows the launcher "meets" NHTSA. The criteria are participant tests with 24 participants (driver-ux 3.1). Until that test is run, only the proxy checks above are claimed.

## 6. Driving state in the UI

Input: the driving state of the system spec: Parked, Stopped, Moving, Unknown (REQ-SYS-120..122). The design needs one boolean, "restricted" (REQ-UX-024): true when Moving after the Unknown mapping, or when the manual Driving switch is on. How Stopped maps is decided in T-023 (HD-10), not here. Until then Stopped follows REQ-SYS-123: setup surfaces are blocked as in Moving. Options for T-023:
- (a) Stopped restricted for setup (REQ-SYS-123 as written). Matches `driver-ux-and-safety.md` DS-51 ("stopped may allow more than moving but not video or setup") and AAOS, which blocks setup while idling (driver-ux 3.4).
- (b) Stopped not restricted (the designer's earlier proposal). Reason given: a unit with only a speed source reports Stopped at speed zero and never Parked (REQ-VEH-011), so setup would be blocked for ever there. Conflicts with DS-51, because Stopped includes waiting at a red light.
- Escape for speed-only units under option (a): the passenger override (REQ-SYS-124, REQ-UX-032), not unlocking setup in Stopped. The manual Driving switch cannot serve as the escape: it only adds restriction.
Unresolved for both options: REQ-SYS-120 does not say what a speed-only unit reports at zero speed, and REQ-CORE-089 allows level changes only in Parked or Unknown.

| Item | Parked | Restricted |
|---|---|---|
| Layout and sizes | same | same (REQ-UX-025) |
| Edit mode, settings, onboarding, widget picker | open | blocked with notice |
| Search and text entry | available | removed; voice instead |
| Drawer | scrolls | pages with Previous and Next |
| Hosted third-party widgets | shown | covered by tile unless declared drive-safe |
| Seek bar, brightness and volume | seek can be dragged; steps | steps only |
| Animation | tokens | none except touch feedback; content at most once per second |
| Quick settings | all | all except settings that open screens |

Unknown state: the single mapping setting decides (REQ-SYS-121). The design recommendation is fail open (treat as parked) with the manual Driving switch, because a unit with no speed source (likely common, `unverified`) would otherwise block editing for ever. AAOS also fails open until it has a driving state (driver-ux 3.4). Because Tier D sizes apply everywhere, a wrong "parked" costs less than in a design that grows targets only when moving.

Hysteresis is a vehicle-spec value. The only sourced number is Dash Car Launcher's 30 km/h in and 18 km/h out for a reduced layout (other-launchers idea 9); this design does not reflow, so it needs no layout threshold.

## 7. Day, night, and sunlight

- Night: default, black background, light text, 96% white primary (driver-ux 3.3).
- Day: light neutral surface for direct sun (AAOS framework; other-launchers 4). Google's Android Auto color page uses black in both themes. Both are official and no sunlight data exists, so the day palette is a hypothesis that needs a sunlight test on a unit (driver-ux DS-09, needs-human).
- Triggers are defined by REQ-SYS-100..104: manual, fixed schedule, offline sunrise and sunset, the system dark setting, and a vehicle illumination signal where a provider reports one. The headlight signal alone is wrong for drivers who use lights in daytime (user-pain-points Rank 9). This design adds the control placement (REQ-UX-011) and the in-place switch (REQ-UX-012).
- Brightness: set by the unit; the launcher offers steps only where an adapter or system API allows (REQ-UX-108). No nit values exist in the research (driver-ux 9).
- Theme plugins change token values only. They cannot change target sizes, spacing, text minimums, or layout (NFR-UX-008) and their pairs pass the same contrast test before applying (REQ-UX-007).

## 8. Competitor and OEM patterns used or rejected

Cited as patterns only, from `docs/research/other-launchers-and-oem-uis.md`; no visual asset is copied.

| Pattern | Used | Where and why |
|---|---|---|
| Few large cards, tap to open the full app | yes | Home slot grid (idea 1; Android Auto, Polestar 2, AAOS, StradaOS) |
| Persistent bar: launcher, voice, pinned, recent, status | yes | Dock (idea 2; Android Auto, Rivian, AAOS) |
| Edit in place, press and hold, Park only | yes, with tap-to-place | Edit mode (idea 3; Rivian, Polestar 4) |
| Pinned plus most-recent-non-pinned slot | yes, from launch history only | Recent slot (idea 2; Rivian; recents limit in section 5) |
| Media card that degrades gracefully | yes | Media card (idea 4; AAOS, Dashline, Dash Car Launcher) |
| Bar and player placement options | yes, as driver side | REQ-UX-109 (idea 5) |
| Templates per screen size | yes | REQ-UX-103 (idea 6) |
| First-run wizard that explains each permission | yes | REQ-UX-140 (idea 19) |
| Visible performance switch for the heaviest element | yes, as the level | REQ-UX-028, 132 with REQ-CORE-080..089 (idea 20; StradaOS) |
| Reduced layout above a speed threshold | no | Replaced by a stable layout (REQ-UX-025); Dash Car Launcher uses two thresholds because of flicker |
| Free-form customization as the default | no | Pattern to avoid 1 (Car Launcher Pro) |
| Hiding factory apps | no | Pattern to avoid 2 |
| Split screen via accessibility service | no | Pattern to avoid 8 |
| Prediction-based home | no | Needs a model; no evidence |
| Live map card or recents screen needing system permissions | no | Pattern to avoid 7 |
| Full-screen call or notification takeover | not designed | Deferred; CarPlay moved to a compact view for this reason (idea 23) |

## 9. Evidence summary

- Verified in official documents, not on a device: NHTSA 2 s and 12 s criteria and lock-outs, 0.25 s response; Google 76 dp, 23 dp, 32 and 24 text, 4.5:1, negative polarity, 5-step limit; parked-app 64 dp, 24 dp, 24 sp; AAOS fail-open; no gesture navigation on AAOS; recents unavailable to third-party apps.
- Derived: dp-to-mm conversion, glance distances, grid arithmetic.
- Hypotheses in this design: tier mapping by screen class, 24 dp rounding, 80 dp component, Tier D drawer, no-reflow rule, tap-to-place editing, gesture bans beyond Google's one-hand rule, 120 ms fade, dock cap of 9, drop-out order, accessibility and localization rules, Display size setting, day palette.
- Needs a unit or people: density correctness, 12 mm ruler check, sunlight and night legibility, touch accuracy, glance and occlusion tests, font coverage, key and knob availability.
