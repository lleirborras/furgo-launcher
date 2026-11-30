# Widgets and plugin platform: data-provider contract and signal broker

Status: draft
Catalog ref: PLUG-06, WID-02 (speed source), WID-08 (contract only; the OBD provider itself is a later spec)
Hardware: GPS (built-in speed provider, REQ-PLUG-230). Future providers need an OBD2 ELM327-class adapter (Bluetooth, USB or Wi-Fi) or a CAN decoder or vendor MCU interface; none is specified here.

Part of the group led by `widgets-and-plugin-platform.md`. Citation keys are defined there. The transport is whatever ADR-0001 accepts; nothing here chooses AIDL, Messenger or ContentProvider.

## Goal

One vehicle connection feeds every widget. The driver sees speed, coolant temperature or tyre pressure from whichever source is installed (GPS now; OBD, CAN and TPMS plugins later) in the same widgets, always knows whether a value is live or stale, and never sees an invented value. Plugin authors write a provider once against named signals, not against OBD PIDs, so the same widget works when a CAN provider replaces OBD. Developers and CI exercise every widget with simulated providers, without a car.

## What the user asked for versus what competitors do

- Asked by the owner: a data-provider contract that OBD and CAN providers will use, with typed signals, units, update rates, quality and staleness flags, and simulated providers for tests.
- CarWebGuru (CWG section 5, official): a plugin registers widgets with id, value type (string, integer, float, boolean), min and max, units, a "bad range" rule and a view type, then pushes values one at a time or in batches; the demo batch runs every 200 ms over broadcasts. No staleness or quality flag is documented.
- AGAMA (AGAMA section 3, web and official): OBD and TPMS companion apps run a background service and push data to launcher widgets; speed from GPS with OBD as alternative.
- Torque (PWA F19, OBD section on Torque): plugins bind to an AIDL service with numeric PID IDs; this ties plugins to OBD (OBD 4.1).

## Requirements

### Signals and units

- REQ-PLUG-200 (MUST): Providers publish named signals (for example `vehicle.speed`, `engine.coolant_temp`), never protocol identifiers; each signal has a stable ID, a value type (number, boolean, enumerated state, or short text), a refresh class (fast, normal, slow) and a human label; numeric signals also have one canonical unit and a valid range.
  - Acceptance: The signal catalogue is one declaration table (code or data file, per architect); a unit test checks that every entry has ID, type, refresh class and label, that IDs are unique, and that each numeric signal has exactly one canonical unit and a range.
  - Source: OBD 4.1 ("signals, not PIDs"; same signal from a CAN plugin later); CWG section 5 (value type, min, max, units); OBD idea 2 (rate classes).
- REQ-PLUG-201 (MUST): Providers send values in the signal's canonical unit only; the launcher converts to the user's display units (for example km/h or mph, °C or °F, kPa, bar or psi) at display time.
  - Acceptance: A simulated provider sending speed in the canonical unit is displayed correctly in km/h and in mph when the display unit setting changes, with no change in the provider; a unit-conversion test covers every unit pair the catalogue allows.
  - Source: CWG section 10 (unverified forum snippet: statistics stay in kilometres when miles are selected); GAP "Localization, RTL and number/unit formats" (metric and imperial not researched). Hypothesis that a single canonical unit prevents this class of bug.
- REQ-PLUG-202 (MUST): A provider reports the list of signals it supports for the current vehicle and connection; signals it does not support are absent from the list, not reported as errors later.
  - Acceptance: A simulated provider configured with three supported signals exposes exactly those three; the widget picker offers signal widgets only for signals present in some provider's list.
  - Source: OBD 4.1 (capability query; unsupported signals absent); OBD, patterns common to Torque, Car Scanner and AndrOBD (user picks signals from a list filtered by what the vehicle supports).

### Samples, quality and staleness

- REQ-PLUG-210 (MUST): Each sample carries signal ID, value, source timestamp and a quality flag with at least these values: live, stale, unsupported, source offline, simulated.
  - Acceptance: A contract test decodes a sample of each quality flag from the sample plugin; an unknown future quality value is treated as "source offline" and logged, not rejected.
  - Source: OBD idea 7 (quality state: live, stale, unsupported, adapter offline); PWA F28 (ignore unknown enum values). "Simulated" is added so test data can never be mistaken for real data (hypothesis).
- REQ-PLUG-211 (MUST): The broker keeps the last value and its age for every subscribed signal and marks a signal stale when no sample arrived within its refresh class's staleness limit; limits are proposed by the architect.
  - Acceptance: With a fake clock and a staleness limit set to a test value, a signal changes from live to stale exactly when the limit passes without a sample, and back to live on the next sample.
  - Source: PWA 4.1 item 2 (broker keeps last value and age), OBD idea 6 and 7.
- REQ-PLUG-212 (MUST): Values shown to the driver are only values a provider sent; neither the broker nor widgets interpolate, extrapolate or smooth values unless the signal metadata declares smoothing and the widget shows it as smoothed.
  - Acceptance: Feeding the broker the sequence 10, 20 with a long gap, the broker's output stream contains only 10 and 20; a test asserts no derived values are emitted.
  - Source: OBD 3.6 item 8 and idea 7 (some apps interpolate to look smoother). CWG section 6 and idea 6 (users complain of a jumpy speed readout; vendor added needle smoothing) are the reason declared smoothing is allowed.
- REQ-PLUG-213 (MUST): A widget or screen that subscribes late receives the broker's cached last value and its quality immediately, without a provider round trip.
  - Acceptance: With a simulated provider sending one sample and then pausing, a widget added afterwards shows that value with stale or live state at its first frame (unit test on the broker: subscribe returns the cached sample synchronously from memory).
  - Source: OBD 4.1 (latest-value cache; a widget that binds late reads the cache immediately); NFR-PERF-007, NFR-PERF-009.

### Broker and subscriptions

- REQ-PLUG-220 (MUST): Only the broker talks to data providers; widgets and screens subscribe to the broker. Any number of widgets showing the same signal cause one subscription at the provider.
  - Acceptance: Three widgets bound to `engine.rpm` from one simulated provider produce exactly one subscription at the provider (provider request log); removing two widgets keeps it; removing the third ends it.
  - Source: PWA 4.1 item 2 and idea 2 (one vehicle connection shared by every widget); OBD 4.1 (one connection owner; ELM327 is a single half-duplex channel).
- REQ-PLUG-221 (MUST): The broker subscribes only to signals that a visible widget or open screen needs, with the highest requested refresh class among them, and unsubscribes when none needs the signal.
  - Acceptance: Moving the only `engine.coolant_temp` widget to a page that is not visible ends that subscription after the idle period of REQ-PLUG-136; returning to the page resubscribes and shows the cached value first.
  - Source: OBD idea 2 (poll only visible signals; 10 to 20 requests per second on a clone adapter, 5 on old protocols, cannot feed every gauge at full rate); `docs/research/performance-low-end-android.md` idea 10 (pause updates for off-screen widgets).
- REQ-PLUG-222 (MUST): Providers deliver samples in batches; the broker enforces a maximum delivery rate per refresh class and a maximum batch size, coalescing excess samples so that the newest value per signal wins. Rates and sizes are proposed by the architect.
  - Acceptance: A simulated provider sending 100 samples per second for one fast signal results in no more than the configured delivery rate to widgets, each delivered value being the newest received; a batch above the size cap is rejected per REQ-PLUG-154.
  - Source: OBD 4.1 (coarse batches, for example at most 5 to 10 per second, not one IPC call per value); PWA F29 (1 MB binder buffer shared per process; avoid large or frequent transactions).
- REQ-PLUG-223 (SHOULD): When two or more providers supply the same signal, the user chooses the preferred source per signal (for example GPS or OBD speed); if the preferred source goes offline, the broker falls back to the next source and the widget shows which source is in use.
  - Acceptance: With a simulated GPS provider and a simulated OBD provider both supplying `vehicle.speed` and OBD preferred, the widget shows the OBD value with an "OBD" source mark; stopping the OBD simulation switches it to GPS with a "GPS" mark.
  - Source: CWG section 6 (official: setting "use OBD speed instead of GPS speed", 3.6.2) and CWG idea 6; AGAMA section 3 (GPS speed, OBD as alternative).
- REQ-PLUG-224 (SHOULD): The broker can run its delivery at reduced rates according to the performance level; rate caps per level are undefined until measured.
  - Acceptance: With a test level configuration that halves the fast-class rate, delivery to widgets for a fast simulated signal halves; the level change applies without restart.
  - Source: OBD idea 17 (Low level caps live gauges and refresh); PWA idea 11; NFR-PERF-010.

### Providers

- REQ-PLUG-230 (MUST): The launcher includes a built-in provider that publishes `vehicle.speed` (and heading where available) from the platform location service, through the same broker interface as plugin providers, and reports "source offline" with reason "No GPS fix" when there is no fix.
  - Acceptance: On an emulator with a mock location moving at a known speed, the broker delivers `vehicle.speed` matching that speed within the location update interval; disabling location yields the "No GPS fix" state.
  - Source: AGAMA section 3 (official: GPS-based speedometer); CWG section 2 and 6 (GPS speed, OBD alternative); catalog WID-02. Hardware: GPS receiver (all target head units are assumed to have one; unverified per unit).
- REQ-PLUG-231 (MUST): The launcher includes a simulated provider that implements the same contract, plays deterministic scripted scenarios (steady values, ramps, out-of-range values, stale gaps, source offline, provider crash), marks every sample "simulated", and is enabled only from developer settings or test builds.
  - Acceptance: Each scenario run twice with the same seed produces identical sample sequences; every sample carries the "simulated" flag; in a release build without developer settings enabled, the simulated provider is not listed.
  - Source: OBD idea 16 (demo data source with the same contract, needed for CI and the SDK sample; Car Scanner demo mode); GAP "Testing without hardware" (no simulated ELM327 or replay planned yet).
- REQ-PLUG-232 (SHOULD): A replay provider plays a recorded signal log (signal ID, value, timestamp, quality) at recorded speed, so field recordings from a real unit can reproduce bugs in CI.
  - Acceptance: A recorded log of 60 s played into the broker reproduces the same delivered sequence and timing within the configured tolerance in a JVM test with a fake clock.
  - Source: GAP "Testing without hardware" (replaying recorded OBD/CAN sessions is missing). Hypothesis that this is worth building before the OBD provider exists; log format is open question 3.
- REQ-PLUG-233 (MUST): The v1 data-provider contract is read-only: it has no operation that sends commands, writes, or raw frames to the vehicle. A later write capability would be a separate contract with its own grant, rate limit and visible marking.
  - Acceptance: An API-surface test over the published contract fails if any method or message type other than subscribe, unsubscribe, list-signals, handshake, status and sample delivery exists.
  - Source: PWA F34 and 4.6 (official precedent: actuation restricted to system apps, vehicle HAL rate-limits); OBD 4.1 (read-only by default; no raw pass-through for third-party plugins) and risk 5 (write access is a safety and liability risk).
- REQ-PLUG-234 (MUST): A provider reports a status (connected, connecting, not set up, adapter offline, ignition off, or a provider-defined reason string) that the broker passes to every widget using its signals.
  - Acceptance: A simulated provider switching through each status makes a bound signal widget show the matching text within one delivery period.
  - Source: PWA idea 7 and F14, F16; OBD idea 6 (show last value dimmed with age, then placeholder, never an error dialog).
- REQ-PLUG-235 (MUST): The SDK documents, and its provider sample implements, that a provider which must keep a vehicle connection or log continuously runs its own foreground service, because the launcher's binding alone does not keep it alive when another app is in front.
  - Acceptance: The provider sample declares and starts a foreground service while connected (manifest check and instrumented test on the CI emulator); a device test on a real unit with a navigation app in front for 10 minutes is recorded by the user (needs-human).
  - Source: PWA F30 and 4.5 (official: bound priority drops when the launcher leaves TOP; needs a device test); OBD 4.1 (foreground service of type `connectedDevice`); GAP "OBD provider placement" (memory budget for the provider process not reconciled).

## Out of scope

- The OBD2 provider itself (adapter setup, PID scheduling, vehicle profiles, DTCs): a later spec based on OBD sections 4 and 4.1.
- CAN and MCU providers: no vendor-documented source exists (GAP, canbus-and-mcu.md); a later spec after hands-on research.
- TPMS provider: later plugin; CWG and AGAMA integrate TPMS through companion apps only.
- Trip computer, logging, and storage of vehicle data (privacy not researched, GAP "Privacy and data handling").
- Where the broker runs (launcher process or a launcher-owned process): architect (PWA open question 5).

## Open questions

1. Broker placement and its memory and process budget on 1 GB units (PWA open question 5; GAP "OBD provider placement"). Architect.
2. Sample rate gauges need to feel live, and its Binder cost on the weakest unit (PWA open question 4). Needs a device measurement.
3. Recorded signal log format for REQ-PLUG-232. Architect.
4. Canonical unit per signal (SI or display-oriented). Architect.
5. Is CAN or OBD write access in scope at all (PWA open question 6; OBD open question 4)? Human decision; v1 says no.
6. How OBD adapters behave across head-unit sleep and wake (OBD gap 5). Needs a device.

## Assumptions

- Common OBD adapters accept one client at a time (OBD 4.1, ELM327 is a single half-duplex command channel). Whether some accept more: not sourced (PWA section 8).
- Polling budgets of 10 to 20 requests per second on clone adapters and 5 on old protocols (OBD 3.6) are planning figures from documentation and forums, not measurements on target units.
- GPS is present on all target units: unverified per unit.
