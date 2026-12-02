# Feature catalog

Backlog source for the launcher, rewritten 2026-11-30 from the specs and the consolidated backlog (`docs/backlog/INDEX.md`). Each row is a feature a driver or installer would notice. Requirements live in the spec named in the row; issues live in `docs/backlog/`.

Columns:
- **ID**: catalog key. Existing keys are kept so older references still resolve.
- **Feature**: what it does, with the owning spec.
- **Evidence**: the research file and section behind it, or `hypothesis` with the reason. Claims marked `web` come from listings or reviews and are not confirmed. `docs/research/_gap-check.md` notes that no research is hands-on.
- **HW**: hardware the feature needs, with the device class.
- **Priority**: MUST / SHOULD / COULD at feature level; individual requirements inside a spec may differ.
- **Milestone**: where its issues sit (M0 to M8, see `docs/backlog/INDEX.md`).
- **Status**: idea | draft | ready | in-build | done (transitions in `PLAN.md`). Every spec is `draft`: each depends on ADRs that are still proposed.

Quality bar for every row: `docs/specs/non-functional.md` (NFR-PERF, NFR-UX, NFR-EXT).

## Launcher shell

| ID | Feature | Evidence | HW | Priority | Milestone | Status |
|---|---|---|---|---|---|---|
| CORE-01 | Home with user-arranged shortcuts, in-place edit while parked, vendor-aware default layout (`shell-and-first-run.md`) | `other-launchers-and-oem-uis.md` sections 2 and 7; `agama.md`; `carwebguru.md` | none | MUST | M1, M2 | draft |
| CORE-02 | Large glanceable targets in two tiers: 76 dp on driving-reachable screens, 64 dp on parked-only screens (`design-language.md`, NFR-UX-003/004) | `driver-ux-and-safety.md` (car guidance 76 dp, 24 dp gaps); `_gap-check.md` contradiction "Touch target size", resolved in architecture.md section 16 | none | MUST | M2 | draft |
| CORE-03 | Multiple home pages with a visible page control, not swipe-only (`shell-and-first-run.md`) | `carwebguru.md` (pages); `driver-ux-and-safety.md` DS-32 (visible controls, no swipe-only navigation) | none | SHOULD | M1, M2 | draft |
| CORE-05 | Day and night switching from sun times, schedule, system setting or illumination, with one-tap override and in-place switch (`boot-resume-and-system-behavior-display-and-driving.md`) | `user-pain-points.md` Rank 9 (day and night mode follow the wrong signal); `stradaos.md` theming | illumination input optional (head-unit adapter) | MUST | M5 | draft |
| CORE-06 | Layout templates by measured window size (1024x600, 1280x720, 1920x720, 2400x900, 1280x480), driver side, UI scale (`shell-and-first-run.md`, `design-language-screens.md`) | `other-launchers-and-oem-uis.md` (LiteDash, StradaOS, OpenLauncher) | none | MUST | M1, M2 | draft |
| CORE-07 | Fast cold start and home return on weak units: home drawn from local state before any provider (`boot-resume-and-system-behavior.md`, NFR-PERF-001/002) | `performance-low-end-android.md` 3.1, 3.6, 3.9 (cold start at most ignitions; sideloaded APKs uncompiled) | none | MUST | M0, M2 | draft |
| CORE-08 | App drawer with search, hide, frequent strip, paged with visible controls (`shell-and-first-run.md`, `design-language-screens.md`) | `other-launchers-and-oem-uis.md` (Dashline, OpenLauncher); `_gap-check.md` notes the drawer is thinly researched | none | MUST | M1, M2 | draft |
| CORE-09 | One restricted state for the whole UI: setup actions and text entry blocked while moving, two-step passenger override (`design-language.md`, display-and-driving spec) | `driver-ux-and-safety.md` DS-50 to DS-53 | speed source optional (GPS or CAN); handbrake via adapter | MUST | M1, M2 | draft |
| CORE-10 | Survive every start path (boot, wake, process kill, cover by reverse camera) and recover from crash loops into safe mode (`boot-resume-and-system-behavior.md`) | `user-pain-points.md` Rank 5 and Rank 7; `stradaos.md` 2.14.0; `android-platform-headunits.md` 2.4, 6.5 | rear camera on reverse trigger (test only) | MUST | M1, M2 | draft |
| CORE-11 | Know whether the launcher is default home, offer the right fix route, and a Leave action (`boot-resume-and-system-behavior.md`) | `android-platform-headunits.md` 1.2, 1.3; API 26 to 28 route unsourced, spike T-030 | none | MUST | M1, M2 | draft |
| CORE-12 | First-run setup: skippable, resumable, each permission explained, unit summary, Recommend step (`shell-and-first-run.md`) | `other-launchers-and-oem-uis.md` (OpenLauncher, Dashline, CleanDash); `carwebguru.md`; onboarding itself not researched (`_gap-check.md`) | none | MUST | M1, M2 | draft |
| CORE-13 | Settings at most two levels deep, explained in place, searchable, "not working" list at top (`shell-and-first-run.md`) | `user-pain-points.md` Rank 8; `carwebguru.md` section 11 | none | MUST | M1, M2 | draft |
| CORE-14 | Launch history: recent slot in the dock (frozen while restricted) and frequent-apps strip, clearable, never exported (`shell-and-first-run.md`) | `other-launchers-and-oem-uis.md` sections 2 and 7 (Rivian, Dashline) | none | SHOULD | M1, M2 | draft |
| CORE-15 | App-published shortcuts: list on long-press, pin to home (`shell-and-first-run.md`) | `agama.md` (5.0.2) | none | SHOULD | M2 | draft |
| CORE-16 | Missing-app slots stay in place, dimmed, with reassign (`shell-and-first-run.md`) | `other-launchers-and-oem-uis.md` section 2 (CleanDash, Dash Car Launcher) | none | MUST | M1, M2 | draft |

## Design language

| ID | Feature | Evidence | HW | Priority | Milestone | Status |
|---|---|---|---|---|---|---|
| DES-01 | Tokens only, night theme by default, one accent, no shadows or glow, glass panels in three levels (blur, translucent, solid) with a measured default, no decorative motion while moving (`design-language.md`, REQ-UX-033..035) | `driver-ux-and-safety.md`; `performance-low-end-android.md` (GPU cost of blur and translucency unsourced, so weak units default to Solid); owner decision 2026-12-01 (issue #297) | none | MUST | M2, M5 | draft |
| DES-02 | Units, number and clock formats by region and locale; start and end layout (right-to-left mirroring is SHOULD, REQ-UX-216, until an RTL locale is named); accessible names and key navigation (`design-language-inclusive.md`) | hypothesis: competitors' largest user bases are Russian- and Chinese-speaking (`_gap-check.md`); localization and accessibility were not researched | none | MUST | M2, M4 | draft |

## Widgets and information

| ID | Feature | Evidence | HW | Priority | Milestone | Status |
|---|---|---|---|---|---|---|
| WID-01 | Clock and date widget, offline, user-added; not in the default Home templates because the status strip (WID-06) shows the time (`widgets-and-plugin-platform.md`) | `carwebguru.md` section 2 (clock and date widgets); hypothesis that drivers want a large clock beyond the strip | none | SHOULD (lowered from MUST 2026-11-30: the strip already covers the glance need) | M4 | draft |
| WID-02 | Large speed widget with "No GPS fix" state (`widgets-and-plugin-platform.md`) | `agama.md` line 70 (GPS speedometer, OBD alternative, `official`); `carwebguru.md` line 81 (GPS speedometer) and feature idea 6 (users complain of a jumpy readout); `stradaos.md` line 106 (GPS speedometer); `other-launchers-and-oem-uis.md` idea 17 (gauges accept GPS or OBD) | GPS | MUST | M4 | draft |
| WID-04 | Automatic trip log: segments, distance, times, fuel only where valid, survives power loss (`vehicle-data-obd-can.md`) | `carwebguru.md` (automatic trip counter); `obd2.md` section 7 (fuel method limits) | GPS or OBD2 adapter | MUST | M6 | draft |
| WID-06 | Status strip: clock, connectivity and source indicators (`design-language-screens.md` REQ-UX-101) | AGAMA status indicators (`web`, from the earlier catalog); `agama.md` 4.3.0 changelog (mobile-data icon) | none | MUST | M2 | draft |
| WID-08 | OBD2 readouts from a read-only provider in a separate process or APK (ADR-0001, ADR-0009 decide; if a separate APK, the picker shows a "needs the OBD add-on" entry, REQ-VEH-125) (ELM327 over Bluetooth Classic first, USB second) (`vehicle-data-obd-can-obd2.md`) | `obd2.md` sections 3 and 4; `agama.md`, `carwebguru.md` (OBD dashboards) | OBD2 ELM327 adapter (Bluetooth Classic or USB) | SHOULD | M6 | draft |
| WID-09 | Host standard Android widgets with per-widget failure containment, image limit and driving treatment (`widgets-and-plugin-platform.md`, ADR-0004) | `plugin-and-widget-architecture.md` F2, F7, F10; `android-platform-headunits.md` 5.5 | none | MUST | M4 | draft |
| WID-11 | Multi-state slot: cycle on tap, switch automatically to what matters, no flapping (`widgets-and-plugin-platform.md`) | `carwebguru.md` section 3, `agama.md` section 3 show the pattern; the switching rule is a hypothesis | none | SHOULD | M4 | draft |
| WID-12 | Engine warning-light tile and one-shot alerts for overheating and low battery voltage (`vehicle-data-obd-can.md`) | `obd2.md` signal table (trouble code count and check-engine state: "is it safe to keep driving"); alert limit values have no source (owner decision HD-15) | OBD2 adapter | MUST if WID-08 ships (it needs the OBD provider) | M6 | draft |

## Media, phone and voice

| ID | Feature | Evidence | HW | Priority | Milestone | Status |
|---|---|---|---|---|---|---|
| MED-01 | Now-playing card: controls the player shown, shows last track after sleep, honest states when access is missing (`media-phone-navigation.md`, ADR-0006) | `user-pain-points.md` rank 1; `agama.md` section 3; `other-launchers-and-oem-uis.md` section 2 (StradaOS controls doing nothing) | none | MUST | M3 | draft |
| MED-04 | Phone tile to the vendor Bluetooth app; call strip only if a call-state source is confirmed (`media-phone-navigation-calls-voice.md`) | `_gap-check.md` ("Phone and contacts" thin); spike T-100 decides the strip | Bluetooth (unit's phone app) | SHOULD | M3 | draft |
| MED-05 | Voice button to the driver's assistant, hidden when none resolves (`media-phone-navigation-calls-voice.md`) | `_gap-check.md` ("Voice and assistants" not researched); spike T-101 | microphone | SHOULD | M3 | draft |
| MED-06 | Radio and Bluetooth-music source slots resolved from a vendor package table, assignable when the stock app has no launcher entry (`media-phone-navigation.md`) | `agama.md` section 2 (vendor shortcut pack for hidden stock apps); `radio-integrations.md` (no tuner API found) | none | MUST | M3 | draft |
| MED-07 | Opt-in resume of the last audio after wake (`boot-resume-and-system-behavior.md`, `media-phone-navigation.md`) | `user-pain-points.md` rank 1 (ATOTO S8 USB mount delay) | none | SHOULD | M1, M3 | draft |

## Navigation

| ID | Feature | Evidence | HW | Priority | Milestone | Status |
|---|---|---|---|---|---|---|
| NAV-01 | Navigation tile opens the chosen app without losing its route (`media-phone-navigation-guidance.md`) | hypothesis: one-tap navigation is a basic need; AGAMA pairs a chosen navigator with its widget (`agama.md` manual 4.12); handoff not researched (`_gap-check.md`) | GPS (navigation app) | MUST | M3 | draft |
| NAV-02 | Next-turn widget from the navigation app's notification, with versioned per-app rules (`media-phone-navigation-guidance.md`) | `agama.md`, `carwebguru.md` (guidance from notifications); formats unknown until fixtures (spike T-110) | none (notification access) | SHOULD | M3 | draft |
| NAV-04 | Home usable as a split-screen pane; "open navigation beside" only where it works (`media-phone-navigation-guidance.md`) | `android-platform-headunits.md` 8.1, 8.5; `stradaos.md` 2.9.7 | none | MUST | M2, M3 | draft |

## Vehicle and head unit

| ID | Feature | Evidence | HW | Priority | Milestone | Status |
|---|---|---|---|---|---|---|
| HW-01 | Steering-wheel keys: normalised, short and long press mapping, media keys to the shown player, key test screen (`vehicle-data-obd-can-headunit.md`, ADR-0010) | `canbus-and-mcu.md` F4, F10; delivery per family unverified (`PLAN.md` open question 1a), spike T-236; `user-pain-points.md` Rank 2 and feature idea 2 | steering-wheel key input (unit MCU) | MUST | M3 (standard keys, key test screen, spike T-236), M7 (vendor adapters, status card) | draft |
| HW-03 | Handbrake, gear, ignition and reverse inputs where a head-unit adapter provides them; absent otherwise (`vehicle-data-obd-can.md`, ADR-0007) | `canbus-and-mcu.md` F3 to F7 (reverse-engineered, unconfirmed); `_gap-check.md` contradiction "Wheel-key and ACC handling" | CAN box or vendor MCU service | SHOULD | M6, M7 | draft |
| HW-04 | Day and night brightness where the unit honours it, launcher-only dimming otherwise (display-and-driving spec REQ-SYS-110) | `user-pain-points.md` Rank 9 (brightness follows the wrong signal); system brightness on aftermarket units unverified | vendor backlight control (unverified) | SHOULD | M5 | draft |
| HW-07 | Head-unit adapters per firmware family, read-only, in a separate process or APK (ADR-0001, ADR-0010 decide), FYT/SYU first (`vehicle-data-obd-can-headunit.md`) | `canbus-and-mcu.md` F4 (FYT best documented); `radio-integrations.md` open question 2 | FYT/UIS7862 unit with MCU and CAN box | SHOULD | M7 | draft |

## Platform and extensibility

| ID | Feature | Evidence | HW | Priority | Milestone | Status |
|---|---|---|---|---|---|---|
| PLUG-01 | Versioned plugin SDK with four types and one sample each (`widgets-and-plugin-platform-sdk.md`, ADR-0001) | `plugin-and-widget-architecture.md` sections 4 and 9; owner goal (extensible from day one) | none | MUST | M4, M8 | draft |
| PLUG-02 | Plugin data groups with user grants bound to package and signing certificate; peer authentication (`widgets-and-plugin-platform-sdk.md`) | `plugin-and-widget-architecture.md` F13, F17, F33; `carwebguru.md` section 5 (plugin receiver with no sender check) | none | MUST | M4 | draft |
| PLUG-04 | Plugin lifecycle without restart: discover, enable, disable, update, quarantine after repeated crashes (`widgets-and-plugin-platform-sdk.md`) | `plugin-and-widget-architecture.md` F30 (provider priority follows the launcher), F26 and F28 (additive contract); quarantine thresholds are a hypothesis | none | MUST | M4 | draft |
| PLUG-05 | Theme and icon-pack plugins limited to token values (`widgets-and-plugin-platform-sdk.md` REQ-PLUG-104) | `carwebguru.md` (paid themes) | none | SHOULD | not scheduled (needs T-052, T-053) | draft |
| PLUG-06 | Data-provider plugins through one signal broker: canonical units, staleness, rate caps, source preference, read-only contract (`widgets-and-plugin-platform-data-providers.md`, ADR-0005) | owner goal (OBD and CAN as data-provider plugins); `plugin-and-widget-architecture.md` F34; `carwebguru.md` section 6 (OBD versus GPS speed) | none | MUST | M4 | draft |
| PLUG-08 | Simulated and replay providers so every vehicle feature is testable without a car (`widgets-and-plugin-platform-data-providers.md`) | `_gap-check.md` "Testing without hardware" | none | MUST | M4, M6 | draft |

## System and settings

| ID | Feature | Evidence | HW | Priority | Milestone | Status |
|---|---|---|---|---|---|---|
| SYS-01 | Quick settings panel, one level, steps instead of sliders, only controls the unit can perform; the only home path to the Day/Night override (`design-language-screens.md`) | hypothesis: steps instead of sliders avoid drag gestures, whose distraction cost `driver-ux-and-safety.md` finds unsourced; DS-45 (one-tap mute) | Wi-Fi, Bluetooth; volume and brightness control unverified (HW-04) | MUST | M2 | draft |
| SYS-02 | Backup, restore and layout or theme sharing in one data-only file via the system file picker, snapshots before import (`shell-backup-and-sharing.md`) | `carwebguru.md` section 2 (`.cwg`, 3.7.0); `agama.md` (settings save, 5.0.2) | storage (USB host for sticks) | MUST | M5 | draft |
| SYS-05 | Performance level Low / Medium / High, cumulative, user-changeable, one registry, contents set by measurement (`shell-performance-level.md`, ADR-0013) | `stradaos.md` (Performance switch); `carwebguru.md` (quality settings) | none | MUST | M5 | draft |
| SYS-06 | Recommend: measures frames on the unit, reads signals only to cap, proposes a level, user decides (`shell-performance-level.md`) | `carwebguru.md` (3D compatibility test); `performance-low-end-android.md` 3.9 and `android-platform-headunits.md` 11.5 (spoofed specs) | none | MUST | M5 | draft |
| SYS-07 | Autostart chain after wake with delays, storage wait and cancel on touch (`boot-resume-and-system-behavior.md`) | `agama.md` manual 4.14; `user-pain-points.md` rank 1; feasibility on API 29+ unknown (spike T-177) | none | SHOULD | M1, M5 | draft |
| SYS-08 | Local, size-capped diagnostics log exported only by the user (`boot-resume-and-system-behavior.md`) | `stradaos.md` 2.9.7, 2.38.0 | none | SHOULD | M1 | draft |
| SYS-09 | Unit check report: what this unit really allows, with "reported" labels where firmware can lie (update-privacy-diagnostics spec) | `android-platform-headunits.md` feature idea 4, 11.5 | none | SHOULD | M1, M2 | draft |
| SYS-10 | Verified releases and opt-in self-update without Play services (update-privacy-diagnostics spec, `engineering-enablement-distribution.md`) | not researched (`_gap-check.md` "Update and distribution"); owner decision HD-11 | network (optional) | SHOULD | M8 | draft |
| SYS-11 | No analytics, ads or remote crash reporting; no Play services; stored location rounded (update-privacy-diagnostics spec) | `stradaos.md` privacy statement; `obd2.md` item 11 | none | MUST | M0, M5 | draft |

## Engineering enablement (not driver-visible; required by the quality bar)

| ID | Feature | Evidence | HW | Priority | Milestone | Status |
|---|---|---|---|---|---|---|
| ENG-01 | Head-unit emulator profiles, JVM screenshot tests, wake scenarios, key injection (`engineering-enablement.md`) | `_gap-check.md` "Testing without hardware" | none | MUST | M0, M2, M7 | draft |
| ENG-02 | Benchmarks, adb-only measurement, Baseline Profile, APK size and StrictMode checks (`engineering-enablement-performance.md`) | `performance-low-end-android.md` 3.6, 3.11 | reference units for real numbers | MUST | M0, M2 | draft |
| ENG-03 | Fake ELM327 with clone defects, fault-injection plugin, read-only audit (`engineering-enablement.md`) | `obd2.md` 3.1; `plugin-and-widget-architecture.md` F27 to F29 | none | MUST | M4, M6 | draft |
| ENG-04 | Licence choice and licence check, tag-signed releases, SDK publishing and API compatibility check (`engineering-enablement-distribution.md`) | not researched (`_gap-check.md` "Licensing and monetization"); owner decisions HD-08, HD-11, HD-19 | none | MUST | M8 | draft |

## Cut or deferred

| ID | Feature | Decision | Reason |
|---|---|---|---|
| CORE-04 | Themes: colors, backgrounds, icon packs | Merged into DES-01 and PLUG-05 | Themes are token values; free-form theming would break the contrast and glance rules |
| WID-03 | Compass | Cut | No pain point or requirement; `vehicle.heading` exists in the signal catalogue for a widget pack that wants it |
| WID-05 | GPS track recording | Cut | Keeps a location history on the unit with no driver need found; conflicts with the privacy rule REQ-SYS-221 |
| WID-07 | Weather widget | Cut | Needs network and an account or key; the launcher makes no network request by default (REQ-SYS-220); no pain point found |
| WID-10 | Tire pressure and vehicle status | Deferred | Needs a TPMS or CAN source; no research documents one. Re-enter as a data-provider plugin |
| MED-02 | Music player with visualizer | Cut | The launcher controls players; it is not one. No pain point found |
| MED-03 | Popular music apps' widgets | Merged into WID-09 | Same AppWidget host |
| NAV-03 | Route guidance inside the launcher | Cut | Navigation apps own routing; the launcher shows their guidance (NAV-02) |
| HW-02 | Rear camera on reverse trigger | Deferred | The launcher only tolerates being covered (CORE-10); camera handoff and parking views were not researched |
| HW-05 | Factory-integrated units | Deferred | HD-18 recommends aftermarket only for v0.1; the adapter contract admits them later without launcher changes |
| PLUG-03 | AppWidget host rendering outside the launcher process | Merged into WID-09, corrected | Research F2 shows RemoteViews inflate in the host process; ADR-0004 contains failures in-process instead |
| PLUG-07 | Plugin store | Deferred | Sideload only until `PLAN.md` open question 4 is answered |
| SYS-03 | Ads-free paid tier | Deferred | HD-17 recommends free for v1; REQ-ENG-044 to -047 apply only if that changes |
| SYS-04 | Opt-in remote crash reporting | Cut | Replaced by SYS-08 (local log, user export); REQ-SYS-220 forbids remote crash reporting |
| (D-UX-22) | UI scale calibration card | Deferred | Hypothesis feature; returns only if T-083 shows units report density wrongly |
| (D-VEH-45) | Guided learning of raw adapter codes | Deferred | No adapter delivers raw codes until a family spike (T-236) succeeds |

## Open items

- Every evidence cell rests on desk research; none is hands-on (`_gap-check.md`). Hardware spikes in the backlog (T-030, T-031, T-119, T-177, T-236 and the hands-on validation issues) turn the key assumptions into recorded facts.
- StradaOS features are cited only from its own documentation; the project is days old (`stradaos.md`).
