# Design language: screens and navigation

Status: draft
Catalog ref: CORE-01, CORE-02, CORE-03 (deferred), CORE-06, CORE-08, CORE-09 (UI side), CORE-11, WID-09 (editing), SYS-01, SYS-05 (UI side)
Hardware: none for the UI. Optional: speed source (driving state, REQ-SYS-120), media session (needs notification access), voice assistant app, location for sunrise and sunset.

Defines requirements REQ-UX-100..143. Visual rules are in `docs/specs/design-language.md` (REQ-UX-001..032). Per-resolution layouts, states, and navigation: `docs/specs/design/screens.md`.

Ownership split with `docs/specs/shell-and-first-run.md` (REQ-CORE-001..054), which owns shell behavior: slots, templates and their data model, launch history, drawer contents and search ranking, edit semantics and durable commit, settings registry and search, setup steps and permission logic. This file owns how those screens look and are laid out (cell sizes, dock capacity, tile design, state visuals, step layout) and the touch and gesture rules on them. Each requirement below names the REQ-CORE or REQ-SYS requirement whose behavior it presents. A conflict is resolved in favor of the behavior owner, except for touch tier, size, and gesture rules, which this file owns (shell-and-first-run.md says so under Out of scope).

## Goal

A home that shows media, navigation entry, and time at a glance and puts the five actions a driver repeats (navigation, play or pause, skip, mute, apps) one tap away. A drawer for everything else. In-place editing only when parked. A short settings tree with a guided first run, because settings that cannot be found are a named complaint (user-pain-points Rank 8). Screens work at 1024x600, 1280x720, and 1920x720 landscape, and at worse density assumptions (derived in screens.md).

## Requirements

### Home

- REQ-UX-100 (MUST): Home is a slot grid with 2 rows and a column count computed from the content width: `columns = clamp(floor((contentWidth + 24) / 224), 2, 6)` in dp, with 24 dp gutters and margins. No cell is narrower than 200 dp or shorter than 136 dp at the supported window sizes (height 400 dp or more) listed in screens.md. Rows never exceed 2.
  - Acceptance: a pure JVM test of the layout function returns the column counts and cell sizes in the table in `docs/specs/design/screens.md` section 2 for 1024x600, 1280x720 and 1920x720 at 160 dpi and for the stress sizes; a test asserts no returned cell is under 200 x 136 dp.
  - Evidence: other-launchers idea 1 and 5 (a few large cards; screens from 800x480 to 1920x720 and 1280x480), idea 6 (templates per screen size); driver-ux section 8 (76 dp targets limit item count); user-pain-points. The 224 dp pitch and the 2-row limit are hypothesis values chosen so every cell holds a 76 dp target with room for a 24 sp label; confirm on a real unit.
- REQ-UX-101 (MUST): Home has three regions: a 56 dp status strip (clock, connectivity icons, non-interactive), the slot grid, and the dock (120 dp tall at the bottom when window height is 520 dp or more; 120 dp wide at the side when height is under 520 dp). The grid does not scroll.
  - Acceptance: a layout test at the reference sizes finds the strip, grid and dock bounds, the dock position by height class, and no scrollable container in the grid.
  - Evidence: other-launchers 8 (always-visible bar), idea 2; AAOS and Android Auto bars (other-launchers 3, 4). The 520 dp threshold is a hypothesis derived in screens.md section 2.
- REQ-UX-102 (MUST): The first frame of Home shows every slot at its final size, filled with cached content or a placeholder. A slot whose provider is pending, slow, or failed never changes size or moves other slots.
  - Acceptance: a test composes Home with all providers pending and records slot bounds; resolving each provider in turn leaves all bounds unchanged. A provider that does not answer in 500 ms leaves the placeholder state (REQ-UX-105).
  - Evidence: NFR-PERF-007, NFR-PERF-009; performance idea 3 and 3.6 item 3; user-pain-points Rank 3 (a black or dead home during boot) and idea 4.
- REQ-UX-103 (SHOULD): The visual default templates for the seeded layout (REQ-CORE-004, REQ-CORE-005) are chosen by the measured window size (column count), not by reported model or density: Media 2x2 on the driver side, Navigation shortcut, Speed when a speed signal exists, otherwise pinned-app shortcuts (screens.md section 3). No clock widget is seeded: the status strip (REQ-UX-101) already shows the time, so home shows one clock. Seeding is owned by REQ-CORE-004 and REQ-CORE-005; the slot data model by draft D-CORE-03.
  - Acceptance: a JVM test of the template function returns the listed slot assignments for 2, 3, 4, 5 and 6 columns, with and without a speed signal; every template fits 2 rows; no template contains a clock widget.
  - Evidence: other-launchers idea 6 (LiteDash templates for 7, 10, 11 inch; CleanDash resolutions); user-pain-points Rank 8 (basic setup is not discoverable). The slot choices are a hypothesis.
- REQ-UX-104 (MUST): The media card shows fields in a fixed drop-out order as data or space is missing: title, artist, transport controls, cover art, progress bar, source name. With no title the card still shows the source name and controls; with no active session it shows "Open music app" as one Tier D target (and, when notification access is missing, an "Enable media access" target; REQ-UX-142). Radio and Bluetooth sources that publish no cover art or progress look complete.
  - Acceptance: a JVM test of the card state function maps these inputs to visible fields: full metadata; title only; no art; no progress; no metadata; no session; no access. Each result contains at least one target of 76 dp or more.
  - Evidence: other-launchers idea 4 and "patterns to avoid" 4 (a card that works only with full metadata fails the main use case); user-pain-points idea 3 (clear state when no session exists); AAOS media card hides views without metadata (other-launchers 4). The drop-out order is a hypothesis to tune with the first real sources.
- REQ-UX-105 (MUST): Every card and slot defines its states: loading, empty, no permission, no data source, timeout, error. Each state shows a name, a short reason in 24 sp text, and at most one action. Nothing shows a blank area, a spinner longer than 2 s, or an error dialog.
  - Acceptance: a test renders every built-in card in each of the six states and asserts a visible label, at most one actionable node, and no dialog; a card that has been loading for 2 s shows the timeout state.
  - Evidence: NFR-PERF-007 (500 ms bind timeout with placeholder); driver-ux 3.1 (clear working indication after 2 s), 3.3 (spinner after 2 s); user-pain-points idea 3 (dead widget) and VEH-031 (no modal on source loss).

### Dock, quick settings, driver side

- REQ-UX-106 (MUST): The dock holds Tier D buttons in this order: Apps, Voice (only if an assistant resolves), pinned apps, Recent, page switcher (only when Home has more than one page, REQ-CORE-007), Mute, Quick settings. Day/Night is not a dock item; it lives in Quick settings (REQ-UX-011, REQ-UX-108). Its capacity is `floor((length + 24) / 104)` capped at 9 slots, where length is the dock's long edge minus 48 dp margins (minus the 56 dp strip for a side rail). It never overflows into a menu. When space is short, items drop in this order: pinned apps from the end, Recent, Voice. Apps, Mute and Quick settings always remain. On a 9-slot dock at least 3 pinned apps fit, also with Voice, Recent and the page switcher present. The page switcher always remains on regular windows. On compact windows (3-slot rail) the page control is a visible Tier D control on Home outside the rail (placement: designer), never only inside Quick settings (REQ-CORE-007, REQ-UX-020). Dropped pinned apps appear as 1x1 shortcut cells on Home if a free cell exists. The dock content model is draft D-CORE-03; the Recent slot is REQ-CORE-006.
  - Acceptance: a JVM test of the dock function returns the item lists and slot counts for the reference and stress sizes in screens.md section 2; Apps, Mute and Quick settings are present in every result, as is the page switcher at regular sizes when there is more than one page; at compact sizes with more than one page the result places the page control on Home and not in quick settings; no result has more than 9 slots or contains Day/Night; at R-1024 with Voice, Recent and two pages the result holds at least 3 pinned apps.
  - Evidence: other-launchers 8 (persistent bar: launcher, assistant, pinned, recent, status), idea 2; driver-ux 3.1 and 3.3 (mute reachable; DS-30); AAOS system rail; driver-ux DS-32 (no hidden navigation; page switching must not move behind a panel). Cap of 9 and drop order are hypotheses. Day/Night moved out of the dock on 2026-11-30: user-pain-points Rank 9 supports an override, not a permanent slot for an action used about once a day.
- REQ-UX-107 (SHOULD): The Recent slot (behavior: REQ-CORE-006) shows the most recent app launched from this launcher that is not pinned, drawn as a Tier D dock button with the app icon and label. While the UI is restricted (REQ-UX-024) its content is frozen, so a driver reaching by muscle memory opens the same app as before the drive. No label or setting claims it shows system recents.
  - Acceptance: a Robolectric test launches three apps through the launcher and asserts the Recent slot shows the latest non-pinned one; in the restricted state a further launch leaves the slot unchanged until the state is no longer restricted; no string says "recent apps" without "launched from here" wording.
  - Evidence: other-launchers 5 (the platform no longer gives third-party apps the task list) and 8 (Rivian pinned plus most-recent-non-favourite slot).
- REQ-UX-108 (MUST): Quick settings is one panel opened from the dock, one level deep, with Tier D controls: volume down and up steps with the current level, mute, brightness down and up steps, Day/Night/Auto, the manual Driving switch, Wi-Fi and Bluetooth toggles. Controls the unit cannot perform are not shown. There are no sliders. Panel dismissal is a visible Close target and a tap outside.
  - Acceptance: a UI test opens the panel from Home with one tap, finds the controls with a fake audio manager and no brightness capability (brightness controls absent), asserts no slider node exists, and asserts every control is 76 dp or more with 24 dp gaps.
  - Evidence: SYS-01; driver-ux 3.1 (sound can be reduced to mute), 4.2 DS-24 and DS-30; Rivian quick controls (other-launchers 7). Brightness and volume APIs on aftermarket units are unverified (HW-04, radio-integrations); hiding what cannot work is a safe default.
- REQ-UX-109 (SHOULD): The driver-side setting of REQ-CORE-008 (left-hand drive or right-hand drive) places the Media slot, and the side rail on compact windows, on the driver's side. Right-to-left languages mirror reading order independently of this setting (REQ-UX-216, SHOULD; layouts use start and end per REQ-UX-213).
  - Acceptance: a layout test with each value finds the Media slot on the stated side. The four RTL by driver-side combinations of screens.md section 11 are tested under REQ-UX-216.
  - Evidence: driver-ux 3.6 and section 6 item 12; other-launchers idea 5 (StradaOS player left or right; OpenLauncher sidebar; BMW driver-side column on web evidence). Hypothesis: that a unit's installer or owner will use it.

### Drawer and search

- REQ-UX-110 (MUST): The drawer is a grid of Tier D tiles (icon 64 dp, one-line label at 24 sp, tile 160 x 120 dp). In the restricted state it is paged with visible Previous and Next targets and flicks are accepted; in the parked state it scrolls vertically. Order is REQ-CORE-030 (alphabetical by unit locale); the one-row frequent strip of REQ-CORE-033, when enabled, takes the first row of the first page and the page counts in screens.md section 2 then lose one row.
  - Acceptance: a UI test in each state finds the tile size and the paging controls only in the restricted state; at 1024x600 without the frequent strip the first page shows 10 tiles (5 columns, 2 rows), and with it 5 plus the strip.
  - Evidence: driver-ux 4.1 DS-01, DS-04; CORE-08; other-launchers idea 18 (frequently used strip, hide apps). Icon size 64 dp and tile size are hypotheses derived from the 76 dp target and 24 sp label; the page counts are derived arithmetic.
- REQ-UX-111 (MUST): Search (matching and ranking: REQ-CORE-031) shows its results in the same Tier D grid and is available only when not restricted. In the restricted state the field is removed and, if an assistant resolves, a Voice button appears in its place (REQ-UX-022).
  - Acceptance: a test types a query in the parked state and sees the filtered tiles within 200 ms of the last character on the JVM test device; the restricted-state test finds no editable node.
  - Evidence: CORE-08; driver-ux 3.4 (no list filtering by typing), 4.2 DS-27. The 200 ms bound is a hypothesis; the on-unit measure is needs-human.
- REQ-UX-112 (MUST): The drawer lists every launchable app (REQ-CORE-030), including the unit's factory radio, Bluetooth, camera, and projection receiver apps. Hiding (REQ-CORE-032) is available only when not restricted; hidden apps are listed in Settings > Apps and can be shown again in two taps.
  - Acceptance: a Robolectric test installs fake launchable activities and finds all in the drawer; hiding one removes it from the drawer and lists it under Settings > Apps; unhiding restores it. The hide action is absent in the restricted state.
  - Evidence: other-launchers "patterns to avoid" 2 (hiding factory apps makes the unit worse) and idea 7, 18; user-pain-points Rank 10 (radio and Bluetooth tied to vendor apps).

### Editing

- REQ-UX-120 (MUST): Edit mode (semantics and durable commit: REQ-CORE-020..023) starts only when not restricted, by long-press on a slot or empty cell, or by Settings > Home layout > Edit. Settings is a visible path, so editing never depends on the long-press.
  - Acceptance: parked-state tests start edit mode both ways; a restricted-state test long-presses and sees only the notice (REQ-UX-023).
  - Evidence: other-launchers idea 3 and 8 (press and hold, Park only: Rivian; Tesla, Polestar 4); driver-ux section 6 item 8; REQ-UX-019.
- REQ-UX-121 (MUST): Edit mode changes the layout by tap-to-place, with no drag. Tapping a slot selects it and shows an action bar with Move, Resize, Settings, Remove; Move highlights valid target cells and the next tap on one places the slot; Resize steps through the sizes the widget allows. Action targets are at least 76 dp. A Done button saves and a Cancel button discards.
  - Acceptance: a UI test moves a slot, resizes it, removes it, and cancels, with no drag gesture injected, and finds the saved layout equal to the expected cell assignments.
  - Evidence: other-launchers idea 3. Hypothesis: tap-to-place needs no sustained per-frame work and works on poor touch panels (touch quality on units is unverified); it also makes accessibility key navigation possible (REQ-UX-202).
- REQ-UX-122 (SHOULD): Edit mode offers "Reset to default layout" with a confirmation, and one level of undo for the last change.
  - Acceptance: a test performs two changes, undoes once and finds the first change kept; reset returns the template of REQ-UX-103.
  - Evidence: user-pain-points Rank 7 (layout and settings reset themselves; users want backup and restore); other-launchers pattern 1 (free-form customization is easy to ruin). Backup and restore itself (SYS-02) is a system spec.
- REQ-UX-123 (SHOULD): The widget picker lists widgets by name with a preview and the cells they need. A widget that cannot meet Tier D targets or does not declare drive-safe use is labelled "Shown as a tile while driving" (REQ-UX-027). A widget larger than the grid is not offered.
  - Acceptance: with fake widgets of each kind, the picker lists them with the labels and omits an oversized one.
  - Evidence: driver-ux section 5 and 6 item 9; NFR-EXT-002.

### Settings

- REQ-UX-130 (MUST): The settings root (REQ-CORE-050, REQ-CORE-051, REQ-CORE-053) shows, from top: the list of features not working with their fix actions, a search field (hidden when restricted), and at most 8 categories (one level), each opening one screen (second level), with no third level. Rows are at least 80 dp tall. Settings that are setup actions are blocked when restricted; the short driving set (REQ-SYS-123) is the quick settings panel. Categories: Display and theme, Home layout, Apps, Performance, Vehicle and units, Language and region, Permissions, About and diagnostics; plugin settings appear under one plugins section.
  - Acceptance: a navigation-graph test finds depth 2 from Home to any setting (Home to Settings to the category screen), at most 8 categories plus the plugins section, and row height of at least 80 dp; in the restricted state the search field is absent.
  - Evidence: driver-ux 3.3 (AOSP settings rows 76 dp), 4.2 DS-28; user-pain-points Rank 8 (settings complicated); NFR-UX-005. The category list is a hypothesis; the owner or analyst may merge categories.
- REQ-UX-131 (SHOULD): Every setting row shows a one-line explanation beneath its label and says what changes immediately.
  - Acceptance: a test over the settings registry fails when a row has no description string.
  - Evidence: user-pain-points Rank 8 and idea 8 (CarWebGuru reviewers cannot find instructions).
- REQ-UX-132 (MUST): The Performance screen shows Low, Medium and High as three selectable Tier D buttons, a one-line summary, the list of capabilities the selected level turns on, generated from the level registry (REQ-CORE-082, entries marked provisional while they are), a Recommend button, and the result of Recommend with its reason. Layout and wording of the screen only; behavior is REQ-CORE-080..089. Recommend never changes the level by itself; the user presses Apply or Keep. Controls are blocked with the notice when restricted (REQ-CORE-089).
  - Acceptance: a UI test selects each level and finds the capability list generated from a fake registry with a provisional entry marked; a fake recommender returning High shows the result with Apply and Keep and the level stays unchanged until Apply.
  - Evidence: NFR-PERF-010 idea (user decides); REQ-CORE-084, REQ-CORE-089; performance idea 1 and 9 (suggest only; measured, not spec-based, because RAM and Android version are falsified on units; performance 3.9).
- REQ-UX-133 (SHOULD): The screen has one entry, "About and diagnostics", that opens the unit check screen of REQ-SYS-230 (which also shows the last Recommend run, REQ-CORE-088). It is an entry point, not a second view of the same data. The unit check screen labels values as reported by the device where the source is unreliable.
  - Acceptance: a UI test taps "About and diagnostics" and lands on the REQ-SYS-230 unit check screen, which shows a "reported by device" label next to the RAM and Android version fields; no other screen renders those fields.
  - Evidence: performance idea 8 and 3.9. The contents are specified by the system domain; only the placement and labelling are specified here.

### First run

- REQ-UX-140 (MUST): Each step of the setup sequence of REQ-CORE-040..049 (no language step: REQ-UX-215 is deferred) is one screen with one decision, a "step n of N" indicator, a Skip and a Next target (Tier P, 80 dp), and no more than 3 taps to finish. The default-home step is first (REQ-CORE-042). Before any system permission screen opens, the screen states in one sentence what breaks without the permission and what the launcher will not do with it (REQ-CORE-041). The step list and their order are owned by the CORE requirements; screens.md section 9 lays them out.
  - Acceptance: a UI test completes the sequence with every step skipped and lands on a working Home; every step screen has the indicator, Skip and Next at 80 dp, and at most one decision control group; each permission request is preceded by its explanation screen in the recorded call order.
  - Evidence: other-launchers idea 19 (first-run wizard that explains each permission before asking; OpenLauncher, Dashline, StradaOS, CleanDash, Dash Car Launcher); user-pain-points Rank 4 and 8; REQ-CORE-040, REQ-CORE-041, REQ-CORE-042. The one-decision-per-screen and 3-tap limits are hypotheses; the research has no study of a wizard (_gap-check, onboarding).
- REQ-UX-141 (MUST): The launcher never removes, disables, or hides the stock launcher or any system app. The default-home step and Settings show how to go back to the stock home.
  - Acceptance: a test over the manifest and code shows no call that disables or hides other packages; the default-home step screen contains the instruction string.
  - Evidence: other-launchers "patterns to avoid" 3 (CleanDash and Dash Car Launcher keep the stock launcher available); user-pain-points Rank 4.
- REQ-UX-142 (MUST): A denied or missing permission leaves the card that needs it in the "no permission" state with one Tier D action that opens the explanation; where the unit cannot grant it at all, the card shows a permanent "not supported on this unit" state with no action. The four notification-access cases of REQ-CORE-045 (granted, not yet, unavailable, restricted settings) each have a distinct screen state; the restricted-settings case shows the steps to allow restricted settings.
  - Acceptance: a test with notification access missing shows the media card in "no permission" with the action; a test with the toggle disabled by the system shows the extra steps screen.
  - Evidence: other-launchers 5 and risks (media bar depends on a user-granted permission; first-run and empty state carry real weight); _gap-check (restricted settings on Android 13 sideloads, friction noted, flow not researched; `unverified` on units).
- REQ-UX-143 (SHOULD): The home notice of REQ-SYS-010 (launcher not the current default home) is one dismissible banner with a Tier D action, shown when not restricted, and absent when restricted. Its dismissal is remembered.
  - Acceptance: with a fake "not default" result, the banner appears when not restricted, is absent when restricted, and its dismissal is remembered.
  - Evidence: user-pain-points Rank 4 and idea 5; REQ-SYS-010, REQ-SYS-011. Detection on Android 8 and 9 is unsourced (_gap-check, default launcher persistence) and owned by the system spec.

## Out of scope

- Plugin, widget host and permission contracts; the widget drive-safe declaration.
- What Recommend measures, level contents, and automatic downgrade.
- Backup and restore (SYS-02), notification surface, phone and call UI, navigation route guidance.
- Reverse-camera handoff and boot, wake and state restore.
- Visual rules, tokens and motion: `docs/specs/design-language.md`.

## Open questions

1. Does the media card need album-art color extraction? Cut for v1 (cost, other-launchers risks); revisit with measurements.
2. Is the drawer's Tier D tile (fewer apps per page) acceptable to installers with 80 or more apps, or should the parked state use a denser grid? Tier P would allow 64 dp targets, but REQ-UX-025 prefers an unchanged layout. Needs a use test.
3. Category list and dock order are proposals.
4. Whether a navigation shortcut cell should show anything beyond the app icon (turn guidance needs notification access; NAV-02 is COULD).

## Assumptions (with source or "unverified")

- Window sizes and densities in screens.md are assumptions; the reference list of real units is the architect's (NFR-PERF reference devices). The density of each unit is `unverified` (driver-ux 3.7).
- The units run a standard Android activity stack with an app drawer API, a default-home chooser, and media sessions readable after notification access (other-launchers 5; android-platform-headunits is `unverified` on specific units).
- A voice assistant app may not exist on a unit (no Play Services; _gap-check, voice and assistants); the Voice button is conditional.
