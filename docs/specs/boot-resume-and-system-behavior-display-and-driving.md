# System behavior: day/night, brightness, driving state, multi-window

Status: draft
Catalog ref: CORE-05 (day/night), CORE-09 (driving lock), HW-03 (park-brake state, as a provider input only), HW-04 (brightness only).
Hardware: GPS (speed for driving state, location for sunrise and sunset). Optional vehicle signals (illumination, gear, park brake, vehicle speed) need a CAN box or vendor hardware-adapter plugin; no documented source exists for any vendor family. Brightness writes depend on the unit's firmware.

Main spec and the "Cut or deferred" list for this domain: `boot-resume-and-system-behavior.md`.

## Goal

At night the screen must not blind the driver, and in daylight it must not be dim and dark because the sidelights are on. While the car moves, the launcher must keep the driver's tasks short and must not invite setup work; while parked, it must not get in the way. On units with vendor split screen, the launcher must not break when the system resizes it. Each behavior must work on a unit that gives the launcher no vehicle signals at all.

## What was asked versus what competitors do

Asked by the project owner (task brief): day/night and brightness source selection; driving/parked mode, stating what can and cannot be enforced; multi-window and split-screen limits on custom ROMs; glanceable, safe UI.

Competitor behavior (sourced, not hands-on):
- AGAMA: one button cycles day, night and automatic; automatic uses sunrise and sunset computed offline from GPS once a day; separate day and night brightness; a launcher-only dimming overlay where system brightness cannot be changed (`docs/research/agama.md` section 5, manual 4.7, `official`); themes follow the system dark setting since 6.1.2 (`web`).
- StradaOS: automatic by schedule, offline sunrise/sunset from GPS, system setting, screen brightness, or FYT headlight state, with an optional 1 to 5 s switch delay (`docs/research/stradaos.md`, theming section, `official`). Video gate: blur and confirm while moving, assume moving when speed is unknown (feature idea 16).
- Open Launcher: some units cannot pass the headlight signal to Android; offers "System Sync" and offline sunset (`docs/research/radio-integrations.md` section 13, `web`).
- LiteDash: day/night by time, light sensor or headlights; split screen (`docs/research/other-launchers-and-oem-uis.md` section 2, `official` project claims).
- CarWebGuru: brightness control "may not work on some units" (`docs/research/carwebguru.md` section 9, `official`).

Guidance (not competitor behavior): `docs/research/driver-ux-and-safety.md` sections 3.1 to 3.4 and rules DS-08, DS-28, DS-50 to DS-53.

## Requirements

### Day and night

- REQ-SYS-100 (MUST): The launcher offers theme modes Day, Night and Automatic; Automatic uses one user-selected source from: offline sunrise and sunset at the last known location, a fixed daily schedule, the system dark-theme setting, or a vehicle illumination signal supplied by a data-provider plugin (shown only when such a provider is installed and reporting).
  - Acceptance: JVM test of the resolver: for each source, a fake input sequence produces the expected Day/Night sequence; the illumination option is absent from the source list when no provider reports the signal.
  - Evidence: `docs/research/user-pain-points.md` Rank 9 (night mode follows sidelights so the screen stays dark in daylight; units without a light sensor too bright at night) and feature idea 9; `agama.md` manual 4.7; `stradaos.md` theming; `radio-integrations.md` section 13 (no illumination broadcast found for any vendor family).
- REQ-SYS-101 (MUST): Sunrise and sunset are computed on the device without network, from the last known location persisted across restarts, so Automatic works at start with no GPS fix and no data connection; with no location ever known, the resolver falls back to the fixed schedule and settings say so.
  - Acceptance: JVM test against a reference table of sunrise and sunset times for at least six locations (including one above the Arctic Circle in June and December) within a tolerance set by the architect; a test with no stored location returns the schedule result and the "no location yet" flag.
  - Evidence: `user-pain-points.md` "What users ask for" (night mode computed without network; units offline most of the time); `agama.md` manual 4.7; `stradaos.md` feature idea 15.
- REQ-SYS-102 (SHOULD): Signal-based sources (illumination, system setting) switch the theme only after the new value has been stable for a user-adjustable delay, so tunnels and brief signal changes do not flicker the screen.
  - Acceptance: JVM test with a fake clock: a toggle shorter than the delay causes no switch; a change held longer switches once. Default and range: StradaOS precedent 1 to 5 s, proposal for designer.
  - Evidence: `stradaos.md` theming (1 to 5 s switch delay) and feature idea 7.
- REQ-SYS-103 (MUST): One control, reached from home through quick settings in at most two taps (REQ-UX-011), switches between Day and Night as an override of Automatic; the override holds until the next automatic transition, the next start path, or until the user returns to Automatic, whichever comes first.
  - Acceptance: JVM test: override persists across a source change that matches the current state, ends at the next opposite transition and at the next start path; the home action is reachable while moving.
  - Evidence: `user-pain-points.md` Rank 9 (ATOTO owner wants to override the car's light signal; no hybrid mode in Car Launcher Pro). Ending the override at the next transition is a hypothesis to keep night mode from being stuck off.
- REQ-SYS-104 (SHOULD): A theme switch changes colors in place without reloading home, rebinding widgets or losing scroll position.
  - Acceptance: instrumented test: during a switch the widget host performs no rebind and the selected page is unchanged.
  - Evidence: NFR-UX-006 and NFR-PERF-007 intent; hypothesis that a visible reload at dusk while driving is a distraction.

### Brightness

- REQ-SYS-110 (SHOULD): The user can set separate day and night brightness levels applied with the theme; the launcher writes system brightness only after a one-time check in which the user confirms the screen changed, and otherwise uses a launcher-only dimming layer and says that the dimming applies to the launcher only.
  - Acceptance: emulator test of the flow: when the write permission is denied or the user answers "no change", the launcher selects the dimming layer and settings show "launcher only"; when confirmed, the theme switch writes the configured level. Head-unit checklist records which units honor the write.
  - Evidence: `agama.md` manual 4.7 (overlay fallback that affects only the launcher, `official`); `carwebguru.md` section 9 (brightness may not work, `official`); `radio-integrations.md` section 13 (no head-unit source for programmatic brightness; setting and backlight node can be out of step) and feature idea 8 (controls that verify they work).
  - Hardware: depends on firmware; device class "unit whose backlight follows Android's brightness setting" is not identified for any family.

### Driving state

- REQ-SYS-120 (MUST): The launcher keeps one driving state with the values Parked, Stopped, Moving and Unknown, computed from the speed, gear and park-brake inputs available on the unit; GPS speed is the only built-in input, and other inputs come from data-provider plugins.
  - Acceptance: JVM test of the state machine over recorded or synthetic input sequences: speed above the moving threshold gives Moving; zero speed with gear not in Park gives Stopped when gear is known; a manual-gearbox vehicle counts as Parked only with park brake set and speed under 8 km/h when those inputs exist; no input for longer than a timeout gives Unknown.
  - Evidence: `driver-ux-and-safety.md` 3.1 (NHTSA definition), 3.4 (AAOS three states), DS-50, DS-51. No source shows that aftermarket units expose `CarUxRestrictions`, gear or park brake to apps (`driver-ux-and-safety.md` 3.4 last item, Risks).
  - Hardware: GPS for speed; gear and park brake need a CAN or vendor adapter (catalog HW-03, HW-05).
- REQ-SYS-121 (MUST): The behavior in the Unknown state is a single documented setting with a default chosen by the product owner, not an accident of implementation; the state machine treats Unknown as either Parked or Moving according to that setting.
  - Acceptance: JVM test runs the restriction policy with both settings and asserts the documented mapping; settings show the current choice and its meaning.
  - Evidence: `driver-ux-and-safety.md` DS-52 (AAOS fails open, treats unknown as parked); `stradaos.md` feature idea 16 (assumes moving when speed is unknown). The default is an open decision (see Open questions).
- REQ-SYS-122 (MUST): Moving-to-Stopped and Stopped-to-Moving transitions use hysteresis so the UI does not change mode at every traffic light or GPS jitter.
  - Acceptance: JVM test with a fake clock: speed oscillating around the threshold for shorter than the hold time changes state at most once. Threshold and hold time come from a drive test (DS-53 gives no number).
  - Evidence: `driver-ux-and-safety.md` DS-53; Risks (GPS speed lags at start and is absent in tunnels).
- REQ-SYS-123 (SHOULD): While Moving, the launcher's own setup surfaces (layout edit, widget picker, plugin install and permissions, autostart editor, settings other than a short driving set) do not open and show one short message instead; Stopped allows the same as Moving except where the designer lists exceptions.
  - Acceptance: JVM test over the policy table: every setup action returns "blocked while moving" in Moving and "allowed" in Parked. The driving set of settings (day/night override, brightness, volume where available) is listed in the design spec.
  - Evidence: `driver-ux-and-safety.md` DS-28 and feature idea 8; 3.3, 3.4.
- REQ-SYS-124 (SHOULD): A passenger override lifts REQ-SYS-123 for the rest of the current drive after a deliberate action that cannot be done with a single tap.
  - Acceptance: JVM test: the override lifts blocking until the next Parked state or start path; a single tap does not trigger it. Gesture is the designer's decision.
  - Evidence: `driver-ux-and-safety.md` 3.2 (NHTSA Phase 2: restrictions should not apply to passengers) and feature idea 2. The override design is open in the research.
- REQ-SYS-125 (SHOULD): While Moving, the launcher stops animated wallpapers, visualizers and other decorative motion on home, at every performance level.
  - Acceptance: instrumented test: entering Moving stops every registered decorative animation within one frame interval; entering Parked restores them if the performance level allows.
  - Evidence: `driver-ux-and-safety.md` feature idea 10 (moving content unrelated to driving is restricted in every source read).
- REQ-SYS-126 (MUST): The launcher's settings and documentation state plainly what driving state does not restrict: third-party apps already in front, apps opened from recents, notifications, voice or steering-wheel keys, and the content inside hosted Android widgets.
  - Acceptance: review check: the driving-state help text lists each of these items; no setting or text claims to lock other apps.
  - Evidence: `driver-ux-and-safety.md` section 5 (what the launcher can and cannot enforce; system-level blocking is an AAOS car-service function with no known equivalent on aftermarket units, `unverified`).

### Multi-window and split screen

- REQ-SYS-130 (MUST): Home stays usable and stable at any window size the system gives it, including the reduced size used when Home is pressed in split screen; a size change never triggers a resize loop.
  - Acceptance: emulator test: home is resized through a sequence of sizes, including a third of the screen width and full width, and back; each size settles within a bounded number of layout passes (count asserted), no crash, no content cut off at the minimum size the designer defines.
  - Evidence: `android-platform-headunits.md` 8.1 (launcher must be resizable; Home in split screen resizes the launcher, `official`); `stradaos.md` 2.9.7 (guard against an endless window-resize loop caused by system bars).
- REQ-SYS-131 (COULD): An "open beside" action for an app tile appears only when the unit reports multi-window support and is not a low-RAM or Go configuration, and is labelled as best effort; when the system ignores the request, the app opens normally.
  - Acceptance: emulator test on an image with multi-window enabled shows the action; with the capability probe reporting no multi-window or low-RAM, the action is absent. Head-unit checklist records whether the request works on each family.
  - Evidence: `android-platform-headunits.md` 7.1 (Go disables split screen), 8.2 (adjacent launch is best effort, manufacturers can override), 8.5 (no source for FYT or MTCD behavior); feature idea 8.

## Out of scope

- Blocking or covering third-party apps while moving. Not enforceable by an ordinary launcher (`driver-ux-and-safety.md` section 5); options such as an accessibility service or overlay need an architect and security decision and are not proposed here.
- Embedded navigation or other apps inside a home card or picture-in-picture. Needs platform signing, root or Shizuku (`android-platform-headunits.md` 8.4). See Cut or deferred in the main spec.
- Touch target and text size per driving state. Owned by NFR-UX and the designer; the 48 dp versus 76 dp contradiction is open (`docs/research/_gap-check.md`, "Contradictions").
- Notification gating while driving. Separate feature; not in this domain.

## Open questions

1. Default for the Unknown driving state (REQ-SYS-121). Recommendation from the analyst: treat Unknown as Moving for setup surfaces (REQ-SYS-123), because a GPS fix is often missing in garages and tunnels and setup is the higher-risk class, and rely on the passenger override (REQ-SYS-124) for parked users without a fix. Needs the product owner's decision.
2. Moving speed threshold and hysteresis hold time (REQ-SYS-122). Needs a drive test on a reference unit.
3. Which units honor a system brightness write, and is the `WRITE_SETTINGS` grant acceptable in first-run? Owner: tester (device), architect (permission flow).
4. Does any reference unit expose illumination, gear or park brake to an ordinary app? Ties to `PLAN.md` open question 1a. Owner: researcher.

## Assumptions (with source or "unverified")

- GPS speed is available to an ordinary app on the reference units. Platform behavior; lag at start and loss in tunnels are noted as `unverified` risks in `driver-ux-and-safety.md`.
- The system dark-theme setting exists on the unit's firmware. `unverified` per unit; API-level dependent.
- Unit density is reported correctly enough for layout. `unverified` (`driver-ux-and-safety.md` Risks; `android-platform-headunits.md` 9.7).
