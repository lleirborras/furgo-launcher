# Draft backlog: system behavior (SYS)

Draft issues for the system domain. Format per `docs/workflow/issue-schema.md`, except that `id` is a draft id (`D-SYS-NN`) and `depends_on` lists draft ids. The synthesis step renumbers ids to `T-NNN` and replaces draft ids with issue numbers.

Specs:
- `docs/specs/boot-resume-and-system-behavior.md` (REQ-SYS-001 to -052)
- `docs/specs/boot-resume-and-system-behavior-display-and-driving.md` (REQ-SYS-100 to -131)
- `docs/specs/boot-resume-and-system-behavior-update-privacy-diagnostics.md` (REQ-SYS-200 to -230)

Shared preconditions, not repeated in each issue:
- Every code issue needs the bootstrap issue (#1: Gradle wrapper, empty toolkit-neutral module, green CI) closed first. Its draft id is not known to this domain; synthesis must add it to `depends_on`.
- Module path `:app` and package globs follow the example in `issue-schema.md`. If `architecture.md` places system logic in its own module, synthesis rewrites `files_hint` and `verify` paths only.
- `overnight: true` is used only for pure Kotlin logic with fakes, tested on the JVM, with no new dependency and no toolkit choice. Issues that need Robolectric are marked false until Robolectric is in an accepted ADR.

## D-SYS-01 [system] Decide the persistence mechanism and schema versioning for launcher state

```agent-meta
id: D-SYS-01
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-004]
depends_on: []
area: system
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/adr/**
verify:
  - test -n "$(grep -l -i 'launcher state persistence' docs/specs/adr/*.md)"
```

## Goal
The architect records one ADR on how launcher state is stored (plain files or a library), how writes stay atomic across power cuts, and how schema versions migrate, so the storage issues can be built.

## Acceptance criteria
- [ ] An ADR exists with status accepted, covering storage mechanism, atomic-write method, last-good copy, and schema version field (REQ-SYS-004).
- [ ] The ADR states whether a new dependency is added and names it, or states that none is added (REQ-SYS-004).

## Out of scope
Settings backup and restore to USB (separate feature). Any code.

## Notes
needs-human: architect decision and owner acceptance of an ADR; new dependencies need an accepted ADR. Evidence for the need: `user-pain-points.md` Rank 7. The schema-version part also serves REQ-SYS-213 in `boot-resume-and-system-behavior-update-privacy-diagnostics.md` (implemented in D-SYS-07).

## D-SYS-02 [system] Record start-path, wake, default-home and cover behavior on the reference units

```agent-meta
id: D-SYS-02
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-001, REQ-SYS-002, REQ-SYS-010, REQ-SYS-040, REQ-SYS-041]
depends_on: []
area: system
size: M
risk: low
overnight: false
files_hint:
  - docs/specs/test-plans/**
verify:
  - test -f docs/specs/test-plans/system-start-paths-results.md
```

## Goal
Learn, per reference unit, which wake outcome happens after short and long parking, whether the stock launcher comes back at boot or wake, whether the launcher is killed under a navigation app, and what is on screen when the reverse camera closes.

## Acceptance criteria
- [ ] For each reference unit: wake outcome (resume, fresh state, cold boot) after 1 minute, 1 hour and overnight off, with how it was observed (REQ-SYS-001, REQ-SYS-002).
- [ ] Whether the stock launcher appears first at boot and at wake while another launcher is default (REQ-SYS-010).
- [ ] Whether the launcher process survives 10 minutes behind a navigation app, from `dumpsys activity` or process id comparison (REQ-SYS-040).
- [ ] Reverse engaged during wake and during normal use: launcher state after the camera closes (REQ-SYS-041).
- [ ] Which signals distinguish boot or wake from a Home press on that unit (spec open question 4), including a Home press after the launcher was killed by low memory during a long drive.

## Out of scope
Code changes. Vendor broadcast reverse engineering.

## Notes
needs-human: requires real head units, a car or bench supply with ACC switching, and a rear camera on the reverse trigger. Tester writes the checklist; the user runs it. Basis: `android-platform-headunits.md` open questions 1 to 3; `performance-low-end-android.md` open question 8; `user-pain-points.md` open question 4.

## D-SYS-03 [system] Find the default-home fix route for API 26 to 28 units

```agent-meta
id: D-SYS-03
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-011]
depends_on: []
area: system
size: S
risk: med
overnight: false
files_hint:
  - docs/research/**
  - docs/specs/test-plans/**
verify:
  - test -f docs/specs/test-plans/system-default-home-api26-28.md
```

## Goal
Establish a sourced, tested way for the launcher to send the user to the right place to become the default home app on Android 8 and 9 units, and to detect that it is the default.

## Acceptance criteria
- [ ] Official documentation for the pre-API-29 route is cited, or its absence is stated (REQ-SYS-011).
- [ ] The route is tried on at least one API 26–28 reference unit and the result recorded (REQ-SYS-011).

## Out of scope
API 29+ role request (already sourced). Privileged or root methods.

## Notes
needs-human: research gap (`android-platform-headunits.md` Gaps item 8; `_gap-check.md` contradiction "Default launcher persistence") plus a device test. Routes to researcher, then tester.

## D-SYS-04 [system] Test chained app starts on API 29+ units for the autostart chain

```agent-meta
id: D-SYS-04
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-020, REQ-SYS-021, REQ-SYS-012]
depends_on: [D-SYS-02]
area: system
size: S
risk: high
overnight: false
files_hint:
  - docs/specs/test-plans/**
verify:
  - test -f docs/specs/test-plans/system-autostart-feasibility.md
```

## Goal
Find out whether the launcher can start a second and third app after the first one has taken the foreground, and bring itself back to front, on API 29+ units, with and without the overlay permission.

## Acceptance criteria
- [ ] For each API 29+ reference unit: result of starting app 2 and app 3 after app 1 is in front, without and with `SYSTEM_ALERT_WINDOW` (REQ-SYS-020, REQ-SYS-021).
- [ ] Result of the launcher bringing itself to front after start without and with the overlay permission (REQ-SYS-012).
- [ ] Architect and security-reviewer note on whether asking for the overlay permission is acceptable.

## Out of scope
Accessibility-service workarounds.

## Notes
needs-human: device test plus a permission and security decision. Basis: `android-platform-headunits.md` 2.4 (blocked background starts only log a line), 7.1 (overlay disabled on Go configurations). Risk high because the feature may be impossible on some units.

## D-SYS-05 [system] Classify each launcher start as boot, wake, process restart or resume

```agent-meta
id: D-SYS-05
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-002, REQ-SYS-020, REQ-SYS-052]
depends_on: []
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/java/**/system/start/**
  - app/src/test/java/**/system/start/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*StartPath*'
```

## Goal
One pure function turns the signals available at start (fresh process or not, boot-completed seen since process start, time since home was last visible, a configurable gap threshold) into a start-path value that the autostart chain, media resume and the local log use.

## Acceptance criteria
- [ ] A fresh process with boot seen classifies as boot; a fresh process without boot and a gap above the threshold classifies as wake; a fresh process below the threshold classifies as process restart; an existing process classifies as resume (REQ-SYS-002).
- [ ] Only boot and wake make the autostart chain eligible; resume and process restart do not (REQ-SYS-020).
- [ ] The classification and the inputs behind it are exposed as a value the log can record (REQ-SYS-052).
- [ ] Inputs come through an interface with a fake clock; no Android classes in the logic.

## Out of scope
Android receivers and lifecycle wiring. Choosing the threshold value (configurable; default is a proposal recorded in a constant with a comment pointing at D-SYS-02).

## Notes
The mapping from signals to wake outcomes is a hypothesis until D-SYS-02 reports; the interface is stable, the mapping may change.

## D-SYS-06 [system] Store launcher state with atomic writes and a last-good copy

```agent-meta
id: D-SYS-06
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-004]
depends_on: [D-SYS-01]
area: system
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/java/**/system/state/**
  - app/src/test/java/**/system/state/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*StateStore*'
```

## Goal
Layout and settings survive a power cut at any moment: load returns either the old or the new complete state, and a corrupt primary copy falls back to the last good copy.

## Acceptance criteria
- [ ] A test interrupts a write at every byte boundary of a sample state and load returns either the previous or the new state (REQ-SYS-004).
- [ ] A corrupted primary copy loads the last good copy and emits one fallback event (REQ-SYS-004).

## Out of scope
Schema migration (D-SYS-07). Backup and restore to USB.

## Notes
needs-human until D-SYS-01 is accepted (storage mechanism undecided). Flip to `overnight: true` when the ADR is accepted and adds no unaccepted dependency.

## D-SYS-07 [system] Version the state schema and migrate older versions forward

```agent-meta
id: D-SYS-07
spec: docs/specs/boot-resume-and-system-behavior-update-privacy-diagnostics.md
requirements: [REQ-SYS-213]
depends_on: [D-SYS-06]
area: system
size: S
risk: med
overnight: false
files_hint:
  - app/src/main/java/**/system/state/migration/**
  - app/src/test/java/**/system/state/migration/**
  - app/src/test/resources/state-fixtures/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Migration*'
```

## Goal
An update never resets the driver's layout: each stored state carries a version, and every older version migrates to the current one or fails without touching the original.

## Acceptance criteria
- [ ] Fixtures for each schema version migrate to current with no field lost (REQ-SYS-213).
- [ ] A migration that throws leaves the original file byte-identical and returns a "migration failed" result to the caller (REQ-SYS-213).

## Out of scope
Opening safe mode on failure (D-SYS-14 consumes the result).

## Notes
needs-human until D-SYS-01 is accepted. Basis: `user-pain-points.md` Rank 7.

## D-SYS-08 [system] Re-check dependent services each time home becomes visible

```agent-meta
id: D-SYS-08
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-003]
depends_on: []
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/java/**/system/revalidate/**
  - app/src/test/java/**/system/revalidate/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Revalidat*'
```

## Goal
After every wake, the launcher notices a disconnected listener or lost permission and repairs it or shows why a card is empty, instead of showing a dead card.

## Acceptance criteria
- [ ] On a "visible" event the coordinator runs each registered check after a "first frame drawn" signal, never before (REQ-SYS-003).
- [ ] A check that reports "repairable" triggers its repair once per visible event; a failed repair publishes a reason state for the owning card (REQ-SYS-003).
- [ ] A "hidden" event cancels pending checks (REQ-SYS-003).
- [ ] Pure Kotlin with fake checks and a fake clock.

## Out of scope
The concrete Android checks (notification listener, widget host); owners of those domains register them.

## Notes
Basis: `android-platform-headunits.md` 6.5; `carwebguru.md` feature idea 8.

## D-SYS-09 [system] Release rebuildable caches when home is hidden or memory is low

```agent-meta
id: D-SYS-09
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-040]
depends_on: []
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/java/**/system/memory/**
  - app/src/test/java/**/system/memory/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*TrimPolicy*'
```

## Goal
Keep the launcher small while a navigation app is in front, so it is less likely to be killed and returns fast.

## Acceptance criteria
- [ ] A registry of rebuildable caches with a policy that maps trim levels (as integer constants) to which caches to clear; the "UI hidden" level clears every registered cache (REQ-SYS-040).
- [ ] Persisted state is never in the registry; a test asserts registering a non-rebuildable item is rejected (REQ-SYS-040).

## Out of scope
The icon cache itself. Measuring memory on a unit (head-unit checklist, NFR-PERF-005).

## Notes
Basis: `performance-low-end-android.md` 3.7 and feature idea 6. The one-line Android callback forwarding to this policy is done with the home activity in the core domain.

## D-SYS-10 [system] Schedule the autostart chain with delays, storage wait and cancel on touch

```agent-meta
id: D-SYS-10
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-020, REQ-SYS-021, REQ-SYS-022, REQ-SYS-041]
depends_on: [D-SYS-05]
area: system
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/java/**/system/autostart/**
  - app/src/test/java/**/system/autostart/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Autostart*'
```

## Goal
The driver's apps start in the order and at the delays they chose after the unit wakes, and the chain ends where they chose, without them touching the screen.

## Acceptance criteria
- [ ] Entries start in order at their delays on a fake clock; the end state is requested last (REQ-SYS-020).
- [ ] The chain starts only for start paths classified as boot or wake (REQ-SYS-020).
- [ ] A user touch or user app launch at any time cancels all pending entries (REQ-SYS-021).
- [ ] A starter result "refused" records one event and marks that entry "blocked by this unit" (REQ-SYS-021).
- [ ] The chain does not start entries while a "covered" flag is set and resumes them when cleared, without losing entries (REQ-SYS-021, REQ-SYS-041).
- [ ] Entries marked "needs storage" wait for a fake "mounted" signal or a timeout, whichever comes first (REQ-SYS-022).

## Out of scope
Android activity starts, settings UI (D-SYS-11).

## Notes
Basis: `agama.md` manual 4.14; `android-platform-headunits.md` 2.4. List length and spacing limits are constants, values proposed by the designer.

## D-SYS-11 [system] Wire the autostart chain to Android and add its settings screen

```agent-meta
id: D-SYS-11
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-020, REQ-SYS-021, REQ-SYS-022]
depends_on: [D-SYS-04, D-SYS-10, D-SYS-24]
area: system
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/java/**/system/autostart/android/**
  - app/src/main/java/**/settings/autostart/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Autostart*'
  - ./gradlew :app:assembleDebug
```

## Goal
The user can build the autostart list in settings while parked, and the chain actually starts apps on the unit.

## Acceptance criteria
- [ ] Settings screen to add, order, set delay, mark "needs storage" and choose the end state; it consults the driving policy from D-SYS-24 and does not open while Moving (REQ-SYS-020).
- [ ] Android starter implementation reports "refused" when the platform does not bring the app to front, using the method chosen in D-SYS-04 (REQ-SYS-021).
- [ ] "Blocked by this unit" shown per entry (REQ-SYS-021).

## Out of scope
Scheduler logic (D-SYS-10).

## Notes
needs-human: UI toolkit not decided (preflight decision 4), and the start method depends on D-SYS-04. The Moving block implements REQ-SYS-123 from `boot-resume-and-system-behavior-display-and-driving.md`.

## D-SYS-12 [system] Decide when to resume the last audio session after start

```agent-meta
id: D-SYS-12
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-023]
depends_on: [D-SYS-05]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/java/**/system/resume/**
  - app/src/test/java/**/system/resume/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*AudioResume*'
```

## Goal
Music comes back after the engine starts, once, without fighting a source that is already playing.

## Acceptance criteria
- [ ] With the option on, a known last session and a boot or wake start path, the decision is "send play" exactly once (REQ-SYS-023).
- [ ] No play when another session reports playing, when the start path is resume or process restart, or when the option is off (REQ-SYS-023).
- [ ] With session access unavailable and the low-RAM flag set on API 29 or lower, the decision is "unavailable: notification access blocked on this unit" with the autostart alternative (REQ-SYS-023).

## Out of scope
Media-session plumbing (media domain). Audio-focus arbitration between other apps.

## Notes
"No other session playing" is a hypothesis; audio-conflict research did not run (`user-pain-points.md` Gaps).

## D-SYS-13 [system] Detect crash loops and decide what safe mode suspends

```agent-meta
id: D-SYS-13
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-050, REQ-SYS-051]
depends_on: []
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/java/**/system/safemode/**
  - app/src/test/java/**/system/safemode/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*CrashLoop*'
```

## Goal
A launcher that keeps crashing at start recovers by itself into a usable home instead of leaving the driver with a "keeps stopping" loop.

## Acceptance criteria
- [ ] N crashes within the window after start trigger safe mode on the next start; crashes outside the window do not; a run stable past the window resets the count (REQ-SYS-050).
- [ ] When crashes carry a component id, the decision suspends only that component; without attribution it suspends all third-party items, the autostart chain and return-to-home (REQ-SYS-050, REQ-SYS-051).
- [ ] N and the window are constants marked as proposals for the architect.

## Out of scope
Persisting the counter across process death (uses the state store once D-SYS-06 exists; here behind an interface with an in-memory fake). Safe-mode UI.

## Notes
Basis: `user-pain-points.md` Rank 5; `stradaos.md` 2.14.0. Safe-mode shape is a hypothesis.

## D-SYS-14 [system] Show safe-mode home with suspended items and re-enable actions

```agent-meta
id: D-SYS-14
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-050, REQ-SYS-051, REQ-SYS-013]
depends_on: [D-SYS-13, D-SYS-06, D-SYS-17]
area: system
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/java/**/system/safemode/android/**
  - app/src/androidTest/java/**/system/safemode/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SafeMode*'
  - ./gradlew :app:assembleDebug
```

## Goal
In safe mode the driver sees a working home, a banner naming what was suspended, a way to re-enable each item, and the Leave action.

## Acceptance criteria
- [ ] A test plugin that throws during start crashes the launcher N times (N from D-SYS-13) and the next start shows safe mode with that plugin named (REQ-SYS-050, REQ-SYS-051).
- [ ] Each suspended item has a re-enable action (REQ-SYS-050).
- [ ] The Leave action is reachable from safe mode (REQ-SYS-013).

## Out of scope
Crash-loop logic (D-SYS-13).

## Notes
needs-human: UI toolkit undecided; crash attribution depends on the plugin host in ADR-0001 (cross-domain, draft id not known here).

## D-SYS-15 [system] Keep a capped local log of crashes, freezes and start events with file export

```agent-meta
id: D-SYS-15
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-052]
depends_on: [D-SYS-05]
area: system
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/java/**/system/log/**
  - app/src/test/java/**/system/log/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*LocalLog*'
```

## Goal
When something goes wrong on a unit without adb, the user can export one file that shows what happened.

## Acceptance criteria
- [ ] Entry types: crash, freeze over threshold, start-path classification, autostart refusal, state fallback (REQ-SYS-052).
- [ ] The log never exceeds its size cap; oldest entries are dropped first (REQ-SYS-052).
- [ ] Export writes all entries to a caller-supplied stream only when called; the module has no network code (REQ-SYS-052).
- [ ] A main-thread freeze watchdog reports a freeze when a fake clock passes the threshold without a heartbeat (REQ-SYS-052).
- [ ] Pure Kotlin and `java.io` only; the Android uncaught-exception hook and file picker are not in this issue.

## Out of scope
Log viewer UI. Upload of any kind.

## Notes
Freeze threshold: StradaOS precedent 8 s, proposal for architect. Basis: `stradaos.md` 2.9.7, 2.38.0. The no-network export also satisfies REQ-SYS-222 in `boot-resume-and-system-behavior-update-privacy-diagnostics.md`.

## D-SYS-16 [system] Evaluate default-home status and choose the fix route

```agent-meta
id: D-SYS-16
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-010, REQ-SYS-011]
depends_on: []
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/java/**/system/homerole/**
  - app/src/test/java/**/system/homerole/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*HomeRole*'
```

## Goal
The launcher always knows if it is the home app and which fix to offer, and never nags while the car moves.

## Acceptance criteria
- [ ] Inputs: is-default (true, false, unknown), reported API level, driving state, settings-activity-resolves flag; output: show notice yes or no, and route (role request, system settings, written instructions) (REQ-SYS-010, REQ-SYS-011).
- [ ] No notice in Moving; notice in Parked when not default; no notice when status is unknown (REQ-SYS-010).
- [ ] API 29+ gives role request; API 26–28 gives system settings when it resolves and instructions otherwise (REQ-SYS-011).

## Out of scope
Android adapter and notice UI (D-SYS-17).

## Notes
The API 26–28 route may change after D-SYS-03; only the route table changes.

## D-SYS-17 [system] Add the Android default-home adapter, home notice and Leave action

```agent-meta
id: D-SYS-17
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-010, REQ-SYS-011, REQ-SYS-013]
depends_on: [D-SYS-16, D-SYS-03]
area: system
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/java/**/system/homerole/android/**
  - app/src/main/java/**/settings/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*HomeRole*'
  - ./gradlew :app:assembleDebug
```

## Goal
The user sees when the launcher lost the home role and fixes it in one tap; the installer can leave the launcher without adb.

## Acceptance criteria
- [ ] API 29 emulator: role request OK and CANCELED both handled and reflected in status (REQ-SYS-010, REQ-SYS-011).
- [ ] API 28 emulator: action never crashes when no settings activity resolves (REQ-SYS-011).
- [ ] Leave action makes a second installed home app the default without adb (REQ-SYS-013).

## Out of scope
Return-to-home after power-on (D-SYS-18).

## Notes
needs-human: UI toolkit undecided; API 26–28 route pending D-SYS-03.

## D-SYS-18 [system] Decide when to bring home back to front after power-on

```agent-meta
id: D-SYS-18
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-012]
depends_on: [D-SYS-05]
area: system
size: S
risk: med
overnight: true
files_hint:
  - app/src/main/java/**/system/returnhome/**
  - app/src/test/java/**/system/returnhome/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*ReturnHome*'
```

## Goal
On units where the stock launcher comes up first, the launcher can take its place once after start, without ever fighting the driver.

## Acceptance criteria
- [ ] Off by default (REQ-SYS-012).
- [ ] Acts at most once per boot or wake start path, only inside the window, never after a user touch or a user app launch (REQ-SYS-012).
- [ ] When a capability flag reports the start is not allowed, the decision is "not available on this unit" (REQ-SYS-012).

## Out of scope
The Android start itself (D-SYS-37).

## Notes
Safety: the feature can cover the reverse camera on units without a reverse signal; the head-unit checklist must confirm it does not. Basis: `agama.md` manual 4.10.

## D-SYS-19 [system] Fail the build when the launcher declares the record-audio permission

```agent-meta
id: D-SYS-19
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-030]
depends_on: []
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/build.gradle*
  - app/src/test/java/**/system/hygiene/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*ManifestHygiene*'
```

## Goal
The launcher cannot ship the record-audio permission that mutes radio and background players on some units.

## Acceptance criteria
- [ ] A unit test reads the merged debug manifest and fails when it declares `android.permission.RECORD_AUDIO` (REQ-SYS-030).
- [ ] The test fails on a planted fixture manifest that declares it and passes on the clean build (REQ-SYS-030).

## Out of scope
Dependency denylist (D-SYS-32). CI workflow changes in `.github/`.

## Notes
No new dependency. Basis: `carwebguru.md` section 9 (8227L units). The "no audio focus on start" half of REQ-SYS-030 is verified in D-SYS-33.

## D-SYS-20 [system] Compute sunrise and sunset offline

```agent-meta
id: D-SYS-20
spec: docs/specs/boot-resume-and-system-behavior-display-and-driving.md
requirements: [REQ-SYS-101]
depends_on: []
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/java/**/system/daynight/sun/**
  - app/src/test/java/**/system/daynight/sun/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SunTimes*'
```

## Goal
Night mode switches at the right time with no network and no GPS fix.

## Acceptance criteria
- [ ] Results for at least six locations and dates match a reference table within the tolerance constant (REQ-SYS-101).
- [ ] Polar day and polar night return explicit "always day" and "always night" values, not exceptions (REQ-SYS-101).
- [ ] Pure Kotlin, no library.

## Out of scope
Location acquisition and persistence.

## Notes
Reference values must come from a published almanac source cited in the test file. Tolerance: proposal for architect.

## D-SYS-21 [system] Resolve day or night from the chosen source with delay and override

```agent-meta
id: D-SYS-21
spec: docs/specs/boot-resume-and-system-behavior-display-and-driving.md
requirements: [REQ-SYS-100, REQ-SYS-101, REQ-SYS-102, REQ-SYS-103]
depends_on: [D-SYS-20]
area: system
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/java/**/system/daynight/**
  - app/src/test/java/**/system/daynight/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*DayNight*'
```

## Goal
The screen is dark at night and bright by day from whichever source the user trusts, does not flicker in tunnels, and can be overridden in one action.

## Acceptance criteria
- [ ] Sources: sun times, schedule, system dark setting, provider illumination; illumination listed only when a provider reports it (REQ-SYS-100).
- [ ] With no stored location, sun-times mode falls back to schedule and raises "no location yet" (REQ-SYS-101).
- [ ] Signal sources switch only after the value is stable for the delay (REQ-SYS-102).
- [ ] Override holds until the next opposite automatic transition, the next start path, or return to Automatic (REQ-SYS-103).

## Out of scope
Applying theme tokens; brightness.

## Notes
Basis: `user-pain-points.md` Rank 9; `stradaos.md` theming.

## D-SYS-22 [system] Apply day and night brightness with a verified write or launcher-only dimming

```agent-meta
id: D-SYS-22
spec: docs/specs/boot-resume-and-system-behavior-display-and-driving.md
requirements: [REQ-SYS-110]
depends_on: [D-SYS-21]
area: system
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/java/**/system/brightness/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Brightness*'
  - ./gradlew :app:assembleDebug
```

## Goal
Brightness changes with day and night where the unit allows it, and the user is told honestly when only the launcher dims.

## Acceptance criteria
- [ ] One-time check: user confirms a visible change before system writes are used (REQ-SYS-110).
- [ ] Denied permission or "no change" selects the launcher-only dimming layer and settings show "launcher only" (REQ-SYS-110).

## Out of scope
Vendor brightness adapters.

## Notes
needs-human: needs a device to confirm the backlight follows the setting; permission flow for `WRITE_SETTINGS` needs architect review; UI toolkit undecided.

## D-SYS-23 [system] Compute driving state with hysteresis and an Unknown policy

```agent-meta
id: D-SYS-23
spec: docs/specs/boot-resume-and-system-behavior-display-and-driving.md
requirements: [REQ-SYS-120, REQ-SYS-121, REQ-SYS-122]
depends_on: []
area: system
size: M
risk: med
overnight: true
files_hint:
  - app/src/main/java/**/system/driving/**
  - app/src/test/java/**/system/driving/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*DrivingState*'
```

## Goal
The launcher knows whether the car is parked, stopped or moving, does not flip at every traffic light, and behaves in a documented way when it does not know.

## Acceptance criteria
- [ ] States Parked, Stopped, Moving, Unknown from speed, gear and park-brake inputs, any of which may be absent (REQ-SYS-120).
- [ ] Manual-gearbox rule: Parked only with park brake set and speed under 8 km/h when both inputs exist (REQ-SYS-120).
- [ ] No input for longer than the timeout gives Unknown; the Unknown policy is a parameter with both values tested (REQ-SYS-121).
- [ ] Speed oscillating around the threshold for less than the hold time changes state at most once (REQ-SYS-122).

## Out of scope
GPS and vehicle provider adapters. Choosing the default Unknown policy (owner decision; the code takes it as a parameter and the settings default is set later).

## Notes
Threshold and hold time are constants marked as proposals pending a drive test. Basis: `driver-ux-and-safety.md` DS-50 to DS-53.

## D-SYS-24 [system] Gate setup actions while moving and add the passenger override

```agent-meta
id: D-SYS-24
spec: docs/specs/boot-resume-and-system-behavior-display-and-driving.md
requirements: [REQ-SYS-123, REQ-SYS-124]
depends_on: [D-SYS-23]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/java/**/system/driving/policy/**
  - app/src/test/java/**/system/driving/policy/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*DrivingPolicy*'
```

## Goal
While moving, the launcher does not invite setup work, and a passenger can still use it after a deliberate action.

## Acceptance criteria
- [ ] Policy table: layout edit, widget picker, plugin install and permissions, autostart editor and non-driving settings are blocked in Moving and allowed in Parked (REQ-SYS-123).
- [ ] Override lifts blocking until the next Parked state or start path; a single-step trigger is rejected by the API (REQ-SYS-124).

## Out of scope
Blocked-message UI and the override gesture (designer).

## Notes
Stopped exceptions come from the design spec; until then Stopped equals Moving.

## D-SYS-25 [system] Keep home stable under system resize and split screen

```agent-meta
id: D-SYS-25
spec: docs/specs/boot-resume-and-system-behavior-display-and-driving.md
requirements: [REQ-SYS-130]
depends_on: []
area: system
size: M
risk: med
overnight: false
files_hint:
  - app/src/androidTest/java/**/home/**
verify:
  - ./gradlew :app:connectedDebugAndroidTest
```

## Goal
On units with split screen, pressing Home never breaks or loops the launcher.

## Acceptance criteria
- [ ] Resize sequence (full, one third width, full) settles within a bounded number of layout passes, no crash (REQ-SYS-130).
- [ ] Content at the minimum size defined by the designer is not cut off (REQ-SYS-130).

## Out of scope
"Open beside" action (REQ-SYS-131, later issue).

## Notes
needs-human: depends on the home screen from the core domain and the UI toolkit decision. Basis: `android-platform-headunits.md` 8.1; `stradaos.md` 2.9.7.

## D-SYS-26 [system] Build the unit capability report model and export text

```agent-meta
id: D-SYS-26
spec: docs/specs/boot-resume-and-system-behavior-update-privacy-diagnostics.md
requirements: [REQ-SYS-230]
depends_on: []
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/java/**/system/unitcheck/**
  - app/src/test/java/**/system/unitcheck/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*UnitCheck*'
```

## Goal
One report says what this unit really allows, so installers and support stop guessing from fake spec sheets.

## Acceptance criteria
- [ ] Report model with every field in REQ-SYS-230; each field can be "unknown" and is labelled "reported" where firmware can falsify it (REQ-SYS-230).
- [ ] Derived flag "multi-window usable" is false when low-RAM or multi-window unsupported (REQ-SYS-230).
- [ ] Plain-text export of the report, stable field order (REQ-SYS-230).
- [ ] Inputs through an interface; no Android classes in the model.

## Out of scope
Android probe implementation and screen (D-SYS-27).

## Notes
Basis: `android-platform-headunits.md` feature idea 4, 11.5. The "multi-window usable" flag is the input REQ-SYS-131 (display spec) will consume; the "open beside" action is not sliced yet.

## D-SYS-27 [system] Probe Android capabilities and show the unit check screen

```agent-meta
id: D-SYS-27
spec: docs/specs/boot-resume-and-system-behavior-update-privacy-diagnostics.md
requirements: [REQ-SYS-230]
depends_on: [D-SYS-26]
area: system
size: M
risk: low
overnight: false
files_hint:
  - app/src/main/java/**/system/unitcheck/android/**
  - app/src/main/java/**/settings/unitcheck/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*UnitCheck*'
  - ./gradlew :app:assembleDebug
```

## Goal
The report from D-SYS-26 is filled from the real platform and shown in settings and safe mode.

## Acceptance criteria
- [ ] Probe fills API level, low-RAM flag, reported total memory, app-widget feature, notification access, overlay state, multi-window, window size and density, home-role state (REQ-SYS-230).
- [ ] Screen renders on API 26 and API 34 emulators with every field filled or "unknown" (REQ-SYS-230).

## Out of scope
Performance Recommend logic.

## Notes
needs-human: UI toolkit undecided; probe tests need Robolectric or an emulator job, neither in an accepted ADR yet.

## D-SYS-28 [system] Decide the release channel and update hand-off

```agent-meta
id: D-SYS-28
spec: docs/specs/boot-resume-and-system-behavior-update-privacy-diagnostics.md
requirements: [REQ-SYS-210, REQ-SYS-211, REQ-SYS-212]
depends_on: []
area: system
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/adr/**
verify:
  - test -n "$(grep -l -i 'release channel' docs/specs/adr/*.md)"
```

## Goal
Decide where updates come from, the feed format the launcher reads, and how an APK reaches the system installer, so self-update can be built.

## Acceptance criteria
- [ ] ADR accepted: release host and feed, signing-key custody, install hand-off method, behavior on units that hide "install unknown apps" (REQ-SYS-210, REQ-SYS-212).
- [ ] ADR states the signature-check method (REQ-SYS-211).

## Out of scope
Store listings.

## Notes
needs-human: depends on `PLAN.md` open question 4 (distribution) and on signing, which the workflow reserves for the human. No research exists on this topic (`_gap-check.md`, "Update and distribution").

## D-SYS-29 [system] Decide when the launcher may check for updates

```agent-meta
id: D-SYS-29
spec: docs/specs/boot-resume-and-system-behavior-update-privacy-diagnostics.md
requirements: [REQ-SYS-210]
depends_on: [D-SYS-05]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/java/**/system/update/policy/**
  - app/src/test/java/**/system/update/policy/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*UpdateCheckPolicy*'
```

## Goal
The launcher never makes an update request the user did not allow, and never shows an update while the car moves.

## Acceptance criteria
- [ ] No check when update checks are disabled (REQ-SYS-210).
- [ ] At most one check per start path, only while Parked (REQ-SYS-210).
- [ ] Version comparison handles equal, newer, older and malformed versions without throwing (REQ-SYS-210).

## Out of scope
Network fetch, feed parsing, install hand-off (after D-SYS-28).

## Notes
Pure logic; independent of the release channel.

## D-SYS-30 [system] Verify update APK signatures and hand off to the installer

```agent-meta
id: D-SYS-30
spec: docs/specs/boot-resume-and-system-behavior-update-privacy-diagnostics.md
requirements: [REQ-SYS-211, REQ-SYS-212]
depends_on: [D-SYS-28, D-SYS-29]
area: system
size: M
risk: high
overnight: false
files_hint:
  - app/src/main/java/**/system/update/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*UpdateSignature*'
  - ./gradlew :app:assembleDebug
```

## Goal
The user can update from the release page, a phone-scanned QR code, or a USB file, and the launcher refuses an APK that is not genuinely from this project.

## Acceptance criteria
- [ ] Fixture APKs: same signer passes; different signer and different package are refused with a plain reason (REQ-SYS-211).
- [ ] QR code decodes to the configured release URL; "install from file" reaches the signature check (REQ-SYS-212).

## Out of scope
Silent install.

## Notes
needs-human: release channel and signing decisions (D-SYS-28); signing material is human-only per `issue-schema.md`. Risk high: security-sensitive.

## D-SYS-31 [system] Round stored location and redact it from diagnostics exports

```agent-meta
id: D-SYS-31
spec: docs/specs/boot-resume-and-system-behavior-update-privacy-diagnostics.md
requirements: [REQ-SYS-221]
depends_on: [D-SYS-15]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/java/**/system/privacy/**
  - app/src/test/java/**/system/privacy/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*LocationPrivacy*'
```

## Goal
The unit keeps only the location precision day/night needs, and a shared diagnostics file does not reveal where the driver lives unless they choose to include it.

## Acceptance criteria
- [ ] Stored location is rounded to the precision constant before persisting (REQ-SYS-221).
- [ ] Default export contains no coordinates; with the include option it does (REQ-SYS-221).

## Out of scope
Trip logs and OBD data (other domains).

## Notes
Precision constant: proposal for architect. Basis: `stradaos.md` privacy statement; `obd2.md` item 11.

## D-SYS-32 [system] Fail the build on Play services, analytics, advertising and crash-reporting artifacts

```agent-meta
id: D-SYS-32
spec: docs/specs/boot-resume-and-system-behavior-update-privacy-diagnostics.md
requirements: [REQ-SYS-200, REQ-SYS-220]
depends_on: []
area: system
size: S
risk: med
overnight: false
files_hint:
  - app/build.gradle*
  - gradle/**
verify:
  - ./gradlew :app:checkDependencyDenylist
```

## Goal
The launcher stays usable on units without Google services and cannot ship a tracker by accident.

## Acceptance criteria
- [ ] A Gradle task fails when the launcher's runtime classpath contains a group on the denylist (REQ-SYS-200, REQ-SYS-220).
- [ ] The task fails on a planted test configuration and passes on the clean build (REQ-SYS-220).

## Out of scope
Plugin APKs (they are separate packages). CI workflow changes.

## Notes
needs-human: the denylist is a stack and product policy that binds every domain's dependency choices and has no accepted ADR; merged unattended it could break other domains' builds. Architect writes or accepts the list first.

## D-SYS-33 [system] Draw home from persisted state before any provider binds, on every start path

```agent-meta
id: D-SYS-33
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-001, REQ-SYS-002, REQ-SYS-030]
depends_on: [D-SYS-06]
area: system
size: M
risk: med
overnight: false
files_hint:
  - app/src/androidTest/java/**/system/start/**
  - app/src/main/java/**/home/**
verify:
  - ./gradlew :app:connectedDebugAndroidTest
```

## Goal
Whatever the unit did while parked, the driver gets a usable home at once, with the same layout as before.

## Acceptance criteria
- [ ] With all widget providers, plugins, listeners and location replaced by fakes that never answer, home becomes interactive and no provider bind completes before the first frame (REQ-SYS-001).
- [ ] After `am kill` with another app in front, and after an emulator reboot, the layout and selected page are unchanged (REQ-SYS-002).
- [ ] The start sequence makes no audio-focus request (REQ-SYS-030).

## Out of scope
Timing against NFR-PERF-001 and -002 on hardware (head-unit checklist).

## Notes
needs-human: depends on the home screen from the core domain (draft id unknown here) and the UI toolkit decision.

## D-SYS-34 [system] Survive being covered at any moment and stop work while hidden

```agent-meta
id: D-SYS-34
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-041, REQ-SYS-042]
depends_on: [D-SYS-33, D-SYS-10]
area: system
size: M
risk: med
overnight: false
files_hint:
  - app/src/androidTest/java/**/system/cover/**
verify:
  - ./gradlew :app:connectedDebugAndroidTest
```

## Goal
When the reverse camera or another app takes the screen, even during start, the launcher loses nothing and adds no load.

## Acceptance criteria
- [ ] A fake full-screen activity started at 0 ms, 100 ms, 500 ms and 5 s after process start, held 1 s, 30 s and 5 min: no crash, no ANR, layout identical on uncover, autostart entries neither started while covered nor lost (REQ-SYS-041).
- [ ] While hidden, no launcher frame callbacks or scheduled refreshes run for 60 s; they resume on visible (REQ-SYS-042).

## Out of scope
Real reverse-camera test (head-unit checklist, device class "unit with rear camera on the reverse trigger").

## Notes
needs-human: depends on the home screen (core domain) and the toolkit decision; the real-camera part needs hardware.

## D-SYS-35 [system] Apply driving state to home: stop decorative motion and show what is not restricted

```agent-meta
id: D-SYS-35
spec: docs/specs/boot-resume-and-system-behavior-display-and-driving.md
requirements: [REQ-SYS-125, REQ-SYS-126]
depends_on: [D-SYS-23]
area: system
size: S
risk: low
overnight: false
files_hint:
  - app/src/main/java/**/home/**
  - app/src/main/res/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*DrivingMotion*'
  - ./gradlew :app:assembleDebug
```

## Goal
Nothing decorative moves on home while the car moves, and the driver is told plainly what driving mode does not lock.

## Acceptance criteria
- [ ] Entering Moving stops every registered decorative animation; Parked restores them when the performance level allows (REQ-SYS-125).
- [ ] Driving-state help text lists the items in REQ-SYS-126 and claims no lock on other apps (REQ-SYS-126).

## Out of scope
Performance-level rules.

## Notes
needs-human: UI toolkit undecided; help text wording reviewed by the designer.

## D-SYS-36 [system] Switch day and night in place without reloading home

```agent-meta
id: D-SYS-36
spec: docs/specs/boot-resume-and-system-behavior-display-and-driving.md
requirements: [REQ-SYS-104]
depends_on: [D-SYS-21]
area: system
size: S
risk: low
overnight: false
files_hint:
  - app/src/main/java/**/home/**
  - app/src/androidTest/java/**/daynight/**
verify:
  - ./gradlew :app:connectedDebugAndroidTest
```

## Goal
At dusk the colors change without the home screen reloading in front of the driver.

## Acceptance criteria
- [ ] During a theme switch the widget host performs no rebind and the selected page is unchanged (REQ-SYS-104).

## Out of scope
Token values (designer).

## Notes
needs-human: how a theme is applied in place depends on the UI toolkit decision.

## D-SYS-37 [system] Bring home to front after power-on on units that allow it

```agent-meta
id: D-SYS-37
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-012]
depends_on: [D-SYS-04, D-SYS-18]
area: system
size: S
risk: high
overnight: false
files_hint:
  - app/src/main/java/**/system/returnhome/android/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*ReturnHome*'
  - ./gradlew :app:assembleDebug
```

## Goal
On units where the stock launcher comes up first, this launcher takes its place once, if the unit permits it.

## Acceptance criteria
- [ ] Uses the start method chosen in D-SYS-04; reports "not available on this unit" when the platform refuses (REQ-SYS-012).
- [ ] Head-unit checklist confirms it never covers the reverse camera view (REQ-SYS-012).

## Out of scope
Decision logic (D-SYS-18).

## Notes
needs-human: device test and the overlay-permission decision from D-SYS-04. Risk high: can cover a safety view.

## Not yet sliced

- REQ-SYS-131 ("open beside", COULD): waits for D-SYS-26 and a device result on split screen (`android-platform-headunits.md` 8.5).
- REQ-SYS-110 hardware confirmation per family: covered by D-SYS-22 plus the head-unit checklist, no further slice.
- REQ-SYS-222 (no automatic upload of logs): implemented by D-SYS-15, which belongs to the main spec; listed here because the schema allows requirements from the issue's own spec only.
