# Launcher shell and first run

Status: draft
Catalog ref: CORE-01, CORE-02, CORE-03, CORE-06, CORE-08, CORE-09 (shell part only), CORE-11, CORE-12 to CORE-16 (added with this spec)
Hardware: none for the shell itself. The parked-only rules (REQ-CORE-022, REQ-CORE-031, REQ-CORE-052) consume a driving state that needs a speed source: GPS on any unit with a GPS receiver; parking brake or gear signal only on units with a CAN or vendor adapter (not available, see PLAN.md open question 1a).

Related specs: `shell-backup-and-sharing.md` (REQ-CORE-060 to 069), `shell-performance-level.md` (REQ-CORE-080 to 090). Shared with the system domain and not repeated here: first frame (REQ-SYS-001), durable storage (REQ-SYS-004), default-home detection, notice and fix route (REQ-SYS-010, REQ-SYS-011), "Leave this launcher" (REQ-SYS-013), driving state and its policy (REQ-SYS-120 to REQ-SYS-126), unit check screen (REQ-SYS-230), on-unit schema migration (REQ-SYS-213). Budgets: `non-functional.md`.

## Goal

The shell is what the driver touches most: the home screen, the app drawer, settings, and the first-run setup. While driving, the driver needs one-tap access to a few apps (navigation, media, phone, the unit's radio and camera) from a home screen that is ready the moment the unit wakes, never waits on anything slow, and never changes under a stray tap. While parked, the owner or installer needs to set the unit up once (default home, permissions, default apps, layout) without guessing, and to find any setting quickly later. Every requirement below traces to a pain point or competitor behavior in `docs/research/`, or is labelled hypothesis.

## Definitions

- **Driving state**: one of Parked, Stopped, Moving, Unknown, defined by REQ-SYS-120 in `boot-resume-and-system-behavior-display-and-driving.md`, together with the restriction policy (REQ-SYS-123), the Unknown setting (REQ-SYS-121) and the passenger override (REQ-SYS-124). The shell consumes the state and the policy; it does not detect anything.
- **Setup action**: entering layout edit mode, typing into any search field, opening settings, running first-run setup, importing or restoring a configuration, running the performance Recommend check. Setup actions are the "setup and settings parked-only" class in `driver-ux-and-safety.md` DS-28.
- **Slot**: a place on a home page or in the dock that holds one item: an app shortcut, an app-published shortcut, a launcher action (for example "open drawer"), or a widget area. Widget content is specified by the widget domain; the shell owns only the slot.
- **Launch history**: the launcher's own record of which apps the driver started from the launcher. The system task list is not available to a third-party launcher (`other-launchers-and-oem-uis.md` section 5, `official`).

## Requirements

### A. Home screen model

- REQ-CORE-001 (MUST): Tapping an app shortcut on home or in the dock starts that app with one tap, with no confirmation and no intermediate screen.
  - Acceptance: On a head unit, tap each shortcut on the default layout; the target app comes to the front on the first tap every time (10 of 10 taps per shortcut).
  - Evidence: one-tap access is the stated purpose of the card and bar patterns in `other-launchers-and-oem-uis.md` section 8 and feature ideas 1 and 2 (`official`); task length limit in `driver-ux-and-safety.md` DS-21.
- REQ-CORE-002 (MUST): Slots whose content is pending at first frame (REQ-SYS-001 owns the first-frame rule) show a placeholder of their final size, so no shortcut or slot moves when widget, plugin, media or vehicle content arrives.
  - Acceptance: With every widget provider and data source replaced by fakes that answer after 3 s, no shortcut changes position or size when the content appears (screenshot comparison before and after).
  - Evidence: `user-pain-points.md` Rank 3 (dead home while something else loads); `performance-low-end-android.md` section 4 idea 3 (placeholders first, content fills in). First-frame independence itself is REQ-SYS-001 in `boot-resume-and-system-behavior.md`.
- REQ-CORE-003 (MUST): A shortcut whose target app is uninstalled, disabled or not launchable stays in its slot, is drawn as unavailable, and on tap explains that the app is missing and offers to reassign or remove the slot. The launcher never crashes or silently drops the slot because of a missing target.
  - Acceptance: Pin an app, uninstall it, return home: the slot is shown as unavailable; tapping it shows the explanation and the reassign and remove actions; reinstalling the app restores the normal slot without user action.
  - Evidence: CleanDash and Dash Car Launcher dim tiles for missing apps instead of crashing (`other-launchers-and-oem-uis.md` section 2, `official` project claims); launcher crashes are pain point Rank 5 in `user-pain-points.md`.
- REQ-CORE-004 (MUST): On first run the launcher seeds a default layout instead of an empty screen: the user's chosen navigation and media apps (REQ-CORE-044), then the unit's phone or Bluetooth app, radio app, camera app, Android Auto or CarPlay receiver app and system settings where they are found on the unit. Lookup order per item: known vendor package names from a data table, then the app that handles the matching standard Android intent, then a label match. Items that are not found are not placed.
  - Acceptance: On an emulator with fake apps installed under listed package names, the seeded layout contains exactly those apps in the documented order; with none installed, the layout contains only the drawer entry and settings, and no empty or broken slots.
  - Evidence: CleanDash vendor-first lookup, StradaOS factory-shortcut row, OpenLauncher listing hidden receiver apps (`other-launchers-and-oem-uis.md` feature ideas 7 and 8, `official` project claims); AGAMA cannot list stock radio and player apps and ships a separate shortcut pack (`agama.md` section 2, `official`). The vendor package table has no sourced entries yet: CleanDash names vendors (Topway, FYT, Microntek) but no package names are recorded in research. The table ships empty or with test fixtures until a hands-on pass fills it (D-CORE-15 notes).
- REQ-CORE-005 (MUST): The layout fits the unit's screen without clipped or overlapping targets. On first run the launcher picks a layout template from the window size it measures (not from the reported model or density), with templates at least for 1024x600, 1280x720, 1920x720, 2400x900 and 1280x480 class windows.
  - Acceptance: On emulator profiles at each of the five sizes, the seeded home shows no clipped label, no target smaller than the NFR-UX-004 minimum, and no overlapping hit areas (automated hit-area check plus screenshot).
  - Evidence: LiteDash 7, 10 and 11 inch templates and StradaOS side mode for 1280x480 (`other-launchers-and-oem-uis.md` section 2 and feature idea 6, `official` project claims); unit density is undocumented and may be misreported (`android-platform-headunits.md` 9.3, 9.7). 800x480 is unsupported for now (owner decision 2026-12-04, open question 3).
- REQ-CORE-006 (SHOULD): The dock has one automatic slot that shows the most recently launched app that is not already pinned on home or in the dock, taken from the launch history. While the driving state is restricted the slot does not change; it updates when the state is no longer restricted.
  - Acceptance: Launch app A from the drawer, return home: A is in the automatic slot. Launch pinned app B: the automatic slot still shows A. With the fake driving state Moving, launch app C: the slot still shows A; switch to Parked: it shows C.
  - Evidence: Rivian right-most tray slot is the most recent non-favourite (`other-launchers-and-oem-uis.md` section 7, `official`); the system recents list is unavailable to third-party launchers (same file, section 5, `official`).
- REQ-CORE-007 (SHOULD): The user can have more than one home page. Every page is reachable by a visible, tappable page control, not only by a swipe gesture. Page count limit is an open question.
  - Acceptance: With two pages, tap the page control: page 2 shows; tap again: page 1 shows. No page is reachable only by swipe.
  - Evidence: CarWebGuru multiple windows (`carwebguru.md` section 2, `official`); AGAMA user asks for "at least two screens" (`agama.md` section 2, `web`); OpenLauncher open request (`user-pain-points.md` positive signals, `web`). Visible control: `driver-ux-and-safety.md` DS-32 (no gesture-only navigation); gesture distraction cost is unsourced (`driver-ux-and-safety.md` section 9).
- REQ-CORE-008 (SHOULD): A driver-side setting (left-hand or right-hand drive) places the dock and primary controls on the side nearest the driver.
  - Acceptance: Switch the setting: the dock and the primary slot column move to the other screen side; tap targets keep their size.
  - Evidence: `driver-ux-and-safety.md` DS-11 and feature idea 12; StradaOS player left or right and OpenLauncher sidebar side (`other-launchers-and-oem-uis.md` section 8, `official`).
- REQ-CORE-009 (SHOULD): A UI scale setting changes the size of the launcher's own UI independently of the unit's system density, within a bounded range, without affecting other apps.
  - Acceptance: Set scale to the minimum and the maximum: launcher targets and text resize; no target falls below the NFR-UX-004 minimum at the minimum scale; other apps are unchanged.
  - Evidence: OpenLauncher UI scale and text scale settings (`android-platform-headunits.md` 9.6, `web`); unit densities unknown (9.7).

### B. Layout editing

- REQ-CORE-020 (MUST): Layout editing happens in place on home, entered by a visible Edit control or by a long-press on a slot. In edit mode the user can add, replace, remove and reorder slots. Done saves; Cancel restores the layout exactly as it was before edit mode was entered.
  - Acceptance: Enter edit mode from the visible control and from a long-press; perform one of each action; Cancel: layout identical to before (layout file byte-equal). Repeat and press Done: changes are kept after a launcher restart.
  - Evidence: press-and-hold edit in Rivian, Polestar 4, LiteDash, Dashline (`other-launchers-and-oem-uis.md` section 8, `official`); CarWebGuru users cannot find hidden long-press and swipe entry points (`carwebguru.md` section 11 and feature idea 2, `official` and `web`).
- REQ-CORE-021 (MUST): Outside edit mode, no touch on home can move, remove or resize a slot.
  - Acceptance: Script 200 random taps, long-presses under the long-press timeout, and drags on home outside edit mode: the stored layout is unchanged.
  - Evidence: `driver-ux-and-safety.md` feature idea 8 (parked-only editing removes accidental changes from bumps and mis-taps).
- REQ-CORE-022 (MUST): Edit mode is a setup action and follows REQ-CORE-052. If the driving state becomes Moving while edit mode is open, edit mode closes and keeps the changes made so far.
  - Acceptance: With a fake driving-state source: in Moving, the Edit control is dimmed and a long-press does not enter edit mode; tapping the dimmed control shows "Available when parked". Enter edit mode in Parked, switch the fake to Moving: edit mode closes, completed edits are kept.
  - Evidence: Rivian allows reordering only in Park (`other-launchers-and-oem-uis.md` section 7, `official`); `driver-ux-and-safety.md` DS-28 and DS-29.
- REQ-CORE-023 (MUST): Done in edit mode commits the whole edit session as one write through the durable store of REQ-SYS-004, so a power cut during or after Done leaves the layout from before the session or the complete new one, never part of the session.
  - Acceptance: JVM test: a session with five operations is committed with a fake store that fails at each write step; reload always returns the pre-session layout or the full post-session layout. On a head unit, edit, press Done, cut power within 2 s, power on: one of the two layouts is shown.
  - Evidence: `user-pain-points.md` Rank 7 (layout resets after power loss, `web`). Atomic storage itself is REQ-SYS-004 in `boot-resume-and-system-behavior.md`; this requirement only fixes the edit-session boundary.

### C. App drawer and search

- REQ-CORE-030 (MUST): The drawer lists every app that has a launcher entry, including system and vendor apps, sorted by label using the unit's locale. It updates on install, uninstall, update, enable and disable without restarting the launcher. The drawer opens with one tap from home.
  - Acceptance: Install and uninstall a test APK while the drawer is open: the list updates within 2 s without a restart. A vendor app with a launcher entry appears in the list. Labels in Cyrillic and Latin sort per locale rules.
  - Evidence: Dashline refreshes the drawer on install and uninstall and OpenLauncher lists system apps so hidden receiver apps can be found (`other-launchers-and-oem-uis.md` section 2, `official` project claims); stock apps missing from third-party launchers (`agama.md` section 9, `official` and `web (snippet)`).
- REQ-CORE-031 (MUST): Drawer search filters the list as each character is typed, matches label prefixes and word starts, ignores case and diacritics, and ranks prefix matches first, then word-start matches, then by launch count. Search is a setup action (REQ-CORE-052): while Moving the search field is hidden or disabled and the alphabetical list stays usable.
  - Acceptance: JVM tests: "map" finds "Google Maps" and "Maps"; "e" matches "é" and Cyrillic "е" matches "ё"; "MAP" and "map" give the same result; ranking order matches the rule. On a head unit with the fake driving state set to Moving, the search field cannot receive focus and the list still scrolls and launches apps.
  - Evidence: Dashline live search (`other-launchers-and-oem-uis.md` section 2, `official` project claim); no text entry while driving, `driver-ux-and-safety.md` DS-27; large Russian user base of competitors (`_gap-check.md` localization gap).
- REQ-CORE-032 (SHOULD): The user can hide any app from the drawer and the search results, see the list of hidden apps, and unhide each one.
  - Acceptance: Hide an app: it disappears from the drawer and from search; it appears in the hidden list; unhide: it returns. A hidden app pinned on home stays on home.
  - Evidence: hide apps in Dashline, StradaOS and Android Auto; head units ship many vendor apps the user never opens (`other-launchers-and-oem-uis.md` feature idea 18, `official` and `web`).
- REQ-CORE-033 (SHOULD): The drawer shows a strip of the most frequently launched apps from the launch history, capped at one row.
  - Acceptance: Launch app C five times and app D once: C is in the strip before D. Clearing history (REQ-CORE-036) empties the strip.
  - Evidence: Dashline "frequently used" strip from its own launch history (`other-launchers-and-oem-uis.md` section 2, `official` project claim).
- REQ-CORE-034 (SHOULD): The shortcuts an app publishes to the launcher are listed by a visible "App shortcuts" entry in edit mode, in the slot action bar for the selected app (REQ-UX-121) and in the "+" picker, and any of them can be pinned to a home slot. Long-press on an app (drawer or home) opens the same list as an accelerator only, never as the only path (REQ-UX-019). Where the platform provides none (for example Android Go configurations, or the launcher is not the default home) the entry shows only the launcher's own actions and no error.
  - Acceptance: On an emulator where the launcher is default home: enter edit mode through its visible control, select an app that publishes shortcuts, tap "App shortcuts": they are listed; pin one with taps only and no long-press: it appears in a slot and launches its target. Long-press on the same app opens the same list. With the launcher not default home: no shortcut entries and no error.
  - Evidence: AGAMA added app shortcuts in 5.0.2 (`agama.md` section 2, `official` changelog); OpenLauncher open request (`user-pain-points.md` positive signals, `web`); Go configurations disable launcher shortcuts by default (`android-platform-headunits.md` 5.4 and 7.1, `official`).
- REQ-CORE-035 (COULD): The launcher accepts shortcut pin requests from other apps (for example a navigation app offering a "drive to home" shortcut) and places the shortcut in the first free slot after the user confirms, only while parked.
  - Acceptance: A test app sends a pin request: a confirmation appears while Parked; after confirming, the shortcut is on home and launches its target. In Moving the request waits until Parked.
  - Evidence: hypothesis. Reasoning: one-tap route to home or work is the most direct navigation shortcut, and navigation handoff has no research yet (`_gap-check.md`, navigation and maps handoff). Cut if the navigation domain covers it.
- REQ-CORE-036 (MUST): Launch history is stored only on the unit, is never included in any export or share file, has a fixed maximum size, and can be cleared from settings in one action.
  - Acceptance: Inspect a full backup and a share file: no launch-history data. Clear history: the automatic dock slot and the frequent strip are empty.
  - Evidence: privacy and data handling are unresearched (`_gap-check.md`); hypothesis that a driver lending or selling the unit, or sharing a layout, does not expect app usage to travel with it.

### D. First-run setup

- REQ-CORE-040 (MUST): First-run setup is a short sequence of steps, each skippable, resumable after a restart or a sleep and wake cycle, and reachable again later from settings. Home and the drawer are fully usable with every permission denied and every step skipped; features that lack a permission show a "needs permission" state with a fix action instead of failing silently.
  - Acceptance: Skip every step: home shows the seeded layout, the drawer works, and each feature that needs a permission shows its fix action. Kill the launcher during step 3 and restart: setup resumes at step 3.
  - Evidence: OpenLauncher, Dashline, StradaOS, CleanDash first-run flows (`other-launchers-and-oem-uis.md` feature idea 19, `official` project claims); CarWebGuru setup wizard and missing-permission warnings (`carwebguru.md` section 2, `official`); settings and setup not discoverable (`user-pain-points.md` Rank 8). The flow itself is unresearched (`_gap-check.md`, onboarding), so its step order is a hypothesis for the designer.
- REQ-CORE-041 (MUST): Each permission step states, before the system prompt, which feature it enables and what will not work without it. The launcher requests a permission only when the user has enabled a feature that needs it; features and plugins declare their permissions and the reason text in one registry that setup reads.
  - Acceptance: Disable every optional feature in setup: no system permission prompt appears. Enable one feature: only its permissions are requested, each after an explanation screen. A test plugin that declares a permission appears in the setup list with its reason.
  - Evidence: each permission explained when requested is praised in CarWebGuru reviews (`carwebguru.md` section 10, `web`); LiteDash claims disabled features use no permissions (`other-launchers-and-oem-uis.md` section 2, `official` project claim); AGAMA permission footprint draws distrust (`agama.md` Risks). Plugin permissions: NFR-EXT-004.
- REQ-CORE-042 (MUST): Setup has a default-home step as its first step. It explains in one sentence why the launcher should be the home app, runs the fix route of REQ-SYS-011 for the unit's API level, and reports the result in plain words. Skipping it leaves the REQ-SYS-010 notice to remind the user later. The step never disables, hides or uninstalls the stock launcher.
  - Acceptance: On an API 29+ emulator, complete the step: the launcher holds the home role and the stock launcher is still installed and enabled. Skip the step: setup continues and the REQ-SYS-010 notice appears on home.
  - Evidence: Dashline guided setup ends with the default-launcher prompt; CleanDash ships the home entry off until the user chooses "Set as Home" and never disables the stock launcher (`other-launchers-and-oem-uis.md` section 2 and Patterns to avoid 3, `official` project claims); `user-pain-points.md` Rank 4. Detection, notice and the API 26 to 28 route are owned by REQ-SYS-010 and REQ-SYS-011.
- REQ-CORE-044 (MUST): Setup asks the user to pick a navigation app and a media app from the installed candidates, and uses them to seed home (REQ-CORE-004). Both can be changed later in one place in settings.
  - Acceptance: With two navigation apps installed, setup lists both; pick one: it is in the seeded layout. Change it in settings: the home slot follows.
  - Evidence: a CarWebGuru reviewer could not work out how to set the navigator (`carwebguru.md` section 10, `web`); Dashline setup asks for default apps (`other-launchers-and-oem-uis.md` section 2, `official` project claim).
- REQ-CORE-045 (MUST): The notification-access step tells the user which of these cases applies and gives the matching next step: granted; not yet granted (open the system screen); unavailable on this unit because it reports a low-RAM configuration on Android 10 or lower (no fix; dependent features show a permanent "not supported on this unit" state); not granted on Android 13 or later after the user returned from the system screen (show how to use "Allow restricted settings").
  - Acceptance: JVM tests cover each case from inputs (API level, low-RAM flag, granted flag, returned-from-settings flag). On an API 33+ emulator with a sideloaded build, the restricted-settings guidance appears after a failed attempt.
  - Evidence: notification listeners unavailable on low-RAM devices up to Android 10 (`android-platform-headunits.md` 6.2, `official`); restricted settings on Android 13 sideloads (6.6 `official`, 6.7 `web (excerpt)`); CarWebGuru check and restore of notification access (`carwebguru.md` feature idea 8, `official`). Whether target units report low-RAM is unknown (Gaps 4).
- REQ-CORE-046 (MUST): Setup includes a unit step that runs the unit check of REQ-SYS-230 and shows its result in plain words: what works on this unit, and which features will be unavailable and why (for example "Now playing is not available: this unit blocks notification access"). The step also records whether launcher shortcuts are available (REQ-CORE-034).
  - Acceptance: On an emulator image configured as low-RAM on API 29, the step states that features needing notification access are unavailable; on an API 33 image it does not.
  - Evidence: `android-platform-headunits.md` feature idea 4, 6.2, 11.5; CarWebGuru compatibility check (`carwebguru.md` section 2, `official`). The check itself, its screen and its export are REQ-SYS-230 in `boot-resume-and-system-behavior-update-privacy-diagnostics.md`; it reports capabilities only, not vendor or chipset.
- REQ-CORE-047 (COULD): The unit step adds a vendor-family hint (for example FYT or MTCx) when a package from a known-vendor table is installed, labelled as a hint.
  - Acceptance: With a fake package from the table installed, the hint shows that family; with none, it shows "unknown".
  - Evidence: hypothesis. Vendor-package presence is how CleanDash finds factory apps (`other-launchers-and-oem-uis.md` section 2, `official` project claim), but no source lists package names per family, and reported model strings are unreliable (`android-platform-headunits.md` 11.5). Stays empty until a hands-on pass supplies entries.
- REQ-CORE-048 (MUST): Setup offers the performance Recommend check (REQ-CORE-084) as one step and applies a level only if the user accepts. The step also shows the proposed glass level (REQ-CORE-090) and applies it only on the same accept.
  - Acceptance: Run setup: the Recommend step shows a proposed level and reason; Dismiss leaves the level at its default; Accept sets it.
  - Evidence: NFR-PERF-010 idea; catalog SYS-06.
- REQ-CORE-049 (MUST): Setup and every shell function work with no network connection and without Google Play services.
  - Acceptance: On an emulator image without Play services and with networking disabled, complete setup and use home, drawer, search and settings.
  - Evidence: offline-first design for units that are mostly offline (`user-pain-points.md` positive signals, `web`); AGAMA licence path for units without Google services (`agama.md` section 6, `official`); Dashline needs no Play services (`other-launchers-and-oem-uis.md` section 2).

### E. Settings structure

- REQ-CORE-050 (MUST): Every user setting is at most two levels below the settings root. Each setting shows a one-line explanation of its effect in place.
  - Acceptance: Automated walk of the settings registry: no entry deeper than two levels; no entry without an explanation string.
  - Evidence: settings complicated and undocumented (`user-pain-points.md` Rank 8, `carwebguru.md` section 10, `web`); task length limit 5 steps (`driver-ux-and-safety.md` DS-21).
- REQ-CORE-051 (MUST): Settings search finds any setting by words from its title, its explanation or listed synonyms, and opens the setting directly. Settings contributed by plugins are searchable the same way and live under one plugins section.
  - Acceptance: For every registry entry, searching its title returns it first; searching a listed synonym returns it; selecting a result opens the screen with that setting visible. A test plugin setting is found by its title.
  - Evidence: users cannot find purchase, weather or navigator settings in CarWebGuru (`carwebguru.md` section 11, `official` and `web`). Plugin settings: NFR-EXT-006.
- REQ-CORE-052 (MUST): Every shell setup action (see Definitions) is registered in the driving restriction policy of REQ-SYS-123 and obeys it, including the Unknown mapping (REQ-SYS-121) and the passenger override (REQ-SYS-124). A blocked control is shown dimmed and on tap says it is available when parked. When the policy starts blocking while a settings or setup screen is open, the screen closes and keeps every value already saved.
  - Acceptance: With a fake policy, each shell setup action is checked in the blocked and allowed answers: blocked controls are dimmed and show the message; a settings value changed while allowed is kept after the switch to blocked; every action in the Definitions list is present in the policy table.
  - Evidence: `driver-ux-and-safety.md` DS-28, DS-29. Driving state and policy are owned by `boot-resume-and-system-behavior-display-and-driving.md`; this requirement lists the shell's actions and their blocked presentation.
- REQ-CORE-054 (MUST): First-run setup, and the permission steps inside it, can be completed when the driving state is Unknown because no speed source has ever been available on this install (location not granted and no vehicle data provider), regardless of the REQ-SYS-121 setting. Once any speed source has reported a state, the normal policy applies.
  - Acceptance: Fresh install with location denied and no provider: setup opens and completes without the passenger override. Grant location, let the fake source report Moving, then reopen setup from settings: it is blocked.
  - Evidence: hypothesis with reasoning. The driving-state spec recommends treating Unknown as Moving for setup (its Open question 1). On a fresh install the location permission that makes the state knowable is requested inside setup, so without this exemption setup would block itself on every first run and every user would need the passenger override. Needs the owner's decision together with REQ-SYS-121.
- REQ-CORE-053 (MUST): The top of settings lists every feature currently not working because of a missing permission or an unsupported capability, each with its fix action or the reason it cannot be fixed on this unit.
  - Acceptance: Revoke notification access: the media feature appears in the list with an action that opens the right system screen; grant it again: the entry disappears.
  - Evidence: CarWebGuru shows warning icons when permissions are missing (`carwebguru.md` section 2, `official`); silent failure from missing permissions (`carwebguru.md` feature idea 13).

## Out of scope

- Widget host behavior, built-in widget content, media card, navigation hints, day and night switching, boot and wake recovery, steering-wheel keys: other domain specs.
- Driving-state detection and the restriction policy: `boot-resume-and-system-behavior-display-and-driving.md`. This spec only lists the shell's setup actions and consumes the policy.
- Default-home detection, notice and fix route; unit check screen; on-unit data durability and migration: `boot-resume-and-system-behavior*.md` (see Related specs).
- Blocking app launches while moving: not done by the shell (see Cut or deferred).
- Visual design, components and layout of each screen: designer.
- Toolkit, minSdk, applicationId, storage library: architect (see Open questions).

## Open questions

1. First-run exemption from the Unknown driving-state rule (REQ-CORE-054). The system-domain spec recommends Unknown = Moving for setup with a passenger override. This spec asks that a fresh install with no speed source ever seen is exempt for first-run setup only, because setup itself requests the location permission. Needs the owner's decision together with REQ-SYS-121, recorded in PLAN.md by the orchestrator.
2. Touch target and text size on driving screens: NFR-UX-004 (48 dp) against car guidance (76 dp, `driver-ux-and-safety.md` DS-01). Every acceptance here refers to "the NFR-UX-004 minimum" so the number can change without editing this spec. Architect and designer.
3. Closed 2026-12-04 (owner decision, `design-language-screens.md` open item 12 I): 800x480 is unsupported for now. Supported sizes start at 1024 dp wide.
4. Maximum number of home pages (REQ-CORE-007). Proposed: 3, from glanceability; no source.
5. Package names of the radio, phone, camera, projection receiver and settings apps on the owner's units, for the seeding table (REQ-CORE-004): hands-on (D-CORE-15). The Android 8 and 9 default-home route is the system domain's spike (REQ-SYS-011).
6. Does the user want projection receiver apps (Android Auto, CarPlay) seeded on home by default? Proposed yes when found.
7. Stack (for the architect): UI toolkit for home and drawer (performance-low-end-android.md section 6 risk 1), persistence and serialization approach, minSdk. Draft issues D-CORE-01 and D-CORE-02.

## Assumptions (with source or "unverified")

- The launcher is an ordinary, unprivileged APK, installed by sideload or store. A system-signed build is not assumed (`android-platform-headunits.md` 11.2 and Open question 4).
- The launcher's own launch history is an acceptable definition of "recents" (`other-launchers-and-oem-uis.md` Open question 2): assumed yes.
- Standard intents identify a usable default for navigation (a `geo:` handler), media and phone on head units: `unverified`; vendor apps may not register for them, which is why the vendor table comes first (REQ-CORE-004).
- The driving state and policy from the system domain are available before the shell's UI issues start; until then shell code uses a fake policy in tests.

## Cut or deferred

Candidate features considered for this domain and not specified. Reason in each line.

- **Blocking app launches from the drawer while moving** (catalog CORE-09, shell part). Deferred. The launcher is not the only launch path and cannot enforce it (`driver-ux-and-safety.md` section 5, `derived`); blanket lock-outs frustrate passengers (section 7, NHTSA Phase 2 `official`); and the system-domain spec already states that driving state does not restrict other launch paths (REQ-SYS-126). Search and setup are restricted instead (REQ-CORE-031, REQ-CORE-052).
- **System recents / task switcher**. Cut: needs system permissions (`other-launchers-and-oem-uis.md` section 5 and Patterns to avoid 7, `official`). Replaced by launch history (REQ-CORE-006, REQ-CORE-033).
- **Free-form widget grid as the default experience**. Cut as default: Car Launcher Pro is described as slow and cluttered with many widgets (`other-launchers-and-oem-uis.md` Patterns to avoid 1, `web`/`unverified`). Slots plus templates instead.
- **Prediction-based home ("Zero Layer" style)**. Cut: needs a usage model, a wrong suggestion costs attention, and no source on its effectiveness (`other-launchers-and-oem-uis.md` Risks).
- **Uninstall apps from the drawer**. Cut: a parked admin task the system settings already do; no pain point found; adds a dangerous permission (AGAMA requests REQUEST_DELETE_PACKAGES, `agama.md` section 1).
- **Hidden-module explorer (shortcuts to non-launcher activities of vendor apps)**. Deferred. Real pain (`carwebguru.md` feature idea 15, `agama.md` feature idea 8, `official`), but which activities are exported and launchable on each family is unverified. Needs a hands-on pass first; default seeding (REQ-CORE-004) covers the main apps meanwhile.
- **In-app language switch in setup**. Deferred: localization is unresearched (`_gap-check.md`); the system locale is used.
- **PIN lock for settings or parked-only editing**. Deferred: CarWebGuru has a PIN lock (`carwebguru.md` section 2, `official`) but no pain point or research on profiles and security (`_gap-check.md`).
- **Multiple driver profiles**. Deferred: unresearched (`_gap-check.md`).
- **Gestures (edge swipes, swipe-up tools panel) as primary navigation**. Cut: hidden gestures are CarWebGuru's main discoverability complaint (`carwebguru.md` section 11) and gesture cost while driving is unsourced (`driver-ux-and-safety.md` section 9).
- **Animated or live home backgrounds**. Not a shell feature; motion while driving is restricted (DS-26) and cost is gated by the performance level (`shell-performance-level.md`).
- **QR transfer of layouts**, **cloud sync**: see `shell-backup-and-sharing.md` Cut or deferred.
- **Heat-aware automatic throttling**: see `shell-performance-level.md` Cut or deferred.
