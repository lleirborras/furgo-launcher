# Draft backlog: vehicle data (OBD, CAN/MCU, wheel keys, alerts, trip log, simulation)

Draft issues for the synthesis step. Format per `docs/workflow/issue-schema.md`, except: `id` is `D-VEH-NN`, `depends_on` lists draft ids, and body sections use `###` so each issue stays under its `##` heading.

Specs:
- `docs/specs/vehicle-data-obd-can.md` (main: vehicle signal set, driving-state inputs, simulation, alerts, trip log)
- `docs/specs/vehicle-data-obd-can-obd2.md` (OBD2 provider)
- `docs/specs/vehicle-data-obd-can-headunit.md` (head-unit adapters, wheel keys)

Conventions:
- The repository bootstrap (issue #1, `docs/workflow/implementation-workflow.md` section 14) precedes everything and is not listed, as in the sibling drafts.
- Cross-domain ids used: D-PLUG-01 (ADR-0001), D-PLUG-03 (signal schema), D-PLUG-04 (broker cache), D-PLUG-05 (broker subscriptions), D-PLUG-07 (simulated provider), D-PLUG-08 (replay provider), D-PLUG-11 (rebind back-off), D-PLUG-16 (widget picker model), D-PLUG-21 and D-PLUG-22 (plugin IPC and peer authentication) from `plugins.md`; D-SYS-01 and D-SYS-06 (state persistence), D-SYS-23 (driving state), D-SYS-26 (unit capability report) from `system.md`; D-MEDIA-21 (media command routing) from `media-phone-nav.md`; D-CORE-01 (UI toolkit) from `shell.md`.
- Launcher-side vehicle code goes in `:app` under a `vehicle` package, as the sibling drafts do. The OBD command layer goes in a separate module; `:vehicle-obd` in verify lines is provisional, D-VEH-19 fixes the name and D-VEH-20 creates the module.
- `overnight: true` only for pure logic or Robolectric/emulator work against fakes whose remaining open items are dependencies listed in `depends_on`.
- Requirements without an issue on purpose: REQ-VEH-122 (BLE) and REQ-VEH-123 (Wi-Fi) are COULD and wait for demand; REQ-VEH-211 and REQ-VEH-212 (MTC and other families) wait for a unit of that family.

## D-VEH-01 [vehicle] Add the v1 vehicle signal set to the signal catalogue

```agent-meta
id: D-VEH-01
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-001, REQ-VEH-002, REQ-VEH-005]
depends_on: [D-PLUG-03]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/vehicle/signals/**
  - app/src/test/**/vehicle/signals/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*VehicleSignalSet*'
```

### Goal
Every vehicle value the launcher can show has one name and one unit, whatever source supplies it.

### Acceptance criteria
- [ ] Every signal in the main spec's v1 vehicle signal set is in the catalogue with the listed unit and refresh class; a test fails on any difference (REQ-VEH-002).
- [ ] A test asserts no vehicle signal id encodes a PID or vendor code (REQ-VEH-001).
- [ ] Unit conversion tests from D-PLUG-03 cover every vehicle unit in the table (REQ-VEH-005).

### Out of scope
Schema and conversion code (D-PLUG-03).

### Notes
Units are proposals until the architect confirms them (data-provider spec open question 4).

## D-VEH-02 [vehicle] Map vehicle source states to unavailability reasons

```agent-meta
id: D-VEH-02
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-003]
depends_on: [D-VEH-01, D-PLUG-07]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/vehicle/status/**
  - app/src/test/**/vehicle/status/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*VehicleUnavailableReason*'
```

### Goal
An empty vehicle tile always says why: no adapter, adapter offline, unit asleep, not in this car, or not on this unit.

### Acceptance criteria
- [ ] Each of the five reasons is produced from the matching simulated-provider status or capability case and reaches a bound widget as its reason key (REQ-VEH-003).

### Out of scope
Reason wording and widget visuals.

### Notes
Uses the provider status of REQ-PLUG-234.

## D-VEH-03 [vehicle] Declare bounded smoothing for vehicle speed

```agent-meta
id: D-VEH-03
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-009, REQ-VEH-008]
depends_on: [D-VEH-01, D-PLUG-04]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/vehicle/speed/**
  - app/src/test/**/vehicle/speed/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SpeedSmoothing*'
```

### Goal
The speed readout is steady without lying.

### Acceptance criteria
- [ ] On a jittery replay fixture, displayed steps stay below the set bound and inside the raw window's min and max (REQ-VEH-009).
- [ ] Speed metadata declares smoothing, as REQ-PLUG-212 requires (REQ-VEH-009).
- [ ] With no stored preference and GPS and OBD speed both live, GPS is selected (REQ-VEH-008).

### Out of scope
Source preference mechanics (D-PLUG-06).

### Notes
Bound and window are placeholders until a drive test. The GPS-first default may change after D-VEH-06.

## D-VEH-04 [vehicle] Feed speed, gear and handbrake into the driving state

```agent-meta
id: D-VEH-04
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-010, REQ-VEH-011, REQ-VEH-012]
depends_on: [D-VEH-01, D-SYS-23, D-PLUG-05]
area: vehicle
size: S
risk: med
overnight: true
files_hint:
  - app/src/main/**/vehicle/driving/**
  - app/src/test/**/vehicle/driving/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*DrivingInputs*'
```

### Goal
The driving state gets honest inputs: absent when unknown, never a fake zero.

### Acceptance criteria
- [ ] Speed that is stale, offline or unsupported reaches the driving state as absent (REQ-VEH-010).
- [ ] Handbrake and park-gear from the fake adapter reach the driving state; unsupported means absent (REQ-VEH-011).
- [ ] With no source at all, the driving state reports Unknown and the vehicle layer contains no Parked or Moving fallback (REQ-VEH-012).

### Out of scope
The state machine and Unknown policy (D-SYS-23).

### Notes
Uses the fake adapter from D-VEH-39 when available; a stub input is enough for this issue.

## D-VEH-05 [vehicle] Publish the unit.awake proxy signal

```agent-meta
id: D-VEH-05
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-013]
depends_on: [D-VEH-01, D-PLUG-05]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/vehicle/awake/**
  - app/src/test/**/vehicle/awake/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*UnitAwake*'
```

### Goal
Vehicle sources and the trip log pause when the unit sleeps, without relying on ACC broadcasts that do not reach apps.

### Acceptance criteria
- [ ] Robolectric: screen-off or power-disconnected gives `unit.awake=false`; screen-on gives `true` (REQ-VEH-013).
- [ ] Signal metadata labels it a proxy, not ignition (REQ-VEH-013).

### Out of scope
Vendor ACC broadcasts. Start-path classification (D-SYS-05).

### Notes
Real-unit behaviour across sleep is unverified (platform 3); see D-VEH-37 and D-VEH-46.

## D-VEH-06 [vehicle] Record owner decisions for vehicle defaults

```agent-meta
id: D-VEH-06
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-008, REQ-VEH-032, REQ-VEH-044]
depends_on: []
area: vehicle
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/vehicle-data-obd-can.md
verify:
  - scripts/check-specs.sh
```

### Goal
Settle the vehicle defaults the spec leaves open, so builders do not invent them.

### Acceptance criteria
- [ ] Default speed source order confirmed or changed (REQ-VEH-008).
- [ ] Default coolant-high and voltage-low limits chosen, with a source or recorded as owner choice (REQ-VEH-032).
- [ ] Trip retention default chosen (REQ-VEH-044).
- [ ] Main spec open questions 1 to 3 closed by the analyst; decision lines added to PLAN.md.

### Out of scope
Code.

### Notes
needs-human: product decisions for the owner.

## D-VEH-07 [vehicle] Add vehicle scenarios to the simulated provider

```agent-meta
id: D-VEH-07
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-015]
depends_on: [D-VEH-01, D-PLUG-07]
area: vehicle
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/**/provider/sim/vehicle/**
  - app/src/test/**/provider/sim/vehicle/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*VehicleScenario*'
```

### Goal
Every vehicle tile, alert and the trip log can be seen and tested without a car.

### Acceptance criteria
- [ ] Scenarios: idle, urban drive with stops, motorway, engine-off voltage only, coolant ramp, low voltage, warning light with codes, adapter drop and recovery, car without fuel level and oil temperature (REQ-VEH-015).
- [ ] Same seed gives identical sequences; every v1 vehicle signal is live in at least one scenario (REQ-VEH-015).

### Out of scope
The simulated provider itself (D-PLUG-07).

### Notes
Later issues use these scenarios as fixtures.

## D-VEH-08 [vehicle] Extend recordings with raw OBD lines and adapter events

```agent-meta
id: D-VEH-08
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-016]
depends_on: [D-PLUG-08]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/provider/sim/**
  - app/src/test/**/provider/sim/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*VehicleRecording*'
```

### Goal
One recording from a real drive reproduces both the values and the adapter traffic behind them.

### Acceptance criteria
- [ ] A recording with signal samples, raw OBD lines and adapter events round-trips without loss (REQ-VEH-016).
- [ ] Unknown major version is rejected with a clear error (REQ-VEH-016).

### Out of scope
Replay engine and base format (D-PLUG-08). Driving the fake ELM327 from raw lines (D-VEH-22).

### Notes
The base format comes from the architect via D-PLUG-08.

## D-VEH-09 [vehicle] Record sessions on the unit with VIN masking

```agent-meta
id: D-VEH-09
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-019]
depends_on: [D-VEH-08]
area: vehicle
size: S
risk: med
overnight: true
files_hint:
  - app/src/main/**/vehicle/record/**
  - app/src/test/**/vehicle/record/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SessionRecorder*'
```

### Goal
A field problem can be captured on the unit and turned into a test fixture without leaking the VIN.

### Acceptance criteria
- [ ] Recording on writes the documented format with the VIN masked; recording off writes nothing (REQ-VEH-019).

### Out of scope
Sharing or uploading recordings. Settings UI.

### Notes
Masking default is a hypothesis pending a privacy decision; security-reviewer sees this slice.

## D-VEH-10 [vehicle] Verify vehicle signals recover after process death without a boot broadcast

```agent-meta
id: D-VEH-10
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-014]
depends_on: [D-VEH-05, D-VEH-07, D-PLUG-05]
area: vehicle
size: S
risk: med
overnight: true
files_hint:
  - app/src/androidTest/**/vehicle/**
verify:
  - ./gradlew :app:connectedDebugAndroidTest
```

### Goal
After a sleep kill or fast wake, vehicle tiles come back live on their own.

### Acceptance criteria
- [ ] Emulator: kill the launcher process with another app in front, return home without a boot broadcast; scenario signals return to live with no input (REQ-VEH-014).

### Out of scope
Real-unit wake outcomes (D-VEH-37).

### Notes
Runs on the CI emulator job. Complements the generic wake scenarios of REQ-ENG-008.

## D-VEH-11 [vehicle] Evaluate threshold alerts with hysteresis and stale suppression

```agent-meta
id: D-VEH-11
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-030, REQ-VEH-031]
depends_on: [D-VEH-01, D-PLUG-04]
area: vehicle
size: M
risk: med
overnight: true
files_hint:
  - app/src/main/**/vehicle/alert/**
  - app/src/test/**/vehicle/alert/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*VehicleAlert*'
```

### Goal
A real overheating or low-voltage condition raises one clear alert; noise and lost data do not.

### Acceptance criteria
- [ ] Min and max per signal; oscillation around a limit raises one alert; hysteresis clears it; repeat interval honoured (REQ-VEH-030).
- [ ] No alert from stale, unsupported or offline values; source loss gives one passive status change and no dialog (REQ-VEH-031).

### Out of scope
Alert presentation (D-VEH-18). Default limit values (D-VEH-12).

### Notes
Uses the coolant-ramp and adapter-drop scenarios from D-VEH-07 when present.

## D-VEH-12 [vehicle] Apply the default coolant and voltage alert limits

```agent-meta
id: D-VEH-12
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-032]
depends_on: [D-VEH-11, D-VEH-06, D-VEH-07]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/vehicle/alert/**
  - app/src/test/**/vehicle/alert/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*DefaultAlertLimits*'
```

### Goal
A fresh install warns about overheating and a weak battery without any setup.

### Acceptance criteria
- [ ] Coolant-ramp and low-voltage scenarios raise the default alerts on a fresh install; turning one off suppresses it (REQ-VEH-032).

### Out of scope
Limit values (D-VEH-06 decides them).

### Notes
None.

## D-VEH-13 [vehicle] Segment trips automatically from driving state and unit.awake

```agent-meta
id: D-VEH-13
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-040, REQ-VEH-041]
depends_on: [D-SYS-23, D-VEH-05, D-VEH-07]
area: vehicle
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/**/vehicle/trip/**
  - app/src/test/**/vehicle/trip/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*TripSegment*'
```

### Goal
Every drive is recorded with no start button.

### Acceptance criteria
- [ ] Two drives with a 12-minute stop give two trips; an 8-minute stop gives one; split time is a setting (REQ-VEH-040).
- [ ] Start, end, distance, moving time, stationary time and average moving speed match the fixture within tolerance (REQ-VEH-041).

### Out of scope
Persistence (D-VEH-14), fuel (D-VEH-15), trip UI.

### Notes
Default split of 10 minutes follows CarWebGuru's automatic trip counter.

## D-VEH-14 [vehicle] Persist trips so they survive power loss

```agent-meta
id: D-VEH-14
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-042, REQ-VEH-044]
depends_on: [D-VEH-13, D-SYS-06]
area: vehicle
size: M
risk: med
overnight: true
files_hint:
  - app/src/main/**/vehicle/trip/**
  - app/src/test/**/vehicle/trip/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*TripStore*'
```

### Goal
Trip data never resets or goes negative after the unit loses power.

### Acceptance criteria
- [ ] Kill at random points during a replayed trip; the recovered trip is monotonic and loses at most one persist interval (REQ-VEH-042).
- [ ] Delete-all removes every trip; retention is a setting; no network use (REQ-VEH-044).

### Out of scope
Export formats (deferred).

### Notes
Uses the atomic state store of D-SYS-06. Retention default from D-VEH-06; a named placeholder is allowed until then.

## D-VEH-15 [vehicle] Show trip fuel only where the vehicle supports a valid method

```agent-meta
id: D-VEH-15
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-043]
depends_on: [D-VEH-13]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/vehicle/trip/**
  - app/src/test/**/vehicle/trip/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*TripFuel*'
```

### Goal
Drivers never see a wrong fuel figure; a diesel without fuel rate shows none.

### Acceptance criteria
- [ ] Fixtures with fuel rate, MAF on petrol, MAF on diesel and neither give value, estimate, hidden, hidden (REQ-VEH-043).

### Out of scope
Range estimation.

### Notes
The MAF formula source is thin (obd2 7 gap 14); the estimate label is mandatory.

## D-VEH-16 [vehicle] Offer only supported vehicle signals in the widget picker

```agent-meta
id: D-VEH-16
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-023, REQ-VEH-024]
depends_on: [D-VEH-01, D-PLUG-16]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/vehicle/picker/**
  - app/src/test/**/vehicle/picker/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*VehiclePicker*'
```

### Goal
The picker shows what this car can show, with the useful few first.

### Acceptance criteria
- [ ] Default set as in the spec; signals a source does not report are absent (REQ-VEH-023).
- [ ] rpm under "more"; trims, load and throttle only on the detail list (REQ-VEH-024).

### Out of scope
Picker UI.

### Notes
None.

## D-VEH-17 [vehicle] Model the warning-light tile and its parked-only code list

```agent-meta
id: D-VEH-17
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-026]
depends_on: [D-VEH-01, D-VEH-07, D-SYS-23]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/vehicle/warning/**
  - app/src/test/**/vehicle/warning/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*WarningLightTile*'
```

### Goal
The driver sees at a glance whether the engine warning light is on and how many codes are stored.

### Acceptance criteria
- [ ] Tile state shows on/off and count from the warning-light scenario (REQ-VEH-026).
- [ ] Tap opens the code list in Parked and shows the count only in Moving (REQ-VEH-026).

### Out of scope
Rendering (D-VEH-18). Code descriptions.

### Notes
None.

## D-VEH-18 [vehicle] Render the warning-light tile, code list and alert presentation

```agent-meta
id: D-VEH-18
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-026, REQ-VEH-030]
depends_on: [D-VEH-17, D-VEH-11, D-CORE-01]
area: vehicle
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/vehicle/ui/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*WarningLightUi*' --tests '*VehicleAlertUi*'
  - ./gradlew :app:assembleDebug
```

### Goal
Warnings appear on home in the designed, glanceable form.

### Acceptance criteria
- [ ] Tile and code list render each state from D-VEH-17 (REQ-VEH-026).
- [ ] An alert from D-VEH-11 renders as designed, with no modal dialog (REQ-VEH-030).

### Out of scope
Signal and speed widgets (D-PLUG-25).

### Notes
needs-human: waits for designer screens for the tile, list and alert.

## D-VEH-19 [vehicle] Record ADR for OBD provider packaging, command layer and USB library

```agent-meta
id: D-VEH-19
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-100, REQ-VEH-121]
depends_on: [D-PLUG-01]
area: vehicle
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/adr/**
verify:
  - ls docs/specs/adr/*obd*.md
  - scripts/check-specs.sh
```

### Goal
Settle how the OBD provider ships and which code is written in-house, so the command-layer issues can run unattended.

### Acceptance criteria
- [ ] Separate APK or separate process, with memory and process-count reasoning against NFR-PERF-005 (REQ-VEH-100).
- [ ] In-house command layer or an existing library, using the licences and gaps in obd2 3.10 (REQ-VEH-100).
- [ ] USB serial: library or in-house (REQ-VEH-121).
- [ ] Name, language and test task of the command-layer module, replacing the provisional `:vehicle-obd` in D-VEH-20 to D-VEH-32.

### Out of scope
The plugin contract (D-PLUG-01).

### Notes
needs-human: architect decision; any library needs an accepted ADR.

## D-VEH-20 [vehicle] Create the OBD command-layer module and parse ELM327 responses

```agent-meta
id: D-VEH-20
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-106]
depends_on: [D-VEH-19]
area: vehicle
size: M
risk: low
overnight: true
files_hint:
  - settings.gradle*
  - vehicle-obd/build.gradle*
  - vehicle-obd/src/main/**/elm/**
  - vehicle-obd/src/test/**/elm/**
verify:
  - ./gradlew :vehicle-obd:testDebugUnitTest --tests '*ElmResponseParser*'
```

### Goal
Every reply from any clone is understood or classified, so a quirky adapter never crashes the provider.

### Acceptance criteria
- [ ] The module named in D-VEH-19 exists, is included in the build, and its tests run in the CI unit job (REQ-VEH-106).
- [ ] Table-driven test covers spaced, unspaced and echoed replies, two-ECU replies, `SEARCHING...` and each status string in the spec (REQ-VEH-106).
- [ ] An unknown string maps to a defined unknown-response outcome (REQ-VEH-106).

### Out of scope
Value decoding (D-VEH-21).

### Notes
If the module is pure JVM, its test task must be added to the CI unit job; that change touches `.github/` and is a needs-human follow-up.

## D-VEH-21 [vehicle] Decode standard PIDs and adapter voltage

```agent-meta
id: D-VEH-21
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-107]
depends_on: [D-VEH-20]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - vehicle-obd/src/main/**/pid/**
  - vehicle-obd/src/test/**/pid/**
verify:
  - ./gradlew :vehicle-obd:testDebugUnitTest --tests '*PidDecoder*'
```

### Goal
Raw bytes become correct values in canonical units.

### Acceptance criteria
- [ ] Known inputs decode to expected values for PIDs 04, 05, 0B, 0C, 0D, 0F, 10, 11, 2F, 33, 42, 46, 5C, 5E and the adapter voltage read (REQ-VEH-107).
- [ ] Boost is 0B minus 33 (REQ-VEH-107).

### Out of scope
Manufacturer PIDs.

### Notes
Formulas are `web`-sourced; real-vehicle vectors come from D-VEH-37.

## D-VEH-22 [vehicle] Build the fake ELM327 with clone defect profiles

```agent-meta
id: D-VEH-22
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-017]
depends_on: [D-VEH-20]
area: vehicle
size: M
risk: low
overnight: true
files_hint:
  - vehicle-obd/src/test/**/fake/**
verify:
  - ./gradlew :vehicle-obd:testDebugUnitTest --tests '*FakeElm*'
```

### Goal
The OBD provider can be built and regression-tested with no adapter and no car.

### Acceptance criteria
- [ ] Profiles: full; v1.5-class (`?` to the AT commands in obd2 3.1 item 4); v2.1-class (2-byte request truncation); freeze on large response; `LV RESET`; `ERR94` (REQ-VEH-017).
- [ ] Prompt timing, `STOPPED` on early input, configurable request rate, multi-ECU replies, protocol number (REQ-VEH-017).
- [ ] Replays raw request and response lines from a recording when D-VEH-08 is done; otherwise from an inline fixture (REQ-VEH-017).

### Out of scope
Transport code. TCP listener (REQ-ENG-010, engineering domain).

### Notes
Requirement lives in the main spec. Used by D-VEH-24 to D-VEH-31.

## D-VEH-23 [vehicle] Enforce the read-only command allow-list

```agent-meta
id: D-VEH-23
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-103, REQ-VEH-104]
depends_on: [D-VEH-20]
area: vehicle
size: S
risk: med
overnight: true
files_hint:
  - vehicle-obd/src/main/**/gate/**
  - vehicle-obd/src/test/**/gate/**
verify:
  - ./gradlew :vehicle-obd:testDebugUnitTest --tests '*CommandGate*'
```

### Goal
The launcher can never clear codes, actuate anything or write adapter parameters.

### Acceptance criteria
- [ ] Allowed services and AT commands pass; `04`, `08`, `22 xx xx`, `AT PP ...` and unknown AT commands are refused before the transport (REQ-VEH-103).
- [ ] A contract test fails if a free-form command method is added to the provider API (REQ-VEH-104).

### Out of scope
None.

### Notes
Security-reviewer reviews this slice. The allow-list differs from REQ-ENG-011 (services 02 and 22); see OBD spec open question 7.

## D-VEH-24 [vehicle] Decode PID support masks and trouble codes

```agent-meta
id: D-VEH-24
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-111, REQ-VEH-124]
depends_on: [D-VEH-20]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - vehicle-obd/src/main/**/pid/**
  - vehicle-obd/src/test/**/pid/**
verify:
  - ./gradlew :vehicle-obd:testDebugUnitTest --tests '*SupportMask*' --tests '*Dtc*'
```

### Goal
The provider knows which signals this car has, and reads the warning light and codes.

### Acceptance criteria
- [ ] Support masks 00 to C0 decode to a PID set; absent PIDs are unsupported and never requested (REQ-VEH-111).
- [ ] 01 01 decodes warning light and stored count; 03 and 07 replies decode to P, C, B and U codes (REQ-VEH-124).

### Out of scope
Code descriptions (OBD spec open question 3).

### Notes
None.

## D-VEH-25 [vehicle] Serialize requests on the adapter link

```agent-meta
id: D-VEH-25
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-105, REQ-VEH-113]
depends_on: [D-VEH-22, D-VEH-23]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - vehicle-obd/src/main/**/link/**
  - vehicle-obd/src/test/**/link/**
verify:
  - ./gradlew :vehicle-obd:testDebugUnitTest --tests '*ElmLink*'
```

### Goal
No request is ever aborted by another, and old cars are not flooded.

### Acceptance criteria
- [ ] One request in flight; next only after `>` or timeout; no `STOPPED` over 1,000 scripted requests (REQ-VEH-105).
- [ ] At least 100 ms between requests on protocols 1 and 2 (REQ-VEH-113).

### Out of scope
Scheduling policy (D-VEH-28).

### Notes
None.

## D-VEH-26 [vehicle] Initialise, probe and classify the adapter

```agent-meta
id: D-VEH-26
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-108, REQ-VEH-109]
depends_on: [D-VEH-25]
area: vehicle
size: M
risk: low
overnight: true
files_hint:
  - vehicle-obd/src/main/**/init/**
  - vehicle-obd/src/test/**/init/**
verify:
  - ./gradlew :vehicle-obd:testDebugUnitTest --tests '*ElmInit*' --tests '*AdapterClass*'
```

### Goal
Cheap clones connect, and the user gets one honest sentence about the adapter.

### Acceptance criteria
- [ ] Init with `ATZ`, `ATE0`, `ATL0`, `ATH0`, `ATSP0` completes on every fake profile; optional commands are used only after `OK` (REQ-VEH-108).
- [ ] Full and v2.1-class profiles give `full`; v1.5-class gives `limited`; each maps to a sentence key (REQ-VEH-109).
- [ ] No `AT LP` is sent during initialisation (REQ-VEH-108).

### Out of scope
Sentence wording.

### Notes
None.

## D-VEH-27 [vehicle] Cache the vehicle profile: protocol and supported PIDs

```agent-meta
id: D-VEH-27
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-110]
depends_on: [D-VEH-26, D-VEH-24]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - vehicle-obd/src/main/**/profile/**
  - vehicle-obd/src/test/**/profile/**
verify:
  - ./gradlew :vehicle-obd:testDebugUnitTest --tests '*VehicleProfile*'
```

### Goal
Second and later connects are fast: no protocol search, no support-mask scan.

### Acceptance criteria
- [ ] Second connect to the same fake vehicle sends no `ATSP0` and no support-mask requests; a different vehicle triggers a fresh read (REQ-VEH-110).
- [ ] Vehicle key is the VIN where available, else adapter address plus protocol (REQ-VEH-110).

### Out of scope
Manufacturer profiles.

### Notes
Storage behind an interface with an in-memory test double; the on-device store follows D-VEH-19.

## D-VEH-28 [vehicle] Schedule polling by subscription and rate class

```agent-meta
id: D-VEH-28
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-112, REQ-VEH-115]
depends_on: [D-VEH-25, D-VEH-24]
area: vehicle
size: M
risk: med
overnight: true
files_hint:
  - vehicle-obd/src/main/**/schedule/**
  - vehicle-obd/src/test/**/schedule/**
verify:
  - ./gradlew :vehicle-obd:testDebugUnitTest --tests '*PollScheduler*'
```

### Goal
Visible gauges refresh as fast as the adapter allows, and slow values do not waste the budget.

### Acceptance criteria
- [ ] At 10 requests per second with 2 fast and 4 slow subscriptions over 60 s: each fast signal at least 3 updates per second; each slow signal once per slow interval (REQ-VEH-112).
- [ ] Unsubscribed and unsupported signals are never requested (REQ-VEH-112).
- [ ] Measured request rate and active subscription count published as a status within 10% (REQ-VEH-115).

### Out of scope
Response-count optimisation (D-VEH-29).

### Notes
Rates are inferences (obd2 3.6); real figures come from D-VEH-37.

## D-VEH-29 [vehicle] Learn expected response counts and disable them on anomaly

```agent-meta
id: D-VEH-29
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-114]
depends_on: [D-VEH-28, D-VEH-27]
area: vehicle
size: S
risk: med
overnight: true
files_hint:
  - vehicle-obd/src/main/**/schedule/**
  - vehicle-obd/src/test/**/schedule/**
verify:
  - ./gradlew :vehicle-obd:testDebugUnitTest --tests '*ResponseCount*'
```

### Goal
Faster refresh on cars that tolerate it, without resend storms.

### Acceptance criteria
- [ ] A two-ECU fake never receives count 1; an injected `BUS BUSY` disables the optimisation and the vehicle profile records it (REQ-VEH-114).

### Out of scope
Multi-PID requests (mechanism unverified).

### Notes
None.

## D-VEH-30 [vehicle] Recover the adapter link after resets and drops

```agent-meta
id: D-VEH-30
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-116, REQ-VEH-118]
depends_on: [D-VEH-26, D-VEH-27]
area: vehicle
size: M
risk: med
overnight: true
files_hint:
  - vehicle-obd/src/main/**/link/**
  - vehicle-obd/src/test/**/link/**
verify:
  - ./gradlew :vehicle-obd:testDebugUnitTest --tests '*LinkRecovery*'
```

### Goal
The driver never reconnects the adapter by hand and never sees an error dialog.

### Acceptance criteria
- [ ] `LV RESET`, `ERR94`, warm start and link drop each return to connected with bounded exponential backoff (REQ-VEH-116).
- [ ] Subscribers see last value, then stale, then offline during recovery (REQ-VEH-116).
- [ ] A fake sleep and wake cycle reconnects with no `ATSP0` (REQ-VEH-118).

### Out of scope
Real head-unit sleep (D-VEH-37).

### Notes
None.

## D-VEH-31 [vehicle] Stop polling on sleep or engine off, and release the adapter on request

```agent-meta
id: D-VEH-31
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-117, REQ-VEH-102]
depends_on: [D-VEH-30]
area: vehicle
size: S
risk: med
overnight: true
files_hint:
  - vehicle-obd/src/main/**/link/**
  - vehicle-obd/src/test/**/link/**
verify:
  - ./gradlew :vehicle-obd:testDebugUnitTest --tests '*ShutdownPolicy*' --tests '*ReleaseAdapter*'
```

### Goal
The launcher does not keep the adapter or the car awake, and steps aside for other OBD apps.

### Acceptance criteria
- [ ] A sleep input or the engine-off condition stops polling, sends one `AT LP` (none for an adapter recorded as unsupported), records a `?` reply as unsupported, and closes the link (REQ-VEH-117).
- [ ] Release closes the link and holds off reconnects for the configured period (REQ-VEH-102).

### Out of scope
Battery-drain measurement (D-VEH-37). How the provider receives the sleep input (D-VEH-33).

### Notes
Engine-off timing values are placeholders until the spike.

## D-VEH-32 [vehicle] Rank paired devices and build the OBD setup hints

```agent-meta
id: D-VEH-32
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-120]
depends_on: [D-VEH-20]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - vehicle-obd/src/main/**/setup/**
  - vehicle-obd/src/test/**/setup/**
verify:
  - ./gradlew :vehicle-obd:testDebugUnitTest --tests '*AdapterSetupHints*'
```

### Goal
The user finds the adapter in the paired list and knows which PIN to try.

### Acceptance criteria
- [ ] Adapter-like names (for example `OBDII`, `obd2`, known brand prefixes) rank first in a fake paired list (REQ-VEH-120).
- [ ] The hint model contains the common PINs and the fixed-PIN security note (REQ-VEH-120).

### Out of scope
Setup screens.

### Notes
Names and PINs from obd2 3.2.

## D-VEH-33 [vehicle] Package the OBD provider as an isolated, caller-checked service

```agent-meta
id: D-VEH-33
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-100, REQ-VEH-101, REQ-VEH-119]
depends_on: [D-VEH-19, D-VEH-28, D-VEH-31, D-PLUG-21, D-PLUG-22]
area: vehicle
size: M
risk: high
overnight: false
files_hint:
  - vehicle-obd/src/main/AndroidManifest.xml
  - vehicle-obd/src/main/**/service/**
  - vehicle-obd/src/androidTest/**
verify:
  - ./gradlew :vehicle-obd:connectedDebugAndroidTest
```

### Goal
OBD data reaches home through the plugin contract, a provider crash never touches home, and only the launcher can read it.

### Acceptance criteria
- [ ] Killing the provider leaves home interactive; OBD tiles go offline (REQ-VEH-100).
- [ ] A differently signed test app is refused; the launcher is accepted (REQ-VEH-101).
- [ ] `BLUETOOTH_CONNECT` is requested only on entering OBD setup (API 31+); the `connectedDevice` foreground service type is declared (API 34+) (REQ-VEH-119).
- [ ] The provider receives the sleep input used by D-VEH-31 (REQ-VEH-100).

### Out of scope
Bluetooth socket code (D-VEH-34).

### Notes
needs-human: manifest, permission and IPC surface change; risk high; security-reviewer required.

## D-VEH-34 [vehicle] Implement the Bluetooth Classic transport

```agent-meta
id: D-VEH-34
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-119]
depends_on: [D-VEH-25]
area: vehicle
size: M
risk: med
overnight: false
files_hint:
  - vehicle-obd/src/main/**/transport/**
verify:
  - ./gradlew :vehicle-obd:testDebugUnitTest --tests '*BtTransport*'
```

### Goal
The provider talks to a real Bluetooth Classic adapter.

### Acceptance criteria
- [ ] The transport passes the link tests of D-VEH-25 through a socket abstraction (REQ-VEH-119).
- [ ] On the owner's unit with a real adapter, connect, poll and reconnect work; results recorded in the issue (REQ-VEH-119).

### Out of scope
USB, BLE, Wi-Fi.

### Notes
needs-human: needs a real head unit and ELM327 adapter.

## D-VEH-35 [vehicle] Implement the USB serial transport with a remembered grant

```agent-meta
id: D-VEH-35
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-121]
depends_on: [D-VEH-19, D-VEH-25]
area: vehicle
size: M
risk: med
overnight: false
files_hint:
  - vehicle-obd/src/main/**/transport/**
  - vehicle-obd/src/main/res/xml/**
verify:
  - ./gradlew :vehicle-obd:testDebugUnitTest --tests '*UsbTransport*'
```

### Goal
USB adapters work and the permission prompt does not return after each start.

### Acceptance criteria
- [ ] Device filter declared for the chip families in the spec (REQ-VEH-121).
- [ ] On a real unit with a USB adapter, the grant survives reboot (REQ-VEH-121).

### Out of scope
BLE and Wi-Fi.

### Notes
needs-human: library choice from D-VEH-19 and a real USB adapter.

## D-VEH-36 [vehicle] Spike: measure OBD-active CPU and memory on the weakest unit

```agent-meta
id: D-VEH-36
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-100, REQ-VEH-115]
depends_on: [D-VEH-33, D-VEH-34]
area: vehicle
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/test-plans/**
verify:
  - scripts/check-specs.sh
```

### Goal
Give the architect a measured OBD-active budget and input for the performance level.

### Acceptance criteria
- [ ] CPU and resident memory of launcher plus provider with 6 live OBD tiles, measured on the weakest unit, recorded in the issue (REQ-VEH-100).
- [ ] The rate the provider publishes matches the measurement (REQ-VEH-115).

### Out of scope
Setting budget numbers (architect, `non-functional.md`).

### Notes
needs-human: device benchmark on real hardware.

## D-VEH-37 [vehicle] Spike: OBD link behaviour on the owner's unit and car

```agent-meta
id: D-VEH-37
spec: docs/specs/vehicle-data-obd-can-obd2.md
requirements: [REQ-VEH-112, REQ-VEH-117, REQ-VEH-118, REQ-VEH-107]
depends_on: [D-VEH-34, D-VEH-09]
area: vehicle
size: M
risk: med
overnight: false
files_hint:
  - vehicle-obd/src/test/resources/sessions/**
verify:
  - ./gradlew :vehicle-obd:testDebugUnitTest --tests '*RecordedSession*'
```

### Goal
Replace planning figures with measurements and capture real sessions as fixtures.

### Acceptance criteria
- [ ] Requests per second for 1, 4 and 8 subscribed PIDs recorded (REQ-VEH-112).
- [ ] Behaviour across unit sleep and wake recorded for each wake outcome observed (REQ-VEH-118).
- [ ] Engine-off detection, `AT LP` support and battery voltage after engine off recorded (REQ-VEH-117).
- [ ] At least three recordings (idle, drive, engine off) committed as fixtures; decoded values cross-checked against the dashboard (REQ-VEH-107).

### Out of scope
Code changes beyond fixtures.

### Notes
needs-human: requires the owner's head unit, adapter and vehicle.

## D-VEH-38 [vehicle] Define the head-unit adapter interface and capability model

```agent-meta
id: D-VEH-38
spec: docs/specs/vehicle-data-obd-can-headunit.md
requirements: [REQ-VEH-200, REQ-VEH-203, REQ-VEH-205]
depends_on: [D-VEH-01]
area: vehicle
size: M
risk: med
overnight: true
files_hint:
  - app/src/main/**/vehicle/hu/**
  - app/src/test/**/vehicle/hu/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*HeadUnitAdapter*'
```

### Goal
A new head unit needs a new adapter, not a launcher change, and no adapter can write to the car.

### Acceptance criteria
- [ ] The interface declares per-capability state (`works`, `unverified`, `unsupported`) and privilege (`none`, `shell`, `root`) (REQ-VEH-200).
- [ ] A contract test fails if the interface gains a vehicle write method (REQ-VEH-203).
- [ ] With no shell available, shell capabilities report unsupported and the launcher runs (REQ-VEH-205).

### Out of scope
Any real family adapter. The fake adapter (D-VEH-39).

### Notes
Adapter delivery as a separate plugin APK follows D-PLUG-01; this issue covers the launcher-side model only.

## D-VEH-39 [vehicle] Build the fake head-unit adapter

```agent-meta
id: D-VEH-39
spec: docs/specs/vehicle-data-obd-can.md
requirements: [REQ-VEH-018]
depends_on: [D-VEH-38]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - app/src/test/**/vehicle/hu/fake/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*FakeHeadUnitAdapter*'
```

### Goal
Key mapping, adapter recovery and learning can be tested on the JVM with no unit.

### Acceptance criteria
- [ ] The fake emits scripted keys with press durations, ACC-proxy events, capability states, bind timeouts and binder death (REQ-VEH-018).

### Out of scope
Emulator timeline playback (REQ-ENG-009, engineering domain).

### Notes
Requirement lives in the main spec.

## D-VEH-40 [vehicle] Detect the firmware family from rule data

```agent-meta
id: D-VEH-40
spec: docs/specs/vehicle-data-obd-can-headunit.md
requirements: [REQ-VEH-201]
depends_on: [D-VEH-38]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/vehicle/hu/detect/**
  - app/src/test/**/vehicle/hu/detect/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*FamilyDetector*'
```

### Goal
The launcher identifies the firmware family from firmware markers, not from the chipset.

### Acceptance criteria
- [ ] The detector evaluates rule data over synthetic snapshots (packages, properties, binder names) and returns a family or `generic` (REQ-VEH-201).
- [ ] A snapshot with a chipset string but no markers returns `generic` (REQ-VEH-201).
- [ ] The shipped rule file has no enabled vendor rules; real rules come after D-VEH-46 (REQ-VEH-201).

### Out of scope
Real marker strings.

### Notes
Vendor markers in canbus F3-F7 are reverse-engineered and unconfirmed.

## D-VEH-41 [vehicle] Make vendor-service binding resilient

```agent-meta
id: D-VEH-41
spec: docs/specs/vehicle-data-obd-can-headunit.md
requirements: [REQ-VEH-204]
depends_on: [D-VEH-39, D-PLUG-11]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/vehicle/hu/bind/**
  - app/src/test/**/vehicle/hu/bind/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*ResilientBinder*'
```

### Goal
A vendor service that is late, silent or dies does not leave the launcher stuck.

### Acceptance criteria
- [ ] Not ready, bind without connect, null binder and binder death each time out, retry with back-off and recover when the fake becomes available; offline status meanwhile; no main-thread wait (REQ-VEH-204).

### Out of scope
Specific vendor services.

### Notes
Reuses the back-off policy of D-PLUG-11. Failure modes from canbus F4 item 11.

## D-VEH-42 [vehicle] Normalise wheel keys and map short and long presses

```agent-meta
id: D-VEH-42
spec: docs/specs/vehicle-data-obd-can-headunit.md
requirements: [REQ-VEH-222, REQ-VEH-224, REQ-VEH-223]
depends_on: [D-VEH-39, D-MEDIA-21]
area: vehicle
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/**/vehicle/hu/keys/**
  - app/src/test/**/vehicle/hu/keys/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*KeyMapping*'
```

### Goal
Any wheel button does what the driver chose, by short or long press, and media keys reach the player by default.

### Acceptance criteria
- [ ] Raw codes map to the logical key set; unknown codes stay visible and are user-mappable (REQ-VEH-222).
- [ ] Short and long press map to separate actions; the long-press threshold is a setting (REQ-VEH-224).
- [ ] Unmapped next, previous and play/pause go to the media command sink of D-MEDIA-21 exactly once; a remapped key does not (REQ-VEH-223).

### Out of scope
App launching (core domain). Session selection (D-MEDIA-21).

### Notes
None.

## D-VEH-43 [vehicle] Receive standard media key events in the generic adapter

```agent-meta
id: D-VEH-43
spec: docs/specs/vehicle-data-obd-can-headunit.md
requirements: [REQ-VEH-220]
depends_on: [D-VEH-42]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/vehicle/hu/generic/**
  - app/src/test/**/vehicle/hu/generic/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*GenericAdapter*'
```

### Goal
On any unit that delivers wheel keys as standard Android keys, they work with no vendor code.

### Acceptance criteria
- [ ] Robolectric: media next, previous, play/pause and volume keys dispatched to the home activity reach the key stream (REQ-VEH-220).

### Out of scope
Whether real units deliver keys this way (D-VEH-46).

### Notes
The instrumented injection helper is REQ-ENG-007.

## D-VEH-44 [vehicle] Build the adapter status model, including key ownership

```agent-meta
id: D-VEH-44
spec: docs/specs/vehicle-data-obd-can-headunit.md
requirements: [REQ-VEH-202, REQ-VEH-225]
depends_on: [D-VEH-40, D-VEH-42, D-SYS-26]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/vehicle/hu/status/**
  - app/src/test/**/vehicle/hu/status/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*AdapterStatus*'
```

### Goal
Installers see at a glance what this unit gives the launcher.

### Acceptance criteria
- [ ] The status model holds family, link state, keys-received flag and capability states, with a string key per combination, and contributes a section to the D-SYS-26 capability report (REQ-VEH-202).
- [ ] Key ownership lost is shown and triggers no re-take attempt (REQ-VEH-225).

### Out of scope
Card UI (D-VEH-47).

### Notes
None.

## D-VEH-45 [vehicle] Rank raw codes for guided signal learning

```agent-meta
id: D-VEH-45
spec: docs/specs/vehicle-data-obd-can-headunit.md
requirements: [REQ-VEH-207]
depends_on: [D-VEH-39]
area: vehicle
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/vehicle/hu/learn/**
  - app/src/test/**/vehicle/hu/learn/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SignalLearning*'
```

### Goal
A user can teach the launcher which raw code is the door or the handbrake on their car.

### Acceptance criteria
- [ ] In a synthetic stream where one code toggles with each prompt, that code ranks first; confirming stores the mapping (REQ-VEH-207).

### Out of scope
Wizard UI. Real adapters.

### Notes
Approach from canbus F8; no code from that project may be used.

## D-VEH-46 [vehicle] Spike: wheel key delivery and firmware markers on the owner's unit

```agent-meta
id: D-VEH-46
spec: docs/specs/vehicle-data-obd-can-headunit.md
requirements: [REQ-VEH-220, REQ-VEH-201, REQ-VEH-206]
depends_on: [D-VEH-43, D-VEH-40]
area: vehicle
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/assets/**
  - app/src/test/resources/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*FamilyDetector*'
```

### Goal
Find out how the owner's unit delivers wheel keys and which markers identify its family.

### Acceptance criteria
- [ ] Recorded for each wheel key: standard key event, vendor broadcast, binder callback, or nothing (REQ-VEH-220).
- [ ] Packages, relevant properties and binder names captured; one confirmed detection rule added with a snapshot test (REQ-VEH-201).
- [ ] ACC, reverse, illumination, speed and voltage paths observed and recorded for the analyst's source table (REQ-VEH-206).

### Out of scope
Implementing a family adapter.

### Notes
needs-human: requires the owner's head unit and adb access.

## D-VEH-47 [vehicle] Show the key test screen and adapter status card

```agent-meta
id: D-VEH-47
spec: docs/specs/vehicle-data-obd-can-headunit.md
requirements: [REQ-VEH-221, REQ-VEH-202]
depends_on: [D-VEH-44, D-VEH-43, D-CORE-01]
area: vehicle
size: M
risk: low
overnight: false
files_hint:
  - app/src/main/**/vehicle/ui/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*KeyTestScreen*' --tests '*AdapterStatusCard*'
```

### Goal
The user sees which keys arrive and what the unit supports, without logcat.

### Acceptance criteria
- [ ] Three keys from the fake adapter appear in order with raw code, press and release (REQ-VEH-221).
- [ ] Card text matches the status model for each state combination (REQ-VEH-202).

### Out of scope
Mapping editor.

### Notes
needs-human: waits for designer screens.

## D-VEH-48 [vehicle] Decide on privileged opt-ins and reverse-engineered vendor interfaces

```agent-meta
id: D-VEH-48
spec: docs/specs/vehicle-data-obd-can-headunit.md
requirements: [REQ-VEH-205, REQ-VEH-212]
depends_on: []
area: vehicle
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/vehicle-data-obd-can-headunit.md
verify:
  - scripts/check-specs.sh
```

### Goal
Decide, before any family adapter ships, whether shell or root opt-ins and reverse-engineered vendor interfaces are acceptable.

### Acceptance criteria
- [ ] Decision on Shizuku or root opt-in capabilities recorded (REQ-VEH-205).
- [ ] Decision on shipping adapters built on reverse-engineered vendor interfaces, with any legal check the owner requires (REQ-VEH-212).

### Out of scope
Code.

### Notes
needs-human: owner decision; radio-integrations open question 2 and its reverse-engineering risk.

## D-VEH-49 [vehicle] Implement the FYT/SYU adapter (read-only)

```agent-meta
id: D-VEH-49
spec: docs/specs/vehicle-data-obd-can-headunit.md
requirements: [REQ-VEH-210, REQ-VEH-206]
depends_on: [D-VEH-46, D-VEH-41, D-VEH-48]
area: vehicle
size: M
risk: high
overnight: false
files_hint:
  - app/src/main/**/vehicle/hu/fyt/**
  - app/src/test/**/vehicle/hu/fyt/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Fyt*'
```

### Goal
On FYT units, ignition, reverse, speed and keys reach the launcher where the firmware allows it.

### Acceptance criteria
- [ ] On a real FYT unit, at least one capability moves to `works`; a recorded session replays through the adapter's JVM tests (REQ-VEH-210).
- [ ] Speed from the adapter feeds `vehicle.speed` (REQ-VEH-206).
- [ ] Security review confirms no write call to the vendor service.

### Out of scope
Shell-based key capture. Other families.

### Notes
needs-human: real FYT unit, and only if D-VEH-46 shows the owner has one; reverse-engineered interface; risk high. Packaging as a plugin APK follows D-PLUG-01.
