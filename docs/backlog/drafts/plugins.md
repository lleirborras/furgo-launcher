# Draft backlog: widgets and plugin platform

Drafts for the backlog synthesis step. Specs: `docs/specs/widgets-and-plugin-platform.md` (main), `docs/specs/widgets-and-plugin-platform-sdk.md`, `docs/specs/widgets-and-plugin-platform-data-providers.md`.

Conventions used here:
- `depends_on` lists draft IDs and `T-001`, the bootstrap issue created by `scripts/gh-bootstrap.sh` (empty Android project, JDK, Gradle wrapper, green CI). The synthesis step maps them to issue numbers.
- `overnight: true` is set only for plain JVM unit-test work whose acceptance and verify commands stay the same under every ADR-0001 option. It assumes `T-001` has settled the language and the `:app` unit-test task. Package paths are not decided, so `files_hint` uses wide globs; the builder follows the package layout from the accepted architecture.
- Values called "proposed, architect confirms" in the specs (staleness limits, rate caps, quarantine thresholds, dwell and hold times) are injected in tests. No issue picks a production default.
- Every issue marked `overnight: false` gets the `needs-human` label with the reason in Notes.
- Assumption for the overnight-eligible issues: launcher-side logic (broker, validation, plugin health, grants, widget state models) lives in the `:app` module source set created by `T-001`, so the verify commands use `:app:testDebugUnitTest`. If the architecture later moves this code to another module, the verify commands change but the acceptance does not. The analyst flags this to the architect; it is not decided here.
- Instrumented verify lines (`connectedDebugAndroidTest`) run only where an emulator is available (CI job `android-instrumented`, label `ci:instrumented`, see `docs/workflow/ci-cd.md`).

## D-PLUG-01 [plugins] Decide ADR-0001: plugin transport, AppWidget isolation option and SDK module layout

```agent-meta
id: D-PLUG-01
spec: docs/specs/widgets-and-plugin-platform-sdk.md
requirements: [REQ-PLUG-101, REQ-PLUG-121, REQ-PLUG-122, REQ-PLUG-133]
depends_on: []
area: plugins
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/adr/0001-plugin-extensibility.md
verify:
  - grep -q '^Status: accepted' docs/specs/adr/0001-plugin-extensibility.md
```

## Goal
The architect accepts or replaces ADR-0001 so that plugin and widget-host work can start without guessing the transport or the isolation model.

## Acceptance criteria
- [ ] The ADR names the IPC transport per plugin type (bound service, ContentProvider, or both) (REQ-PLUG-121, REQ-PLUG-122).
- [ ] The ADR picks an AppWidget isolation option from the four in `widgets-and-plugin-platform.md` "Isolation options", per API level (REQ-PLUG-101).
- [ ] The ADR corrects item 1 ("rendering happens in the provider's process"), which research finding PWA F2 contradicts (REQ-PLUG-101).
- [ ] The ADR names the SDK module layout and the runtime process in which the broker runs (launcher process or a launcher-owned process) (REQ-PLUG-122).
- [ ] The ADR confirms or replaces the 500 ms default deadline (REQ-PLUG-133, NFR-PERF-007).

## Out of scope
Code. Budget numbers other than the deadline.

## Notes
needs-human: architect decision plus human acceptance of an ADR. Inputs: `docs/research/plugin-and-widget-architecture.md` sections 4 and 9, `docs/research/_gap-check.md` contradiction "Plugin isolation versus widgets". Results of D-PLUG-02 should inform the isolation choice if available.

## D-PLUG-02 [widgets] Spike: AppWidget failure containment and bind-grant persistence on Android 9 and 10

```agent-meta
id: D-PLUG-02
spec: docs/specs/widgets-and-plugin-platform.md
requirements: [REQ-PLUG-011, REQ-PLUG-014, REQ-PLUG-015]
depends_on: [T-001]
area: widgets
size: M
risk: med
overnight: false
files_hint:
  - spike/**
  - docs/specs/spikes/appwidget-host.md
verify:
  - test -s docs/specs/spikes/appwidget-host.md
```

## Goal
Find out, on the API levels head units actually run, whether a misbehaving AppWidget can take down or stall home, and whether the bind grant survives sleep, so ADR-0001 can choose an isolation option on evidence.

## Acceptance criteria
- [ ] Throwaway host and fake provider show whether an exception during RemoteViews apply or draw is contained on API 28 and API 29 emulators (REQ-PLUG-014).
- [ ] The spike measures launcher heap growth for a provider sending one large bitmap and one full-resolution image URI, and says whether a per-widget limit is enforceable before apply (REQ-PLUG-015).
- [ ] The spike records whether "always allow" binding survives a reboot on the emulator and, run by the user, a sleep/wake cycle on one real head unit (REQ-PLUG-011).
- [ ] The results file states device, API level, and each outcome as observed, not inferred (REQ-PLUG-011, REQ-PLUG-014, REQ-PLUG-015).

## Out of scope
Production host code. The decision itself (D-PLUG-01).

## Notes
needs-human: needs a real head unit for the sleep and bind-grant part. Research gaps: PWA F10 checked on AOSP main only; PWA open question 3; APH 5.5. The results path `docs/specs/spikes/` is proposed; the architect may move it.

## D-PLUG-03 [plugins] Add the signal declaration schema, its validator and unit conversion

```agent-meta
id: D-PLUG-03
spec: docs/specs/widgets-and-plugin-platform-data-providers.md
requirements: [REQ-PLUG-200, REQ-PLUG-201]
depends_on: [T-001]
area: plugins
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/signal/**
  - app/src/test/**/signal/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Signal*'
```

## Goal
Widgets and providers will share one list of named signals; this issue builds the shape of that list and the checks on it, so the real list can be filled in later without new code.

## Acceptance criteria
- [ ] A signal declaration type holds ID, value type, refresh class and label, plus canonical unit and range for numeric signals (REQ-PLUG-200).
- [ ] A validator fails on a duplicate ID, a missing required field, or a numeric signal without exactly one unit and a range; tests run it against a test-fixture table only (REQ-PLUG-200).
- [ ] A conversion function converts between any two units of the same dimension for speed (m/s, km/h, mph), temperature (K, °C, °F) and pressure (Pa, kPa, bar, psi), with a test per pair (REQ-PLUG-201).

## Out of scope
The production signal list, its IDs, units and ranges (D-PLUG-30). Parsing a catalogue file (format undecided). Any Android framework class. OBD PID mapping.

## Notes
The canonical unit per signal is open question 4 of the data-provider spec; this issue does not choose it. Fixture IDs in tests must be clearly test-only (for example `test.speed`).

## D-PLUG-04 [plugins] Add the broker last-value cache and staleness state machine

```agent-meta
id: D-PLUG-04
spec: docs/specs/widgets-and-plugin-platform-data-providers.md
requirements: [REQ-PLUG-210, REQ-PLUG-211, REQ-PLUG-212, REQ-PLUG-213]
depends_on: [D-PLUG-03]
area: plugins
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/broker/**
  - app/src/test/**/broker/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Broker*'
```

## Goal
Every signal on home has a last value, an age and a quality, so widgets can show live or stale honestly from the first frame.

## Acceptance criteria
- [ ] A sample type carries signal ID, value, source timestamp and quality (live, stale, unsupported, source offline, simulated); an unknown quality maps to source offline (REQ-PLUG-210).
- [ ] With a fake clock and an injected staleness limit, a signal turns stale exactly when the limit passes and live on the next sample (REQ-PLUG-211).
- [ ] A test asserts the cache emits only received values, never interpolated ones (REQ-PLUG-212).
- [ ] Reading a signal returns the cached sample synchronously from memory (REQ-PLUG-213).

## Out of scope
Subscriptions to providers, threading, IPC.

## Notes
Staleness limits are proposed by the architect; tests inject them.

## D-PLUG-05 [plugins] Add broker subscription fan-out, visibility-driven subscribe and rate coalescing

```agent-meta
id: D-PLUG-05
spec: docs/specs/widgets-and-plugin-platform-data-providers.md
requirements: [REQ-PLUG-220, REQ-PLUG-221, REQ-PLUG-222]
depends_on: [D-PLUG-04]
area: plugins
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/**/broker/**
  - app/src/test/**/broker/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Broker*'
```

## Goal
Any number of widgets can show the same vehicle value while the provider sees one subscription at a bounded rate, so the adapter and the unit are not overloaded.

## Acceptance criteria
- [ ] Against a fake provider interface, three subscribers to one signal create one provider subscription; it ends when the last subscriber leaves (REQ-PLUG-220).
- [ ] The provider subscription uses the highest refresh class requested by visible subscribers and ends when no visible subscriber remains (REQ-PLUG-221).
- [ ] With injected rate caps, 100 samples per second for one signal are delivered at no more than the cap, each delivery being the newest value; a batch over the injected size cap is rejected (REQ-PLUG-222).

## Out of scope
The real IPC transport. Idle-unbind timing (REQ-PLUG-136, later with the transport).

## Notes
The fake provider interface is the seam that D-PLUG-07 and the transport work implement.

## D-PLUG-06 [plugins] Add per-signal source preference and fallback

```agent-meta
id: D-PLUG-06
spec: docs/specs/widgets-and-plugin-platform-data-providers.md
requirements: [REQ-PLUG-223]
depends_on: [D-PLUG-05]
area: plugins
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/broker/**
  - app/src/test/**/broker/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SourcePreference*'
```

## Goal
When GPS and OBD both supply speed, the driver gets the source they picked, with an automatic fallback and a visible source mark.

## Acceptance criteria
- [ ] With two fake providers for `vehicle.speed` and one preferred, delivered samples come from the preferred one and carry its source ID (REQ-PLUG-223).
- [ ] When the preferred provider reports source offline, delivery switches to the other and switches back when it returns (REQ-PLUG-223).

## Out of scope
The settings UI for choosing the source.

## Notes
Evidence: CarWebGuru "use OBD speed instead of GPS speed" (carwebguru.md section 6).

## D-PLUG-07 [plugins] Add the simulated provider with deterministic scenarios

```agent-meta
id: D-PLUG-07
spec: docs/specs/widgets-and-plugin-platform-data-providers.md
requirements: [REQ-PLUG-202, REQ-PLUG-231, REQ-PLUG-234]
depends_on: [D-PLUG-05]
area: plugins
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/**/provider/sim/**
  - app/src/test/**/provider/sim/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Simulated*'
```

## Goal
Widgets, the broker and every later issue can be tested without a car, with the same contract real providers use.

## Acceptance criteria
- [ ] The simulated provider reports a configurable list of supported signals; signals not in the list are absent from its capability answer and never sent (REQ-PLUG-202).
- [ ] Scenarios exist for steady values, ramps, out-of-range values, stale gaps, source offline and provider crash (REQ-PLUG-231).
- [ ] Two runs with the same seed produce identical sample sequences (REQ-PLUG-231).
- [ ] Every sample carries the simulated quality flag (REQ-PLUG-231).
- [ ] The provider emits each status (connected, connecting, not set up, adapter offline, ignition off, custom reason) on script, and the broker passes it to subscribers (REQ-PLUG-234).

## Out of scope
Developer-settings toggle and release-build exclusion (UI and build config, later). Recorded-log replay (D-PLUG-08).

## Notes
Implements the fake provider seam from D-PLUG-05; runs in the launcher process because it is launcher-owned code, not a third-party plugin.

## D-PLUG-08 [plugins] Add a replay provider for recorded signal logs

```agent-meta
id: D-PLUG-08
spec: docs/specs/widgets-and-plugin-platform-data-providers.md
requirements: [REQ-PLUG-232]
depends_on: [D-PLUG-07]
area: plugins
size: S
risk: low
overnight: false
files_hint:
  - app/src/main/**/provider/sim/**
  - app/src/test/**/provider/sim/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Replay*'
```

## Goal
A recording from a real unit reproduces a field bug in CI.

## Acceptance criteria
- [ ] A 60 s recorded log replays into the broker with the recorded sequence and timing within the configured tolerance under a fake clock (REQ-PLUG-232).

## Out of scope
Recording on the unit.

## Notes
needs-human: the log format is undecided (data-provider spec open question 3); the architect sets it first.

## D-PLUG-09 [plugins] Validate incoming plugin samples and batches

```agent-meta
id: D-PLUG-09
spec: docs/specs/widgets-and-plugin-platform-sdk.md
requirements: [REQ-PLUG-154]
depends_on: [D-PLUG-03]
area: plugins
size: S
risk: med
overnight: true
files_hint:
  - app/src/main/**/broker/validation/**
  - app/src/test/**/broker/validation/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Validat*'
```

## Goal
A buggy or hostile provider cannot show a false value or flood home.

## Acceptance criteria
- [ ] Values outside the signal's valid range are dropped (REQ-PLUG-154).
- [ ] Strings above an injected length limit and batches above an injected size cap are dropped (REQ-PLUG-154).
- [ ] Unknown enum values are ignored, not fatal (REQ-PLUG-154).
- [ ] Each dropped message increments a per-plugin failure counter that D-PLUG-11 can read (REQ-PLUG-154).

## Out of scope
Transport-level checks (parcel class loaders), caller identity.

## Notes
Evidence: plugin-and-widget-architecture.md F27 to F29.

## D-PLUG-10 [plugins] Add the plugin protocol version compatibility check

```agent-meta
id: D-PLUG-10
spec: docs/specs/widgets-and-plugin-platform-sdk.md
requirements: [REQ-PLUG-120]
depends_on: [T-001]
area: plugins
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/plugin/compat/**
  - app/src/test/**/plugin/compat/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Compat*'
```

## Goal
An incompatible plugin is never bound and the user is told why in plain words.

## Acceptance criteria
- [ ] Given a launcher protocol range and a plugin's declared range, the check returns compatible, "too old for this launcher" or "needs a newer launcher" (REQ-PLUG-120).
- [ ] Table-driven tests cover below, overlapping, inside, above and malformed ranges (REQ-PLUG-120).

## Out of scope
Reading the range from the manifest (D-PLUG-20). Handshake (D-PLUG-21).

## Notes
Pure function over typed input; independent of the transport chosen in ADR-0001.

## D-PLUG-11 [plugins] Add plugin quarantine policy and rebind back-off

```agent-meta
id: D-PLUG-11
spec: docs/specs/widgets-and-plugin-platform-sdk.md
requirements: [REQ-PLUG-134, REQ-PLUG-135]
depends_on: [T-001]
area: plugins
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/plugin/health/**
  - app/src/test/**/plugin/health/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Quarantine*'
```

## Goal
A plugin that keeps crashing is switched off and named, instead of slowing home down forever.

## Acceptance criteria
- [ ] With a fake clock, rebind delays after successive deaths increase and are capped at an injected maximum (REQ-PLUG-134).
- [ ] After an injected number of crashes, timeouts or dropped messages within an injected window, the plugin state becomes quarantined and no further rebind is scheduled (REQ-PLUG-135).
- [ ] Re-enable resets the counter and state (REQ-PLUG-135).

## Out of scope
User-facing message and plugin manager UI (D-PLUG-26). Production threshold values.

## Notes
Thresholds are "proposed, architect confirms".

## D-PLUG-12 [plugins] Add the request deadline tracker that drops late replies

```agent-meta
id: D-PLUG-12
spec: docs/specs/widgets-and-plugin-platform-sdk.md
requirements: [REQ-PLUG-133]
depends_on: [T-001]
area: plugins
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/plugin/health/**
  - app/src/test/**/plugin/health/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Deadline*'
```

## Goal
Home never waits on a slow plugin: a late reply is ignored and the widget falls back.

## Acceptance criteria
- [ ] Each request gets an ID and a deadline from an injected default; a reply after its deadline is discarded and reported as a timeout (REQ-PLUG-133).
- [ ] The deadline value passed to the plugin equals the one the tracker enforces (REQ-PLUG-133).
- [ ] Timeouts feed the failure counter used by D-PLUG-11 (REQ-PLUG-133).

## Out of scope
Threading and dispatch (decided with the transport). Main-thread StrictMode check (D-PLUG-22).

## Notes
Pure bookkeeping with a fake clock; no concurrency library assumed.

## D-PLUG-13 [plugins] Add the plugin grant model keyed by package and signing certificate

```agent-meta
id: D-PLUG-13
spec: docs/specs/widgets-and-plugin-platform-sdk.md
requirements: [REQ-PLUG-150, REQ-PLUG-155]
depends_on: [T-001]
area: plugins
size: S
risk: med
overnight: true
files_hint:
  - app/src/main/**/plugin/grant/**
  - app/src/test/**/plugin/grant/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Grant*'
```

## Goal
Each plugin reads only the vehicle data the user allowed, and a re-signed impostor gets nothing.

## Acceptance criteria
- [ ] Grants are stored per plugin identity (package, component, certificate digest) and per data-group ID; a check returns false for any group not granted (REQ-PLUG-150).
- [ ] Revoking a group makes the next check return false (REQ-PLUG-150).
- [ ] The same package with a different certificate digest has no grants (REQ-PLUG-155).

## Out of scope
Persistence (storage library undecided). The list of data groups (SDK spec open question 2). UI.

## Notes
Group IDs are opaque strings here so the model does not depend on the undecided group list. security-reviewer pass required.

## D-PLUG-14 [widgets] Map broker quality and provider status to widget display states

```agent-meta
id: D-PLUG-14
spec: docs/specs/widgets-and-plugin-platform.md
requirements: [REQ-PLUG-003, REQ-PLUG-042]
depends_on: [D-PLUG-04, D-PLUG-07]
area: widgets
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/widget/state/**
  - app/src/test/**/widget/state/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*WidgetState*'
```

## Goal
Every widget area is always live, stale with age, or unavailable with a reason, never blank.

## Acceptance criteria
- [ ] A pure mapping turns (sample quality, provider status, grant state, plugin state) into exactly one of live, stale (with age), or unavailable (with reason key and optional action key) (REQ-PLUG-003).
- [ ] Tests cover provider dead, permission missing, plugin removed, plugin quarantined, bind refused and source offline (REQ-PLUG-003).
- [ ] The mapping never yields a value that was not in a received sample (REQ-PLUG-042).

## Out of scope
Rendering and wording of reason strings (designer).

## Notes
Reason and action are keys; text comes from the designer's string set.

## D-PLUG-15 [widgets] Add multi-state slot cycling and automatic priority switching

```agent-meta
id: D-PLUG-15
spec: docs/specs/widgets-and-plugin-platform.md
requirements: [REQ-PLUG-030, REQ-PLUG-031, REQ-PLUG-032]
depends_on: [T-001]
area: widgets
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/widget/slot/**
  - app/src/test/**/widget/slot/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*MultiSlot*'
```

## Goal
One slot can show clock, speed, media or navigation, cycling on tap or switching on its own to what matters now, without flapping.

## Acceptance criteria
- [ ] A cycle action advances through an ordered member list and wraps (REQ-PLUG-030).
- [ ] In automatic mode the visible member is the highest-priority member whose activity flag is set, else the first member (REQ-PLUG-031).
- [ ] With injected dwell and hold durations and a fake clock, no automatic switch happens within the dwell time, and none within the hold time after a manual cycle (REQ-PLUG-032).

## Out of scope
Rendering, the cycle affordance and the production dwell and hold values (designer and architect). Which sources set activity flags (media and navigation specs).

## Notes
The rule set is a hypothesis: neither CarWebGuru nor AGAMA documents theirs (carwebguru.md section 3, agama.md section 3).

## D-PLUG-16 [widgets] Build the widget picker source model with AppWidget feature gating

```agent-meta
id: D-PLUG-16
spec: docs/specs/widgets-and-plugin-platform.md
requirements: [REQ-PLUG-010, REQ-PLUG-020]
depends_on: [D-PLUG-10]
area: widgets
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/widget/picker/**
  - app/src/test/**/widget/picker/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Picker*'
```

## Goal
The picker shows every widget the unit can use, grouped by source, and explains the ones it cannot.

## Acceptance criteria
- [ ] Given an injected capability flag for AppWidgets and lists of built-in, plugin and AppWidget entries, the model returns groups built-in, plugin and Android widget (REQ-PLUG-020).
- [ ] With the capability flag false, the Android widget group is absent and a single reason key is present (REQ-PLUG-010).
- [ ] An incompatible plugin entry (per D-PLUG-10) is present, marked not addable, with its reason (REQ-PLUG-020).

## Out of scope
Querying `PackageManager` or `AppWidgetManager` (D-PLUG-17, D-PLUG-20). UI.

## Notes
The real capability source is `hasSystemFeature(FEATURE_APP_WIDGETS)`, wired in D-PLUG-17.

## D-PLUG-17 [widgets] Host AppWidgets: ID allocation, bind and refusal flow, configuration outcomes

```agent-meta
id: D-PLUG-17
spec: docs/specs/widgets-and-plugin-platform.md
requirements: [REQ-PLUG-010, REQ-PLUG-011, REQ-PLUG-013]
depends_on: [D-PLUG-01, D-PLUG-02, D-PLUG-16]
area: widgets
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/widget/host/**
  - app/src/androidTest/**/widget/host/**
  - app/src/main/AndroidManifest.xml
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*WidgetHost*'
  - ./gradlew :app:connectedDebugAndroidTest
  - ./gradlew :app:assembleDebug
```

## Goal
The user can put existing Android widgets on home, and a refused or abandoned setup leaves no broken widget behind.

## Acceptance criteria
- [ ] `FEATURE_APP_WIDGETS` is read at run time and feeds the picker model (REQ-PLUG-010).
- [ ] Add flow allocates an ID, tries silent bind, launches the system bind prompt when needed, and deletes the ID on refusal, showing the retry state (REQ-PLUG-011).
- [ ] Configuration cancel, failure and no-result all delete the ID and revert the area (REQ-PLUG-013).
- [ ] Instrumented tests on the CI emulator cover each path, run with label `ci:instrumented` (REQ-PLUG-011, REQ-PLUG-013).

## Out of scope
Failure containment and memory limit (D-PLUG-18). Layout persistence (D-PLUG-19). First-run grant step.

## Notes
needs-human: depends on the UI toolkit decision and the ADR-0001 isolation option; touches the manifest (security-reviewer). Instrumented tests need the emulator job.

## D-PLUG-18 [widgets] Contain failing AppWidgets and enforce the per-widget image limit

```agent-meta
id: D-PLUG-18
spec: docs/specs/widgets-and-plugin-platform.md
requirements: [REQ-PLUG-014, REQ-PLUG-015, REQ-PLUG-001]
depends_on: [D-PLUG-17]
area: widgets
size: M
risk: high
overnight: false
files_hint:
  - app/src/main/**/widget/host/**
  - app/src/androidTest/**/widget/host/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*WidgetHost*'
  - ./gradlew :app:connectedDebugAndroidTest
  - ./gradlew :app:assembleDebug
```

## Goal
A broken or oversized Android widget shows an error tile naming its app, and home keeps running.

## Acceptance criteria
- [ ] Fault-injection provider that throws during apply: home keeps the same process ID and shows the error state naming the provider (REQ-PLUG-014).
- [ ] Oversized image: the "too large" state is shown and heap growth stays under the configured limit (REQ-PLUG-015).
- [ ] A provider that blocks on bind does not delay the first frame (REQ-PLUG-001).

## Out of scope
Choosing the mechanism (D-PLUG-01).

## Notes
needs-human: mechanism per ADR-0001 and limit value per architect; risk high (home stability). Evidence: PWA F2, F7, F10.

## D-PLUG-19 [widgets] Restore widget layout after process death and rebind on every resume

```agent-meta
id: D-PLUG-19
spec: docs/specs/widgets-and-plugin-platform.md
requirements: [REQ-PLUG-002, REQ-PLUG-004]
depends_on: [D-PLUG-17, D-PLUG-14]
area: widgets
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/widget/**
  - app/src/androidTest/**/widget/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*WidgetRestore*'
  - ./gradlew :app:connectedDebugAndroidTest
  - ./gradlew :app:assembleDebug
```

## Goal
After an ignition cycle or a killed launcher, every widget is back where it was, and dead ones reconnect on their own.

## Acceptance criteria
- [ ] Layout with a built-in, an AppWidget and a plugin widget survives process kill and emulator reboot unchanged (REQ-PLUG-002).
- [ ] After a provider process is killed while another app is in front, returning home shows stale then live without a tap (REQ-PLUG-004).

## Out of scope
Home grid model (home-screen spec).

## Notes
needs-human: persistence storage library has no ADR; the home layout model is shared with the home-screen spec. Real-unit sleep behaviour is covered by D-PLUG-27.

## D-PLUG-20 [plugins] Discover plugins by intent action, read metadata, rescan on resume

```agent-meta
id: D-PLUG-20
spec: docs/specs/widgets-and-plugin-platform-sdk.md
requirements: [REQ-PLUG-110, REQ-PLUG-111, REQ-PLUG-112, REQ-PLUG-130, REQ-PLUG-131]
depends_on: [D-PLUG-01, D-PLUG-10]
area: plugins
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/plugin/discovery/**
  - app/src/androidTest/**/plugin/discovery/**
  - app/src/main/AndroidManifest.xml
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Discovery*'
  - ./gradlew :app:connectedDebugAndroidTest
  - ./gradlew :app:assembleDebug
```

## Goal
Installing, updating or removing a plugin APK shows up in the launcher at once, without a restart, and without the broad package-visibility permission.

## Acceptance criteria
- [ ] One intent action per plugin type; metadata read without starting the plugin (REQ-PLUG-110).
- [ ] `<queries>` entries per action; no `QUERY_ALL_PACKAGES` for plugin discovery (REQ-PLUG-111).
- [ ] Identity is package plus component (REQ-PLUG-112).
- [ ] Package add, replace and remove events update the plugin list; removal marks widgets "plugin removed" (REQ-PLUG-130).
- [ ] Resume triggers a rescan that corrects a missed event (REQ-PLUG-131).

## Out of scope
Binding and handshake (D-PLUG-21).

## Notes
needs-human: metadata key names and actions are contract surface fixed by ADR-0001; manifest change needs security-reviewer.

## D-PLUG-21 [plugins] Implement plugin IPC contract v1, handshake and SDK base classes

```agent-meta
id: D-PLUG-21
spec: docs/specs/widgets-and-plugin-platform-sdk.md
requirements: [REQ-PLUG-121, REQ-PLUG-122]
depends_on: [D-PLUG-01, D-PLUG-05]
area: plugins
size: M
risk: high
overnight: false
files_hint:
  - plugin-sdk/**
  - app/src/main/**/plugin/ipc/**
verify:
  - ./gradlew testDebugUnitTest
  - ./gradlew assembleDebug
```

## Goal
The broker can talk to real out-of-process providers through a versioned contract that can grow without breaking existing plugins.

## Acceptance criteria
- [ ] The v1 data-provider contract and its handshake exist in the transport chosen by ADR-0001; the handshake returns protocol version and capability flags (REQ-PLUG-121).
- [ ] The launcher uses an optional feature only when the plugin's capability flag is present, verified against a test plugin's request log (REQ-PLUG-121).
- [ ] Rules for additive change are written in the SDK docs, and a compatibility test runs the launcher against a fixture built from the previous contract version (REQ-PLUG-122).

## Out of scope
SDK base classes and provider-side caller check (D-PLUG-32). Read-only API-surface test (D-PLUG-31). Sample plugins (D-PLUG-23). Launcher-side peer authentication (D-PLUG-22).

## Notes
needs-human: transport, module name (`plugin-sdk` is a placeholder) and any new dependency need ADR-0001; risk high (public API is hard to change, PWA F26, F28).

## D-PLUG-22 [plugins] Authenticate plugin peers and forbid unverified entry points

```agent-meta
id: D-PLUG-22
spec: docs/specs/widgets-and-plugin-platform-sdk.md
requirements: [REQ-PLUG-101, REQ-PLUG-151, REQ-PLUG-152]
depends_on: [D-PLUG-13, D-PLUG-21]
area: plugins
size: M
risk: high
overnight: false
files_hint:
  - app/src/main/**/plugin/ipc/**
  - app/src/androidTest/**/plugin/**
  - app/src/main/AndroidManifest.xml
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*PeerAuth*'
  - ./gradlew :app:connectedDebugAndroidTest
  - ./gradlew :app:assembleDebug
```

## Goal
Another app cannot pose as a plugin and put a false speed or warning on the driver's screen.

## Acceptance criteria
- [ ] Every plugin peer is checked by UID and certificate digest against the recorded grant (REQ-PLUG-151).
- [ ] A forged broadcast carrying a speed value changes nothing on home (instrumented) (REQ-PLUG-152).
- [ ] A unit or lint-style test fails on launcher references to class loaders or native loading of plugin code (REQ-PLUG-101).
- [ ] A test lists exported launcher components and fails on any plugin entry point without sender verification (REQ-PLUG-152).

## Out of scope
CI workflow changes.

## Notes
needs-human: depends on the transport from ADR-0001; risk high; security-reviewer pass mandatory. Evidence: carwebguru.md section 5 (plugin-side receiver exported with no sender check), plugin-and-widget-architecture.md F13, F17, F33.

## D-PLUG-23 [plugins] Add one sample plugin per type and build them in CI

```agent-meta
id: D-PLUG-23
spec: docs/specs/widgets-and-plugin-platform-sdk.md
requirements: [REQ-PLUG-100, REQ-PLUG-161]
depends_on: [D-PLUG-21, D-PLUG-32, D-PLUG-33]
area: plugins
size: M
risk: med
overnight: false
files_hint:
  - samples/**
  - settings.gradle.kts
verify:
  - ./gradlew assembleDebug
```

## Goal
Plugin authors have a working example of each type, and the launcher's plugin tests use the same samples as fixtures.

## Acceptance criteria
- [ ] Samples exist for widget pack, data provider, shortcut provider and theme (REQ-PLUG-100).
- [ ] All samples build with `assembleDebug` and are installed by the launcher's instrumented plugin tests (REQ-PLUG-161).

## Out of scope
Publishing the SDK artifact.

## Notes
needs-human: adding Gradle modules and the CI install step changes `.github/` workflows; running samples on the reference head unit is a user task.

## D-PLUG-24 [vehicle] Add the built-in GPS speed provider

```agent-meta
id: D-PLUG-24
spec: docs/specs/widgets-and-plugin-platform-data-providers.md
requirements: [REQ-PLUG-230]
depends_on: [D-PLUG-05]
area: vehicle
size: S
risk: med
overnight: false
files_hint:
  - app/src/main/**/provider/gps/**
  - app/src/androidTest/**/provider/gps/**
  - app/src/main/AndroidManifest.xml
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*GpsSpeed*'
  - ./gradlew :app:connectedDebugAndroidTest
  - ./gradlew :app:assembleDebug
```

## Goal
The driver sees speed on home from the unit's GPS, with "No GPS fix" when there is none.

## Acceptance criteria
- [ ] The provider publishes `vehicle.speed` and `vehicle.heading` through the broker seam (REQ-PLUG-230).
- [ ] Emulator mock location at a known speed produces matching samples; location off yields "No GPS fix" (REQ-PLUG-230).

## Out of scope
Location permission onboarding. Speed smoothing.

## Notes
needs-human: location permission adds a manifest entry and a permission flow with no owner yet; behaviour on a real GPS receiver needs the user's unit. Hardware: GPS.

## D-PLUG-25 [widgets] Render the built-in clock widget

```agent-meta
id: D-PLUG-25
spec: docs/specs/widgets-and-plugin-platform.md
requirements: [REQ-PLUG-022, REQ-PLUG-040]
depends_on: [D-PLUG-14]
area: widgets
size: S
risk: low
overnight: false
files_hint:
  - app/src/main/**/widget/builtin/clock/**
  - app/src/test/**/widget/builtin/clock/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*ClockWidget*'
  - ./gradlew :app:assembleDebug
```

## Goal
Home shows the time and date at a glance, with no network.

## Acceptance criteria
- [ ] The clock follows the 12/24-hour setting and updates within one minute of a time change, with network disabled (REQ-PLUG-040).
- [ ] The widget has no touch target except one meeting the token minimum, if the designer gives it an action (REQ-PLUG-022).

## Out of scope
Signal and speed widgets (D-PLUG-34).

## Notes
needs-human: needs the UI toolkit ADR, design tokens and a designer screen.

## D-PLUG-34 [widgets] Render the built-in signal and speed widgets

```agent-meta
id: D-PLUG-34
spec: docs/specs/widgets-and-plugin-platform.md
requirements: [REQ-PLUG-022, REQ-PLUG-041, REQ-PLUG-043]
depends_on: [D-PLUG-14, D-PLUG-30, D-PLUG-25]
area: widgets
size: M
risk: low
overnight: false
files_hint:
  - app/src/main/**/widget/builtin/signal/**
  - app/src/test/**/widget/builtin/signal/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SignalWidget*'
  - ./gradlew :app:assembleDebug
```

## Goal
Home shows speed and any vehicle value as a large tile or gauge that a driver can read at a glance.

## Acceptance criteria
- [ ] The signal widget shows a tile or gauge with label, unit, range, warning zones, user overrides and an option to hide the digital value, driven by the simulated provider (REQ-PLUG-041).
- [ ] The speed widget shows `vehicle.speed` in the user's unit and "No GPS fix" when unavailable (REQ-PLUG-043).
- [ ] All touch targets meet the token minimum (REQ-PLUG-022).

## Out of scope
Now-playing and navigation widgets (media and navigation specs). The GPS provider (D-PLUG-24).

## Notes
needs-human: needs the UI toolkit ADR, design tokens, designer screens for tile and gauge, and the production signal list (D-PLUG-30).

## D-PLUG-26 [plugins] Build the plugin manager screen

```agent-meta
id: D-PLUG-26
spec: docs/specs/widgets-and-plugin-platform-sdk.md
requirements: [REQ-PLUG-132, REQ-PLUG-135, REQ-PLUG-160]
depends_on: [D-PLUG-11, D-PLUG-20]
area: plugins
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/plugin/manager/**
  - app/src/test/**/plugin/manager/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*PluginManager*'
  - ./gradlew :app:assembleDebug
```

## Goal
The owner sees every plugin, whether it works and why not, and can switch it off or back on.

## Acceptance criteria
- [ ] The list shows type, version, compatibility, data groups, cost class and state (REQ-PLUG-160).
- [ ] Setup-needed and compatibility reasons are shown (REQ-PLUG-132).
- [ ] Quarantined plugins are named with one re-enable action (REQ-PLUG-135).
- [ ] Enable and disable take effect on home without restart (REQ-PLUG-160).

## Out of scope
Data-access grants (D-PLUG-35). Store or download of plugins.

## Notes
needs-human: needs the UI toolkit ADR and designer screens.

## D-PLUG-35 [plugins] Build the per-plugin data-access grant screen

```agent-meta
id: D-PLUG-35
spec: docs/specs/widgets-and-plugin-platform-sdk.md
requirements: [REQ-PLUG-150]
depends_on: [D-PLUG-13, D-PLUG-26]
area: plugins
size: S
risk: med
overnight: false
files_hint:
  - app/src/main/**/plugin/grant/**
  - app/src/test/**/plugin/grant/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*GrantScreen*'
  - ./gradlew :app:assembleDebug
```

## Goal
The owner decides which plugin may read which vehicle data, and can take it back at any time.

## Acceptance criteria
- [ ] For each plugin the screen lists its declared data groups with grant and revoke (REQ-PLUG-150).
- [ ] Revoke stops delivery within one sample period and the widget shows "permission needed", without restart (REQ-PLUG-150).

## Out of scope
Grant persistence format.

## Notes
needs-human: needs the UI toolkit ADR, designer screens and the data-group list (SDK spec open question 2); security-reviewer pass.

## D-PLUG-27 [plugins] Device test: provider survival, widget restore and bind grant across sleep

```agent-meta
id: D-PLUG-27
spec: docs/specs/widgets-and-plugin-platform-data-providers.md
requirements: [REQ-PLUG-235]
depends_on: [D-PLUG-19, D-PLUG-23]
area: plugins
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/test-plans/**
verify:
  - test -s docs/specs/test-plans/plugins-head-unit.md
```

## Goal
Confirm on the user's head unit that providers and widgets survive a navigation app in front and an ignition cycle.

## Acceptance criteria
- [ ] Sample provider with its foreground service keeps delivering for 10 minutes with a navigation app in front (REQ-PLUG-235).
- [ ] Results are recorded per unit model and real Android version in the test plan (REQ-PLUG-235).

## Out of scope
Fixes found by the test (new issues).

## Notes
needs-human: real head unit required. Tester writes the checklist; the user runs it. In the same session the tester should add the widget checks from the main spec (layout restore and rebind after ignition-off sleep, REQ-PLUG-002 and REQ-PLUG-004; bind grant still valid, REQ-PLUG-011). Research gaps: PWA open questions 2 and 3, APH section 4.

## D-PLUG-28 [widgets] Gate widget editing and apply AppWidget driving treatment by driving state

```agent-meta
id: D-PLUG-28
spec: docs/specs/widgets-and-plugin-platform.md
requirements: [REQ-PLUG-016, REQ-PLUG-021]
depends_on: [D-PLUG-17]
area: widgets
size: S
risk: med
overnight: false
files_hint:
  - app/src/main/**/widget/**
  - app/src/test/**/widget/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*DrivingState*'
```

## Goal
Widgets cannot be rearranged by mistake while moving, and phone-style widgets do not demand attention while driving.

## Acceptance criteria
- [ ] With the driving-state input simulated as moving, edit actions show "available when parked" and change nothing (REQ-PLUG-021).
- [ ] Each configured AppWidget treatment (shown, dimmed and not touchable, hidden) is applied while moving (REQ-PLUG-016).

## Out of scope
Producing the driving-state signal (core/driver-safety spec, catalog CORE-09).

## Notes
needs-human: driving-state source and default treatment are open (main spec open questions 2 and 3).

## D-PLUG-29 [plugins] Add the shortcut-provider contract and placed shortcuts

```agent-meta
id: D-PLUG-29
spec: docs/specs/widgets-and-plugin-platform-sdk.md
requirements: [REQ-PLUG-103]
depends_on: [D-PLUG-21, D-PLUG-32]
area: plugins
size: S
risk: med
overnight: false
files_hint:
  - plugin-sdk/**
  - app/src/main/**/plugin/shortcut/**
verify:
  - ./gradlew testDebugUnitTest
```

## Goal
A shortcut pack can expose hidden stock apps (radio, Bluetooth phone) that do not appear in the app list.

## Acceptance criteria
- [ ] A shortcut provider lists named actions; placed shortcuts start their target only on tap (REQ-PLUG-103).
- [ ] A missing target shows "not available" (REQ-PLUG-103).

## Out of scope
Discovering hidden stock components automatically.

## Notes
needs-human: contract shape depends on ADR-0001. Evidence: agama.md section 2 (vendor shortcut pack for hidden stock apps).

## D-PLUG-30 [plugins] Define the production signal list with IDs, canonical units and ranges

```agent-meta
id: D-PLUG-30
spec: docs/specs/widgets-and-plugin-platform-data-providers.md
requirements: [REQ-PLUG-200, REQ-PLUG-201]
depends_on: [D-PLUG-03]
area: plugins
size: S
risk: med
overnight: false
files_hint:
  - app/src/main/**/signal/**
  - app/src/test/**/signal/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Signal*'
```

## Goal
Providers and widgets share one fixed list of signal names and units that later OBD and CAN plugins will publish against.

## Acceptance criteria
- [ ] The list contains at least `vehicle.speed`, `vehicle.heading`, `engine.rpm` and `engine.coolant_temp`, each passing the D-PLUG-03 validator (REQ-PLUG-200).
- [ ] Each numeric signal names its canonical unit as decided by the architect, and display conversion covers it (REQ-PLUG-201).

## Out of scope
OBD PID mapping. CAN signals.

## Notes
needs-human: signal IDs and canonical units become public contract; the architect decides them (data-provider spec open question 4).

## D-PLUG-31 [plugins] Add the read-only API-surface test for the data-provider contract

```agent-meta
id: D-PLUG-31
spec: docs/specs/widgets-and-plugin-platform-data-providers.md
requirements: [REQ-PLUG-233]
depends_on: [D-PLUG-21]
area: plugins
size: S
risk: med
overnight: false
files_hint:
  - plugin-sdk/src/test/**
verify:
  - ./gradlew testDebugUnitTest
```

## Goal
No plugin can ever send commands to the vehicle through the v1 contract, and a future change that adds such a path fails the build.

## Acceptance criteria
- [ ] A test enumerates the operations and message types of the published data contract and fails on anything other than subscribe, unsubscribe, list-signals, handshake, status and sample delivery (REQ-PLUG-233).

## Out of scope
Any write capability.

## Notes
needs-human: how operations are enumerated depends on the transport chosen in ADR-0001. Evidence: plugin-and-widget-architecture.md F34, obd2.md section 4.1.

## D-PLUG-32 [plugins] Add SDK base classes with launcher caller verification

```agent-meta
id: D-PLUG-32
spec: docs/specs/widgets-and-plugin-platform-sdk.md
requirements: [REQ-PLUG-153, REQ-PLUG-162]
depends_on: [D-PLUG-21]
area: plugins
size: M
risk: high
overnight: false
files_hint:
  - plugin-sdk/**
verify:
  - ./gradlew testDebugUnitTest
  - ./gradlew assembleDebug
```

## Goal
Plugin authors write one class and get the safety checks for free, and no other app can read a provider through the SDK.

## Acceptance criteria
- [ ] The provider base class rejects any caller that is not the launcher, by package and signing-certificate digest, before serving data (REQ-PLUG-153).
- [ ] A minimal plugin of each type is one subclass plus one manifest entry; the base class owns handshake, batching and caller verification (REQ-PLUG-162).

## Out of scope
Sample plugins (D-PLUG-23).

## Notes
needs-human: how the SDK learns the launcher's certificate digest depends on the signing decision (SDK spec open question 6); risk high; security-reviewer pass mandatory.

## D-PLUG-33 [plugins] Define the widget-pack declarative contract

```agent-meta
id: D-PLUG-33
spec: docs/specs/widgets-and-plugin-platform-sdk.md
requirements: [REQ-PLUG-102]
depends_on: [D-PLUG-01, D-PLUG-14]
area: plugins
size: M
risk: med
overnight: false
files_hint:
  - plugin-sdk/**
  - app/src/main/**/widget/pack/**
verify:
  - ./gradlew testDebugUnitTest
  - ./gradlew assembleDebug
```

## Goal
Third parties can ship gauges and tiles for any signal that look and behave like built-in widgets, with no code running on home.

## Acceptance criteria
- [ ] A widget-pack description binds signals or plugin values, range, zones, label, size class and optional icon assets, and the launcher renders it with its own components (REQ-PLUG-102).
- [ ] Colour, font-size, target-size or animation values in a description are ignored in favour of design tokens (REQ-PLUG-102).

## Out of scope
Free-form plugin drawing (deferred, main spec "Cut or deferred").

## Notes
needs-human: description format and asset packaging depend on ADR-0001 and the designer's token set.

## Not yet sliced

These requirements have no draft issue yet, for the reason given:
- REQ-PLUG-012 (first-run widget-access step): no owner for the first-run flow (main spec open question 4).
- REQ-PLUG-104 (theme plugin): needs the designer's token set and contrast rules to exist first.
- REQ-PLUG-105 (drive-safe declaration): needs the driving-state input from the core/driver-safety spec.
- REQ-PLUG-136 (idle unbind and bind priority): needs the transport and bind flags from ADR-0001; slice after D-PLUG-21.
- REQ-PLUG-137 and REQ-PLUG-224 (performance-level caps): level contents are undefined until measured on real units (NFR-PERF-010).
