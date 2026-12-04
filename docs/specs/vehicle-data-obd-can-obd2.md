# Vehicle data: OBD2 data-provider plugin

Status: draft
Catalog ref: WID-08, PLUG-06. Parent spec: `vehicle-data-obd-can.md` (signal model, simulator, widgets, cut list).
Hardware: OBD (ELM327-compatible adapter: Bluetooth Classic, USB serial, BLE, or Wi-Fi). Every requirement is testable on the JVM against the fake ELM327 (REQ-VEH-017); confirmation on a real adapter and head unit is a spike.

## Goal

Drivers who plug in a cheap OBD adapter want three or four live values on the home screen and a warning when something is wrong, without learning AT commands or opening a second app. Today this is an expert task: CarWebGuru's own help says users without OBD knowledge may need help (carwebguru 6), pairing on head units fails on fixed PINs (obd2 3.2), and most adapters on sale are clones that misbehave in ways users blame on the app (obd2 3.1). This spec defines a read-only provider that owns the adapter, survives clone defects and sleep cycles, and feeds the signal model of the parent spec.

Phasing: the owner placed OBD after the launcher core. MUST here means "must ship when the OBD provider ships".

## Requirements

### Process and ownership

- REQ-VEH-100 (MUST): The OBD provider runs outside the launcher process, is the only component that opens the adapter, and publishes signals only through the vehicle signal contract. A crash or hang in the provider does not restart or block home.
  - Acceptance: an instrumented test kills the provider process while home is shown; home stays interactive and OBD widgets turn `source-offline` within the offline age.
  - Evidence: obd2 4 idea 1, 4.1 (one connection owner); plugin 4.5; NFR-EXT-003; ADR-0001 (accepted). Separate APK versus separate process is decided by ADR-0009 decisions 1 and 2 (accepted). Hardware: none for the test.
- REQ-VEH-101 (MUST): The provider accepts bindings only from the launcher (package and signing certificate check, using the SDK peer check of the plugin specs). No other app can read signals or send requests through it.
  - Acceptance: a test app with a different signature binds to the provider and is refused; the launcher binds and is accepted.
  - Evidence: plugin 4.6 (providers check the caller; the SDK should do it for the author); obd2 4.1 (permission gate). Hardware: none.
- REQ-VEH-102 (MUST): The user can release the adapter from the launcher with one action, so another OBD app can connect; the provider does not reconnect until the user re-enables it or the unit wakes again, whichever the user chose.
  - Acceptance: with the fake transport, "release" closes the link and no connect attempt happens for the configured hold period.
  - Evidence: obd2 4.1 (release action), 6 risk 12 (only one app can hold the adapter). Hardware: OBD adapter for confirmation.
- REQ-VEH-125 (MUST): If ADR-0009 ships the OBD provider as a package separate from the launcher APK, then when no vehicle provider is installed the widget picker and the setup flow still list the OBD widgets, in a "needs the OBD add-on" state. That entry has one action that explains in plain words where to get the add-on and how to install it offline from a file. A missing add-on never makes OBD widgets disappear without explanation. If ADR-0009 keeps the provider inside the launcher APK, this requirement does not apply.
  - Acceptance: with the separate-package decision and no provider installed, a JVM test of the picker source model returns the OBD widget entries with the state "needs the OBD add-on" and one explain action; after a fake provider registers, the same entries become selectable.
  - Evidence: `carwebguru.md` section 11 ("OBD setup needs a second app, a running launcher, and OBD knowledge the vendor itself says many users lack"); `user-pain-points.md` Rank 8 (settings complicated and undocumented; a CarWebGuru reviewer asks how to set up an ELM adapter); this spec's Goal (no second app to open). Hardware: none for the test.

### Read-only enforcement

- REQ-VEH-103 (MUST): The transport layer sends only an allow-list: OBD services 01, 03, 07, 09 and 0A, and a fixed set of non-persistent AT commands (reset, echo, linefeed, spaces, headers, protocol select and query, timeout, adaptive timing, voltage read, low power, describe). Service 04, service 08, service 22 and `AT PP` writes are refused before reaching the adapter.
  - Acceptance: a unit test passes every allowed command through the gate and rejects `04`, `08`, `22 xx xx`, `AT PP 0E SV FF` and an unknown AT command; the fake adapter receives none of the rejected bytes.
  - Evidence: obd2 3.11 items 1 and 5 (service 04 erases data; write services listed), 4.1 (allow-list); plugin 4.6 (write is a distinct capability). Service 02 (freeze frame) and service 22 for profiles are deferred, not allowed in v1; `engineering-enablement.md` REQ-ENG-011 lists them in its audit allow-list, so the two lists must be reconciled (open question 7). Hardware: none.
- REQ-VEH-104 (MUST): The provider exposes no raw command or pass-through API to the launcher, widgets or other plugins.
  - Acceptance: review of the provider's published contract shows only signal subscription, capability, status and release calls; a contract test fails if a method accepting free-form command text is added.
  - Evidence: obd2 6 risk 5; plugin 7 (vehicle write access). Hardware: none.

### Link discipline and parsing

- REQ-VEH-105 (MUST): Exactly one request is in flight at a time; the next request is sent only after the `>` prompt or a timeout. A timeout without a prompt triggers the recovery path, not a second request.
  - Acceptance: against a fake adapter that delays its prompt, the provider never writes while a request is pending; a test asserting no `STOPPED` response passes over 1,000 scripted requests.
  - Evidence: obd2 3.4 (input during a request aborts it, `STOPPED`). Hardware: none.
- REQ-VEH-106 (MUST): The response parser accepts spaced and unspaced hex, echoed commands, multi-line multi-ECU replies, `SEARCHING...`, and every documented status string (`?`, `NO DATA`, `BUFFER FULL`, `BUS BUSY`, `BUS ERROR`, `CAN ERROR`, `DATA ERROR`, `<DATA ERROR`, `<RX ERROR`, `FB ERROR`, `ERRxx`, `LV RESET`, `ACT ALERT`, `LP ALERT`, `STOPPED`), mapping each to a defined outcome.
  - Acceptance: a table-driven unit test covers every string above plus spaced, unspaced and echoed variants of one PID reply, and two-ECU replies.
  - Evidence: obd2 3.4 (status strings, datasheet pp. 72-73; `UNABLE TO CONNECT` is unverified and handled as an unknown-string case). Hardware: none.
- REQ-VEH-107 (MUST): Standard PID decoding uses the formulas for PIDs 04, 05, 0B, 0C, 0D, 0F, 10, 11, 2F, 33, 42, 46, 5C, 5E and the voltage reading from `AT RV`; boost is derived as manifold pressure minus barometric pressure.
  - Acceptance: a table-driven test decodes known byte inputs to expected values for each PID.
  - Evidence: obd2 3.5 (formula table from Wikipedia OBD-II PIDs, `web`), 3.4 (`AT RV`), 3.8 (boost derivation). Formula source is `web`; a test vector from a real vehicle is a spike item. Hardware: none.

### Connect, probe and classify

- REQ-VEH-108 (MUST): Initialisation works with the minimal command subset `ATZ`, `ATE0`, `ATL0`, `ATH0`, `ATSP0`. Every other command is probed and used only if the adapter answers `OK`.
  - Acceptance: against each fake defect profile (full, v1.5-class missing commands, v2.1-class truncation) initialisation completes and reaches the connected state.
  - Evidence: obd2 3.1 items 4 and 9 (version string untrustworthy; minimal subset). Hardware: none.
- REQ-VEH-109 (MUST): After first connect, the adapter is classified from the AT command probe as `full` or `limited` (no timing control, so slower refresh), and the user sees one plain sentence for the class, not a log.
  - Acceptance: the full fake profile yields `full`; the v1.5-class profile (answers `?` to `ATST32`, `ATS0`, `ATAT1`) yields `limited`; the v2.1-class profile yields `full`, because its defects (`ATPP`, `ATR1`, long requests) involve commands v1 never sends; each class maps to its sentence key.
  - Evidence: obd2 4 idea 4; 3.1 item 4; 5 pain point 1. The third class from obd2 4 idea 4 ("cannot read manufacturer data", 3-byte truncation) is detected with a service 22 request, which v1 does not send; it is deferred with manufacturer profiles. Hardware: none for the test; adapter for confirmation.
- REQ-VEH-110 (MUST): Supported PIDs are read once per vehicle from the service 01 support masks (PID 00 and its continuation chain), stored with the detected protocol and a vehicle key, and reused on the next connect without a protocol search.
  - Acceptance: a test connects twice to the same fake vehicle; the second connect sends no `ATSP0` search and no support-mask requests; a different fake vehicle triggers a fresh read.
  - Evidence: obd2 3.5 (support discovery), 3.4 (store detected protocol), 4 idea 3. Vehicle key: VIN (service 09) where available, else adapter address plus protocol (hypothesis). Hardware: none.
- REQ-VEH-111 (MUST): A signal whose PID is not in the support mask is reported `unsupported` and never polled.
  - Acceptance: a fake vehicle without PID 2F yields `vehicle.fuel_level` = `unsupported` and the request log contains no `01 2F`.
  - Evidence: obd2 4 idea 3 (unsupported PIDs waste a full timeout). Hardware: none.

### Polling policy

- REQ-VEH-112 (MUST): Polling is driven by subscriptions. Each signal has a rate class (fast, normal, slow); the scheduler shares the measured request budget so fast signals are polled every cycle and slow signals (coolant, fuel level, voltage) every few seconds. No signal starves.
  - Acceptance: against a fake adapter limited to 10 requests per second with 2 fast and 4 slow subscriptions, each fast signal is updated at least 3 times per second and each slow signal at least once per its slow interval over a 60-second run.
  - Evidence: obd2 3.6 (10-20 requests per second on clones, 5 on non-CAN), 4 idea 2. Planning figures are inferences, not measurements. Hardware: none.
- REQ-VEH-113 (MUST): On J1850 and other pre-CAN protocols the provider keeps at least 100 ms between requests.
  - Acceptance: a fake vehicle reporting protocol 1 or 2 shows request spacing of at least 100 ms in the request log.
  - Evidence: obd2 3.6 item 3 (datasheet p. 30). Hardware: none.
- REQ-VEH-114 (SHOULD): The provider may append the expected response count to a request only after learning the count for that PID on this vehicle, and disables the optimisation for the vehicle on any anomaly (missing reply, `BUS BUSY`, repeated reply).
  - Acceptance: a fake vehicle answering from two ECUs never receives a count of 1; an injected `BUS BUSY` turns the optimisation off and the stored vehicle profile records it.
  - Evidence: obd2 3.6 item 2, 6 risk 4. Hardware: none.
- REQ-VEH-115 (SHOULD): The provider reports its measured request rate and active subscription count as a status signal, so the performance level (SYS-05) can cap live gauges once level contents are defined.
  - Acceptance: the status signal shows the rate measured against the fake adapter within 10% of the fake's configured rate.
  - Evidence: obd2 4 idea 17; non-functional NFR-PERF-010 idea (contents undefined). Hardware: none.

### Recovery and shutdown

- REQ-VEH-116 (MUST): After `LV RESET`, `ERR94`, a warm start or a link drop, the provider re-runs initialisation with the stored protocol, retries with bounded exponential backoff, and keeps widgets on last value with `stale` then `source-offline`. It never shows a dialog.
  - Acceptance: fake scenarios for each trigger return to `connected` without user action; the retry schedule matches the configured backoff; widgets show the expected quality sequence.
  - Evidence: obd2 3.4 (reset returns adapter to defaults), 3.7, 4 idea 6. Hardware: none.
- REQ-VEH-117 (MUST): When `unit.awake` becomes false, or the configured engine-off condition holds (vehicle speed and rpm zero for a set time, or rpm unsupported and no ECU reply), the provider stops polling, sends `AT LP` once, treats a `?` reply as "low power unsupported" and records it for that adapter, and closes the link. `AT LP` is never probed at connect, because it puts the adapter to sleep and the wake resets its settings.
  - Acceptance: a fake scenario for each trigger shows polling stopped, one `AT LP` sent (none for an adapter recorded as unsupported), and the link closed; no `AT LP` appears during initialisation.
  - Evidence: obd2 3.7 items 1 and 3 (connected app keeps adapter and car awake), 4 idea 15, 6 risk 3. Battery-drain behaviour on real vehicles is a spike. Hardware: none for the test.
- REQ-VEH-118 (MUST): On wake, the provider reconnects to the last adapter automatically without a protocol search.
  - Acceptance: a fake sleep and wake cycle reconnects and resumes subscriptions with no `ATSP0` sent.
  - Evidence: obd2 4 idea 6; platform 3 (fast wake into fresh state). Behaviour across real head-unit sleep is unknown (obd2 7 gap 5). Hardware: OBD adapter and head unit for confirmation.

### Transports and setup

- REQ-VEH-119 (MUST): Bluetooth Classic serial is the first transport. The provider requests `BLUETOOTH_CONNECT` (Android 12+) at the moment it is needed and runs as a `connectedDevice` foreground service on Android 14+.
  - Acceptance: on an emulator image for API 31+ the permission is requested only on entering OBD setup; on API 34+ the service declares the `connectedDevice` type. Link behaviour needs a real adapter (spike).
  - Evidence: obd2 3.2 (Car Scanner: about 95% of its Android users on Bluetooth Classic; platform rules). Hardware: Bluetooth Classic ELM327 adapter.
- REQ-VEH-120 (MUST): OBD setup lists paired devices, highlights names typical of adapters, states common PINs, and explains that pairing happens in the unit's Bluetooth settings when the unit's own stack requires it. It states that fixed-PIN adapters can be reached by anyone nearby.
  - Acceptance: with a fake paired-device list, adapter-like names are highlighted; the setup text contains the PIN hint and the security note.
  - Evidence: obd2 3.2 (fixed PINs, vendor stacks, typical names and PINs), 3.11 item 2 (CVE-2019-12797), 6 risk 6. Hardware: none for the test.
- REQ-VEH-121 (SHOULD): USB serial adapters are supported, and the USB permission is remembered across reboots through a declared device filter.
  - Acceptance: on an emulator, the manifest declares the filter; with a real USB adapter (spike) the grant is not requested again after reboot.
  - Evidence: platform 10 and idea 10 (USB is the only documented unprivileged path; repeated prompts are a known complaint); other-launchers 2 (StradaOS users request OBD over USB). A USB serial library needs an ADR. Hardware: USB ELM327 adapter (FTDI, CH340, CP210x, PL2303 or CDC class).
- REQ-VEH-122 (COULD): BLE adapters are supported by discovering services and choosing the notify and write characteristics by property, with chunked writes sized to the negotiated MTU.
  - Acceptance: against a fake GATT description with service `FFF0` and one with `18F0`, the provider picks the right characteristics; writes never exceed MTU minus 3 bytes.
  - Evidence: obd2 3.2 (no standard BLE profile; OBDLink CX `official`, others `web`). StradaOS states BLE-only adapters do not work in its build (other-launchers 2). Hardware: BLE ELM327 adapter.
- REQ-VEH-123 (COULD): Wi-Fi adapters are supported only after a warning that the unit loses internet while connected to the adapter.
  - Acceptance: choosing Wi-Fi in setup shows the warning before any connection attempt.
  - Evidence: obd2 3.2 (adapter is an access point without internet; conflict is an inference). Hardware: Wi-Fi ELM327 adapter.

### Diagnostics

- REQ-VEH-124 (MUST): The provider publishes the warning-light state and stored code count (service 01 PID 01) as signals, and the stored and pending code list (services 03 and 07) on request. The launcher shows codes read-only; clearing codes is not offered.
  - Acceptance: a fake vehicle with two stored and one pending code yields MIL on, count 2, and a list of three correctly formatted codes (P, C, B, U prefixes).
  - Evidence: obd2 3.8 (universal), 4 idea 14, 3.11 item 1 (clear is a write). Code descriptions need a licensed data source; until then only codes are shown (open question). Hardware: OBD adapter.

## Out of scope

- Clearing codes (service 04), actuator tests (service 08), manufacturer routines, adapter `AT PP` writes.
- Manufacturer-specific signals (service 22), vehicle profile files and the custom PID editor: deferred (parent spec, Cut or deferred).
- Multi-PID requests in one message: mechanism unverified (obd2 3.6 item 6, 7 gap 1).
- Reading another OBD app's data (Torque bridge): deferred; `ITorqueService` was not read (obd2 7 gap 9).

## Open questions

1. Resolved: separate APK or separate process for the provider is decided by ADR-0009 decisions 1-2 (ADR-0001 and ADR-0009 accepted 2026-12-04). Affects the memory and process budget (_gap-check "OBD provider placement") and whether REQ-VEH-125 (add-on discovery) applies.
2. OBD-active CPU and memory budget on the weakest unit (obd2 8 question 6): architect number after the measurement spike.
3. Source and licence for trouble-code descriptions (StradaOS claims offline descriptions in 13 languages; no licensed dataset found).
4. Which adapter, transport, head unit and vehicle the owner uses (obd2 8 question 2, 3): needed for the hands-on spikes.
5. Whether a USB serial library is adopted (licence MIT per obd2 3.10) or USB is written in-house: architect ADR.
6. Whether an existing OBD library is used or the command layer is written in-house: obd2 3.10 says none covers probing, scheduling, BLE or reconnect. Architect ADR.
7. Allow-list mismatch: REQ-VEH-103 refuses services 02 and 22 in v1; REQ-ENG-011 allows them in the test audit. Analyst proposes the narrower v1 list until manufacturer profiles are specified.

## Assumptions

- Formulas for standard PIDs are taken from a `web` source (Wikipedia OBD-II PIDs); unverified against a real vehicle in this project.
- Planning rates (10-20 requests per second on a CAN car with a clone, 5 on non-CAN) are inferences from forum reports and the datasheet, not measurements (obd2 3.6).
- Head-unit Bluetooth stacks can pair with adapters after PIN changes on at least some units (obd2 3.2, `web`). Coexistence with hands-free audio is unmeasured (obd2 6 risk 9).
