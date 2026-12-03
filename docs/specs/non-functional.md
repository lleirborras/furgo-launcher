# Non-functional requirements: speed, look, extensibility

Status: proposed, 2026-11-30. Owner: architect (budget numbers, reference device), analyst (requirement wording). Budgets are targets, not measurements. The architect accepts or changes each number from measurements recorded by the tester or the user on the reference device. Until then, a number without a measurement is not a pass.

## Change record

2026-11-30, architect (resolves the contradictions listed in `docs/research/_gap-check.md`; details in `docs/specs/architecture.md` section 16):
- Reference devices: replaced the unverified tier notes with a selection rule (R1, R2). No unit is named yet.
- Every budget now says "proposed, unmeasured" unless a source supports it. Only two numbers are sourced: the 700 ms frozen-frame rule and the 5 s cold-start "excessive" ceiling (`performance-low-end-android.md` 3.12).
- NFR-PERF-001: names TTID and TTFD, the compilation state, the sourced 5 s ceiling, and an adb fallback where Macrobenchmark does not run. Added TTFD 2.5 s.
- NFR-PERF-002: names the measurement (HOME from another app, process alive).
- NFR-PERF-003: marked as a loose ceiling (web sources); named the frame-trace method.
- NFR-PERF-004: replaced "no frame over 16 ms" (unachievable as written, `performance-low-end-android.md` 3.2 item 9 and 6 risk 7) with percentiles per refresh interval plus the frozen-frame rule, and a metric per API level.
- NFR-PERF-005: defined the 6 widgets and the measurement; added a hidden-state budget of 100 MB.
- NFR-PERF-006: replaced "about 0%" with a measurable 1% of one core and split out OBD-active load to NFR-PERF-011.
- NFR-PERF-007: points to ADR-0001 for the deadline.
- NFR-PERF-008: scoped to the launcher APK.
- NFR-PERF-009: added binder calls to other apps.
- NFR-PERF-010: added a table row pointing to `shell-performance-level.md` and ADR-0013; the owner's idea section is kept with one architect note.
- NFR-PERF-011 added: OBD-active budget (ADR-0009).
- NFR-UX-003, NFR-UX-004: replaced 18 sp and 48 dp with the two screen-class tiers requested in `docs/specs/design/language.md` section 2 (Google car guidance, `driver-ux-and-safety.md` 3.3); 48 dp kept as a test floor; marked proposed with a measurement method.
- NFR-UX-005: added the depth and tap rules of REQ-UX-020.
- NFR-EXT-002, -003: AppWidget rendering is in the launcher process (`plugin-and-widget-architecture.md` F2); recorded as a contained exception (ADR-0004).
- NFR-EXT-006: original wording kept; appended that head-unit adapters are data providers with an extension contract (ADR-0010).
- 2026-12-01, designer (issue #297, owner decision): NFR-PERF-010 now says Low is measured at Solid glass level, and lists the glass level and global panel opacity as exceptions to "no per-feature toggles". Whether Low caps glass is open for the architect (`shell-performance-level.md` open question 5).
- "Rules for builders": "Compose or View trees" made toolkit-neutral, icon cache at grid-cell size and media sessions added, pointer to the startup phases in `architecture.md` section 8; added a paragraph on which measurements run in CI and which on units.
- NFR-EXT-007: split into a CI emulator run and a once-per-release device run (REQ-ENG-053, REQ-ENG-056).
- "Open for architect" replaced by "Resolved and still open".
- 2026-12-02, architect: NFR-UX-003 now says which text is primary (32 sp) and which is secondary (24 sp). Labels under or beside an icon, including those on home cards and in the dock, are secondary, so the 24 sp labels in the screens agree with the rule (closes `design-language.md` open question 8). No size changed.

Three pillars apply to every feature from the first slice. They are not a later polish pass.

## 1. Speed (NFR-PERF)

Reference devices. One real unit is measured (see Reference unit below); R1 is not yet chosen (decision HD-07 in `docs/specs/decisions-needed.md`). Selection rule:
- R1 is the slowest unit the owner has, judged by a measured cold start of the toolkit prototypes (ADR-0002), not by the RAM or Android version it reports, which can be falsified (`performance-low-end-android.md` 3.9).
- R2 is the owner's most common mainstream unit, if a second unit exists.
- Budgets apply to R1 unless stated. Emulator profiles (REQ-ENG-001) check function only and never pass a budget (REQ-ENG-021).
- Each recorded result states unit model, real API level, real RAM, build variant, compilation state, number of runs and median (REQ-ENG-027). Budgets compare medians.

### Reference unit

Measured on the owner unit, 2026-12-03, with adb-free Termux. The vendor table values 2400x900 and 12 GB RAM were wrong for this unit; the 256 GB value is withdrawn as unverified.

| Item | Measured value |
|---|---|
| Model line | Topway TS18-class (from the owner, not re-measured) |
| Screen | 1920x720 px at 240 dpi, density 1.5, 1280x480 dp (window class S-1280, `design/tokens.md` section 2) |
| RAM | 5.9 GB total (about 6 GB); MemFree only about 340 MB at idle (`/proc/meminfo`) |
| SoC | Unisoc SC9863A (`ro.board.platform` sp9863a), 8 cores |
| Android | 10 |
| Fingerprint | `SPRD/s9863a1h10_Natv/s9863a1h10:10/QP1A.190711.020/14613:user/release-keys` |
| Storage | not measured |
| adb | untested (measured with Termux only) |

This is the only real unit. Whether it is also R1 (slowest) stays open until the ADR-0002 prototypes run on it (HD-07).

| ID | Requirement | Proposed budget | Measured by |
|---|---|---|---|
| NFR-PERF-001 | Cold start to interactive home | Proposed, unmeasured: TTID at most 2.0 s and TTFD at most 2.5 s, median of 10 cold starts on R1, with no compiled profile; also reported with the profile compiled. Sourced ceiling: 5 s TTID is "excessive" per Android vitals. Fully drawn means every visible tile shows cached content or its placeholder | Macrobenchmark `StartupTimingMetric` where it runs on R1; otherwise the adb script of REQ-ENG-023 (`am start -S -W`, `Displayed` line). Release-like build (REQ-ENG-024) |
| NFR-PERF-002 | Return to home from any app (warm, process alive) | Proposed, unmeasured: at most 300 ms from the HOME key to the first home frame, median of 10. Sourced ceiling: 2 s warm start is "excessive" | `am start -W` of the HOME intent with another app in front, or Macrobenchmark warm/hot startup, on R1 |
| NFR-PERF-003 | Touch to visual feedback | Proposed, unmeasured: pressed state visible in the first frame after the touch and within 100 ms. 100 ms is a commonly cited loose upper bound from web sources, not a standard | System trace on R1: input event to the frame that shows the pressed state |
| NFR-PERF-004 | Scroll and page swipe on home and drawer | Proposed, unmeasured: P90 frame time at most one refresh interval (16.7 ms at 60 Hz) and P99 at most two intervals; janky frames at most 5%. Sourced rule: no frozen frame (over 700 ms) on any launcher screen, including startup. Startup and screen-transition first frames are excluded from the percentiles, because they normally exceed one interval | API 31 and higher: Macrobenchmark `frameOverrunMs` and Perfetto FrameTimeline. Below API 31: `frameDurationCpuMs` and `dumpsys gfxinfo` percentiles and janky count. Each result names its metric and the measured refresh rate (REQ-ENG-022) |
| NFR-PERF-005 | Resident memory | Proposed, unmeasured; no launcher figure exists for 1 to 2 GB devices: at most 150 MB total PSS with home visible and 6 widgets (clock, speed, two signal tiles, two AppWidgets from the test fixture) after 10 minutes idle; at most 100 MB total PSS 60 s after home is hidden behind a navigation app | `dumpsys meminfo <package>` TOTAL PSS, median of 3 runs on R1 |
| NFR-PERF-006 | Idle CPU | Proposed, unmeasured: home visible, no vehicle provider active: launcher CPU at most 1% of one core averaged over 5 minutes; only the clock (at most once per minute) and visible-signal deliveries run. Home hidden: no launcher-scheduled work (REQ-SYS-042). OBD active: NFR-PERF-011 | `top` or `dumpsys cpuinfo` sampling on R1; simpleperf where available |
| NFR-PERF-007 | Widget or plugin cannot block home render | Proposed, unmeasured: request deadline 500 ms (ADR-0001); placeholder or stale state on timeout; first frame never waits for any widget or plugin | Fault-injection plugin (REQ-ENG-012) on the CI emulator; deadline value checked against IPC timing on R1 |
| NFR-PERF-008 | Base APK size | Proposed: launcher APK at most 15 MB (plugin and provider APKs are separate) | Build check on the release APK (REQ-ENG-028) |
| NFR-PERF-009 | Startup work | No disk or network I/O and no binder call to another app on the main thread; no widget data load before the first frame (supported by `performance-low-end-android.md` 3.6 item 3) | StrictMode in debug builds (REQ-ENG-029); `am trace-ipc` during the startup test |
| NFR-PERF-010 | Performance level | Contents undefined until measured; mechanism in `shell-performance-level.md` and ADR-0013. Low, at Solid glass level (REQ-UX-033), must meet every NFR-PERF budget on R1 | Device runs that calibrate the registry (draft D-CORE-29) |
| NFR-PERF-011 | OBD provider active | Proposed, unmeasured: provider process at most 40 MB PSS while connected; provider CPU at most 10% of one core averaged over 5 minutes at the adapter's maximum polling rate; added launcher CPU for delivery at most 3% of one core; no polling while `unit.awake` is false; launcher plus provider at most 190 MB PSS | `dumpsys meminfo` and `top` on R1 with a real adapter (spike D-VEH-36) |

Rules for builders: avoid reflection on the hot path, keep view or composition trees shallow on home, load icons off the main thread with a persistent cache at grid-cell size, and never block the first frame on GPS, OBD, media sessions or network. The startup phases and their trace sections are in `architecture.md` section 8.

### Idea: performance level setting (NFR-PERF-010)

Kept as the owner's shape; the mechanism is specified in `shell-performance-level.md` and ADR-0013.
- One setting, starting with **Low / Medium / High**. More levels can be added if testing shows a need.
- Levels are cumulative: a higher level enables more effects and features on top of the lower ones. No per-feature toggles (a reduce-motion accessibility switch, the glass level of REQ-UX-033 and the global panel opacity of REQ-UX-036 are the only exceptions; owner decision 2026-12-01, issue #297).
- The user can change the level at any time.
- A **Recommend** button checks the device's specs (and may run a short frame-time check) and suggests the best level. The user decides whether to apply it. Architect note: because specs can be falsified, the measured frame check decides and reported specs only cap the result (ADR-0013).
- What each level enables is not decided. It will be set from measurements on real units. Low must meet every NFR-PERF budget on the weakest supported unit.
- Open: whether to also downgrade automatically on sustained jank (the spec chose a parked-only suggestion, REQ-CORE-087), and how widgets and plugins declare their cost (cost classes in the registry, ADR-0013).

Which measurements run where: CI runs the APK size check, StrictMode startup test, Baseline Profile packaging check and a benchmark build smoke test (REQ-ENG-021, -028 to -030). Every budget number is measured only on real units (REQ-ENG-026).

## 2. Look: modern, clean, easy to use (NFR-UX)

| ID | Requirement | Proposed rule |
|---|---|---|
| NFR-UX-001 | Visual system | One accent color, neutral surfaces, dark theme as default. Tokens only; no hard-coded colors or sizes in screens. |
| NFR-UX-002 | Layout grid | Single spacing grid (e.g. 8 dp). Content-first: no decorative chrome on home. |
| NFR-UX-003 | Legibility | Text contrast at least 4.5:1 in both day and night themes. Driving-reachable screens (home, dock, quick settings, drawer, media card, notices): primary text at least 32 sp, secondary at least 24 sp. Primary text is the main text line of a card or of a text-only control: card titles, the media title, text-only button labels, headings, the status-strip clock. Secondary text is everything else, including the name label under or beside an icon (dock quick links, pinned apps, drawer tiles, the navigation shortcut, the centre slot's app name), widget captions and state text, artist, date, units and notices. A control whose main element is an icon or a numeral needs no 32 sp text; its label is secondary (REQ-UX-005). Parked-only screens (edit mode, widget picker, setup, settings): at least 24 sp; settings row labels at 32 sp are a design choice (parked-only screen), not a requirement. Source: Google car guidance and the parked-app tier (`driver-ux-and-safety.md` 3.3, `official`); whether units report true panel density is `unverified`. Measured by the layout check of REQ-ENG-006 and a ruler check on R1. |
| NFR-UX-004 | Touch | Proposed, unmeasured on any unit (the dp values come from official car guidance; their physical size depends on the unit reporting its true density, `unverified`). Driving-reachable screens: targets at least 76 x 76 dp, at least 24 dp between targets and from the screen edge. Parked-only screens: at least 64 x 64 dp, 24 dp apart. 48 dp is an absolute floor for automated checks only, never a design value. "The NFR-UX-004 minimum" in other specs means the tier minimum of the screen's class (76 dp or 64 dp). Source as NFR-UX-003; tiers from `docs/specs/design/language.md` section 2. Measured by the layout check of REQ-ENG-006 at every emulator profile, and by a ruler check of one 76 dp target (about 12 mm) on R1. |
| NFR-UX-005 | Glanceability | Primary information readable in under 2 s at a glance. Max 2 levels of navigation while moving; task depth and tap counts per REQ-UX-020. |
| NFR-UX-006 | Motion | Short transitions (at most 200 ms), only to confirm an action or show direction. No motion that delays input. |
| NFR-UX-007 | Consistency | Every feature uses the same components (`docs/specs/design/tokens.md`). Designer rejects one-off styles. |
| NFR-UX-008 | Theming | Theme plugins change tokens only; they cannot change layout or hit targets. |

## 3. Extensibility from day one (NFR-EXT)

The launcher is a platform. Widgets and plugins are first-class from the first slice, even if the first release ships only built-in widgets.

| ID | Requirement | Proposed rule |
|---|---|---|
| NFR-EXT-001 | Stable plugin API | Versioned (semver). Breaking change = major version. Support previous major for at least one release. |
| NFR-EXT-002 | Widget host | Compatible with the Android AppWidget model (RemoteViews, provider + config activity) so existing widgets run. Mechanism in ADR-0004. |
| NFR-EXT-003 | Process isolation | No third-party code runs in the launcher process: plugins and providers run in their own processes (ADR-0001). The one accepted exception is standard AppWidgets, whose RemoteViews the platform inflates and draws in the host process (`plugin-and-widget-architecture.md` F2); they carry framework views only and are contained per widget (error state, image cap, count limit, crash attribution; ADR-0004). A crash or timeout in one plugin or widget does not restart or hang home. |
| NFR-EXT-004 | Declared permissions | Each plugin declares the data it needs (location, OBD, CAN, media, network). The user grants per permission. No implicit vehicle-data access. |
| NFR-EXT-005 | Lifecycle | Install, enable, disable, update, uninstall without a launcher restart. |
| NFR-EXT-006 | Plugin types | Widgets, app-shortcut providers, themes/icon packs, data providers (e.g. OBD source). Each type has its own contract. Head-unit adapters are data providers that also implement the read-only adapter extension contract (ADR-0010). |
| NFR-EXT-007 | SDK | A published SDK with docs and a sample plugin per type. Every sample builds in CI from the published artifact and passes the emulator integration test (REQ-ENG-052, REQ-ENG-053); once per release each sample is run on the reference unit and recorded (REQ-ENG-056). |
| NFR-EXT-008 | Hardware adapters are plugins too | OEM-specific steering-wheel, CAN, and brightness code lives behind the adapter interface (ADR-0010), so a new head unit needs a new adapter, not a launcher change. |

## Resolved and still open

Resolved by proposed ADRs (accepted only when the owner accepts them): widget and plugin host (ADR-0001, ADR-0004, ADR-0005); which measurements run in CI and which on hardware (section 1 above).

Still open:
- Reference units R1 and R2 (HD-07). One unit is measured (Reference unit above); no budget can pass until R1 is chosen and run.
- Whether budgets need a second tier for R2: decide after the first R1 and R2 runs, if a second unit exists.
- Memory budgets (NFR-PERF-005, NFR-PERF-011) against MemFree about 340 MB at idle on the measured unit: owner decision needed.
- Every "proposed, unmeasured" number above, until a recorded device run supports or replaces it.
