# Design language: visual system, touch, motion, driving-state behaviour

Status: draft
Catalog ref: CORE-02, CORE-05, CORE-06, CORE-09 (UI side only), SYS-05 (UI side only); NFR-UX-001..008
Hardware: none. Inputs consumed from other specs: the driving state (Parked, Stopped, Moving, Unknown) and its policy from `docs/specs/boot-resume-and-system-behavior-display-and-driving.md` (REQ-SYS-120..126); level registry and motion policy from `docs/specs/shell-performance-level.md` (REQ-CORE-080..089); display density as reported by the unit.

Ownership: this file owns how things look and how touch rules apply. Behavior of the shell (drawer, edit, setup, settings search) is in `docs/specs/shell-and-first-run.md`; day and night sources in REQ-SYS-100..104; driving-state computation in REQ-SYS-120..122. Where a requirement below touches one of those, it adds the visual or interaction rule and cites the owner; it does not redefine the behavior.

Companion files: `docs/specs/design-language-screens.md` (REQ-UX-1xx, screens), `docs/specs/design-language-inclusive.md` (REQ-UX-2xx, accessibility, localization, units). Design documents: `docs/specs/design/language.md`, `docs/specs/design/tokens.md`, `docs/specs/design/screens.md`. Requirements are defined only in the three spec files; the design documents cite them.

## Goal

Give every screen one visual and interaction system that a driver can read in one glance, operate with one finger, and that costs almost nothing to draw on a weak head unit. The system is dark-first with one accent, one 8 dp grid, and tokens only. Glass panels (blur, translucent, or solid) are a three-level setting whose default follows measured frame time (REQ-UX-033..035). Driving-reachable screens use the larger of the two touch tiers all the time, so the layout does not depend on a driving signal that many aftermarket units cannot supply (REQ-SYS-121, driver-ux 3.4 and section 8). The design is made "with reference to" NHTSA and Google car guidance; it does not claim compliance, because compliance needs a 24-participant test (driver-ux section 8, last bullet).

## Requirements

### Visual system

- REQ-UX-001 (MUST): Screens use design tokens only. No literal color, dimension, text size, duration, or elevation value appears in screen code or layout files outside the token source.
  - Acceptance: a scan test over UI source and resource files reports zero literals outside the token source; the test fails when a literal is added.
  - Evidence: NFR-UX-001, NFR-UX-007. Toolkit-neutral; the scan patterns depend on the toolkit decision (D-CORE-01).
- REQ-UX-002 (MUST): All spacing and component sizes are multiples of 8 dp. The only exceptions are: the 76 dp minimum hit area; the 44 dp and 36 dp icon sizes; 1 dp, 2 dp and 3 dp strokes; and the text line heights that the type scale lists.
  - Acceptance: the token file contains no spacing or size value that is not a multiple of 8, apart from the listed exceptions (76, 44, 36, 1, 2, 3 dp and the type-scale line heights); a unit test over the token data checks this.
  - Evidence: NFR-UX-002.
- REQ-UX-003 (MUST): Touch targets follow two tiers. Tier D (screens reachable while moving): hit area at least 76 x 76 dp, at least 24 dp between adjacent targets, at least 24 dp from screen edges. Tier P (screens blocked while moving): hit area at least 64 x 64 dp with the same gaps. No launcher-owned interactive node is below 48 dp on any screen.
  - Acceptance: a test inflates every launcher screen at the supported reference window sizes in `docs/specs/design/tokens.md` section 2 (rows not marked unsupported) and asserts the minimum clickable bounds and gaps for the screen's tier; a screen with a node under 48 dp fails regardless of tier.
  - Evidence: driver-ux 3.3 (76 dp, 23 dp gap, parked-app tier 64 dp and 24 dp), 3.7; resolution and the verified/assumed split in `docs/specs/design/language.md` section 2. Hypothesis: the 24 dp gap rounds Google's "at least 23 dp" up to the 8 dp grid.
- REQ-UX-004 (MUST): Every screen is registered with exactly one tier. A screen reachable while the motion state is `moving` or `unknown` is Tier D in every state, including when parked.
  - Acceptance: a unit test lists all screens from the navigation graph and fails if one has no tier, or if a screen reachable from home in at most two taps is registered as Tier P.
  - Evidence: driver-ux 4.1 DS-01; REQ-SYS-121 (the driving signal can be absent); reasoning in `docs/specs/design/language.md` section 2.
- REQ-UX-005 (MUST): Text is never smaller than 24 sp. Primary text is 32 sp, secondary text 24 sp, numerals for clock and speed are larger per the type scale. Primary text is the main text line of a card or of a text-only control (card titles, the media title, text-only button labels, headings, the status-strip clock); everything else is secondary, including the name label under or beside an icon (dock quick links, pinned apps, drawer tiles, the navigation shortcut, the centre slot's app name), widget captions and state text, artist, date, units and notices. A control whose main element is an icon or a numeral needs no 32 sp text. Settings row labels sit on a parked-only screen and use 32 sp as a design choice (screens.md section 8), not by this rule. Font weight is Regular (400) or heavier.
  - Acceptance: the token data has no text style below 24 sp or below weight 400; the scan test of REQ-UX-001 finds no text size outside the type scale; text styles bound to primary roles use `type.headline` or larger.
  - Evidence: driver-ux 3.3 (32/24), 4.1 DS-04; AOSP parked tier UX-3 (24 sp). NFR-UX-003 was updated from 18 sp to these tiers on 2026-11-30.
- REQ-UX-006 (MUST): A text item shows at most 120 characters. Longer text is truncated with an ellipsis; text never scrolls automatically.
  - Acceptance: a unit test on the shared label component with a 300-character string shows at most 120 characters plus ellipsis, and a test confirms no marquee or auto-scroll property is set anywhere in the UI source.
  - Evidence: driver-ux 3.1 (no automatically scrolling text), 3.3 (120 characters), 4.1 DS-05.
- REQ-UX-007 (MUST): Text and informational icons have a contrast ratio of at least 4.5:1 against the surface they sit on. Control shapes, focus and selection indicators have at least 3:1. This holds for every shipped theme, including theme plugins.
  - Acceptance: a test computes the WCAG ratio for every foreground/surface pairing declared in the token data for the day and night themes and fails below the thresholds; the same test runs on a theme plugin's tokens before it is applied.
  - Evidence: driver-ux 3.3, 3.7, 4.1 DS-06 and DS-07; NFR-UX-003, NFR-UX-008.
- REQ-UX-008 (MUST): The night theme is light-on-dark. Its background is black or near black, and primary text is not 100% white.
  - Acceptance: token test: night background luminance is at or below 0.01 and the night primary text token is not `#FFFFFF`.
  - Evidence: driver-ux 3.3 (negative polarity at night, white at 96%), 4.1 DS-08. The luminance bound is a hypothesis chosen to admit black and the card surface in tokens.md.
- REQ-UX-009 (MUST): One accent hue. The accent marks interactive or selected elements only. State colors (warning, error) appear only together with an icon or text, and only to show state.
  - Acceptance: token data has one accent role; a design-review checklist item and a screenshot review of each screen show no non-interactive element drawn in the accent.
  - Evidence: NFR-UX-001; driver-ux 3.3 (one accent, sparingly), 3.6 (do not use the same color for interactive and non-interactive), 4.1 DS-10.
- REQ-UX-010 (MUST): The default theme is Night (dark). The user can choose Day, Night, or Auto from Settings and from quick settings.
  - Acceptance: a fresh install resolves to the Night token set; a test sets each of the three modes and asserts the resolved token set.
  - Evidence: NFR-UX-001 (dark-first); AAOS guidance dark in low light, light in direct sun (other-launchers 4).
- REQ-UX-011 (MUST): The Day, Night, Auto choice and the Auto source list defined by REQ-SYS-100 are shown as one three-way Tier D control in Settings > Display and theme and in quick settings. The Day/Night override of REQ-SYS-103 is the quick-settings control on every window class; it has no dock slot and no second copy on Home.
  - Acceptance: a UI test finds the control in both places with the Auto source list populated from a fake resolver; from Home on a regular and a compact window the override is reachable in two taps (open quick settings, then toggle) while restricted; no dock item toggles Day/Night.
  - Evidence: REQ-SYS-100, REQ-SYS-103 (override reachable while moving); user-pain-points Rank 9 (an override is wanted; nothing indicates a daily-use action that needs its own slot). Decision 2026-11-30 (analyst, critique): one place for the override instead of three, to free a dock slot for pinned apps.
- REQ-UX-012 (MUST): A day and night switch changes token values in place within one frame, as an instant change or a 120 ms fade, and changes no size, position, or layout.
  - Acceptance: a test switches the mode and compares the bounds of all nodes before and after (equal); the transition duration read from the motion token is 0 or at most 120 ms.
  - Evidence: REQ-SYS-104 (no reload, no rebind); NFR-UX-006; REQ-UX-025. The 120 ms value is a hypothesis.
- REQ-UX-013 (MUST): Depth is shown by tonal surface steps. Shadow and glow do not exist in the token set. Blur and translucent fills exist only in two places: the glass surface of REQ-UX-033, at the levels of that requirement, and the night backdrop dim overlay `dim.backdrop` of REQ-UX-152. At the Solid level every panel is opaque; the dim applies at every glass level.
  - Acceptance: the token data defines elevation as surface roles only and has no shadow or glow token; a scan test finds no shadow, glow, blur or render-effect API in UI source outside the one glass surface component of REQ-UX-033 and the dim overlay of REQ-UX-152.
  - Evidence: performance 3.2 item 3 (clip and path costs), 3.3 item 4 (blur, translucency and shadow cost on head-unit GPUs `unverified`), NFR-PERF-004. Reworded 2026-12-01 (issue #297, owner decision): the earlier text banned blur and translucency in v1; the owner wants glass with levels. The GPU cost is still unmeasured, which is why weak units default to Solid (REQ-UX-034).
- REQ-UX-033 (MUST): A glass setting has three levels: Blur (translucent panels over a blurred backdrop), Translucent (translucent panels, no blur), and Solid (opaque panels, the token surfaces of tokens.md section 1). It applies to the panels of Home only (widget columns, centre slot frame, dock). Quick settings, sheets and dialogs stay opaque `surface.2` at every level. Blur and the backdrop dim use only launcher-owned pixels (the launcher's own wallpaper image and its own views): the launcher never reads the system wallpaper bitmap and never captures or draws over another app's window. Below API 31 the Blur level falls back to Translucent. It is chosen in Settings > Display and theme as three selectable Tier P buttons with a one-line summary each. It is a setup action: blocked with the notice when restricted (REQ-UX-023).
  - Acceptance: a UI test finds exactly three options in Settings > Display and theme; selecting each changes the resolved panel style on Home without restarting the launcher and without changing any node bounds (REQ-UX-025); in the restricted state the control is dimmed and shows the notice; quick settings is opaque `surface.2` at all three levels; a scan test finds no read of the system wallpaper bitmap and no screen-capture or other-window draw API; on a fake API 30 the Blur choice resolves to Translucent.
  - Evidence: owner decision 2026-12-01 (issue #297). Glass levels are a second user setting next to the performance level; REQ-CORE-081 and REQ-CORE-082 name it as an exception besides reduce motion. Security review: launcher-owned pixels only.
- REQ-UX-034 (MUST): The unit proposes the default glass level from a measured frame-time budget, by the Recommend run of REQ-CORE-090; the proposal is applied only by Apply. Before any measurement the level is Solid. The owner can change it at any time; a level the owner has chosen is never changed by the launcher, and a later Recommend run only proposes. Weak units default to Solid because the GPU cost of blur and translucency on head-unit GPUs is unmeasured (performance 3.3 item 4; `unverified`).
  - Acceptance: a fresh install resolves to Solid; a JVM test of the default function with fake frame statistics in the passing, borderline and failing bands returns Blur, Translucent and Solid; after the owner picks a level, a fake Recommend result leaves it unchanged until Apply.
  - Evidence: owner decision 2026-12-01; REQ-CORE-084, REQ-CORE-085 (measurement decides); the proposal is applied only by Apply (REQ-UX-132, REQ-CORE-048); performance 3.3 item 4 and open question 9 (what blur costs on target GPUs). The bands and thresholds are data and `provisional` until measured on reference units (D-CORE-29).
- REQ-UX-035 (MUST): Panel opacity has a floor. At Blur and Translucent, a panel's fill alpha is never below the floor token `glass.opacity.min`, and the floor is computed for primary and secondary text only: both hold the 4.5:1 contrast of REQ-UX-007 against the worst-case backdrop (pure white and pure black behind the panel), in the day and night themes. Tertiary text (blocked controls, hints), accent elements, state colours (warn, error), control outlines and shapes, focus and selection indicators, and informational icons sit on an opaque backing inside the panel, not on the translucent fill. Text never sits directly on a backdrop without a panel. The Solid level needs no floor.
  - Acceptance: the token contrast test of REQ-UX-007 composites the primary and secondary text roles over each glass panel role on a white and a black backdrop at `glass.opacity.min` and fails below 4.5:1; the same test checks tertiary text, accent, warn, error, outline, focus and icon roles against their opaque backing (4.5:1 text and icons, 3:1 shapes); a token set with alpha below the floor fails the token test; a theme plugin's glass roles are checked the same way before apply.
  - Evidence: REQ-UX-007; NFR-UX-003; driver-ux DS-06. Hypothesis: a hand calculation with the night tokens (primary text `#F5F5F5`, secondary `#B8B8B8` on `surface.1` `#161616` over white) needs alpha of about 0.55 for primary and 0.78 for secondary text; the day tokens need about 0.51 and 0.76 over black. The floor is set at 0.80 in tokens.md section 9; the contrast test decides.
- REQ-UX-036 (COULD): The owner can lower or raise one panel opacity for all panels in Settings > Display and theme within the floor of REQ-UX-035, parked only. A per-widget opacity option is not offered in v1.
  - Acceptance: with the setting at its minimum, the contrast test of REQ-UX-035 still passes; a test finds no per-widget opacity control.
  - Evidence: user-pain-points positive signals (widget background options requested in one open-source launcher's issues); owner decision 2026-12-01. Hypothesis: one global value is enough and keeps the contrast test finite.

### Motion

- REQ-UX-014 (MUST): Every duration comes from the motion tokens, none exceeds 200 ms, and animation changes draw properties (translation, alpha, scale) only, never layout size or padding.
  - Acceptance: the token data has no duration above 200 ms; a scan test finds no animation of layout properties (padding, margin, width, height) in UI source.
  - Evidence: NFR-UX-006; performance 3.2 item 5 (animating layout is likely to drop frames).
- REQ-UX-015 (MUST): While the UI is in the restricted state (REQ-UX-024) nothing moves except direct feedback to a touch and a state change the driver asked for. No looping animation, ticker, auto-scrolling text, animated wallpaper, or visualizer runs. Content that updates on its own changes at most once per second.
  - Acceptance: an instrumented or Robolectric test in the restricted state with a fake media session and a fake speed feed shows no running animators and no more than one content invalidation per second per card; optional animated features (visualizer, animated wallpaper) are absent.
  - Evidence: driver-ux 3.1, 3.3, 3.4 (no video, defined as animated frames faster than 1 fps), 4.2 DS-26 and section 6 item 10 (motion reduction tied to driving state); REQ-SYS-125 (decorative motion stops while Moving). Independent of the performance level.
- REQ-UX-016 (MUST): Every motion token resolves through the single motion policy of REQ-CORE-086 (level, reduce-motion switch, and the moving stop of REQ-SYS-125). When the policy says "no motion", all token durations read 0 and every screen is complete without them.
  - Acceptance: a test reads the resolved durations of all motion tokens with the policy set to "no motion" (all 0) and to "motion allowed" (the token values), and asserts no screen reads a raw duration.
  - Evidence: REQ-CORE-086, REQ-SYS-125; NFR-PERF-010 idea (reduce-motion is the one allowed switch). Which levels allow motion is not decided here.
- REQ-UX-017 (MUST): A touch changes the pressed state of its target within 100 ms, and no animation or transition blocks input. A screen change never waits for an animation to finish.
  - Acceptance: an instrumented test injects a tap during a running transition and sees the tap delivered; the press state is visible in the first frame after the touch event in a frame trace on the reference unit (the measurement itself is hardware: needs-human).
  - Evidence: NFR-PERF-003, NFR-UX-006; driver-ux 3.1 and 4.2 DS-23 (0.25 s response). The 100 ms figure is stricter than the sourced 0.25 s and is a project budget (performance 3.12, `web`).

### Interaction while moving

- REQ-UX-018 (MUST): In the restricted state only single-finger taps and single-finger flicks on lists and pages are accepted as input. Long-press, drag-and-drop, double-tap, two-finger gestures, slider drags, and swipe-to-dismiss do nothing and show the "available when parked" notice where an action was intended.
  - Acceptance: an instrumented test injects each listed gesture on home, drawer and quick settings in the restricted state and asserts no state change; a tap is accepted; the notice is shown for long-press on a slot.
  - Evidence: driver-ux 3.3 (one hand, gestures one-handed only), 4.2 DS-24 (no multi-finger, no precise drag); Rivian (reorder only in Park), other-launchers 7. Hypothesis: the ban on long-press, double-tap and flick-free swipe beyond Google's one-hand rule is a precaution; driver-ux 3.8 states no source quantifies swipe or multi-touch cost.
- REQ-UX-019 (MUST): Every function a driver needs is reachable by a visible tap control. No function depends on a gesture, a hardware key, or a hidden edge swipe as its only path.
  - Acceptance: a test walks the navigation graph and for each destination finds at least one visible node that performs the navigation; every launcher screen except Home shows a visible Home or Back control.
  - Evidence: driver-ux 3.4 (AAOS has no gesture navigation), 4.2 DS-32.
- REQ-UX-020 (MUST): Each driving task takes at most 3 taps from Home and never more than 5 steps counting the first and last screen. Menus are at most 2 levels deep. The driving tasks are: open navigation, play or pause, next or previous track, mute, volume step, open a pinned or recent app, start voice, switch day or night.
  - Acceptance: a scripted UI test performs each listed task from Home and asserts tap count at most 3; a navigation-graph test asserts maximum depth 2 from Home.
  - Evidence: driver-ux 3.3 (5 steps maximum, 2 to 3 recommended), 4.2 DS-21; NFR-UX-005.
- REQ-UX-021 (MUST): These actions are one tap from Home: open the navigation app, play or pause, next track, previous track, open the drawer, mute, open quick settings.
  - Acceptance: a UI test from Home reaches each action's effect with one tap, with the default layout and a fake media session and a fake navigation app installed.
  - Evidence: other-launchers 8 (cards and persistent bar), idea 2; driver-ux section 6 item 3; NFR-UX-005.
- REQ-UX-022 (MUST): In the restricted state no text field, keyboard, or list filter can be opened. Where text entry would be offered, a voice button replaces it if a voice assistant intent resolves on the unit; otherwise nothing replaces it.
  - Acceptance: a test in the restricted state finds no editable node on drawer and quick settings; with a fake assistant activity registered, a voice button is shown; with none registered, it is not.
  - Evidence: driver-ux 3.1 (text entry lock-out), 3.4 (no keyboard, no filtering), 4.2 DS-27, section 6 item 4 (TRL study: voice stayed within NHTSA limits). Voice availability on units without Play Services is not researched (_gap-check).
- REQ-UX-023 (MUST): Functions that need setup or editing (edit mode, settings categories, widget picker, onboarding, plugin management) are blocked in the restricted state. A blocked control stays visible, is dimmed, shows a lock glyph, and a tap shows a non-modal notice "Available when parked" that needs no dismissal.
  - Acceptance: a test in the restricted state taps each listed entry and asserts no screen change and the notice; a test in the parked state asserts they open.
  - Evidence: driver-ux 3.3, 3.4, 4.2 DS-28 and DS-29, section 6 item 8; Rivian (reorder in Park only); VEH-031 (no modal dialog while moving).
- REQ-UX-024 (MUST): One function gives the UI's "restricted" value. It is true when the driving state of REQ-SYS-120 is Moving after the Unknown mapping of REQ-SYS-121, or when a manual "Driving" switch in quick settings is on. How Stopped maps is fixed by the T-023 decision (HD-10), not a user setting; until that decision, Stopped counts as restricted for setup surfaces, as REQ-SYS-123 states. Every screen reads this one value.
  - Acceptance: a JVM test table (Parked, Stopped, Moving, Unknown x Unknown mapping setting x manual switch, 16 rows) yields the expected value, with Stopped giving the value T-023 fixed (true until decided); a scan test shows no screen reads the driving state directly.
  - Evidence: driver-ux 4.4 DS-50..DS-52 (DS-51: "stopped may allow more than moving but not video or setup"); REQ-SYS-120..123. The designer proposed treating Stopped as not restricted because REQ-VEH-010 and REQ-VEH-011 give a speed-only unit `stopped` at speed zero and never `parked`; that proposal conflicts with DS-51 and is recorded as option (b) in `docs/specs/design/language.md` section 6 for T-023. Escape for speed-only units: the passenger override (REQ-SYS-124, REQ-UX-032). REQ-SYS-120 does not say what a speed-only unit reports at zero speed, and REQ-CORE-089 allows level changes only in Parked or Unknown. Thresholds, dwell time, and the Unknown default are not set here.
- REQ-UX-032 (SHOULD): The passenger override of REQ-SYS-124 is a two-step action on two different Tier D targets: "I am not driving" on the blocked notice, then "Unlock until parked" on a confirmation that opens in a different screen position and does not auto-confirm. A single tap, long-press, or double-tap does not lift blocking.
  - Acceptance: a UI test shows one tap on the first target leaves blocking in place and shows the confirmation; the second target lifts it; leaving the confirmation or waiting 10 s cancels it; the lift ends where REQ-SYS-124 ends it (the next Parked state or start path).
  - Evidence: REQ-SYS-124 leaves the gesture to the designer; driver-ux 3.2 (a head unit cannot tell driver from passenger) and section 6 item 2. Hypothesis: two taps on moving targets is enough friction; whether a driver will use it anyway is unverified and cannot be prevented.
- REQ-UX-025 (MUST): Layout does not change when the restricted state changes. Positions and sizes on Home and Drawer are identical in both states; only enablement, hiding of text entry, and motion change.
  - Acceptance: a screenshot or bounds test captures Home and Drawer in both states and the bounds of all nodes present in both are equal.
  - Evidence: other-launchers "patterns to avoid" 9 (layout change at one speed threshold flickers; Dash Car Launcher uses 30 km/h in and 18 km/h out). Hypothesis: avoiding reflow entirely is better than two thresholds, because Tier D sizes are already used in both states.
- REQ-UX-026 (SHOULD): No dialog, selection, or edit session times out and discards input. Leaving a screen and returning restores the previous state, and a session that ends because the restricted state began saves what was done.
  - Acceptance: a test starts an edit session, waits 30 s, and continues; a test switches to restricted during edit and finds the layout saved with the changes made so far.
  - Evidence: driver-ux 3.1 (interruptibility), 4.2 DS-25.
- REQ-UX-027 (SHOULD): Every hosted third-party widget is covered in the restricted state by a solid tile with the widget name, icon, and one Tier D target that opens the widget's app, until the plugin spec defines how a driving-use claim is verified (design-language-screens.md open item 11). A widget's own declaration does not lift the cover. In the parked state the widget is shown normally.
  - Acceptance: with a fake hosted widget, with and without a driving-use declaration, a restricted-state test finds the cover tile with a 76 dp target and no node of the widget receiving touches in both cases; in the parked state the widget is shown.
  - Evidence: driver-ux 5 (the launcher controls cell size and cover, not RemoteViews content), section 6 item 9; NFR-UX "a widget that cannot meet the rules is rejected or placed behind a tap". Changed 2026-12-01 (review): a self-declaration is not trusted. The verification mechanism belongs to the plugin spec (ADR-0001).

### Performance-level degradation

- REQ-UX-028 (MUST): Every visual effect of the token set (tokens.md section 9) is declared as a capability with a cost class in the level registry of REQ-CORE-082, never compared against the level directly. With every capability off, every screen is fully legible, every target keeps its size, and every contrast rule holds. The glass level (REQ-UX-033) is excepted: it is set by its own setting, not by the capability set.
  - Acceptance: a test builds the UI with an empty capability set (glass level excepted, at Solid) and runs the Tier D size test (REQ-UX-003), the token contrast test (REQ-UX-007) and a bounds-equality check against the full set; a scan test finds no screen reading the level value.
  - Evidence: NFR-PERF-010 idea (Low meets every budget); REQ-CORE-081, REQ-CORE-082; performance idea 2. The glass level (REQ-UX-033) is the one capability set by its own setting instead of the level; Solid is its no-effect state. Which level enables which capability is not decided and comes from measurements (REQ-CORE-082 marks entries provisional); candidate list with cost evidence in tokens.md section 9.
- REQ-UX-029 (SHOULD): The UI scale setting of REQ-CORE-009 offers 100%, 115% and 130% and scales all dp tokens together, so Tier D sizes only grow. A calibration card in Settings draws a box whose edge is stated as 12 mm for the 76 dp target at 100%, with a "does it measure 12 mm?" prompt that offers the next size up.
  - Acceptance: with 130% set, a test finds all targets at least 76 x 1.3 dp; the calibration card is reachable from Settings in two taps. Whether the physical size is right is checked with a ruler on a real unit (needs-human).
  - Evidence: driver-ux 3.7 and section 8 (density misreporting on head units `unverified`, so 76 dp may not be 12 mm); performance 3.9 (specs are falsified on cheap units). Hypothesis: whether installers or users need this is unknown; cut it if the first units report density correctly.

### Claims and verification

- REQ-UX-030 (MUST): No UI string, store text, or document claims the launcher "complies with", "is certified by", or "meets" NHTSA or Google automotive guidelines. Approved wording is "designed with reference to".
  - Acceptance: a text scan over string resources, `README.md` and store-listing text finds none of those claims. `docs/research/**` and `docs/specs/**` are excluded because they quote the phrases as sources or as this rule.
  - Evidence: driver-ux section 8 last bullet and section 5 (glance criteria are participant tests).
- REQ-UX-031 (SHOULD): The glance and occlusion tests (each home element understood in 2 s, each driving task within 12 s of screen time with 1.5 s views) are run with at least 5 people on a reference unit before a release is called "driving-ready", and the results are recorded in `docs/specs/test-plans/`.
  - Acceptance: a recorded result file per release lists participants, tasks, and pass or fail per task. Needs-human: not automatable.
  - Evidence: driver-ux 4.2 DS-20 and DS-22; section 10 open question 7 (who runs the tests and with how many people is open).

## Out of scope

- Computing the driving state, its hysteresis, the Unknown default (REQ-SYS-120..122, REQ-VEH-010..012), and the setup-action policy itself (REQ-SYS-123). Day and night source logic (REQ-SYS-100..104). The level registry and Recommend (REQ-CORE-080..090).
- Which screens exist and their layouts: `docs/specs/design-language-screens.md`.
- Accessibility, localization, units: `docs/specs/design-language-inclusive.md`.
- The theme plugin contract and the SDK declaration of drive-safe widgets (plugin spec, ADR-0001).
- Choosing Views or Compose, minSdk, applicationId, libraries (architect).
- What each performance level enables, and the Recommend measurement (system spec; measurements).

## Open questions

1. Closed 2026-11-30: NFR-UX-003 and NFR-UX-004 were updated to the tiers of REQ-UX-003 and REQ-UX-005 (non-functional.md change list).
2. Unknown driving state: fail open (treat as Parked) or fail closed (treat as Moving). Owner decision in T-023 (REQ-SYS-121). The designer recommends fail open, with the manual Driving switch, because many units may have no speed source (REQ-CORE-054 already exempts first-run setup; unverified; driver-ux 8). The system and media specs recommend fail closed (Unknown = Moving). Both recommendations go to T-023 side by side.
3. Stopped: decided in T-023. Default until then: restricted for setup, per REQ-SYS-123 and DS-51. Options and the speed-only-unit problem are in `docs/specs/design/language.md` section 6.
4. Closed 2026-11-30: the Day/Night override is a quick-settings control on every window class (two taps from Home); REQ-SYS-103 was reworded to match (REQ-UX-011).
5. The manual "Driving" switch (REQ-UX-024) is new behavior that the system spec does not define; the system owner confirms or rejects it.
6. Whether the day theme is light (as the AAOS framework says for direct sun) or black (as Google's Android Auto color page says for both themes). Both are official and no sunlight data exists. Needs a sunlight test on a real unit (driver-ux DS-09).
7. The toolkit decision (D-CORE-01) and the token source format (D-UX-01) change how REQ-UX-001, REQ-UX-013, REQ-UX-014 are scanned, not what they require.
8. Closed 2026-12-02 (architect): label sizes. Primary text (32 sp) is the main text line of a card or of a text-only control. A name label under or beside an icon is secondary (24 sp): drawer tiles (REQ-UX-110), pinned apps and dock quick links, the navigation shortcut, and the centre slot's app name. Widget captions and state text are secondary too. REQ-UX-005 and NFR-UX-003 now state this, so the 24 sp labels in the screens are valid. The glass home mock used sizes below 24 sp; those remain invalid (REQ-UX-005).
9. Whether the Low performance level should cap the glass level at Solid, or the two settings stay independent with only the measured default linking them (REQ-CORE-090). Proposed: independent. Architect.

## Assumptions (with source or "unverified")

- Verified from official documents, not on a device: 76 dp and 23 dp gap, 32 sp and 24 sp text, 4.5:1 contrast, negative polarity at night, parked-app tier 64 dp and 24 dp and 24 sp, 5-step task limit, 0.25 s response, 2 s and 12 s NHTSA criteria (driver-ux 3.1, 3.3).
- Assumed: the unit reports density correctly, so 76 dp is about 12 mm (driver-ux 3.7; `unverified`); Google's car guidance applies to aftermarket units (it is written for Android Auto and AAOS; NHTSA Phase 2 proposes the same criteria for aftermarket head units but is a 2016 proposal of unknown status, driver-ux 3.2).
- Unverified: units expose a speed source; touch quality on cheap panels; sunlight legibility of any palette; GPU cost of blur and translucency (hence the Solid default, REQ-UX-034).
- No hands-on evidence exists for any value in this file (_gap-check).

## Cut or deferred

| Candidate | Decision | Reason |
|---|---|---|
| Shadows, glow | Cut | Depth by tonal surface is enough; fails "would a driver notice and care". |
| Blur, glass or translucent panels | In (three levels, 2026-12-01) | Owner decision, issue #297: REQ-UX-033..035. Reversed from "Cut". The original reason stays as the reason weak units default to Solid: GPU cost on head-unit GPUs is unmeasured (performance 3.3 item 4), so the default comes from a measured frame-time budget (REQ-UX-034). |
| Animated or live wallpaper, visualizer on Home | Cut for v1 | Moving content unrelated to driving is restricted in every source (driver-ux 3.1, 3.3); memory cost (performance 3.4). A static wallpaper stays. |
| Global panel opacity option | In as COULD (2026-12-01) | REQ-UX-036, bounded by the contrast floor of REQ-UX-035. |
| Per-widget transparency and background-alpha options | Cut | Requested in one open-source launcher's issues (user-pain-points positive signals); the glass levels and one global opacity within the floor answer the request, and a per-widget value would multiply the contrast cases the test must cover. |
| Drag-and-drop with wiggle animation | Cut for v1 | Edit uses tap-to-place (design-language-screens.md); drag needs sustained per-frame work and precise input on unverified touch panels. Drag may return as a COULD later. |
| More than one home page in the default layout | Deferred | The shell spec allows pages (REQ-CORE-007, SHOULD); the design provides a dock page switcher (REQ-UX-106) but the default template is one page, because evidence is a listing claim and one open request, and one page plus the drawer meets the 3-tap rule. |
| Edge-swipe and swipe-down panels as navigation | Cut | Gestures cannot be the only path (REQ-UX-019); no source quantifies swipe cost (driver-ux 3.8). |
| Predictive home (Mercedes "Zero Layer" style) | Cut | Needs a usage model; no evidence of value; a wrong suggestion costs attention (other-launchers risks). |
| Split-screen and two-app view | Cut, except the REQ-SYS-131 best-effort action | Only route is an accessibility service with manufacturer-dependent results (other-launchers 5, pattern to avoid 8). The standard best-effort request stays (REQ-SYS-131). How the centre slot hosts an app is undecided (REQ-UX-150, spike #296). |
| Seek by dragging while moving | Cut | Precise drag is forbidden (DS-24). Seek bar is display-only while restricted. |
| Screen-off or standby clock | Deferred | Needs the vendor brightness and screen API (HW-04), unverified; a black window on an LCD does not remove the backlight. Evidence of demand: other-launchers 11. |
| In-call compact UI and call-over-navigation behaviour | Deferred | Call ownership on MCU units is not researched (_gap-check, phone and contacts). |
| Heads-up notification surface in the launcher | Deferred | Depends on notification access, unavailable on low-RAM units up to Android 10 (driver-ux 3.5). Rules DS-40..DS-46 apply when it is specified. |
| Passenger override that lasts beyond the current drive | Cut | The override of REQ-UX-032 ends where REQ-SYS-124 ends it (next Parked state or start path); a persistent unlock defeats the purpose of blocking. |
| Own voice assistant UI | Cut | Only the system assistant is launched (REQ-UX-022); a custom assistant is a feature of its own with no evidence. |
| Haptic or tap sounds | Cut | No evidence; sound must be mutable and head-unit audio paths are vendor-specific. |
| Full TalkBack support and voice-only operation | Deferred | No evidence that drivers use a screen reader on a head unit; content labels are kept (REQ-UX-200). |
| Third "dark day" theme | Deferred | Needs the sunlight test (open question 4). |
| OLED burn-in shifting | Cut | Head-unit panels are not researched; no evidence of the problem. |
| Icon packs and theme marketplace | Deferred | CORE-04 and PLUG-05 belong to the plugin spec; the token rules here bound what a theme may change. |
| Theme editor with free color pickers | Cut | A free picker would bypass the contrast rule (REQ-UX-007) and the single accent. |
