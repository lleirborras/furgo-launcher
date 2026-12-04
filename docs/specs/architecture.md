# Architecture

Status: proposed, 2026-11-30. Owner: architect. ADR-0001, 0004, 0005, 0007, 0009 and 0010 were accepted by the owner on 2026-12-04 (ADR-0009 with one open point, see its file); ADR-0003, 0012 and 0016 were accepted on 2026-11-30. Every other ADR referenced here is still `proposed`; those parts of this file are not accepted until the owner accepts them (see `docs/specs/decisions-needed.md`).

Scope: how the launcher is split into modules and processes, how data flows, how home starts fast, how state survives sleep and power cuts, where head-unit specifics live, and how all of this is tested without a car. It is toolkit-neutral: the UI toolkit is chosen by measurement (ADR-0002). The architect's prior is Views for home and drawer, because cold start without a compiled profile is likely on sideloaded units; the ADR-0002 prototype run on R1 with no compiled profile confirms or overturns it.

## 1. Ground rules and evidence weighting

1. Home never waits on widgets, plugins, GPS, OBD, media sessions, network or vendor services (NFR-PERF-007, NFR-PERF-009, REQ-SYS-001).
2. No third-party code runs in the launcher process. The one accepted exception is RemoteViews inflation for standard AppWidgets, which runs framework views only and is contained (ADR-0004).
3. No feature reads vehicle data except through the signal broker; no feature talks to vendor firmware except through a head-unit adapter (NFR-EXT-008, REQ-VEH-001).
4. All decision logic is plain Kotlin with no Android types, so it is tested on the JVM in seconds; framework calls sit behind interfaces (ADR-0003).
5. Evidence weighting used in this file and the ADRs: platform documentation read (`official` in `android-platform-headunits.md` and `performance-low-end-android.md`) outranks a vendor's own claim (`official` in the competitor files), which outranks forum reports (`web`). Anything else is labelled hypothesis with the spike that confirms it. No head-unit behaviour here has been observed hands-on.

## 2. Reference device and budgets

The reference device is not fixed: no unit model has been named (HD-07). Selection rule, recorded in `non-functional.md`: R1 is the unit the owner has that is slowest by a measured cold start of the ADR-0002 prototypes, not by its sticker; R2 is the owner's most common mainstream unit, if a second one exists. Budgets apply to R1. Emulator profiles (REQ-ENG-001) are for function only.

Budgets this architecture must meet, all proposed and unmeasured except where stated, with methods in `non-functional.md`. This table is a summary; `non-functional.md` is authoritative and holds limits not repeated here (for example the 5% janky-frame cap of NFR-PERF-004, and the 3% launcher delivery CPU and 190 MB combined PSS of NFR-PERF-011):

| Budget | Value | Where it constrains this design |
|---|---|---|
| NFR-PERF-001 cold start | TTID at most 2.0 s, TTFD at most 2.5 s on R1 without a compiled profile; 5 s TTID is the sourced ceiling | Section 8 startup path |
| NFR-PERF-002 warm return | at most 300 ms | No work on resume except state already in memory |
| NFR-PERF-003 touch feedback | at most 100 ms | Main thread free of binder and disk |
| NFR-PERF-004 frames | P90 within one refresh interval, P99 within two, no frozen frame (over 700 ms, sourced) | One-per-frame AppWidget inflation, off-thread decode |
| NFR-PERF-005 memory | at most 150 MB PSS visible with 6 widgets; at most 100 MB when hidden | Trim on hide (REQ-SYS-040), image caps (ADR-0004) |
| NFR-PERF-006 idle CPU | at most 1% of one core, home visible, no vehicle provider | Visible-only subscriptions, no polling |
| NFR-PERF-007 plugin deadline | 500 ms | ADR-0001 |
| NFR-PERF-008 APK | at most 15 MB | ADR-0012 dependency rule |
| NFR-PERF-011 OBD active | provider at most 40 MB PSS and 10% of one core | ADR-0009 |

## 3. Modules and boundaries

Gradle modules (ADR-0003):

| Module | Kind | Holds | Unit test task | Draft names it replaces |
|---|---|---|---|---|
| `:app` | launcher APK | everything the launcher runs, by package | `:app:testDebugUnitTest`, `:app:connectedDebugAndroidTest` | `:app` (unchanged) |
| `:plugin-sdk` | published Android library | plugin contracts, HU adapter contract, base classes, peer check | `:plugin-sdk:testDebugUnitTest` | `plugin-sdk` |
| `:vehicle-obd` | Kotlin JVM library | ELM327 command layer, read-only gate, fake ELM327 (`testFixtures`) | `:vehicle-obd:test` | `:vehicle-obd`, `vehicle-obd` |
| `:obd-provider` | OBD provider APK | Bluetooth and USB transports, foreground service, setup | `:obd-provider:testDebugUnitTest` | none |
| `:fault-plugin` | test-only APK | fault-injection plugin (REQ-ENG-012) | none | none |
| `:benchmark` | test module | Macrobenchmarks, Baseline Profile generation (ADR-0016) | device only | `benchmark/**` |
| `samples/` | separate build | one sample plugin per type, against the published SDK | own tasks | none |

`vehicle-hu` from the ENG drafts is not a module: the fake head-unit adapter lives in `:app` test sources and family adapters are separate APK modules created when a family spike succeeds (`:hu-adapter-<family>`).

Packages inside `:app` (root = applicationId):

| Package | Owns | Android types allowed |
|---|---|---|
| `core.state` | layout, settings, widget instances, grants, migrations, store interface | no |
| `core.signals` | signal catalogue, broker, staleness, coalescing, source preference, unit conversion | no |
| `core.driving` | driving state machine, restriction policy, passenger override | no |
| `core.perf` | level registry, policy, Recommend function, jank suggestion | no |
| `core.plugins` | plugin model, compatibility, grants, health, quarantine | no |
| `core.widgets` | widget slot and state models, multi-state slot rules | no |
| `core.media`, `core.nav`, `core.phone`, `core.voice` | card state, session selection, guidance extraction rules, command routing | no |
| `core.vehicle` | vehicle signal set, alerts, trip log | no |
| `core.hu` | `HeadUnitAdapter`, key normalisation and mapping | no |
| `core.system` | start-path classifier, crash-loop detector, autostart scheduler, day/night resolver, update check policy | no |
| `platform.*` | framework adapters: AppWidget host, plugin binding, notification listener, location, package catalog, power, role and home detection, unit probes, file system, installer | yes |
| `ui.*` | screens and components, after ADR-0002 | yes |

Dependency direction: `ui` and `platform` depend on `core`; `core` depends on nothing Android. `core` references no `com.furgo.launcher.*` outside `core`, including `BuildConfig` and `R`, and no package outside `java`, `javax` (minus `javax.microedition`), `kotlin`, `kotlinx` (minus `kotlinx.coroutines.android`) and `org.jetbrains.annotations` (annotations in compiled classes only; origin rules and the core-test relaxation for JUnit/Hamcrest in ADR-0003 point 7). ADR-0003 point 7 is the rule; the JVM guard test `CorePackageRuleTest` enforces it on `core` sources and compiled classes. The drafts' `files_hint` globs `app/src/**/shell/**` map to `core.state`, `core.perf` and `ui.*`; synthesis narrows them with this table.

## 4. Process model

| Process | Runs | Lifetime | Priority source |
|---|---|---|---|
| Launcher (`:app`) | UI, AppWidget host, signal broker, built-in providers (GPS speed, `unit.awake`, simulated in developer builds), generic head-unit adapter, notification listener, plugin host thread | while the system keeps it; restarted by the system as home | home process bucket (`performance-low-end-android.md` 3.7 item 5, `web`); whether the system's binding of the notification listener raises it further is a hypothesis, checked in the REQ-ENG-026 kill test |
| Each plugin APK | its provider service and any UI | while bound or while its own foreground service runs | binding from the launcher (drops when the launcher leaves the foreground, `plugin-and-widget-architecture.md` F30); own foreground service if it must stay connected (REQ-PLUG-235) |
| OBD provider | ELM327 connection, scheduler | foreground service of type `connectedDevice` while connected | own foreground service (ADR-0009) |
| system_server | AppWidget service, notification and media session services | system | system |

Decisions recorded here rather than in an ADR:
1. No secondary launcher process in v1 (no broker process, no widget process; ADR-0004, ADR-0005).
2. No keep-alive foreground service in the launcher (boot spec open question 5). It would cost a notification and memory priority for the heaviest process on the unit. Revisit only if the REQ-ENG-026 device run shows the launcher killed within 30 minutes under a navigation app on R1.
3. No boot receiver, no device admin, no accessibility service, no overlay permission in v1 (ADR-0007, ADR-0008; overlay waits for D-SYS-04 and HD-12).

## 5. Data flow

### 5.1 Vehicle signals (ADR-0005)

```
provider process (OBD, adapter, third-party)        launcher process
  source -> canonical units -> batch  ==oneway==>  plugin host thread -> validate (range, size, grant)
                                                     -> broker thread: last value + age, coalesce, rate cap
                                                     -> subscribers: widgets, driving state, alerts, trip log
built-in providers (GPS, unit.awake, simulated) ------^
```

- Samples carry signal ID, value, `elapsedRealtimeNanos` timestamp, quality (live, stale, unsupported, source offline, simulated).
- Refresh classes fast, normal, slow: delivery caps 5/s, 2/s, 1 per 5 s; stale after 3 s, 5 s, 30 s (proposed).
- Subscriptions follow visibility; one subscription per signal at the provider no matter how many widgets (REQ-PLUG-220, -221).
- Grants are checked on every subscription and revoke stops delivery within one sample period (REQ-PLUG-150).
- Simulated and replayed values keep their source to the widget and show the demo marker (REQ-ENG-015).
- The driving state consumes `vehicle.speed` from the broker; absent or stale speed is passed as absent, never zero (REQ-VEH-010).

### 5.2 Media and navigation guidance (ADR-0006)

Notification listener (main-thread callbacks) copies the needed fields, then `core.media` selects the controlled session and builds card state; `core.nav` applies the per-app rule set to the chosen navigation app's notification. The media last-known state is persisted so the card renders before the listener connects (REQ-MEDIA-008).

### 5.3 Keys (ADR-0010)

Adapter raw key event, then adapter key table, then logical key, then the user mapping (short or long press), then a launcher action or the media command entry (REQ-MEDIA-015). Key events are never coalesced.

## 6. Widget host strategy (ADR-0004, ADR-0001)

Three widget kinds share one slot and state model (`core.widgets`):
1. Built-in widgets drawn by the launcher from tokens (clock, signal tile or gauge, speed, media card, guidance).
2. Widget-pack widgets: declarative descriptions from plugin APKs, drawn by the same launcher components; values from the broker.
3. Standard AppWidgets: hosted in the launcher process with per-widget containment, one inflation per frame after the first home frame, an image cap, a per-level count limit and crash attribution for safe mode.

Every slot is always live, stale (with age) or unavailable (with a reason and at most one action) (REQ-PLUG-003). Third-party AppWidgets get the user-chosen driving treatment (REQ-PLUG-016).

## 7. Hardware adapters (ADR-0010, ADR-0007)

Head-unit specifics live only in adapters behind `HeadUnitAdapter`. The generic adapter is built in and uses public APIs only. Family adapters are separate APKs: data-provider plugins plus the read-only `IHeadUnitAdapter` extension contract. A new head-unit family is a new adapter APK and a data rule, never a launcher change. Family detection uses markers declared as data, never SoC names or reported Android versions. On a stock unit with no adapter, ACC, reverse, handbrake and illumination are "not available on this unit" and every consumer has a defined fallback (ADR-0007).

## 8. Startup path and first-frame budget

Goal: the first frame is the restored home, drawn from local files only, without blocking the main thread.

| Phase | Thread | Work | Budget on R1 (proposed, unmeasured) | Trace section |
|---|---|---|---|---|
| Process start to `Application.onCreate` end | main | create the lazy object graph; start the state reader; no disk, no binder | at most 50 ms of main-thread time | `startup.app` |
| State read | background | read and decode `layout`, `settings`, `widgets`, `media-last`, theme inputs (last location, schedule) | at most 150 ms for state files up to 64 kB total | `startup.state` |
| Icon cache read | background | load icons for visible shortcuts at grid cell size from the persistent cache; missing icons become placeholder tiles | at most 200 ms for 150 icons | `startup.icons` |
| Activity create | main | build the shell for the window size class; postpone the first draw until state is ready, capped at 300 ms, then draw a skeleton if state is late | at most 100 ms of main-thread time | `startup.activity` |
| First frame | main | restored pages, dock, cached icons, built-in widgets with placeholders or last media state, day or night theme from persisted inputs | TTID at most 2.0 s from process start | system `Displayed` line |
| Fully drawn | main | report fully drawn when every visible tile shows cached content or its placeholder (REQ-ENG-020) | TTFD at most 2.5 s | `reportFullyDrawn` |
| After first frame | background, then main one item per frame | start the broker and built-in providers; listener rebind check; AppWidget host `startListening` and staggered inflation; plugin reconcile and binds for visible widgets; default-home check; unit probes; package catalog refresh | AppWidgets live within 3 s after the first frame | `startup.post.*` |

Rules: nothing in the first three phases makes a binder call to another app or reads the network. The installed-app list is a binder call to the package manager, so the drawer opens from the persisted catalog snapshot and refreshes after the first frame. The Baseline Profile covers this path (ADR-0016). Measurement: TTID and TTFD with Macrobenchmark or the REQ-ENG-023 script; phase times from the trace sections with a system trace on R1.

## 9. State restore

| Start path (REQ-SYS-001, -002) | What survives | Where the first frame gets it |
|---|---|---|
| Warm resume (process alive) | everything in memory | memory; only re-checks run (REQ-SYS-003) |
| Process restart (sleep kill, low-memory kill, crash) | files in `filesDir`; AppWidget IDs in the system | state files (section 8) |
| Cold boot | same as process restart; broker values and driving state are gone | state files; driving state starts Unknown |
| Wake into fresh state | same as process restart | state files; vehicle sources reconnect without a boot broadcast (REQ-VEH-014) |

Each visible event re-checks widget bindings, plugin list, listener connection, grants and default-home status after the first frame (REQ-SYS-003, REQ-PLUG-004, REQ-PLUG-131). The persisted selected page, layout and theme inputs make "same as before" the default outcome; nothing is restored from the network.

## 10. Persistence (ADR-0011, ADR-0015)

JSON envelopes with type and schema version, one file per aggregate in app-private storage, atomic write by temp file, sync and rename with a last-good copy, forward migrations as pure functions with fixtures, backup and share files through the system file picker, platform backup off. Recordings for replay are JSON Lines with a provenance header.

## 11. Threading

| Thread | Work |
|---|---|
| Main | input, layout, drawing, applying state; nothing else |
| State writer (1) | coalesced writes of state files |
| Broker (1) | all broker state; single writer |
| Plugin host (1) | all plugin binding and IPC, deadlines, validation |
| Image decode (2) | icons, album art, widget-pack assets at display size |
| I/O pool | state reads at start, package catalog, file import and export |

Binder calls to other apps never run on the main thread. StrictMode detects disk and network on the main thread in debug builds (REQ-ENG-029); binder calls on the main thread are checked with `am trace-ipc` in the startup test on the emulator.

## 12. Performance level mechanism (ADR-0013)

One registry table maps capabilities and plugin cost classes to minimum levels and caps; one policy object exposes them as observable state; features ask the policy and never compare levels. Recommend measures frames with `FrameMetrics` in a fixed workload; reported specifications only cap the result (low-RAM flag caps at Low) or are recorded for calibration. Thresholds are a versioned data file with provenance. Reduce motion and the moving-state motion stop override the level (REQ-CORE-086, REQ-SYS-125).

## 13. Permissions, background work and platform limits

| Item | Launcher v1 | Reason |
|---|---|---|
| Location (fine and coarse) | requested when the user enables a feature that needs it (speed, automatic day/night) | GPS speed and sunrise (REQ-CORE-041) |
| `BIND_APPWIDGET` | declared; user grants binding | AppWidget host (REQ-PLUG-011) |
| Notification listener | declared service; user enables | ADR-0006 |
| `WRITE_SETTINGS` | special access, only when the user enables system brightness | REQ-SYS-110 |
| `INTERNET`, `REQUEST_INSTALL_PACKAGES` | only if ADR-0014 is accepted | self-update |
| Cleartext and TLS | cleartext off by manifest and network security config; release trusts system CAs only; network clients limit protocols to TLS 1.2+ | ADR-0003 points 2a and 3, ADR-0014 |
| `<queries>` | launchable apps (`MAIN`/`LAUNCHER`), `HOME`, each plugin action, navigation and media candidates | package visibility without `QUERY_ALL_PACKAGES` (REQ-PLUG-111) |
| Not requested | `QUERY_ALL_PACKAGES`, `SYSTEM_ALERT_WINDOW`, `RECORD_AUDIO`, accessibility, device admin, `RECEIVE_BOOT_COMPLETED`, any foreground service | REQ-SYS-030; ADR-0006, -007, -008; section 4 |
| Pending a spike | Bluetooth or phone-state permissions for the call strip and Bluetooth status: none planned; spike D-MEDIA-19 decides whether the call-state source is a standard API (would need a permission) or the vendor app's notification (listener access only). OBD Bluetooth permissions live in the OBD provider APK (ADR-0009) | REQ-MEDIA-041, -042 |

Exported components: the home activity (`MAIN` with `HOME`, `DEFAULT`, `LAUNCHER`) and the notification listener (protected by its system permission). Plugin data never enters through an exported component; callbacks are binder objects handed to the provider at bind time (REQ-PLUG-152).

Driving safety: the restriction policy lives in one place (`core.driving`) and is consumed by every setup surface. What it does not restrict (third-party apps in front, recents, keys, hosted AppWidget content) is stated in settings (REQ-SYS-126). The app drawer itself is not blocked while moving; search and setup actions are (REQ-CORE-031, REQ-CORE-052), as the shell spec decided.

## 14. Testing seams

| Seam (interface in `core`) | Production implementation | Test double | Used by |
|---|---|---|---|
| `Clock` (monotonic and wall) | system clocks | fake clock | everything time-based |
| `FileSystem` / `StateStore` | `filesDir` files | in-memory with write-cut injection at any byte | REQ-SYS-004, -213 |
| `SignalProvider` | GPS, `unit.awake`, plugin proxies | simulated provider (scenarios), replay provider | broker, widgets, driving state |
| `PluginConnection` | AIDL client on the plugin host thread | in-memory fake with fault modes; `:fault-plugin` APK on the emulator | plugin host, quarantine |
| `HeadUnitAdapter` | generic adapter, IPC proxy | fake adapter (keys with durations, capabilities, bind failures) | key pipeline, status card |
| `MediaSessionSource`, `GuidanceNotificationSource` | listener and session adapters | fake sessions and recorded notification fixtures | media and guidance |
| `AppWidgetHostFacade` | `AppWidgetHost` wrapper | fake host with throwing views | slot states |
| `PackageCatalog` | package manager | fake catalog | drawer, seeding, plugin discovery |
| `UnitProbe` | API level, low-RAM flag, features, window metrics | fixture probes, including misleading units (REQ-ENG-032) | unit check, Recommend |
| `PowerStateSource` | screen and power broadcasts | fake power source | `unit.awake` |
| `LocationSource` | location manager | fake locations | speed, sunrise |
| `ActivityStarter` | context start with result | fake starter that can refuse | autostart, default-home route |
| `FrameSampler` | `FrameMetrics` | recorded frame series | Recommend, jank suggestion |
| `HttpFetcher` | `HttpsURLConnection` | fake feed and APK fixtures | update check |
| `ElmTransport` (`:vehicle-obd`) | Bluetooth, USB, TCP | fake ELM327 with defect profiles; TCP mode for the emulator (REQ-ENG-010) | OBD provider |

Where tests run:

| Layer | Runs on | Overnight eligible |
|---|---|---|
| `core` logic with fakes | JVM (`:app:testDebugUnitTest`, `:vehicle-obd:test`) | yes, once ADR-0003 and ADR-0012 are accepted |
| `platform` adapters | Robolectric in `:app:testDebugUnitTest` | yes, once ADR-0012 is accepted |
| Widget containment, plugin IPC with sample APKs, wake scenarios (a) and (b) | CI API 29 emulator, label `ci:instrumented` | not yet: human-run. The run machine has no AVD (preflight item 2) and the overnight driver neither starts one nor applies `ci:instrumented`, so these issues are `needs-human` until both change (corrected 2026-11-30) |
| Screens | JVM screenshot tests after ADR-0002 and the screenshot ADR | after those ADRs |
| Budgets, keys, sleep, OBD with a real adapter | reference units, recorded by tester or owner | never |

The lowest emulator profile is at minSdk (API 26, ADR-0003 accepted) and runs locally; CI stays on API 29 (`docs/workflow/ci-cd.md`).

## 15. Architect parameters requested by the specs

All values are proposed and unmeasured; each lives in one config object that tests inject.

| Parameter | Proposed value | Requirement | Confirmed by |
|---|---|---|---|
| Plugin request deadline | 500 ms | REQ-PLUG-133, NFR-PERF-007 | fault-injection runs, R1 IPC timing |
| Quarantine | 3 failures in 10 min | REQ-PLUG-135 | field use |
| Idle unbind | 15 s | REQ-PLUG-136, -221 | D-VEH-36 |
| Rebind back-off | 1 s doubling to 60 s | REQ-PLUG-134, REQ-VEH-204 | field use |
| Stale ages fast, normal, slow | 3 s, 5 s, 30 s | REQ-PLUG-211 | drive test |
| Delivery caps fast, normal, slow | 5/s, 2/s, 1 per 5 s | REQ-PLUG-222 | D-VEH-36 |
| Batch limits | 64 samples, 10 batches/s, 16 kB, text 256 chars | REQ-PLUG-222, -154 | D-VEH-36 |
| AppWidget image cap | one full-screen ARGB_8888 buffer of the unit | REQ-PLUG-015 | D-PLUG-02 |
| Multi-state slot dwell and manual hold | 10 s dwell, 60 s hold (designer may change) | REQ-PLUG-032 | designer review, drive test |
| Crash loop for safe mode | 3 crashes within 60 s of start | REQ-SYS-050 | field use |
| Safe-mode suspended-package cap | 8 packages, 16 components | REQ-SYS-051 | field use |
| Freeze threshold for the local log | 5 s (StradaOS uses 8 s; 5 s matches the platform ANR limit, `performance-low-end-android.md` 3.12) | REQ-SYS-052 | field use |
| Return-to-home window after power-on | 30 s (AGAMA precedent) | REQ-SYS-012 | D-SYS-02 |
| Autostart list | at most 5 entries, at least 3 s apart (AGAMA advises 5 s) | REQ-SYS-020 | D-SYS-04 |
| Storage mount wait | 15 s (reported mount delay about 10 s) | REQ-SYS-022 | D-SYS-02 |
| Persisted location precision | 2 decimal places (about 1 km) | REQ-SYS-221 | sunrise test |
| Sunrise and sunset tolerance | 2 minutes against the reference table | REQ-SYS-101 | JVM test |
| State write debounce | 500 ms | ADR-0011 | startup and power-cut tests |
| Trip persist interval | 30 s | REQ-VEH-042, vehicle open question 4 | drive test |
| Import file cap | 1 MB | REQ-CORE-061 | largest real layout |
| Key long-press threshold default | platform long-press timeout | REQ-VEH-224 | owner use |
| Canonical units | units of the vehicle signal set | REQ-VEH-002, data-provider open question 4 | ADR-0005 |
| Recommend thresholds | ADR-0013 point 5 | REQ-CORE-085, REQ-ENG-034 | D-CORE-29 |

Not set here because only a drive test can set them: moving speed threshold and hysteresis hold (REQ-SYS-122), speed smoothing window (REQ-VEH-009), alert hysteresis (REQ-VEH-030).

## 16. Contradictions in `docs/research/_gap-check.md` and how they are resolved

| Contradiction | Resolution | Where |
|---|---|---|
| Touch target size (48 dp versus 76 dp) | Two tiers by screen class: driving-reachable screens 76 dp targets, 24 dp gaps, 32 sp and 24 sp text; parked-only screens 64 dp; 48 dp only as a test floor. "The NFR-UX-004 minimum" means the tier minimum of the screen's class | NFR-UX-003, NFR-UX-004 |
| Frame budget, 2.0 s cold start, 150 MB | Kept as intent, marked proposed and unmeasured; frames as percentiles plus the sourced 700 ms frozen rule; cold start names TTID, TTFD and compilation state; memory names the measurement | NFR-PERF-001, -004, -005 |
| Plugin isolation versus widgets | ADR-0001 item corrected; AppWidgets are a contained, documented exception; no other third-party code in the launcher | ADR-0001, ADR-0004, NFR-EXT-003 |
| Notification access as the main data path | Kept as the only path, with explicit states and fallbacks; no accessibility | ADR-0006 |
| Recommend versus spoofed specs | Measured frames decide; reported specs only cap or are recorded; low-RAM caps at Low | ADR-0013 |
| Frame and thermal measurement on target OS | Frame metric chosen per API level with an adb fallback; thermal is diagnostics only | NFR-PERF-004, ADR-0013 |
| Wheel-key and ACC handling | No ACC, reverse, handbrake or illumination on stock units; `unit.awake` proxy; keys through the adapter contract | ADR-0007, ADR-0010 |
| Default launcher persistence | Role API on 29+, resolve-based detection and settings route on 26 to 28 (hypothesis, spike D-SYS-03); detect and explain, not prevent | ADR-0008 |
| OBD provider placement | Separate first-party APK with its own foreground service and its own budget | ADR-0009, NFR-PERF-011 |
| Source labeling | Not an architecture question; routed to the researcher. Architecture weights platform documentation above vendor claims above forum reports (section 1) | section 1 |

## 17. ADR index

| ADR | Decision | Closes draft |
|---|---|---|
| 0001 | Plugin contracts and transport (revised) | D-PLUG-01 (with 0004, 0005) |
| 0002 | UI toolkit decision framework and prototype protocol | D-CORE-01 |
| 0003 | Language, build baseline and module layout | bootstrap T-001 assumptions |
| 0004 | AppWidget hosting and failure containment | D-PLUG-01 (isolation option) |
| 0005 | Signal broker placement, refresh classes, canonical units | D-PLUG-01 (broker), data-provider open questions 1 and 4 |
| 0006 | Notification access and fallbacks | D-MEDIA-01 |
| 0007 | Signal sources without a vendor API | gap-check "Wheel-key and ACC handling" |
| 0008 | Default home detection and fix route | gap-check "Default launcher persistence"; input to D-SYS-03 |
| 0009 | OBD provider packaging, process and budget | D-VEH-19 |
| 0010 | Head-unit adapter contract | input to D-VEH-40 |
| 0011 | Launcher state persistence and config file format | D-SYS-01, D-CORE-02 |
| 0012 | Dependency policy and allow-list | guardrail list |
| 0013 | Performance level registry and Recommend inputs | gap-check "Recommend versus spoofed specs" |
| 0014 | Release channel and self-update hand-off | D-SYS-28 (technical part) |
| 0015 | Signal recording and replay format | D-PLUG-08 prerequisite |
| 0016 | Benchmark and Baseline Profile modules | D-ENG-14 |

Decisions that wait for ADR-0002: token source format (D-UX-01) and the JVM screenshot library (D-ENG-01).

## 18. Measurement plan that turns "proposed" into "accepted"

| Spike or run | Settles |
|---|---|
| ADR-0002 prototypes on R1 | UI toolkit; first real TTID, TTFD and frame numbers |
| REQ-ENG-026 device run on R1 (and R2) | NFR-PERF-001 to -006 values; launcher kill under a navigation app; dexopt state after sideload |
| D-PLUG-02 | AppWidget containment on API 29 and one real unit; image cap mechanism; bind-grant persistence |
| D-SYS-02 | wake outcomes, screen and power broadcasts around ACC, stock launcher reappearing |
| D-SYS-03 | default-home detection and route on API 26 to 28 |
| D-SYS-04 | chained activity starts on API 29+ |
| D-VEH-36, D-VEH-37 | OBD provider CPU, memory, background survival |
| D-VEH-46 | wheel key delivery, firmware markers, `getprop` readability |
| D-MEDIA-17 | transport-only fallback without notification access |
| D-CORE-29 | level contents and Recommend thresholds |
