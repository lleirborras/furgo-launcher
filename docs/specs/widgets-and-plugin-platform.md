# Widgets and plugin platform: widget host, slots, built-in widgets

Status: draft
Catalog ref: WID-01, WID-09, PLUG-03 (see "Catalog notes" below for a wording conflict in PLUG-03)
Hardware: GPS for the speed widget (REQ-PLUG-043, through the provider in `widgets-and-plugin-platform-data-providers.md`); none for the rest of this file.

Related specs in this group:
- `widgets-and-plugin-platform-sdk.md`: plugin types, manifest, discovery, versioning, permissions, lifecycle, isolation, IPC security.
- `widgets-and-plugin-platform-data-providers.md`: signal contract for OBD, CAN, GPS and simulated providers, broker, staleness.

Citation keys used below: `PWA` = `docs/research/plugin-and-widget-architecture.md` (finding numbers F1 to F38, sections 4 to 7); `CWG` = `docs/research/carwebguru.md`; `AGAMA` = `docs/research/agama.md`; `APH` = `docs/research/android-platform-headunits.md`; `OBD` = `docs/research/obd2.md`; `DUX` = `docs/research/driver-ux-and-safety.md`; `UPP` = `docs/research/user-pain-points.md`; `GAP` = `docs/research/_gap-check.md`; `PERF` = `docs/research/performance-low-end-android.md`. None of the research is hands-on.

## Goal

The driver sees live, glanceable information on home (time, speed, vehicle values, media and navigation from other specs) without home ever stalling, going blank, or crashing because of a widget. The installer or owner can place the widgets they already use (standard Android AppWidgets) next to launcher-drawn widgets, and gets a clear message, not an empty box, when a widget cannot work on this unit. Widgets are arranged while parked; while driving the driver only reads them or taps one large target.

## Requirements

### Home never waits on widgets

- REQ-PLUG-001 (MUST): The first home frame draws every widget area from the launcher's cached last state or from a placeholder; no widget binding, inflation, plugin call or data load happens before the first frame.
  - Acceptance: With a test widget provider and a test plugin that each block for 5 s on bind, cold start shows home with placeholders in those areas and the app grid accepts a tap before either returns (instrumented test on emulator; StrictMode reports no widget work on the main thread before first frame).
  - Source: NFR-PERF-007, NFR-PERF-009; PWA 4.5; UPP idea 4 ("home screen that never waits").
- REQ-PLUG-002 (MUST): The launcher persists each widget instance (kind, position, size, configuration, AppWidget ID where applicable) itself and restores the full layout after a cold boot, a launcher process kill, or a unit wake, without waiting for any provider.
  - Acceptance: Place one built-in widget, one AppWidget and one plugin widget; kill the launcher process and also reboot the emulator; layout is identical on return and each area shows its last state or a placeholder until rebind completes.
  - Source: PWA F3 (host must persist size and position per ID), F36 (widgets lost after car was off, web), PWA idea 8; APH section 4 (vendor sleep kills processes).
- REQ-PLUG-003 (MUST): Every widget area is always in exactly one visible state: live, stale (with the age of the value), or unavailable (with a short plain-language reason and, where one exists, one action such as "Grant access" or "Open plugin setup"). A widget area is never blank and never raises a dialog on home.
  - Acceptance: Using the simulated provider and a fake AppWidget provider, force each state (live, stale, provider dead, permission missing, plugin removed, bind refused); a screenshot of each shows the expected state text and no dialog.
  - Source: OBD idea 7 (stale-data honesty) and idea 6 (no error dialog while driving); PWA F14, F16 (compatibility state with a reason); AGAMA idea 3 (clear "not supported" state instead of an empty widget).
- REQ-PLUG-004 (MUST): After every return to the foreground (wake, return from another app), the launcher re-checks each widget's binding and rebinds dead ones in the background without user action.
  - Acceptance: Kill the process of a hosted AppWidget provider and of a plugin provider while another app is in front; on return to home both areas show stale or placeholder state first, then live state again without any tap.
  - Source: APH idea 2 ("correct state after every wake, not only after boot") and section 4; PWA 4.5 (rebind with back-off).

### Standard Android AppWidgets

- REQ-PLUG-010 (MUST): The launcher detects `FEATURE_APP_WIDGETS` at run time. When it is absent, AppWidgets are not offered in the widget picker, the reason is shown once in the picker and in the plugin manager, and built-in and plugin widgets work unchanged.
  - Acceptance: With the feature reported absent (test double for the capability check), the picker lists no AppWidgets, shows the reason text, and still lists built-in and plugin widgets; with the feature present, AppWidgets are listed.
  - Source: APH 5.1 (official: AppWidgetManager requires the feature). Which head-unit firmwares lack it: no source found (APH 5.5, GAP).
- REQ-PLUG-011 (MUST): Adding an AppWidget allocates a widget ID, tries silent binding, and when binding is not allowed shows the system bind prompt; if the user refuses or the prompt never appears, the ID is deleted and the area shows "Widget access not granted" with a retry action.
  - Acceptance: On an emulator, add a widget with binding not pre-granted: the system prompt appears; choosing deny leaves no allocated ID (checked through the host's ID list) and shows the retry state; choosing allow binds the widget.
  - Source: PWA F3, F4 (official); APH 5.2 (official); PWA F37 (web: a user never saw the prompt).
- REQ-PLUG-012 (SHOULD): The first-run flow offers the widget-access grant once, with the advice to choose "always allow", so later widget additions do not fail silently.
  - Acceptance: On a clean install, first run reaches a widget-access step; after "always allow" is chosen, adding a second AppWidget shows no system prompt.
  - Source: PWA idea 9; F4 (official), F37 (web). First-run flow ownership: open question 4.
- REQ-PLUG-013 (MUST): When an AppWidget requires a configuration activity, the launcher starts it and treats cancel, failure, or no return as a normal outcome: the ID is deleted and the area reverts to its previous content.
  - Acceptance: With a fake provider whose configuration activity returns cancel, and one that finishes without a result, both leave no allocated ID and no half-added widget on home.
  - Source: PWA F3 (official: host must handle a configuration activity that never returns or fails).
- REQ-PLUG-014 (MUST): An exception while applying, laying out or drawing a hosted AppWidget's views replaces only that widget with an error state naming the provider app; home keeps running and other widgets are unaffected. The mechanism is pending ADR-0001 (see "Isolation options").
  - Acceptance: Fault-injection test on the CI emulator (API 29): a fake provider sends views that throw during apply; home stays in the foreground with the same process ID, the area shows the error state with the provider name, and a neighbouring widget still updates.
  - Source: PWA F10 (AOSP main branch catches these errors; behaviour on Android 9 to 13 not checked); UPP idea 6 (crash containment).
- REQ-PLUG-015 (SHOULD): The launcher limits the image memory a single hosted AppWidget can occupy and shows "Widget too large for this unit" instead of rendering it when the limit is exceeded. The limit value is proposed by the architect from measurements; feasibility on Android 9 to 13 is pending a spike.
  - Acceptance: With a fake provider that sends an image above the configured limit, the area shows the "too large" state and launcher heap grows by less than the configured limit (heap dump comparison on emulator).
  - Source: PWA F2, F7 (official: widget bitmaps live in the launcher process; the only platform cap is on Android 17), PWA risk "RemoteViews memory lands in the launcher"; APH 5.4 (Android Go reduces remote view image size).
- REQ-PLUG-016 (SHOULD): Hosted AppWidgets get a per-widget driving-state treatment (shown, dimmed and not touchable, or hidden) chosen by the user, because the launcher cannot control their text size, contrast or targets. While restricted, the allowed treatments are the cover tile or dimmed-and-not-touchable, or hidden; "shown" is not allowed until the plugin spec defines how a driving-use claim is verified (REQ-UX-027, REQ-UX-147). The default treatment is an open question.
  - Acceptance: With the driving-state input simulated as "moving", each of the allowed treatments is applied to a test AppWidget as configured, and "shown" is not offered; with "parked", the widget is shown normally.
  - Source: DUX section 5 (launcher controls only size and shown/dimmed/covered for AppWidgets; phone widgets usually fail DS-01 and DS-04). Driving-state input is owned by another spec (see Dependencies).

### Placement and editing

- REQ-PLUG-020 (MUST): One widget picker lists all available widgets grouped by source (built-in, plugin, Android widget), and marks entries that cannot work on this unit with the reason instead of hiding them silently (except when the whole AppWidget feature is absent, per REQ-PLUG-010).
  - Acceptance: With one built-in widget, one compatible plugin widget, one incompatible plugin widget and one AppWidget installed, the picker shows four entries in three groups and the incompatible one carries its reason and cannot be added.
  - Source: PWA idea 10 (plugin manager with compatibility), F16 (compatibility state); CWG section 3 (a slot can hold shortcuts, info blocks, visualisations, player commands, AppWidgets).
- REQ-PLUG-021 (MUST): Adding, removing, moving, resizing or configuring widgets is possible only while the driving-state input reports parked; while moving, the edit entry point shows a short "available when parked" message.
  - Acceptance: With the driving-state input simulated as "moving", long-press on a widget and the edit entry point both show the message and change nothing; with "parked", editing works.
  - Source: DUX idea 8 and rule DS-28 (parked-only editing). If no driving-state source exists on a unit, behaviour is open question 2.
- REQ-PLUG-022 (MUST): A placed widget is touchable only through targets that meet NFR-UX-004 and the design token sizes; a widget area that has no interactive content is not a touch target. In a multi-state slot the cycle action of REQ-PLUG-030 is a visible control (for example page dots with a Tier D tap area); the rest of the slot follows the shown member's own action, so no invisible area changes what the slot shows.
  - Acceptance: Layout inspection of each built-in widget and of a multi-state slot shows every touch target at or above the token minimum; taps on non-interactive areas of a single-state widget do nothing; in a multi-state slot only a tap on the visible cycle control changes the shown member.
  - Source: NFR-UX-004; DUX section 5 (launcher can guarantee targets only for content it draws). The target size number itself is contested (GAP contradiction "touch target size") and owned by non-functional.md.

### Multi-state slot (one slot, several views)

- REQ-PLUG-030 (SHOULD): A widget area can hold an ordered list of two or more widgets (a multi-state slot); one tap on the slot's cycle target shows the next widget, and only one widget is visible at a time.
  - Acceptance: A slot configured with clock, speed and a vehicle-value widget cycles in that order on each tap of the cycle target and wraps from the last to the first.
  - Source: CWG section 3 (official: multiwidgets cycle through modes on a single tap); AGAMA section 2 (central widget shows one view at a time) and CWG idea 3.
- REQ-PLUG-031 (SHOULD): A multi-state slot can run in automatic mode: it shows the highest-priority member whose source currently reports active content (for example navigation guidance active, media playing), with a user-ordered priority list. While the UI is restricted (REQ-UX-024), the only automatic switches are on guidance start and guidance end; other source changes (for example media starting) take effect when the state is no longer restricted. The rule set is a hypothesis: neither competitor documents its rules.
  - Acceptance: With simulated sources while parked, a slot ordered [navigation, media, clock] shows clock when nothing is active, media when media starts, and navigation when guidance starts while media plays; it returns to media when guidance ends. While restricted, starting media leaves the slot on clock, and starting guidance switches it to navigation.
  - Source: CWG section 3 (official: Multiwidget 2.0 automatic mode switches by priority, rules undocumented); AGAMA section 3 and idea 5 (official: auto widget switches on external events, event list undocumented).
- REQ-PLUG-032 (SHOULD): Automatic switching never changes the visible member more often than a minimum dwell time, and a manual tap suspends automatic mode for a hold period before it resumes. Both values are proposed by the designer and architect, not set here.
  - Acceptance: With dwell and hold set to test values, toggling a simulated source faster than the dwell time causes at most one switch per dwell period; after a manual tap no automatic switch happens until the hold period has passed.
  - Source: Hypothesis. Reasoning: content that changes on its own competes for glances (DUX idea 10 and section 3 on motion while driving); flapping between two active sources would defeat the glanceability goal (NFR-UX-005).

### Built-in widgets

Built-in widgets are drawn by the launcher from design tokens. Now-playing (MED-01) and next-turn navigation (NAV-02) widgets are owned by the media and navigation specs; they use the slot, state and multi-state rules in this file.

- REQ-PLUG-040 (SHOULD): A built-in clock and date widget shows local time and date, follows the system 12/24-hour setting, and works with no network. It is user-added and not part of the default Home templates (REQ-UX-103), because the status strip already shows the time.
  - Acceptance: With network disabled and the system set to 12-hour and then 24-hour format, the widget shows the correct time format and date within one minute of a time change.
  - Source: Catalog WID-01; CWG section 2 (clock, date widgets); UPP idea 10 (fully offline operation on home).
- REQ-PLUG-041 (MUST): A built-in signal widget displays any numeric signal from the data broker as a numeric tile or a gauge, using the signal's label, unit, range and warning zones from its metadata, with user override of range and zones and an option to hide the digital value on gauges.
  - Acceptance: Bound to a simulated coolant-temperature signal with range 40 to 130 and a warning zone above 105, the gauge shows the value with unit, turns to the warning style above 105, and follows a user-set range override; the same widget bound to a speed signal shows speed in the user's display unit.
  - Source: CWG section 3 (official: gauges with colour zones, min/max/step, rounding, option to hide the digital value) and CWG idea 4; PWA 4.1 Tier 1 and idea 1; OBD 4.1 ("signals, not PIDs").
- REQ-PLUG-042 (MUST): The signal widget shows the stale and unavailable states of REQ-PLUG-003 using the sample quality from the broker, and never shows an interpolated or invented value.
  - Acceptance: Simulated provider stops sending: the widget dims the last value and shows its age after the stale threshold; provider reports "source offline": the widget shows the reason; no frame shows a value the provider did not send.
  - Source: OBD idea 7 and 3.6 item 8 (some apps interpolate values).
- REQ-PLUG-043 (MUST): A built-in speed widget shows the `vehicle.speed` signal in large type in the user's unit, from whichever source the user selected (see the data-provider spec).
  - Acceptance: With the GPS provider fed by an emulator mock location moving at a known speed, the widget shows that speed in km/h and in mph after the unit setting changes; with no fix it shows the unavailable state "No GPS fix".
  - Source: Catalog WID-02; AGAMA section 3 (GPS speedometer, OBD as alternative); CWG section 6 (setting to use OBD speed instead of GPS speed).

## Isolation options for AppWidgets (decision for the architect, ADR-0001)

The contradiction (GAP, "Plugin isolation versus widgets"): NFR-EXT-003 and PWA 4.5 require that no plugin code runs in the launcher process, but standard AppWidgets inflate the provider's RemoteViews and hold their bitmaps inside the host (launcher) process (PWA F2, F7, official). ADR-0001 item 1 states the opposite ("rendering happens in the provider's process"), and catalog row PLUG-03 asks for "rendering outside launcher process". Both are contradicted by PWA F2. The requirements above are written so that they hold under any option; only REQ-PLUG-014 and REQ-PLUG-015 depend on the mechanism.

What is and is not code: RemoteViews carry no provider code; only a fixed set of framework views is inflated (PWA F1). The risk is therefore not third-party code execution but (a) exceptions in framework inflation or drawing, (b) memory from large images, and (c) main-thread time spent inflating heavy layouts.

| Option | What it means | Evidence for | Evidence against or unknown |
|---|---|---|---|
| A. In-process host with containment | Launcher hosts AppWidgets in its own process; catches apply/draw errors per widget; caps image bytes per widget; inflates off the main thread where the framework allows | AOSP main `AppWidgetHostView` catches RuntimeExceptions and supports an inflation executor (PWA F10); simplest; works on every API level the unit has | F10 is unverified on Android 9 to 13; out-of-memory and main-thread stalls are not contained by catching exceptions; image memory counts against NFR-PERF-005 (PWA F7, risk list) |
| B. Host process plus surface embedding | A separate launcher-owned process hosts AppWidgets and hands each one to home as an embedded surface | `SurfaceControlViewHost` embeds another process's views (PWA F12, official) | API 30+ only, so absent on the Android 9 and 10 budget units (PWA F12, 4.2); memory and compositing cost on head units unmeasured; a second process is a second memory footprint on 1 GB units (GAP "OBD provider placement" makes the same point for providers); whether an AppWidgetHost in a secondary process works this way is an inference, unverified |
| C. Launcher-rendered widgets only on weak units | AppWidgets are not offered at the Low performance level or on units without the feature; Tier 1 widgets only | Tier 1 is the only tier that guarantees frame rate and token theming (PWA 4.1); CWG itself does not guarantee AppWidget display (CWG section 3, official) | Users lose widgets they already own (PWA idea 3); Low level contents are undecided (NFR-PERF-010) |
| D. Documented exception | AppWidgets are declared an accepted exception to NFR-EXT-003, opt-in per widget, with the per-widget error state and memory limit | Matches how phone launchers work (PWA F2) | Weakens the isolation pillar; needs explicit wording in non-functional.md (architect) |

Options are not exclusive (for example A everywhere, plus B on API 30+). A spike on the CI emulator at API 29 and on one real unit is needed before the decision: draft D-PLUG-02.

## Dependencies on other specs

- Driving-state input (parked, stopped, moving): owned by the core/driver-safety spec (catalog CORE-09). Its signal source on a unit without vendor access is unresolved (GAP, "Wheel-key and ACC handling"). REQ-PLUG-016, REQ-PLUG-021 and REQ-PLUG-031 consume it and must be testable with a simulated input.
- Performance level (NFR-PERF-010, SYS-05): may cap the number of live widgets and their update rates (PERF idea 10). Level contents are undefined until measured; nothing here assumes them.
- Now-playing and navigation widgets: media and navigation specs. Their data path through notification access is contested on low-RAM Android 10 and below (GAP, "Notification access as the main data path").
- First-run flow: no owner yet (GAP, "Onboarding and first-run flow").

## Out of scope

- Home layout grid, page model and visual design of widgets (home-screen spec and designer).
- Plugin contracts, permissions and security (see `widgets-and-plugin-platform-sdk.md`).
- Signal definitions, broker and providers (see `widgets-and-plugin-platform-data-providers.md`).
- Status indicators (WID-06), weather (WID-07), compass (WID-03): see "Cut or deferred".

## Open questions

1. Which isolation option (A to D above) does ADR-0001 adopt, per API level?
2. When a unit has no driving-state source at all, is editing always allowed, or gated by a parking-brake or speed input the unit may not have?
3. Default driving-state treatment for third-party AppWidgets (REQ-PLUG-016): shown, dimmed, or hidden?
4. Who owns the first-run flow that includes the widget-access grant (REQ-PLUG-012)?
5. Does the widget-bind grant survive sleep and reboot on target units (PWA open question 3)? Needs a device.
6. Which head-unit firmwares lack `FEATURE_APP_WIDGETS` (APH 5.5)? Needs device data from the user.

## Assumptions

- Head units run Android 8.1 to 13 in practice, often reporting a false version (GAP, "Recommend button versus spoofed specs"; APH 11.5). Unverified per unit.
- Third-party AppWidgets are phone designs and will often fail in-car legibility rules (DUX section 5, derived).
- Some third-party widgets degrade on non-system launchers (APH 5.3, web, Spotify forum). Not verified on a unit.
- CarWebGuru hosts AppWidgets in slots (CWG section 3, official). Whether AGAMA hosts AppWidgets: no source found (AGAMA section 3); this spec does not rely on AGAMA for AppWidget behaviour.

## Catalog notes (for the catalog owner; not edited here)

- PLUG-03 wording "rendering outside launcher process" is contradicted by PWA F2; proposed wording: "AppWidget-compatible widget host with per-widget failure containment (mechanism per ADR-0001)".
- WID-09, PLUG-03 and WID-01 are covered by this file; proposed status draft.
- New rows proposed: multi-state slot with automatic priority (CWG, AGAMA), generic signal widget (CWG).

## Cut or deferred

What the user asked for versus what competitors do: the owner asked for a widget host, a useful built-in set, slots, multi-widgets and auto-priority, and a plugin platform ready for OBD and CAN. Competitor behaviours considered are labelled with their source. Each item below failed the "would a driver or installer notice and care" test, rests on unverifiable evidence, or is postponed.

- Cut: animated or 3D car-model widgets and "Supercar" style multiwidget variants (CWG section 3 and 4). Vanity: no driver task depends on them, CWG needed a device compatibility gate for 3D (CWG section 4), and moving decorative content is restricted while driving (DUX idea 10).
- Cut: script widget (CWG 3.7.1). Language, sandbox and capabilities have no source (CWG section 3, gaps); an in-launcher script engine also conflicts with NFR-EXT-003.
- Cut: time-based automatic widget switching (AGAMA 5.1.1). No driver need identified beyond event-based switching (REQ-PLUG-031); rule set undocumented.
- Cut: widget overlap and sub-grid placement (PWA F24, web snippets about phone launchers). No car-launcher evidence and it works against large targets.
- Deferred: out-of-process free-form plugin surfaces (PWA Tier 3, F12). API 30+ only and unmeasured on head units; revisit after D-PLUG-02.
- Deferred: built-in weather widget (catalog WID-07, AGAMA idea 12). Needs a network provider, API key and licensing decision that no research covers; better delivered as a data-provider plus widget-pack plugin. Offline behaviour (hide or show age) is the lesson to keep.
- Deferred: compass widget (WID-03). Needs a magnetometer that head units may not have; no source on head-unit sensors.
- Deferred to the home-screen or system spec: status indicators (WID-06). AGAMA shows them in a top bar, not as a widget (AGAMA section 2).
- Deferred to the data-provider plugin work: Torque Pro bridge provider (PWA idea 12, OBD 4.x). `ITorqueService.aidl` was not read (PWA section 8); feasibility unverified.
- Deferred: third-party theme marketplace and paid themes (CWG section 4). Business decision (catalog SYS-03), not a platform requirement.
