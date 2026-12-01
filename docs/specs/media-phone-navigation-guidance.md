# Navigation: app handoff, guidance mini widget and split view

Status: draft   (transitions and owners: see PLAN.md)
Catalog ref: NAV-01 (launch navigation app), NAV-02 (navigation mini widget; proposed COULD → SHOULD), proposed NAV-04 (split view). NAV-03 is proposed for cut. Main file of this domain: `docs/specs/media-phone-navigation.md` (driving-state rule, proposed decisions and catalog changes).
Hardware: none for handoff (GPS belongs to the navigation app). Guidance widget: notification access, unavailable on low-RAM units up to Android 10. Split view: firmware multi-window support.

## Goal

The navigation app the driver uses is one tap from home and comes back with the route intact. While the driver is on the home screen (for example to change music), the next turn stays visible in a small widget. On units that allow it, navigation and the launcher can share the screen. The launcher never draws its own map.

## Evidence position

- AGAMA and CarWebGuru both show turn guidance by reading the navigation app's notification through a notification listener: AGAMA names Google Maps, Sygic, Yandex Navigator, 2GIS and Yango (agama.md section 3, vendor manual 4.12 and changelog); CarWebGuru names Google Maps, Yandex Maps and Yandex Navigator and lets the user correct the field mapping (carwebguru.md section 2, vendor FAQ and changelog 3.5.5). Both are vendor claims, not tested.
- Waze does not render in AGAMA's widget (agama.md section 3, web source that says it is not hands-on).
- CarWebGuru's hints fail where the unit maker removed notification classes (carwebguru.md section 9, vendor statement). AGAMA had to refresh and drop navigators in 5.1.1 (agama.md Risks).
- The content and layout of any navigation app's guidance notification is not documented in docs/research. No field names, icon formats or update rates are asserted in this spec; they come from fixtures captured in spike D-MEDIA-29.
- Navigation intent and deep-link handoff, home/work shortcuts and speed limits were not researched (_gap-check.md, "Navigation and maps handoff").
- Split view: `FLAG_ACTIVITY_LAUNCH_ADJACENT` is best effort, enters split from full screen only from Android 12L, and makers can override multi-window behaviour; Android Go disables split-screen (android-platform-headunits.md 7.1, 8.2; radio-integrations.md section 14, official). No source confirms it works on FYT, MTC or TopWay firmware (radio-integrations.md section 14). Since Android 8, pressing Home in split-screen resizes the launcher into a pane (android-platform-headunits.md 8.1, official).

## Requirements

### Navigation app handoff

- REQ-NAV-001 (MUST): The home navigation tile opens the navigation app chosen under REQ-CORE-044 in one tap; when none is chosen the tile shows "choose navigation app", which opens that chooser only when the driving policy of REQ-SYS-123 allows setup actions.
  - Acceptance: Robolectric test: with a chosen fake package the tile produces a launch intent for it; with none chosen the tile shows the choose label; tapping it opens the chooser when a fake policy allows setup and does not when it blocks setup.
  - Evidence: user-pain-points.md rank 8 and carwebguru.md section 10 (a user could not work out how to set or change the navigator, user report); agama.md section 3 (Waze opened by a button, web); other-launchers-and-oem-uis.md section 2 StradaOS (navigator in the factory shortcut row); driver-ux-and-safety.md DS-28.
- REQ-NAV-002 (MUST): When the chosen navigation app is already running, tapping the tile brings its existing task to the front instead of starting a fresh instance, so an active route is not lost.
  - Acceptance: Emulator test with a test "navigation" app that holds a counter in its activity: start it, increment the counter, return home, tap the tile; the counter value is unchanged. A Robolectric test asserts the launch intent uses the same flags as a normal launcher icon tap.
  - Evidence: hypothesis. Reasoning: a relaunch that drops the route is a failure every driver notices; the tile must behave exactly like a launcher icon tap.

### Guidance mini widget

- REQ-NAV-010 (SHOULD): When notification access is granted and the chosen navigation app shows guidance, the guidance widget shows the next manoeuvre icon, the distance to it and the road name taken from that app's guidance notification, and shows one of the states "not connected", "waiting for guidance", "guiding" or "this app does not provide guidance" otherwise.
  - Acceptance: Robolectric test with recorded fixture notifications from D-MEDIA-29: each fixture produces the expected icon, distance and road text; with access not granted the widget shows "not connected" and the access next step from REQ-MEDIA-001; with no guidance notification it shows "waiting for guidance".
  - Hardware: notification access (unavailable on low-RAM units up to Android 10, android-platform-headunits.md 6.2).
  - Evidence: agama.md section 3 and feature idea 4 (navigation widget with an explicit connected state, vendor manual); carwebguru.md section 2 and feature idea 7 (navigation hint widget, vendor FAQ); catalog NAV-02.
- REQ-NAV-011 (SHOULD): Extraction of manoeuvre, distance and road from a navigation app's notification is driven by a versioned per-app rule set separate from code, with a generic rule for apps without a specific rule; a changed notification format is fixed by changing the rule set only.
  - Acceptance: Unit test: a fixture that fails with rule set version N passes after a rule-only change in version N+1, with no change to the extraction code; an app without a rule is handled by the generic rule or reported as "does not provide guidance".
  - Evidence: agama.md Risks (navigator notification formats change; vendor refreshed and dropped navigators in 5.1.1); carwebguru.md section 2 (user-correctable mapping since 3.5.5) and Risks. That a generic rule extracts anything useful is a hypothesis, tested against fixtures.
- REQ-NAV-012 (SHOULD): For a navigation app that provides no usable guidance notification, the widget area shows a plain tile that opens the app, never an empty widget.
  - Acceptance: Robolectric test with a fake navigation app that posts no guidance notification: after the waiting period defined in the state model, the widget shows the open-app tile.
  - Evidence: agama.md section 3 (Waze does not render, a button opens it; web); carwebguru.md section 9 (hints fail on some firmware, vendor statement).
- REQ-NAV-013 (MUST): Guidance text is limited to one line per field and truncated, never auto-scrolled, and the widget redraws at most once per second.
  - Acceptance: Unit test: a 200-character road name renders truncated on one line; feeding 10 updates per second for 5 s produces at most 5 redraws.
  - Evidence: driver-ux-and-safety.md DS-05 (no auto-scroll, 120-character item limit), DS-26 (more than 1 fps counts as video), 3.1 (automatically scrolling text is a per se lock-out).
- REQ-NAV-014 (SHOULD): The widget leaves the "guiding" state within 2 s after the guidance notification is removed, and tapping the widget in any state opens the navigation app as in REQ-NAV-002.
  - Acceptance: Robolectric test: removing the fixture notification moves the widget to "waiting for guidance" within 2 s of simulated time; a tap produces the same intent as the navigation tile.
  - Evidence: hypothesis. Reasoning: a stale arrow after the route ends shows wrong information at a glance; the 2 s value is a starting point for the designer and tester, not a measured budget.
- REQ-NAV-015 (SHOULD): When guidance starts, the home screen's navigation area switches to the guidance widget by itself, and switches back when guidance ends, unless the user has turned this off.
  - Acceptance: Robolectric test with fixtures: guidance start switches the area; guidance end restores the previous content; with the setting off nothing switches.
  - Evidence: agama.md section 3 (central widget switches automatically on external events, vendor manual 4.13); carwebguru.md section 11 and feature idea 3 (multiwidgets switch by priority, vendor help). The layout itself is the home-screen domain's, and the generic slot-switching mechanism is the widget domain's (draft D-PLUG-15, multi-state slot cycling and automatic priority switching); this requirement only fixes the trigger.

### Split view

- REQ-NAV-020 (MUST): The launcher's home layout stays usable when its window is a split-screen pane: at half the screen width and at a third of the screen width it shows at least the media card transport buttons and the guidance widget, with no clipped or overlapping targets.
  - Acceptance: Robolectric or screenshot tests at 1/2 and 1/3 of 1024x600 and 1920x720 widths: the transport buttons and the guidance widget are fully visible and hit targets do not overlap; no other content is required at these sizes.
  - Evidence: content rule on top of REQ-SYS-130 (stability at any window size, system domain); android-platform-headunits.md 8.1 (since Android 8, Home in split-screen resizes the launcher into a pane, official) and 8.3; carwebguru.md section 2 (split-screen support, depends on the unit maker, vendor FAQ); user-pain-points.md "What users ask for" (navigation on the home screen is the most visible request).
- REQ-NAV-021 (SHOULD): An "open navigation beside" action, offered only where the generic gate of REQ-SYS-131 allows it, launches the navigation app in the adjacent split-screen window; the first use on a unit checks whether the launcher ended up in a split pane, and if not the action is hidden on that unit, with a "test again" option in settings.
  - Acceptance: JVM test of the capability store: a failed check hides the action and persists the result; "test again" clears it. Hardware check on the reference unit: record whether adjacent launch works and on which Android version.
  - Hardware: firmware multi-window support. Device class: units on Android 12L or later, or older units where the maker enabled the behaviour; Android Go configurations are excluded (android-platform-headunits.md 7.1, 8.2).
  - Evidence: radio-integrations.md section 14 and feature idea 6 (split as a best-effort action with a capability check); android-platform-headunits.md feature idea 8.

## Out of scope

- A map drawn by the launcher, route guidance inside the launcher, or a minimap (NAV-03): see Cut or deferred.
- Embedding the navigation app's live UI in a home card, or picture-in-picture panes: need system permissions or platform signing (other-launchers-and-oem-uis.md section 4, AOSP CarLauncher manifest; android-platform-headunits.md 8.4).
- Split screen driven by an accessibility service (DuoPanel pattern): accessibility is switched off after wake on several units and is not used in this domain (other-launchers-and-oem-uis.md "Patterns to avoid" 8; android-platform-headunits.md 7.3).
- Starting the navigation app automatically at boot or wake: system domain (autostart chain, agama.md section 5).
- Audio ducking of media under navigation prompts: done by the platform and the navigation app; one report says TopWay radio ignores it (radio-integrations.md section 13). Not a launcher function.

## Open questions

1. Which navigation apps do the user and target drivers use? Fixture capture in D-MEDIA-29 needs that list. Proposed starting set from the evidence: Google Maps, Waze, Sygic, Yandex Navigator, OsmAnd (OsmAnd is a hypothesis; no source in docs/research mentions it).
2. Do guidance notifications from these apps appear on the reference unit at all (carwebguru.md section 9 reports firmware that removed notification classes)?
3. Does adjacent launch work on the reference unit, and does the vendor firmware have its own split mode that conflicts with it (android-platform-headunits.md 8.5, no source)?
4. Navigation deep links (home, work, favourite destinations) and speed-limit display were requested by StradaOS users but not researched. Researcher.

## Assumptions (with source or "unverified")

- Guidance notifications exist and carry manoeuvre, distance and road data for at least Google Maps. Vendor claims only (agama.md, carwebguru.md); unverified until fixtures exist.
- The launcher can tell which app posted a notification and whether it is ongoing. Standard listener behaviour; specific behaviour on target firmware is unverified.
- Driving state is the single state of REQ-SYS-120; "moving" includes Unknown only when REQ-SYS-121 maps it to Moving (main media spec, "Driving state").
- The navigation app is chosen in setup under REQ-CORE-044 (shell spec); this file only defines the tile and the handoff.
- The system file rates the generic "open beside" action (REQ-SYS-131) COULD; this file rates the navigation use SHOULD because navigation plus media is the combination users ask for (user-pain-points.md "What users ask for"). The priority difference is an open product decision.

## Cut or deferred (this file)

| Candidate | Decision | Reason |
|---|---|---|
| Route guidance or minimap inside the launcher (NAV-03, AGAMA claim, Car Launcher Pro, StradaOS) | Cut | Weaker than the driver's navigation app and draws complaints (jumpy minimap, few options) and endless feature requests (speed limits, 3D, street names) (other-launchers-and-oem-uis.md "Patterns to avoid" 15). GPU and memory cost on weak units (StradaOS tells users to turn its live map off). |
| Live navigation card embedding the navigation app's UI (AAOS, Polestar 4) | Deferred | Needs system permissions; possible only in a privileged build, which is undecided (android-platform-headunits.md open question 4). Still deferred on 2026-12-01: the home centre slot (REQ-UX-144) may host a map app, but the hosting method is undecided until spike #296 reports (REQ-UX-150); split-screen stays best effort (REQ-SYS-131, REQ-NAV-021). |
| Speed-limit display | Deferred | Requested (StradaOS issues) but no data source researched. Researcher. |
| Home/work and favourite destination shortcuts (Android Auto frequent destinations) | Deferred | Deep-link formats per navigation app not researched (_gap-check.md). Researcher. |
| Second navigation app slot | Cut | No evidence that drivers switch navigation apps during a drive; the app drawer covers it. |
