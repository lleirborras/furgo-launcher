# Design language: accessibility, localization, RTL, units and formats

Status: draft
Catalog ref: CORE-02, CORE-06, WID-01, WID-02, WID-04, WID-08 (formatting only); NFR-UX-003..005
Hardware: none. Directional keys or a rotary knob are assumed on some units (unverified).

Defines requirements REQ-UX-200..224. The research has almost no coverage of these topics: the gap check says "locali" returns zero hits, accessibility appears only as the AccessibilityService permission issue, and units and number formats are not covered (`docs/research/_gap-check.md`, "Topics not covered"). Every requirement here is therefore labelled either "Evidence" with a source or "Hypothesis" with the reasoning. A hypothesis is not a finding; the analyst may cut it.

## Goal

A driver with a different language, script, reading direction, or unit system reads the same glanceable screens, and a driver with a worn touch panel, a rotary knob, or reduced color vision can still operate them. The competitors' large user bases are Russian-speaking and Chinese-speaking according to the sources cited by the research (RuStore, drive2.ru, ichip.ru and 4PDA in user-pain-points; Chinese vendors in performance 3.9), so Cyrillic and CJK rendering are day-one concerns, not polish.

## Requirements

### Accessibility

- REQ-UX-200 (MUST): Every interactive node has an accessible name, and every non-text status icon has a text description. Labels use the same strings as the visible text where one exists.
  - Acceptance: a UI test traverses each screen and fails when an interactive node has no accessible name; a lint or scan check lists icons without descriptions.
  - Evidence: hypothesis (platform baseline); the research covers accessibility only as the AccessibilityService permission issue (_gap-check). It also supports automated testing and voice control later.
- REQ-UX-201 (MUST): State is never shown by color alone. Errors, warnings, selected, muted, and disabled states each add an icon or a text change.
  - Acceptance: a review checklist item per component and a unit test of the state-to-visual mapping show that each state differs from the default in more than color.
  - Evidence: WCAG 2.1 is cited for contrast in driver-ux 3.7; "use of color" is not quoted there, so this is a hypothesis from general WCAG practice. Reason: cabin light changes washed-out colors in sun (driver-ux 3.6).
- REQ-UX-202 (SHOULD): Every interactive element is reachable and operable with directional keys and an enter key, in a visible and logical focus order, with a focus indicator of at least 3:1 contrast and at least 2 dp thick.
  - Acceptance: an instrumented test moves focus through Home, drawer, quick settings and settings using only key events and activates each control; the focus indicator contrast is checked by the REQ-UX-007 token test.
  - Evidence: hypothesis. Rotary knobs or key pads exist on some units; wheel-key delivery to a launcher is untested (canbus-and-mcu, _gap-check). Costs little when built in from the first slice and is expensive to retrofit.
- REQ-UX-203 (SHOULD): The layout survives the system font scale up to 1.3 without clipped text or targets below the tier minimum. Text that does not fit is truncated with an ellipsis (REQ-UX-006) and the target grows.
  - Acceptance: a test at font scale 1.3 at the reference window sizes finds no clipped text node and all targets at or above the tier minimum.
  - Evidence: hypothesis; unit font scale defaults are not researched. Tied to REQ-UX-029 (Display size).

### Localization

- REQ-UX-210 (MUST): All user-visible text comes from string resources with plurals and placeholders. No sentence is built by concatenating fragments, and no text is baked into images.
  - Acceptance: a lint or scan test finds no hardcoded user-visible string and no string-building pattern across fragments in UI code; a pseudo-locale run shows every string transformed.
  - Evidence: hypothesis (the research has no localization coverage). One open-source launcher's issue list asks for language selection (user-pain-points, positive signals).
- REQ-UX-211 (MUST): Layouts tolerate 40% longer text than English without clipping a target or overlapping a neighbor: labels are one line with ellipsis, buttons size to the label within the tier minimum, and two-line text is limited to cards that reserve the height.
  - Acceptance: a test with a pseudo-locale expanded by 40% at the reference window sizes finds no overlapping bounds and no label cut other than by ellipsis.
  - Evidence: hypothesis. The 40% figure is a common planning value, not a researched one; Russian and German strings often exceed English by that amount.
- REQ-UX-212 (MUST): Text uses the system font only. The launcher bundles no font. Latin, Cyrillic, Greek and CJK strings render without missing-glyph boxes using the system's fallback fonts. Numerals for clock and speed use tabular figures where the system font offers them. Arabic and Hebrew glyph coverage is REQ-UX-216.
  - Acceptance: an emulator screenshot test of the label component with sample strings in ru, el, zh-CN and ja shows no missing-glyph box (verified by a glyph-coverage check, not by eye); the APK contains no font file.
  - Evidence: hypothesis; NFR-PERF-008 (APK 15 MB) is the reason not to bundle fonts; _gap-check lists "fonts for CJK/Cyrillic/Arabic" as missing research and names Russian- and Chinese-speaking users as the only market hint. Whether head-unit firmware ships CJK fallback fonts is `unverified` and needs a unit test.
- REQ-UX-213 (MUST): All screens are laid out with start and end, never left and right, so that a right-to-left locale can be added without rework. The driver-side setting (REQ-UX-109) is independent and decides only where the Media slot (and the side rail on compact windows) sits.
  - Acceptance: a scan test finds no left or right layout attribute or alignment in UI sources outside the documented exceptions (media transport order, REQ-UX-214).
  - Evidence: hypothesis (the research has no RTL coverage; _gap-check). The driver-side evidence is driver-ux section 6 item 12. Mirroring tests moved to REQ-UX-216 (SHOULD) on 2026-11-30: no market or owner decision names an RTL locale.
- REQ-UX-216 (SHOULD): Under a right-to-left locale all screens mirror, and Arabic and Hebrew strings render without missing-glyph boxes. This becomes MUST when the owner or a market decision names an RTL locale.
  - Acceptance: a UI test under an RTL pseudo-locale finds mirrored order for lists, back control, and dock; four combinations of RTL and driver side place the Media slot as listed in `docs/specs/design/screens.md` section 11; the glyph-coverage check of REQ-UX-212 passes for ar and he sample strings.
  - Evidence: hypothesis (the research has no RTL coverage; _gap-check names Russian- and Chinese-speaking users, neither of which is RTL). Whether head-unit firmware ships Arabic fallback fonts is `unverified`.
- REQ-UX-214 (SHOULD): Media transport controls (previous, play or pause, next) and the progress bar keep a left-to-right order in RTL locales; their icons and labels do not mirror.
  - Acceptance: an RTL UI test finds previous left of play and next right of play.
  - Evidence: hypothesis. This follows common Material guidance for transport controls, which the research did not read; the architect or a native-speaker review may reverse it.
- REQ-UX-215 (SHOULD, deferred): A language setting offers every shipped language independently of the system language and applies without a reboot. Deferred on 2026-11-30 to match `shell-and-first-run.md` (Cut or deferred: in-app language switch): localization was not researched (_gap-check) and the architect has not chosen a mechanism. It is not part of first-run setup until it is re-entered.
  - Acceptance: once re-entered, a test sets a language different from the system locale and finds the resolved strings and layout direction change; the setting is present in Settings > Language and region.
  - Evidence: user-pain-points positive signals (an open request for language selection in one open-source launcher); performance 3.9 (units are sold with wrong system settings; the system language on a unit may not be changeable by the owner, `unverified`). The mechanism is the architect's.

### Units and formats

- REQ-UX-220 (MUST): Settings > Vehicle and units sets units separately for speed and distance (km/h and km, or mph and miles), temperature (degrees C or F), pressure (kPa, bar or psi), and fuel economy (L/100 km, km/L, mpg US, mpg UK). Defaults come from the system region by the table below; the user can override. Changing a unit changes all widgets at once. Default table (hypothesis, no source): region US gives mph, miles, degrees F, psi, mpg US; region GB gives mph, miles, degrees C, psi, mpg UK; every other region gives km/h, km, degrees C, bar, L/100 km. The table is data and the owner may edit it.
  - Acceptance: a test sets regions US, GB, DE and RU and finds the table's defaults; changing a unit updates a fake speedometer, trip and pressure widget in the same frame.
  - Evidence: hypothesis with this reasoning: the speedometer is a MUST (WID-02) and a driver who sees mph on the head unit and km/h on the instrument cluster misreads speed. The research has no unit coverage (_gap-check). REQ-VEH-005 already says display conversion is a user setting.
- REQ-UX-221 (MUST): Signal values reach the UI in canonical units and only the UI formatting layer converts them. Plugins and widgets never convert units themselves.
  - Acceptance: a scan test finds unit conversion constants only inside the formatting module; a conversion table test (speed, distance, temperature, pressure, consumption) passes with round-trip errors under 0.01%.
  - Evidence: REQ-VEH-001 and REQ-VEH-005 (canonical unit per quantity); conversion factors are standard constants.
- REQ-UX-222 (MUST): Speed is shown as a whole number, distance with one decimal, temperature as a whole number, and consumption with one decimal. A value that is stale, unsupported or missing shows "--" with its unit, never zero.
  - Acceptance: table-driven JVM tests of the formatter for each quantity, locale (en-US, ru-RU, de-DE, ar-EG) and edge input (negative, NaN, stale) return the strings in the test table.
  - Evidence: hypothesis (precision chosen for glance reading). The "--" rule follows REQ-VEH-031 (no alert from stale or unsupported values). Whether a speed under 3 km/h is shown as 0 is a smoothing decision in the vehicle spec; Dash Car Launcher shows 0 under 3 km/h and "--" after 5 s with no fix (other-launchers idea 22, `official`).
- REQ-UX-223 (SHOULD): Clock and date follow the system 12 or 24 hour setting and date order, with a launcher override. Home shows hours and minutes only, no seconds.
  - Acceptance: tests with a 12 hour and a 24 hour setting, and with a launcher override, return the expected strings for 00:05, 12:00 and 23:59 in en-US and ru-RU; no seconds field exists in the home clock.
  - Evidence: WID-01 (SHOULD) and the status-strip clock (WID-06, MUST); REQ-UX-015 (no content updating faster than once per second; seconds would update at 1 Hz and add idle work, NFR-PERF-006). The format default is a hypothesis.
- REQ-UX-224 (MUST): Numbers use the locale's decimal separator and grouping; digits follow the locale's default numerals. The formatter is a single shared component.
  - Acceptance: JVM tests with locales en-US, de-DE, ru-RU, fr-FR and ar-EG assert the expected separators and digit set for the same value, labelled "JVM only"; the same values are checked on the reference unit in the T-083 checklist, because Android formats with its own ICU and CLDR data; the component is the only number-formatting call site in a scan.
  - Evidence: hypothesis (no research). Arabic-Indic digits for ar-EG are the platform default for that locale; a test pins what the platform returns so a change is noticed.

## Out of scope

- Translation workflow, string review process, and which languages ship first (analyst and owner).
- Full screen-reader and voice-only operation (deferred, see design-language.md).
- Time zone and daylight saving behavior of the clock widget (widget spec).
- Colorblind palettes (the single-accent palette plus REQ-UX-201 is the v1 answer; no evidence of a need beyond it).

## Open questions

1. Which languages ship in v1? Russian and Chinese are the only languages the research implies; the owner decides.
2. Do the reference units ship CJK and Arabic fallback fonts? Needs a hands-on check (REQ-UX-212).
3. Per-app language mechanism and minSdk interact; architect.
4. Whether units provide directional keys or a knob; needs a hands-on check.

## Assumptions (with source or "unverified")

- The Android platform provides locale-aware formatting and RTL layout support for the toolkit the architect picks (general platform knowledge, not sourced in the research).
- Russian and Chinese user bases: inferred from the sources the research used (RuStore, drive2.ru, ichip.ru, 4PDA, Chinese vendors); not a market study.
- 40% expansion, one-decimal precision, and the default units by region are hypotheses.
