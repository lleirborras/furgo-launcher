# Vehicle data: signals, sources, simulation, alerts and trip log

Status: draft
Catalog ref: WID-02 (speed source only), WID-04, WID-08, WID-10, HW-03, HW-05, PLUG-06. CORE-09 consumes this spec's speed, gear and handbrake inputs. Companion specs: `vehicle-data-obd-can-obd2.md` (OBD2 provider), `vehicle-data-obd-can-headunit.md` (head-unit adapters and steering wheel keys).
Hardware: none for the signal set, simulation and replay. GPS for speed and the trip log. Optional sources, specified in the companion specs: OBD (ELM327-class adapter) and CAN (decoder box behind the head-unit MCU, reached through vendor firmware).

## Goal

The driver wants a few vehicle facts on the home screen at a glance (speed, battery voltage, coolant temperature, whether a warning light is on) and a trip record that is always there without pressing anything. The installer wants the launcher to work on any unit with whatever sources exist, and to say plainly which ones do not. This spec defines the vehicle signals, where each can come from on a unit without vendor access, what vehicle sources must do on top of the plugin data-provider contract, the vehicle scenarios and recordings that let the stack be built and tested without a car, threshold alerts, and the trip log.

## Boundaries with other specs

- The data-provider contract, signal broker, sample quality, staleness, last-value cache, batching, visibility-driven subscription, source preference and fallback, the built-in GPS speed provider, the simulated provider and the replay provider belong to `widgets-and-plugin-platform-data-providers.md` (REQ-PLUG-200 to REQ-PLUG-235). This spec does not restate them.
- The built-in signal widget and speed widget belong to `widgets-and-plugin-platform.md` (REQ-PLUG-041 to REQ-PLUG-043).
- The driving state (Parked, Stopped, Moving, Unknown), its hysteresis and its Unknown policy belong to `boot-resume-and-system-behavior-display-and-driving.md` (REQ-SYS-120 to REQ-SYS-122). This spec only supplies its vehicle inputs.
- Routing media commands to the displayed player belongs to `media-phone-navigation.md` (REQ-MEDIA-015). The head-unit spec only captures keys.
- Emulator bridges and the read-only audit around the fakes belong to `engineering-enablement.md` (REQ-ENG-007 to REQ-ENG-011).

## Scope and phasing

The owner placed OBD and CAN after the launcher core, as data-provider plugins. MUST therefore has two meanings here:

- **Day one** (needed before any vehicle plugin exists, because widgets, the driving state and tests depend on them): the vehicle signal set, the vehicle inputs to the driving state, the unit-awake signal, the vehicle scenarios, the recording content and the fakes. REQ-VEH-001 to REQ-VEH-019.
- **Within the vehicle feature**: picker defaults, warning-light tile, alerts and trip log. MUST means "must ship when this feature ships", not "must ship in v0.1". REQ-VEH-020 to REQ-VEH-049.

The companion specs follow the same rule: their MUST items apply when the OBD provider or a head-unit adapter ships.

## What the owner asked for and what competitors do

- Owner: real, useful features only; OBD and CAN later as widget or data-provider plugins; fast on weak hardware; extensible from day one; everything testable without a car.
- CarWebGuru: OBD only through companion apps and a plugin SDK; "use OBD speed instead of GPS speed" setting; automatic trip counter with a 10-minute stop split; gauges bound to any parameter (`carwebguru.md` sections 6, 2, feature ideas 4, 6, 11).
- AGAMA: GPS speedometer with OBD as an alternative; OBD and TPMS from its own companion apps; launcher sleep on power loss or screen off (`agama.md` sections 3, manual 4.8, idea 11).
- StradaOS (GitHub project, maintainer claims): optional OBD panel that opens itself on serious alerts, voice alerts, simulated car (`other-launchers-and-oem-uis.md` section 2).
- Torque and Car Scanner: threshold alarms, demo-mode dashboards, user-filtered signal lists (`obd2.md` 3.9).

Requirements below cite which of these they rest on, or say "hypothesis".

## Evidence base

- `docs/research/obd2.md` (cited as obd2 with section), `canbus-and-mcu.md` (canbus, F1 to F10), `radio-integrations.md` (radio), `plugin-and-widget-architecture.md` (plugin), `android-platform-headunits.md` (platform), `carwebguru.md`, `agama.md`, `other-launchers-and-oem-uis.md`, `user-pain-points.md`, `driver-ux-and-safety.md`.
- `docs/research/_gap-check.md` lists "testing without hardware" and "which signal source supplies ACC, reverse and illumination" as unresolved. The table below answers the second and admits "none"; the simulation section treats the first as a day-one requirement.

No figure here is a measurement made by this project. No head-unit behaviour here is `hands-on`.

## Vehicle signals and where they come from

"Without vendor access" means a stock unit: no root, no shell, no vendor binder; only public Android APIs and a user-supplied OBD adapter. Vendor identifiers are cited by research section only; canbus says each must be re-checked on a unit before use.

| Signal | Launcher use | Without vendor access | Via head-unit adapter (reverse-engineered, per family, unconfirmed on a target unit) | Evidence |
|---|---|---|---|---|
| ACC / ignition | Save on power-down, restore on wake, stop OBD polling | **None reliable.** ACC broadcasts are reported not to reach ordinary apps on Android 8+. Proxy: screen on/off and external power (`unit.awake`, REQ-VEH-013), which is not ignition. OBD supply voltage is a hint only; no threshold is sourced for cars. | Vendor ACC broadcasts per family: canbus F4 item 10 (FYT), F5 (TopWay), F6 (HCN and others) | canbus F3-F6; radio 13; platform 2.7, 3.1-3.9; agama manual 4.8 |
| Reverse | None in v1 beyond surviving the camera covering home | **None.** The MCU or firmware switches the screen; no source shows a third-party launcher receiving the event. | canbus F4 item 5 and item 7 (FYT, per car), F6 (HCN, one unit) | radio 4; canbus F4, F6 |
| Handbrake | Input to the driving state (manual gearbox case) | **None.** | One FYT per-car code and one Hiworld serial bit; nothing general | canbus F2, F4 item 5, F10 |
| Illumination (headlights) | Input to day/night switching (owned by the system spec) | **None.** No illumination broadcast found for any family; time or sunset fallback is required. | Hiworld serial bit for one box; did not reach Android on two documented cars | radio 13; canbus F2, F4 item 6 |
| Speed | Speed widget, driving state, trip log | **GPS** through the built-in provider (REQ-PLUG-230). **OBD PID 0D** when an adapter is connected. | canbus F4 items 3 and 5 (FYT, generic code unconfirmed), F5 (TopWay, unconfirmed), F6 (HCN, some firmware only) | agama 3; carwebguru 6; obd2 3.5; canbus F4-F6 |
| Battery voltage | Voltage tile, low-voltage alert | **OBD adapter voltage read** (works with engine off, no ECU needed). Without OBD: none. | canbus F4 item 7 (FYT, decode unconfirmed); F2 (Raise VW status frame) | obd2 3.4, 3.7 item 6; canbus F2, F4; carwebguru (users ask for voltage without OBD) |

Consequence: on a unit without vendor access and without an OBD adapter, the launcher has GPS speed and the unit-awake proxy, nothing else. Every other vehicle signal is optional, and its absence is a normal state.

## Requirements

### Vehicle signal set and source obligations (day one)

- REQ-VEH-001 (MUST): Every vehicle source (OBD provider, head-unit adapter, vehicle scenarios, replay) publishes only through the data-provider contract (REQ-PLUG-200 to REQ-PLUG-235). No launcher feature or widget reads OBD PIDs, vendor codes or vendor broadcasts directly.
  - Acceptance: a test feeds the same speed from a vehicle scenario, from OBD request/response lines through the OBD command layer, and from the fake head-unit adapter; the samples reaching a broker subscriber are identical except for source id and timestamp.
  - Evidence: obd2 4.1 ("signals, not PIDs"); plugin 4.1 (signal broker); NFR-EXT-008. Hardware: none.
v1 vehicle signal set, referenced by REQ-VEH-002:

| Signal id | Proposed unit | Refresh class | Sources |
|---|---|---|---|
| `vehicle.speed` | km/h | fast | GPS, OBD 0D, adapter |
| `vehicle.battery_voltage` | V | slow | OBD adapter read, PID 42, adapter |
| `engine.coolant_temp` | °C | slow | OBD 05 |
| `engine.rpm` | rpm | fast | OBD 0C, adapter |
| `engine.intake_air_temp` | °C | slow | OBD 0F |
| `vehicle.ambient_temp` | °C | slow | OBD 46, adapter |
| `engine.load` | % | normal | OBD 04 |
| `engine.throttle` | % | normal | OBD 11 |
| `engine.boost` | kPa | fast | OBD 0B minus 33 |
| `vehicle.fuel_level` | % | slow | OBD 2F |
| `engine.oil_temp` | °C | slow | OBD 5C |
| `engine.fuel_rate` | L/h | normal | OBD 5E |
| `engine.maf` | g/s | normal | OBD 10 |
| `vehicle.mil_on` | boolean | slow | OBD 01 01 |
| `vehicle.dtc_count` | count | slow | OBD 01 01 |
| `vehicle.gear_park` | boolean | normal | adapter |
| `vehicle.handbrake` | boolean | normal | adapter |
| `vehicle.reverse` | boolean | fast | adapter |
| `vehicle.illumination` | boolean | slow | adapter |
| `unit.awake` | boolean | slow | launcher (REQ-VEH-013) |

- REQ-VEH-002 (MUST): The signal catalogue (REQ-PLUG-200) contains every signal in the v1 vehicle signal set above, with the listed canonical unit and refresh class. The architect confirms units (data-provider spec open question 4).
  - Acceptance: a catalogue test fails if any listed signal is missing or has a different unit or refresh class.
  - Evidence: obd2 3.5 (PID table, `web`), 3.8 (signals users set up); canbus "What an adapter layer must abstract" item 5 (scaling). Hardware: none.
- REQ-VEH-003 (MUST): Vehicle sources report why a signal is unavailable with one of a fixed set of reasons, delivered through the capability list (REQ-PLUG-202) and provider status (REQ-PLUG-234): `no adapter set up`, `adapter offline`, `unit asleep`, `not provided by this car`, `not available on this unit`.
  - Acceptance: a test drives the vehicle scenarios through each case and checks that a bound widget receives the matching reason key.
  - Evidence: canbus idea 9 and F4 item 6 (signals absent per car); obd2 3.5 (no PID except 00 is mandatory), 4 idea 6. Hardware: none.
- REQ-VEH-005 (MUST): Each vehicle source converts raw values (PID formulas, vendor scaling such as ×100 or ×10 with offsets) to the canonical unit inside the source. No consumer sees source-specific scaling. Display conversion is the user setting of REQ-PLUG-201.
  - Acceptance: tests for each OBD decoder and the fake adapter assert canonical units at the contract boundary.
  - Evidence: canbus F2, F4 (speed ×100, temperature ×10, per-unit voltage formulas); obd2 3.5. Hardware: none.
- REQ-VEH-008 (SHOULD): Until the owner records a default speed source order, `vehicle.speed` prefers GPS, because GPS exists on every target unit without an adapter; the user can prefer the vehicle source (REQ-PLUG-223).
  - Acceptance: with no stored preference and both a GPS and an OBD speed source live, the speed widget shows the GPS source mark.
  - Evidence: carwebguru 6 (OBD speed is an opt-in setting, 3.6.2); agama 3 (OBD as alternative). The default is a hypothesis; no source compares accuracy. Hardware: GPS; OBD optional.
- REQ-VEH-009 (SHOULD): `vehicle.speed` declares smoothing in its metadata (as REQ-PLUG-212 allows) with a bounded lag, and the smoothed value never leaves the min and max of the raw samples in the window.
  - Acceptance: a replayed GPS session with jitter yields displayed steps below a set bound and values within the raw window's range.
  - Evidence: carwebguru 6 (users complain of a jumpy readout; vendor added smoothing in 3.4.9 and 3.6.3). Bound and window are hypothesis values to tune on a drive. Hardware: GPS.

### Vehicle inputs to the driving state (day one)

- REQ-VEH-010 (MUST): The driving state (REQ-SYS-120) receives the selected `vehicle.speed` with its quality. A stale, offline or unsupported speed is passed as absent, never as zero.
  - Acceptance: a replay with GPS loss shows the driving-state input changes to absent after the stale age; no zero is passed while the sample is not live.
  - Evidence: driver-ux 4.4 DS-50 to DS-52; REQ-SYS-120. Hardware: GPS or OBD or head-unit adapter.
- REQ-VEH-011 (MUST): When an adapter provides `vehicle.gear_park` or `vehicle.handbrake`, the driving state receives them; when they are unsupported, the input is absent and the driving state uses speed only.
  - Acceptance: with the fake adapter providing handbrake on and speed below the threshold, the driving state reports Parked; with handbrake unsupported it never reports Parked from the handbrake rule.
  - Evidence: driver-ux 3.4, DS-50; canbus F10 (handbrake rarely available). Hardware: CAN via head-unit adapter (FYT-class unit with a decoder box).
- REQ-VEH-012 (MUST): The vehicle layer makes no fallback decision of its own when no speed source exists. It reports all inputs as absent, so the single Unknown policy of REQ-SYS-121 applies everywhere.
  - Acceptance: fault injection with no GPS fix and no vehicle source: the driving state reports Unknown, and a code search finds no vehicle-layer branch that assumes Parked or Moving.
  - Evidence: driver-ux DS-52 (unknown must be a written decision); REQ-SYS-121. Hardware: none.

### Unit awake and recovery (day one)

- REQ-VEH-013 (MUST): The launcher publishes `unit.awake` from screen on/off and external power connect/disconnect events, labelled as a proxy, not ignition. Vehicle sources and the trip log use it to pause and resume.
  - Acceptance: Robolectric: screen-off or power-disconnected gives `unit.awake=false`; screen-on gives `true`; the signal metadata says "proxy".
  - Evidence: agama manual 4.8 (sleep on power loss or screen off); radio 13 and platform 2.7, 3.9 (ACC broadcasts unreliable on Android 8+). Hardware: none.
- REQ-VEH-014 (MUST): After any wake, including a fast wake into a fresh process, vehicle sources reconnect and vehicle signals return to live without user action. Nothing depends on an ACC broadcast or `BOOT_COMPLETED`.
  - Acceptance: emulator test kills the launcher process and restarts it without a boot broadcast; signals from the vehicle scenario return to live with no input.
  - Evidence: platform 3.2-3.4 and the consequence after 3.10 (three wake outcomes); radio 13. Real-unit confirmation is a spike. Hardware: none for the test.

### Simulation, recording and fakes (day one)

- REQ-VEH-015 (MUST): The simulated provider (REQ-PLUG-231) ships vehicle scenarios covering every signal in REQ-VEH-002: idle, urban drive with stops, motorway, engine-off with voltage only, coolant ramp past a limit, low voltage, warning light with codes, adapter drop and recovery, and a car that lacks fuel level and oil temperature.
  - Acceptance: each scenario runs twice with the same seed and gives identical sequences; every v1 vehicle signal appears live in at least one scenario.
  - Evidence: obd2 4 idea 16 and 3.9 (Car Scanner demo mode); other-launchers 2 (StradaOS simulated car); _gap-check "testing without hardware". Hardware: none.
- REQ-VEH-016 (MUST): The recorded-session format chosen for REQ-PLUG-232 carries, besides signal samples, the raw OBD request and response lines and head-unit adapter events (keys, ACC proxy, bind state), each timestamped, with a format version.
  - Acceptance: a recording containing all three kinds round-trips without loss; its raw OBD lines drive the fake ELM327 (REQ-VEH-017) to reproduce the recorded samples; an unknown major version is rejected with a clear error.
  - Evidence: _gap-check "replaying recorded OBD/CAN sessions" missing; obd2 7 gap 5 (link behaviour needs hands-on). Hardware: none.
- REQ-VEH-017 (MUST): The test suite contains a fake ELM327 that answers from scripted behaviour, including the documented clone defects (2-byte request truncation, `?` for unsupported AT commands, freeze on large responses, `LV RESET` and `ERR94` resets), so the OBD provider is tested without an adapter. Details in `vehicle-data-obd-can-obd2.md`.
  - Acceptance: one test per defect profile runs the OBD init and polling against the fake and passes.
  - Evidence: obd2 3.1 item 4 (FORScan defect classes), 3.4 (status strings). Hardware: none.
- REQ-VEH-018 (MUST): The test suite contains a fake head-unit adapter that emits scripted key events with press durations, ACC-proxy events, capability states, bind timeouts and binder death. Details in `vehicle-data-obd-can-headunit.md`.
  - Acceptance: key mapping and adapter-recovery tests run on the JVM against the fake with no device.
  - Evidence: canbus F4 item 11 (silent bind failure, binder death); _gap-check "fake MCU and key events". Hardware: none.
- REQ-VEH-019 (SHOULD): The user can record a session on a real unit to a local file (opt-in) so field problems become replay fixtures. The VIN is masked by default.
  - Acceptance: with recording on and a scenario that reports a VIN, the file is in the documented format and the VIN is masked; with recording off no file is written.
  - Evidence: _gap-check (no hardware test harness); obd2 6 risk 11 and plugin 4.6 (VIN identifies the vehicle). Masking default is a hypothesis pending a privacy decision. Hardware: none to test; OBD adapter for real recordings.

### Vehicle widgets (within the feature)

The signal and speed widgets themselves are REQ-PLUG-041 to REQ-PLUG-043. This section fixes which vehicle signals are offered and one vehicle-specific tile.

- REQ-VEH-023 (MUST): The default vehicle set in the widget picker is speed, battery voltage, coolant temperature and the warning-light tile; fuel level, intake or ambient temperature, oil temperature and boost are added when a source reports them supported. Unsupported signals are not offered.
  - Acceptance: with a scenario that lacks fuel level, the picker does not list fuel level; with the full scenario it lists all eight.
  - Evidence: obd2 3.8 (availability table), 4 ideas 3, 8, 9, 14. Hardware: OBD adapter or head-unit adapter.
- REQ-VEH-024 (SHOULD): Engine speed is offered under "more", not in the default set. Fuel trims, load and throttle are offered only on a parked detail screen, not as home widgets.
  - Acceptance: the picker shows rpm under "more" and does not list fuel trims, load or throttle; the detail screen lists them.
  - Evidence: obd2 3.8 (trims are diagnostic, not glance values; rpm matters only without a tachometer). Hardware: OBD adapter.
- REQ-VEH-026 (MUST): A warning-light tile shows whether the engine warning light is on and the stored code count. Tapping it opens the code list (REQ-VEH-124) while Parked; while Moving it shows only the count.
  - Acceptance: with the warning-light scenario, the tile shows on and the count; in Parked the code list opens; in Moving the tap shows the count only.
  - Evidence: obd2 3.8 ("is it safe to keep driving", universal), 4 idea 14; driver-ux 3.4 (limited content while moving). Hardware: OBD adapter.

### Alerts (within the feature)

- REQ-VEH-030 (MUST): The user can set a minimum and a maximum per numeric vehicle signal. Crossing a limit raises one glanceable alert naming the signal and value; it clears with hysteresis and does not repeat more often than a set interval.
  - Acceptance: a replay oscillating around the limit raises one alert, not one per oscillation; crossing back by the hysteresis clears it.
  - Evidence: Torque alarms on min and max (obd2 3.9); StradaOS panel opens on serious alerts (other-launchers 2). Hysteresis and interval are hypothesis values. Hardware: OBD adapter or head-unit adapter.
- REQ-VEH-031 (MUST): Alerts never fire from stale, unsupported or offline values. Loss of the source produces at most one passive status change, never a modal dialog while moving.
  - Acceptance: a replay that drops the adapter mid-alert raises no new alert and no dialog; the source status changes once.
  - Evidence: obd2 4 idea 6 (never an error dialog while driving); driver-ux 3.5 (heads-up only for drive-critical items). Hardware: none to test.
- REQ-VEH-032 (SHOULD): Default limits ship for coolant temperature (high) and battery voltage (low); the user can turn each off. Values are an owner decision.
  - Acceptance: a fresh install running the coolant-ramp and low-voltage scenarios raises both default alerts; turning one off suppresses it.
  - Evidence: obd2 3.8 and 4 idea 10; other-launchers 2 (StradaOS alerts for overheating and charging problems). No source gives values. Hardware: OBD adapter.

### Trip log (within the feature)

- REQ-VEH-040 (MUST): A trip starts when the driving state becomes Moving and ends after a configurable time not Moving or with `unit.awake` false (default 10 minutes). No start button.
  - Acceptance: a replay with two drives separated by a 12-minute stop gives two trips; with an 8-minute stop it gives one.
  - Evidence: carwebguru (automatic trip counter, 10-minute split, a setting since 3.4.x). Hardware: GPS or vehicle speed.
- REQ-VEH-041 (MUST): Each trip records start time, end time, distance, moving time, stationary time and average moving speed.
  - Acceptance: a replay with known distance and timing gives values within a stated tolerance.
  - Evidence: carwebguru (fields of its trip counter). Hardware: GPS or vehicle speed.
- REQ-VEH-042 (MUST): Trip data survives abrupt power loss: at most the last persist interval is lost, and no trip shows negative or reset values after restart.
  - Acceptance: a test kills the process at random points during a replayed trip and restarts; the recovered trip is monotonic and loses no more than one persist interval.
  - Evidence: user-pain-points rank 7 (trip counter resets and goes negative after shutdown, `unverified (snippet)`); platform 3.2 (processes killed at sleep). Hardware: none to test.
- REQ-VEH-043 (SHOULD): Fuel used per trip is shown only when the vehicle provides fuel rate (PID 5E) or, for petrol engines only, mass air flow; it is labelled as an estimate. For diesel without fuel rate, or an unknown fuel type, the field is hidden.
  - Acceptance: replays with 5E, with MAF on petrol, with MAF on diesel and with neither show: value, estimate, hidden, hidden.
  - Evidence: obd2 3.8 (MAF method invalid for diesel), 4 idea 13. Hardware: OBD adapter.
- REQ-VEH-044 (SHOULD): Trip history stays on the unit; the user can delete all trips; retention length is a setting.
  - Acceptance: delete-all leaves no trip records in storage; the trip log uses no network permission.
  - Evidence: obd2 6 risk 11 (trip logs are personal data); _gap-check (privacy not researched). Retention default is open. Hardware: none.

## Out of scope

- Broker, staleness, batching, source preference mechanics and generic widgets (plugin specs).
- Driving-state computation and the Unknown policy (system spec).
- Widget visuals and alert presentation (designer). Day/night logic (system spec); this spec only names the illumination signal.
- Writing to the vehicle in any form (companion specs).
- Module layout, persistence technology and IPC mechanism (architect).

## Open questions

1. Default speed source order (REQ-VEH-008): owner decision; GPS-first is a hypothesis.
2. Default alert limits for coolant and voltage (REQ-VEH-032): no source; owner decision or researcher pass.
3. Trip retention default (REQ-VEH-044), and whether GPX/KML export is wanted later.
4. Stale ages per refresh class, smoothing window and trip persist interval: architect numbers, set from replays and a drive test.
5. Recording format (REQ-VEH-016 content, REQ-PLUG-232 format): architect, data-provider spec open question 3.
6. Whether `stopped` counts as restricted for the warning-tile code list (REQ-VEH-026): follows the designer's restricted-state rule.

## Assumptions

- Screen on/off and power connect/disconnect broadcasts reach the launcher on target units. The APIs are platform-documented; behaviour across head-unit sleep is unverified (platform 3).
- GPS is present on every target unit (unverified per unit; the data-provider spec makes the same assumption).
- The data-provider contract is as drafted in REQ-PLUG-200 to REQ-PLUG-235, on top of ADR-0001 (proposed, not accepted).

## Cut or deferred

| Candidate | Decision | Reason |
|---|---|---|
| Reverse-triggered launcher behaviour (auto camera, overlay, mute) | Cut | The MCU switches the screen; no source shows a launcher receiving the event (radio 4). The launcher only has to survive being covered, which the system spec covers. |
| Door, parking-sensor and steering-angle display | Deferred | Data exists only through per-car, per-family reverse-engineered codes that conflict between sources (canbus F4 item 5). Revisit after a head-unit spike succeeds on a real unit. |
| TPMS widget | Deferred | TPMS lives in accessory apps that expose no data to other apps as far as any source shows (radio 6). |
| 0-100 timer, G-meter, horsepower estimate, lap timing | Cut (vanity) | No driver pain point cites them and they invite use while driving. They appear only as feature-list items (LiteDash, Torque reviews: other-launchers 2, obd2 3.9). |
| Mirrored head-up display mode | Cut | A phone feature (Car Scanner, obd2 3.9); a fixed head-unit screen cannot act as a windscreen reflector. |
| Interpolated "smooth" gauges | Cut | Invents values (obd2 3.6 item 8). Bounded, declared smoothing for speed only (REQ-VEH-009). |
| Diesel particulate filter widget and manufacturer profiles | Deferred | Needs per-engine identifiers from forum threads, units unconfirmed, and the worst clones cannot send the requests (obd2 3.5, 6 risk 7). Revisit with a verified profile for the owner's vehicle. |
| Custom PID editor UI | Deferred | Expert feature (obd2 3.9); depends on manufacturer profiles above. |
| Voice alerts | Deferred | StradaOS has them (other-launchers 2); audio focus and TTS on head units are not researched (_gap-check). |
| GPX/KML trip export, trip calendar and map | Deferred | CarWebGuru offers them; parked-only, low-frequency. Revisit after the trip log ships. |
| Fuel consumption on diesel from MAF | Cut | Method does not apply to lean-burn engines (obd2 3.8). |
| Engine-running detection from a voltage threshold | Deferred | Only an STN example threshold exists (obd2 3.7 item 6); no source for cars. Hypothesis to test in the OBD spike. |
| Clearing trouble codes | Cut for v1 | A write that erases emissions data; the app carries the confirmation duty (obd2 3.11 item 1). Not needed to answer "is it safe to keep driving". |
| Torque bridge provider | Deferred | `ITorqueService` was not read; feasibility unverified (obd2 7 gap 9, plugin idea 12). |
