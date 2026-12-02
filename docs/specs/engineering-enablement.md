# Engineering enablement: verifying the launcher without a head unit

Status: draft
Catalog ref: no catalog row yet. Proposed rows: ENG-01 (head-unit emulator profiles and screenshot tests), ENG-02 (hardware-free test harness: key injection, wake scenarios, simulator bridge, fault-injection plugin), ENG-03 (benchmark plan and Recommend inputs, see `engineering-enablement-performance.md`), ENG-04 (distribution, licensing and plugin SDK samples, see `engineering-enablement-distribution.md`). Supports CORE-06, CORE-07, CORE-10, HW-01, WID-08, PLUG-01, PLUG-03, PLUG-06.
Hardware: none for every requirement in this file. Real head units are needed only for the checks that this file explicitly hands to the head-unit checklist.
Companion specs: `engineering-enablement-performance.md` (REQ-ENG-020 to 039), `engineering-enablement-distribution.md` (REQ-ENG-040 to 059).

## Goal

The people who build and test this launcher, including unattended overnight agents, have no head unit, no car, no OBD adapter and no CAN decoder on the build machine. The driver still expects every release to work on a 1024x600 budget radio and a 1920x720 wide unit, to survive ignition cycles, and to stay up when a plugin misbehaves. This spec defines the test harness that lets those properties be checked on a JVM or an emulator: head-unit-shaped emulator profiles, screenshot tests at those shapes, injection of key and vehicle events, scripted approximations of the reported wake behaviours, an end-to-end path for the simulated ELM327, one shared fault-injection plugin, provenance for fixtures, and a hard boundary that keeps every simulator out of what the driver sees as live data.

The driver never uses this spec directly. They notice it when a regression that would have shown up in the car is caught before release, and they must never notice it as a simulated value on their screen.

## Evidence base and what it does not establish

- `docs/research/_gap-check.md`, "Testing without hardware" and "Multi-agent overnight execution itself": the research contains no emulator profiles, no OBD/CAN replay, no simulated ELM327, no fake MCU, no screenshot or benchmark farm and no lab plan. Most requirements below therefore rest on the platform and protocol findings named per requirement, or are labelled hypothesis.
- `docs/research/android-platform-headunits.md` (cited as platform, item number), `performance-low-end-android.md` (performance), `obd2.md` (obd2), `canbus-and-mcu.md` (canbus), `plugin-and-widget-architecture.md` (plugin), `driver-ux-and-safety.md` (driver-ux), `other-launchers-and-oem-uis.md` (other-launchers), `stradaos.md`.
- No research file contains a hands-on measurement. An emulator reproduces Android behaviour, not vendor MCU, sleep or key-routing behaviour. A test passing in this harness is never evidence that the same behaviour holds on a real unit.

Ownership boundary with sibling specs (no duplication):

- Demo source, recorded-session format and replay, fake ELM327 behaviour, fake head-unit adapter, session recording: `vehicle-data-obd-can.md` REQ-VEH-015 to REQ-VEH-019. Simulated and replay providers: `widgets-and-plugin-platform-data-providers.md` REQ-PLUG-231, REQ-PLUG-232. This spec adds the emulator bridge, the read-only audit and the provenance and ship-boundary rules around them.
- Unit check: `boot-resume-and-system-behavior-update-privacy-diagnostics.md` REQ-SYS-230 (setup step REQ-CORE-046). Performance level, Recommend function and frame workload: `shell-performance-level.md` REQ-CORE-080 to 089. `engineering-enablement-performance.md` adds measurement method, extra diagnostic fields and test fixtures only.
- Persistence across process death and reboot: REQ-SYS-002 (draft D-SYS-33). This spec supplies the reusable wake-scenario commands those tests call.
- Widget-host fault containment: `widgets-and-plugin-platform.md`. This spec supplies the shared fault-injection plugin that those tests use.
- No Play Services, update keeps state: REQ-SYS-200 and REQ-SYS-213. Sample per plugin type: REQ-PLUG-100, REQ-PLUG-161.

## Requirements

### A. Head-unit emulator profiles

- REQ-ENG-001 (MUST): The repository holds checked-in emulator profile definitions for landscape head-unit screens of 1024x600, 1280x720 and 1920x720 pixels. Each definition names resolution, density, RAM, API level and system image, and one script turns it into an identical AVD on any developer machine or CI runner. Profiles exist at least for API 29 (the CI emulator level in `docs/workflow/ci-cd.md`) and for the minimum SDK the architect sets (draft issues D-CORE-01, D-CORE-02).
  - Acceptance: on a machine with the Android SDK, the script creates each AVD from its definition; after boot, `adb shell wm size` prints the profile's resolution and `adb shell wm density` prints its density; a definition with a missing field makes the script exit non-zero.
  - Evidence: 1024x600 named for FYT factory UIs (platform 9.1, `web`), as the StradaOS test unit (stradaos.md, `official` project claim) and as a Dashline design target (other-launchers, Dashline entry, `official`); 720p units (platform 9.3, `web`); 1920x720 wide units (platform 9.3, `web`; StradaOS 2.11.0 wide layout, stradaos.md). Gap: _gap-check "Testing without hardware".
- REQ-ENG-002 (MUST): Each resolution has at least two density variants, and every density value carries a provenance field, `hypothesis` or `measured:<unit model>`. Hypothesis values are replaced by `adb shell wm density` readings from the user's units when those are recorded.
  - Acceptance: the profile check fails when a resolution has fewer than two densities or a density lacks provenance; screenshot tests (REQ-ENG-005) run at every density listed.
  - Evidence: no source for real system density on 1024x600, 1280x720 or 1920x720 units (platform 9.7); whether units report a density that matches the panel is unverified (driver-ux section 4.1 and line 362). Two variants per resolution is a hypothesis: if real densities are unknown, testing a spread catches layouts that only work at one density.
- REQ-ENG-003 (SHOULD): A 1 GB RAM variant of the 1024x600 profile exists for functional tests of trim-memory and process-death paths. Results from it are labelled "functional only" and never count toward an NFR-PERF budget.
  - Acceptance: the 1 GB profile boots and runs the wake scenarios (REQ-ENG-008); the test report for runs on it carries the "functional only" label.
  - Evidence: budget units around 1 GB RAM (non-functional.md reference note, `unverified`; performance 3.9 items 1, 2 and 4, `web`); the home process is killable while another app is in front (performance 3.7 item 5, `web`); emulators are discouraged for benchmarks (performance 3.11, `official`).
- REQ-ENG-004 (COULD): Profiles for 800x480 and 1280x480 exist with the same rules as REQ-ENG-001 and REQ-ENG-002.
  - Acceptance: as REQ-ENG-001 for 800x480 and 1280x480.
  - Evidence: Dashline designed for 1024x600 and 800x480 (other-launchers, Dashline entry, `official` repository claim); 1280x480 ultrawide is named only by the unaffiliated stradaos.com site (stradaos.md, `web`) and is used by the shell layout check (draft D-CORE-38). Weak evidence for both; COULD until the user's units confirm demand.

### B. Screenshot tests

- REQ-ENG-005 (MUST): Home, app drawer, settings and every widget state screen have screenshot tests that run on the JVM without an emulator, at every profile resolution and density from REQ-ENG-001 and REQ-ENG-002, in day and night themes. An unapproved pixel change fails the test; approved changes are re-recorded and committed as golden images in the same pull request.
  - Acceptance: changing one token colour makes the screenshot verification task fail and write a diff image; re-recording and committing the goldens makes it pass; the task runs inside the `android-unit` CI job.
  - Evidence: `docs/workflow/ci-cd.md` "Screenshot tests: keep them JVM-based ... Needs an ADR for the dependency"; _gap-check "visual regression testing" missing; NFR-UX-001 and NFR-UX-007 require token-only, consistent screens that a reviewer cannot check by eye at three resolutions. Library choice: draft D-ENG-01 (ADR, needs-human).
- REQ-ENG-006 (SHOULD): A layout check run with the screenshot tests reports every interactive element whose touch target or spacing is below the configured minimum, every text in a primary role (NFR-UX-003 roles) below 32 sp on a driving-reachable screen, and any text below 24 sp, at each profile. The minimums, including the text minimum per role, are read from one constant that follows NFR-UX-003 and NFR-UX-004.
  - Acceptance: a fixture screen with a target 8 dp below the configured minimum fails the check and names the element; the shipped screens pass.
  - Evidence: touch-target contradiction between NFR-UX-004 (48 dp) and the 76 dp car guidance cited in driver-ux (_gap-check "Contradictions", touch target size). The check is written against a constant so that resolving the contradiction changes one value, not the tests.

### C. Input and vehicle-event injection

- REQ-ENG-007 (MUST): A test helper injects standard Android key events (media next, media previous, play/pause, volume up, volume down, HOME) as short presses and as long presses held past the platform long-press time, both from instrumented tests and from a command-line script using `adb shell input keyevent`. A key-recorder test activity, present only in test builds, proves delivery of the media and volume keys; HOME is proven by its effect (the default home activity is resumed), because the system handles HOME before app key callbacks (hypothesis, not covered by the research).
  - Acceptance: on each API 29 profile, an instrumented test injects every media and volume key in both press styles and the recorder receives the matching key code with down, up and long-press flags; injecting HOME from another app resumes the default home activity; the command-line script does the same and exits non-zero on any mismatch.
  - Evidence: `input keyevent 3` documented as "go to the Home screen" and `input keyevent 126/127` used to drive players on FYT units (platform 1.5 and radio-integrations 13, `web`); short and long press mapping is the most requested wheel-key capability (canbus feature idea 2). Limit: whether wheel keys reach a third-party launcher as standard key events on any family is unknown (canbus F10, "Standard Android delivery"); these tests cover only the standard path. Vendor broadcasts and binders are covered by the fake adapter of REQ-VEH-018.
- REQ-ENG-008 (MUST): Reusable scenario commands drive a running emulator through approximations of the three reported wake outcomes, for a given home package: (a) screen off and on with the process intact; (b) home process killed while another app is in front, followed by HOME; (c) full emulator reboot. After each, the command checks the expected process outcome (same or new process ID) and that the home activity is resumed, then runs an optional instrumented assertion passed by the caller. Feature tests (for example REQ-SYS-002 layout persistence) use these commands instead of scripting their own. (a) and (b) are suitable for CI on the API 29 emulator; (c) is local-only and also listed in the head-unit checklist for real units.
  - Acceptance: each scenario is one command that prints pass or fail and exits non-zero on failure; run against the emulator's stock launcher, (a) reports the same process ID, (b) a new one, and both report the home activity resumed; a caller assertion that fails makes the command fail.
  - Evidence: three wake outcomes reported and they cannot be told apart from documentation (platform section 3 consequence, 3.2, 3.3, `web`); cold start likely at most ignitions (performance 3.9 item 7, `unverified`); MTC firmware force-stops non-whitelisted apps at ignition off (canbus F3 item 9, `web`). Hypothesis: an emulator screen-off, process kill or reboot is the closest reproducible approximation; MCU-driven sleep cannot be emulated, so real-unit results stay in the checklist.
- REQ-ENG-009 (SHOULD): In debug builds only, a documented command plays a vehicle-event timeline file (ignition on and off, reverse on and off, illumination on and off, speed samples, wheel keys with short and long press) through the fake head-unit adapter of REQ-VEH-018 on a running emulator, so a tester or designer can see the launcher's reaction to each state without a car.
  - Acceptance: on a debug build in the emulator, playing a timeline that turns reverse on and off produces the launcher's reverse behaviour and its reversal at the scripted times; the same command against a release build has no effect.
  - Evidence: ACC, reverse and illumination reach the head unit per family as wire levels or serial bits, with no common source (canbus F1 item 3, adapter variance list); _gap-check "fake MCU and key events" missing and "Wheel-key and ACC handling" contradiction. Value to the driver is indirect: the reverse and ignition paths get exercised on every build instead of only in a car.

### D. Simulated ELM327 end to end

- REQ-ENG-010 (SHOULD): The fake ELM327 of REQ-VEH-017 can also listen on a TCP port on the build machine, so an OBD provider installed on an emulator connects to it the way it would connect to a Wi-Fi adapter (host and port set in the provider), and the whole path from adapter to home widget runs without hardware.
  - Acceptance: a JVM test opens a socket to the simulator, completes the init sequence (`ATZ`, `ATE0`, `ATL0`, `ATH0`, `ATSP0`) and reads PID `0105`; on an emulator with the port forwarded, a coolant widget fed by the OBD provider shows `live`, and stopping the simulator moves it to stale and then offline.
  - Evidence: Wi-Fi ELM327 adapters are TCP access points, usually `192.168.0.10` port `35000` (obd2 3.2, `official` vendor guide); smallest common command subset (obd2 3.1 item 9); simulated car for testing without an adapter (other-launchers feature idea 16, StradaOS `official` project claim). The TCP listener is a test path; whether Wi-Fi adapters are a shipped transport is decided in the OBD provider spec.
- REQ-ENG-011 (MUST): The simulator records every request it receives, and the OBD test suite fails if the provider sends any request outside the read-only allow-list (services 01, 02, 03, 07, 09, 0A, service 22 only for profile-declared identifiers, and the fixed AT command set), in any test.
  - Acceptance: a test that makes the provider attempt service 04 fails with the offending request in the message; the normal suite passes with an empty violation list.
  - Evidence: service 04 erases codes, freeze frames and test results and needs user confirmation that the adapter does not enforce (obd2 3.11 item 1, `official` datasheet); services that change vehicle state (obd2 3.11 item 5); read-only allow-list proposal (obd2 4.1); write access is a safety and liability risk (obd2 6 risk 5).

### E. Shared fault-injection plugin

- REQ-ENG-012 (MUST): One test-only plugin APK, configured per test, misbehaves in each documented failure mode: crash on bind, no answer past the launcher deadline, process death mid-stream, sample flood above the rate cap, oversized batch, out-of-range values and over-long strings, and AppWidget views that throw on apply. Widget, plugin and vehicle tests use it instead of writing their own misbehaving providers.
  - Acceptance: for each mode an instrumented test on the API 29 emulator shows that home's first frame after launch is not delayed beyond the NFR-PERF-007 deadline, the launcher process ID is unchanged, and the affected tile shows its error or stale state while a neighbouring tile keeps updating.
  - Evidence: deadlines, `DeadObjectException`, quarantine (plugin 4.5); plugin input is untrusted, range-check values and cap batch sizes (plugin 4.6); one 1 MB Binder buffer per process (plugin section 7, F29); NFR-PERF-007 is "measured by fault-injection test"; ADR-0001 item 4. Depends on ADR-0001 being accepted.

### F. Fixtures, provenance and the ship boundary

- REQ-ENG-013 (MUST): Every replay fixture, simulator defect profile, emulator density value and recorded measurement in the repository carries a provenance header: `synthetic` (hand-written or generated, with the research finding it imitates), `captured` (output captured from an emulator or host tool, with emulator profile and date), or `recorded` (real unit: unit model, firmware family if known, adapter, vehicle, date). A test that claims to reproduce a real-unit behaviour must use a `recorded` fixture.
  - Acceptance: a repository test fails when any file under a fixtures directory lacks the header or uses another value; all fixtures present pass.
  - Evidence: no research finding is hands-on (_gap-check "No hands-on evidence in any file"); manufacturer profiles need a provenance and "verified on" field (obd2 6 risk 7); most non-FYT identifiers are self-declared unconfirmed (canbus risk 7).
- REQ-ENG-014 (MUST): Test harness code is absent from release builds: the fake ELM327 and its TCP listener, the fake head-unit adapter, the vehicle-event timeline command, the key recorder, test fixtures and the fault-injection plugin. Simulated, demo and replay sources that other specs ship on purpose (REQ-VEH-015, REQ-PLUG-231, REQ-PLUG-232) are not harness; they follow their own gating and REQ-ENG-015.
  - Acceptance: a build check on the release variant fails if any harness module, test-fixtures artifact or test plugin is on its runtime classpath, or any component from a debug or test source set is in its merged manifest; on a release build the timeline command of REQ-ENG-009 has no effect.
  - Evidence: a spoofed speed or warning value on a driver display is a safety issue; do not accept vehicle values over unauthenticated input (plugin 4.6); vendor services are reachable by any app on the unit (canbus risk 3).
- REQ-ENG-015 (MUST): Every value that comes from the demo source, a simulator or a replay keeps its source identity up to the widget, and every widget showing such a value shows a visible "demo" marker, so a driver can never take a simulated speed or a simulated warning for live data.
  - Acceptance: a screenshot test of each vehicle widget fed by the demo source shows the marker; the same widget fed by a non-demo fake source shows no marker.
  - Evidence: stale-data honesty and no invented values (obd2 feature idea 7); spoofed values are a safety issue (plugin 4.6). The demo source itself is REQ-VEH-015; the marker's look is a designer decision.
- REQ-ENG-016 (MUST): Every check in this spec runs headless and unattended as one command that exits zero on pass and non-zero on failure, so the overnight driver and CI can re-run it.
  - Acceptance: each command in the draft issues for this spec, run in CI with no display and no input, returns 0 on the current code and non-zero when its fixture is deliberately broken.
  - Evidence: _gap-check "Multi-agent overnight execution itself" (nothing on how agents verify UI without hardware); `docs/workflow/issue-schema.md` verify rule.

## Out of scope

- Behaviour of real MCUs, canbox decoders and vendor firmware. The harness approximates; the head-unit checklist (tester) records the real behaviour.
- The demo source, recording format, replay engine, fake ELM327 behaviour and fake head-unit adapter themselves (REQ-VEH-015 to REQ-VEH-019).
- Benchmarks and performance budgets (`engineering-enablement-performance.md`).
- CI workflow files: changes to `.github/` are made by a human (protected path). Issues here produce commands; wiring them into `ci.yml` is a needs-human step.

## Open questions

1. Screenshot-test library (JVM-based per `ci-cd.md`): ADR needed before REQ-ENG-005 can be built (D-ENG-01, architect).
2. Minimum SDK and therefore the lowest emulator profile API level (architect, D-CORE-01 and D-CORE-02).
3. Real densities, window insets and refresh rates of the user's units: needed to replace hypothesis densities (platform 9.7; performance gap 16). Tester to record with the unit check (REQ-SYS-230).
4. Can an emulator image be configured to report `isLowRamDevice() == true`? No source in the research; treat as a spike before relying on it for REQ-ENG-003. Note that REQ-CORE-046's acceptance already assumes a "low-RAM" API 29 image.
5. Module names: harness code goes in the modules named by the vehicle module ADR (draft D-VEH-01, `vehicle-obd`, `vehicle-hu` test fixtures) and in debug or test source sets of `app`; the architect may rename them.
6. Catalog: rows ENG-01 to ENG-04 proposed above are not yet in `feature-catalog.md`; they should be added by the analyst at synthesis to avoid parallel edits.
7. `implementation-workflow.md` section 13 lists "CAN decoding against recorded frames" as overnight work. The launcher never sees canbox frames (canbus F2, "Relevance to a launcher"); replay is at the adapter-callback and signal level. Wording to be corrected by the workflow owner.
8. REQ-SYS-002's draft (D-SYS-33) and REQ-CORE-046's acceptance both script emulator scenarios; synthesis should point them at the REQ-ENG-008 commands and the REQ-ENG-001 profiles (also D-CORE-38) so there is one implementation.

## Assumptions (with source or "unverified")

- The bootstrap issue (#1, `implementation-workflow.md` section 14) provides a Gradle build with JUnit, Robolectric and AndroidX instrumentation test support under an accepted ADR. Draft issues marked `overnight: true` depend on this; if it does not hold, they must be flipped to `false` at synthesis. `unverified` until the bootstrap ADR exists.
- The CI emulator runs API 29 x86_64 (`docs/workflow/ci-cd.md`).
- The overnight machine can start an emulator for instrumented verify commands. `unverified`; preflight must confirm.
- Emulator screen-off, process kill and reboot approximate head-unit wake outcomes closely enough to catch persistence bugs. Hypothesis.

## Cut or deferred

| Candidate | Decision | Reason |
|---|---|---|
| Raw canbox UART frame simulator and replay (Raise, Hiworld framing) | Cut | The launcher never sees these frames; the vendor CAN app owns the serial port, and no source shows unprivileged access (canbus F2 "Relevance to a launcher", F5, F6). README example frames even fail their own checksum (canbus F2 notes), so fixtures would be unverifiable. |
| Emulating vendor key and ACC broadcasts (`com.microntek.irkeyDown`, `com.fyt.boot.ACCON` and others) as emulator fixtures | Deferred | Identifiers are reverse-engineered and partly contradicted (canbus F3 item 3, F4 item 10); the JVM fake adapter (REQ-VEH-018) covers adapter logic. Revisit once a family adapter is specified and one identifier is confirmed on a real unit. |
| Android Automotive VHAL or CarUxRestrictions emulation | Cut | No source shows any aftermarket family implements the AOSP key or restriction path (canbus F1 item 5; driver-ux line 149). Testing against it would test a platform the units do not have. |
| Performance budgets as CI gates on emulator results | Cut | Emulators are discouraged for Macrobenchmark (performance 3.11) and `ci-cd.md` excludes them; a green emulator number would be false assurance. See `engineering-enablement-performance.md`. |
| Remote head-unit device farm | Cut | No such service is named in any research file; unverifiable. The user's own units and the head-unit checklist are the lab. |
| Low-RAM flag emulation (`isLowRamDevice`) | Deferred | No source on whether an emulator can report it (open question 4). Spike first. |
| Reboot scenario (c) in CI | Deferred | A full emulator reboot inside a shared CI job is slow and fragile (hypothesis); it runs locally and on real units instead. |
| Automated visual comparison against competitor launchers | Cut | Vanity: no driver task depends on it, and no competitor has been run hands-on (_gap-check). |
