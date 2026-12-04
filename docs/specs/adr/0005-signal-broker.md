# 0005: Signal broker placement, refresh classes and canonical units

Status: accepted (owner, 2026-12-04). Proposed by the architect, 2026-11-30. Answers the broker-placement part of draft D-PLUG-01 and the architect parameters in REQ-PLUG-211, REQ-PLUG-222 and data-provider open questions 1 and 4.

Context: One vehicle connection must feed every widget, with staleness honesty and no invented values (REQ-PLUG-200 to -235). ELM327 clones manage about 10 to 20 requests per second, 5 on older protocols (`obd2.md` 3.6, planning figures). Binder transactions share a 1 MB buffer per process (`plugin-and-widget-architecture.md` F29). A launcher-owned broker process would be a second runtime footprint on 1 to 2 GB units (F31; `_gap-check.md` "OBD provider placement"). How often gauges must update to feel live is unknown (data-provider open question 2).

Decision:
1. Placement: the broker runs in the launcher process, on one dedicated background thread that owns all broker state (single-writer). It is launcher code, so no isolation is gained from a separate process; providers already run in their own processes. Built-in providers (GPS speed, `unit.awake`, simulated in developer builds) publish through the same internal interface as plugins (REQ-PLUG-230).
2. Signal catalogue: one Kotlin declaration table in `core.signals` (compile-time checked), with stable string IDs (`domain.name`). The handshake maps IDs to small integers per binding so samples stay compact.
3. Canonical units: the automotive metric units of the vehicle signal set in `vehicle-data-obd-can.md` (km/h, °C, kPa, V, %, rpm, L/h, g/s, boolean, count). Not strict SI: OBD PIDs deliver these units directly, so the fast path needs no conversion. Display conversion happens only in the UI (REQ-PLUG-201).
4. Time: providers stamp samples with `SystemClock.elapsedRealtimeNanos()`, which is monotonic and shared by all processes on the unit; staleness uses the same clock.
5. Refresh classes (proposed, unmeasured; one config object, injected in tests):

| Class | Max delivery to consumers | Stale after no sample for |
|---|---|---|
| fast | 5 per second | 3 s |
| normal | 2 per second | 5 s |
| slow | 1 per 5 s | 30 s |

   "Source offline" comes from provider status, not from age. Screens may show less often than delivery: the design rule limits content updates to once per second while driving is restricted (`docs/specs/design/language.md` section 3).
6. Batching (proposed): at most 64 samples per batch, 10 batches per second per provider, short-text values at most 256 characters, one batch parcel at most 16 kB. Excess samples are coalesced newest-wins per signal; oversized or malformed batches are dropped and counted toward quarantine (REQ-PLUG-154).
7. Subscriptions: reference-counted per signal, only for visible widgets and open screens, at the highest requested class; released after the shared idle period of ADR-0001 (15 s).
8. No interpolation. Smoothing only where signal metadata declares it (`vehicle.speed`, REQ-VEH-009), with the window set by draft D-VEH-03.
9. Late subscribers get the cached last value and quality synchronously from memory (REQ-PLUG-213). Cached values are not persisted across process death, so a cold start shows placeholders, never yesterday's speed.

Alternatives:
- Broker in a launcher-owned separate process: survives a launcher UI crash, but costs a second process on the weakest units and adds a second IPC hop for every sample.
- Widgets talk to providers directly: one connection per widget, which an ELM327 cannot serve (`obd2.md` 4.1).
- Strict SI units: one more conversion on the hot path and more rounding, no driver benefit.

Consequences:
- Easier: one hop from provider to widget; all broker logic is pure Kotlin and JVM-testable with a fake clock.
- Harder: a launcher crash also restarts the broker; providers must reconnect and samples resume after rebind (REQ-VEH-014).
- The rates and stale ages are placeholders until spike D-VEH-36 measures delivery cost on R1 and a drive test checks the stale ages.
