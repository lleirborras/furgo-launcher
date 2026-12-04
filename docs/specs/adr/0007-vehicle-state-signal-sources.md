# 0007: Signal sources for ACC, reverse, handbrake and illumination on units without a vendor API

Status: accepted (owner, 2026-12-04). Proposed by the architect, 2026-11-30. Resolves the `_gap-check.md` contradiction "Wheel-key and ACC handling" for the vehicle-state part; wheel keys are in ADR-0010.

Context: No vendor-documented API exists for any head-unit family (`canbus-and-mcu.md` headline, F10). ACC_ON broadcasts do not work on Android 8 and later on FYT units (`android-platform-headunits.md` 3.9, `web`), and no ACC, wake or illumination broadcast is documented for any family (`radio-integrations.md` section 13). `BOOT_COMPLETED` is sent once at first boot (2.1, `official`), while units often wake into a fresh state without a boot (section 3). Several specs consume ignition, reverse, handbrake and illumination (driving state, day/night, OBD low power, trip log). `vehicle-data-obd-can.md` already states the answer for a stock unit is "none" for four of them.

Decision:
1. On a unit without a head-unit adapter plugin, the launcher has no ignition, reverse, handbrake or illumination signal. It does not listen for vendor broadcasts and does not depend on `BOOT_COMPLETED` (no boot receiver in v1). Each of these signals is reported "not available on this unit" (REQ-VEH-003), and every consumer has a defined behaviour without it.
2. Ignition is replaced by the `unit.awake` proxy (REQ-VEH-013), labelled as a proxy. It becomes true on screen-on, on power-connect and whenever the launcher starts or becomes visible with the screen interactive (`PowerManager.isInteractive()`). It becomes false only on an observed screen-off or an observed power-disconnect event. An unknown or never-changing power state is ignored, so a unit that always reports "not plugged" (no battery, constant value) still reads awake while its screen is on. Events come from `ACTION_SCREEN_ON`/`ACTION_SCREEN_OFF` and `ACTION_POWER_CONNECTED`/`ACTION_POWER_DISCONNECTED` receivers registered at run time while the process lives. That screen broadcasts reach only run-time receivers, and that units send them around ACC, are hypotheses (platform behaviour not in the research); spike D-SYS-02 records them on the reference units. Consumers: OBD low power and reconnect (REQ-VEH-117, -118), trip end (REQ-VEH-040), broker pause.
3. Start-path classification (boot, wake, process restart, resume) uses process start, time since the launcher was last visible and `SystemClock.elapsedRealtime()` (a value lower than the last recorded one means a reboot), not ACC (draft D-SYS-05; the separation of "long drive with low-memory kill" from "wake" stays open in REQ-SYS-020 open question 4).
4. Reverse: not detected. The launcher tolerates being covered at any time (REQ-SYS-041) and stops its own work while hidden (REQ-SYS-042). An adapter may publish `vehicle.reverse`; nothing in v1 consumes it.
5. Handbrake and gear: absent unless an adapter supplies them. The driving state uses speed only, and the Unknown policy of REQ-SYS-121 applies (owner decision HD-10).
6. Illumination: absent unless an adapter supplies it. Automatic day/night uses offline sunrise and sunset at the last known location, a fixed schedule, or the system dark setting (REQ-SYS-100, -101).
7. With an adapter plugin (ADR-0010) the same signal IDs appear through the broker, and consumers switch to them without code changes.

Alternatives:
- Listen for vendor ACC broadcasts per family in the launcher: reported broken on Android 8+ on FYT, unnamed elsewhere, and it would put vendor code in the launcher (NFR-EXT-008). Rejected; a family adapter may do it.
- OBD supply voltage as an ignition proxy: no sourced threshold for cars (`obd2.md` 3.7 item 6); deferred to the OBD spike.
- Accessibility or overlay tricks to infer reverse (camera covering the screen): unreliable and not core-safe (`android-platform-headunits.md` 7.3). Rejected.

Consequences:
- Easier: every feature works on a stock unit with GPS only, and tests need only the fake adapter and fake power source.
- Harder: on generic units the driving state depends on a GPS fix; in garages and tunnels it is Unknown, so the HD-10 default matters to every driver.
