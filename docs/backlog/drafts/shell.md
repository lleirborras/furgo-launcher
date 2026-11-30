# Draft backlog: launcher shell (CORE)

Draft issues for the shell domain. Specs: `docs/specs/shell-and-first-run.md` (main), `docs/specs/shell-backup-and-sharing.md`, `docs/specs/shell-performance-level.md`.

Conventions used in this file:
- `id` is a draft id (`D-CORE-NN`). Synthesis assigns `T-NNN` ids and issue numbers and rewrites `depends_on` to issue numbers.
- `T-001` in `depends_on` is the bootstrap issue created by `scripts/gh-bootstrap.sh` (empty `app` module, Gradle wrapper, green CI). It is not a CORE draft.
- Shared pieces owned by the system domain (`docs/specs/boot-resume-and-system-behavior*.md`) are consumed, not rebuilt: durable store (REQ-SYS-004), default-home detection and fix route (REQ-SYS-010, REQ-SYS-011), driving state and restriction policy (REQ-SYS-120 to REQ-SYS-125), unit check (REQ-SYS-230), on-unit migration (REQ-SYS-213). No SYS draft ids existed when this file was written; the Notes of each issue name the SYS requirement it needs, and synthesis must add the matching SYS issue to `depends_on`.
- Module and package names are not decided. `files_hint` uses `app/src/**/shell/**` globs; synthesis may narrow them once the package exists.
- `overnight: true` is set only for plain JVM unit-test work with no Android framework class in the tested code and no new dependency. Android adapters in those issues are only compiled (`assembleDebug`). Tests use fakes for every SYS interface.
- Every issue that renders UI depends on the UI toolkit ADR (D-CORE-01) and is `overnight: false` with `needs-human` until that ADR is accepted. Flip at synthesis time only if the ADR is accepted by then.

## D-CORE-01 [infra] Decide the UI toolkit for home and drawer by benchmark

```agent-meta
id: D-CORE-01
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-002, REQ-CORE-030]
depends_on: [T-001]
area: infra
size: M
risk: high
overnight: false
files_hint:
  - docs/specs/adr/**
  - benchmark/**
verify:
  - grep -q "Status: accepted" docs/specs/adr/*-ui-toolkit.md
```

## Goal
Pick the UI toolkit for the home screen and the app drawer from measured cold start and scroll frame times on the weakest real unit, so home is ready at once and the drawer scrolls smoothly on weak hardware.

## Acceptance criteria
- [ ] Two minimal prototypes (home with 12 shortcuts and placeholders, a 150-app drawer), one per candidate toolkit, built in release mode (REQ-CORE-002, REQ-CORE-030).
- [ ] Cold start (TTID) and drawer scroll frame durations recorded for each prototype on at least the weakest reference unit, with the method in `docs/research/performance-low-end-android.md` 3.11.
- [ ] ADR `docs/specs/adr/*-ui-toolkit.md` records the decision, the numbers and the units, status accepted by the owner.

## Out of scope
Production UI.

## Notes
needs-human: real head-unit benchmark and an architect decision accepted by the owner. Other domains may raise the same ADR; merge at synthesis. Evidence: `performance-low-end-android.md` section 6 risk 1; `docs/workflow/preflight-checklist.md` decision 4.

## D-CORE-02 [infra] Decide the backup and share file format

```agent-meta
id: D-CORE-02
spec: docs/specs/shell-backup-and-sharing.md
requirements: [REQ-CORE-060, REQ-CORE-062, REQ-CORE-063]
depends_on: []
area: infra
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/adr/**
verify:
  - grep -q "Status: accepted" docs/specs/adr/*-config-file-format.md
```

## Goal
Choose how backup and share files are encoded, so a configuration saved today still restores on another unit and a later launcher version.

## Acceptance criteria
- [ ] ADR `*-config-file-format.md` states the encoding, the type marker and schema version fields, the size cap, the file extension and MIME type (REQ-CORE-060, REQ-CORE-063).
- [ ] The ADR states whether a library is used (and which) or a hand-written encoder, and lists any new dependency so the guardrail accepts it (REQ-CORE-062).
- [ ] The ADR states how it relates to the on-unit store of REQ-SYS-004 (same encoding or not).
- [ ] Status accepted by the owner.

## Out of scope
Implementation. The on-unit store mechanism (system domain).

## Notes
needs-human: architect decision plus owner acceptance; new dependencies need an accepted ADR (`docs/workflow/implementation-workflow.md` guardrails).

## D-CORE-03 [core] Model home pages, dock, slots and layout templates

```agent-meta
id: D-CORE-03
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-005, REQ-CORE-007, REQ-CORE-008, REQ-CORE-020]
depends_on: [T-001]
area: core
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/**/shell/layout/**
  - app/src/test/**/shell/layout/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*HomeLayout*'
```

## Goal
A pure, immutable model of the home layout that the rest of the shell builds on: pages, dock, slots, templates by window size, and the edit operations.

## Acceptance criteria
- [ ] A template is data: grid size, dock size and dock side, keyed by window size class; fixtures exist for 1024x600, 1280x720, 1920x720 and 1280x480 class windows; selection uses measured window size only (REQ-CORE-005).
- [ ] Operations add, replace, remove and reorder return a new layout and never produce overlapping slots or slots outside the template; invalid operations return an error value, not an exception (REQ-CORE-020).
- [ ] An edit session supports begin, apply, cancel (returns the exact original layout) and commit (REQ-CORE-020).
- [ ] Layout holds 1 to N pages, N a named constant (proposed 3, spec open question 4) (REQ-CORE-007).
- [ ] Driver side (left or right) mirrors dock side and slot order (REQ-CORE-008).
- [ ] JVM tests cover each operation, cancel equality and each template fixture.

## Out of scope
Persistence, rendering, widget content, seeding.

## Notes
Slot content types: app shortcut (package and activity), app-published shortcut (package and shortcut id), launcher action, widget area (opaque id owned by the widget domain, see `docs/backlog/drafts/plugins.md` D-PLUG-19).

## D-CORE-04 [core] Commit an edit session as one durable write

```agent-meta
id: D-CORE-04
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-023]
depends_on: [D-CORE-03]
area: core
size: S
risk: med
overnight: true
files_hint:
  - app/src/main/**/shell/layout/**
  - app/src/test/**/shell/layout/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*LayoutCommit*'
```

## Goal
A power cut during or right after Done never leaves half an edit on home.

## Acceptance criteria
- [ ] Commit writes the whole session through a `LayoutStore` interface in one call (REQ-CORE-023).
- [ ] JVM test with a fake store that fails at each write step: reload returns the pre-session or full post-session layout, never a mix (REQ-CORE-023).
- [ ] The commit API does no I/O on the caller's thread (suspending or callback), so home never blocks on it (NFR-PERF-009).

## Out of scope
The atomic file mechanism itself (REQ-SYS-004, system domain).

## Notes
Needs the system-domain store issue for REQ-SYS-004 in `depends_on` at synthesis; tests here use a fake store.

## D-CORE-05 [core] Build the installed-app catalog model with hide and sort

```agent-meta
id: D-CORE-05
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-030, REQ-CORE-032]
depends_on: [T-001]
area: core
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/shell/apps/**
  - app/src/test/**/shell/apps/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*AppCatalog*'
  - ./gradlew :app:assembleDebug
```

## Goal
One source of truth for the apps the driver can start, including vendor and system apps, kept current as apps change.

## Acceptance criteria
- [ ] The catalog takes entries (package, activity, label, isSystem, enabled) from an `AppSource` interface and sorts by label with a locale-aware collator; Cyrillic and Latin fixtures sort correctly (REQ-CORE-030).
- [ ] Package events (added, removed, changed, enabled, disabled) update the catalog incrementally; JVM tests feed events through a fake source (REQ-CORE-030).
- [ ] Hidden set: hide, unhide, list hidden; hidden apps are excluded from the visible list but stay resolvable for home slots (REQ-CORE-032).
- [ ] An Android `AppSource` adapter that queries launcher activities, including system apps, compiles.

## Out of scope
Drawer UI, search, icons.

## Notes
Package visibility on Android 11+ needs `<queries>` or `QUERY_ALL_PACKAGES`. Declare the narrowest form (`<queries>` for MAIN/LAUNCHER) and flag it in the PR for the security-reviewer; the store-policy question is the architect's.

## D-CORE-06 [core] Resolve slot targets to available, disabled or missing

```agent-meta
id: D-CORE-06
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-003]
depends_on: [D-CORE-03, D-CORE-05]
area: core
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/shell/layout/**
  - app/src/test/**/shell/layout/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SlotResolver*'
```

## Goal
A shortcut to an app that has been removed stays in place and explains itself instead of crashing or disappearing.

## Acceptance criteria
- [ ] For each slot the resolver returns Available, Disabled or Missing from the catalog (REQ-CORE-003).
- [ ] A Missing slot becomes Available again when the app is reinstalled (catalog event), with no layout change (REQ-CORE-003).
- [ ] Resolution never throws for any slot content; fuzz test with 1,000 random package strings (REQ-CORE-003).

## Out of scope
Unavailable-slot visuals and the reassign dialog (D-CORE-30).

## Notes
Evidence: CleanDash and Dash Car Launcher dim missing tiles (`docs/research/other-launchers-and-oem-uis.md` section 2).

## D-CORE-07 [core] Seed the first-run layout from default apps and found vendor apps

```agent-meta
id: D-CORE-07
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-004, REQ-CORE-044]
depends_on: [D-CORE-03, D-CORE-05]
area: core
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/**/shell/seed/**
  - app/src/test/**/shell/seed/**
  - app/src/main/assets/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*LayoutSeeder*'
```

## Goal
The first home screen already holds the driver's navigation and media apps and the unit's radio, phone, camera and projection apps, instead of an empty grid.

## Acceptance criteria
- [ ] Inputs: catalog, chosen navigation and media apps, standard intent handlers (from a fake resolver), a vendor package table (data file), a template. Output: a layout (REQ-CORE-004, REQ-CORE-044).
- [ ] Lookup order per item: vendor table, then standard intent handler, then label match; items not found are not placed; JVM tests cover each path (REQ-CORE-004).
- [ ] With an empty catalog the result holds only the drawer entry and settings, with no empty or broken slots (REQ-CORE-004).
- [ ] The vendor table ships with no real vendor entries; tests use fixture entries.

## Out of scope
Real vendor package names (D-CORE-15). Setup screens.

## Notes
Which standard intents identify navigation, media and phone is for the architect to confirm (assumption marked `unverified` in the spec). No research source lists vendor package names.

## D-CORE-08 [core] Record launch history for the recent slot and frequent strip

```agent-meta
id: D-CORE-08
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-006, REQ-CORE-033, REQ-CORE-036]
depends_on: [D-CORE-03]
area: core
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/shell/history/**
  - app/src/test/**/shell/history/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*LaunchHistory*'
```

## Goal
The app the driver used last, and the apps used most, are one tap away without opening the drawer.

## Acceptance criteria
- [ ] Each launch from the launcher records (app, time); history has a fixed maximum size and drops the oldest (REQ-CORE-036).
- [ ] `mostRecentNotPinned(layout)` returns the most recent app not pinned on home or dock (REQ-CORE-006).
- [ ] `frequent(n)` returns apps by launch count, ties broken by recency (REQ-CORE-033).
- [ ] `clear()` empties history; both queries then return empty (REQ-CORE-036).
- [ ] History is a separate type from layout and settings, so backup code cannot include it by accident (checked again in D-CORE-17) (REQ-CORE-036).

## Out of scope
System recents or usage-access APIs.

## Notes
Storage goes through the system-domain store (REQ-SYS-004); tests use a fake. Evidence: Rivian recent slot, Dashline frequent strip (`other-launchers-and-oem-uis.md` sections 2 and 7).

## D-CORE-09 [core] Match and rank drawer search results

```agent-meta
id: D-CORE-09
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-031]
depends_on: [D-CORE-05, D-CORE-08]
area: core
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/shell/search/**
  - app/src/test/**/shell/search/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*AppSearch*'
```

## Goal
While parked, the driver finds any app in a few keystrokes regardless of case, accents or script.

## Acceptance criteria
- [ ] Matching is case-insensitive and diacritic-insensitive (Unicode decomposition), on label prefix and word starts (REQ-CORE-031).
- [ ] Ranking: prefix matches, then word-start matches, then launch count from D-CORE-08 (REQ-CORE-031).
- [ ] JVM tests: "map" finds "Google Maps"; "e" matches "é"; Cyrillic "е" matches "ё"; hidden apps never appear (REQ-CORE-031, REQ-CORE-032).
- [ ] Matching 300 apps for one query completes in under 5 ms on the test host (guard against quadratic work).

## Out of scope
The search field and its driving-state behavior (D-CORE-32). Transliteration across scripts.

## Notes
Uses only `java.text.Normalizer` from the JDK; no new dependency.

## D-CORE-10 [core] Register shell setup actions with the driving policy and add the first-run exemption

```agent-meta
id: D-CORE-10
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-052, REQ-CORE-054, REQ-CORE-022, REQ-CORE-067, REQ-CORE-089]
depends_on: [T-001]
area: core
size: S
risk: med
overnight: true
files_hint:
  - app/src/main/**/shell/gate/**
  - app/src/test/**/shell/gate/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SetupGate*'
```

## Goal
Layout editing, search, settings, setup, import and performance changes follow the one driving restriction policy, and a fresh install can still be set up before any speed source exists.

## Acceptance criteria
- [ ] Every shell setup action in the spec Definitions is an entry in the restriction policy, consumed through a `RestrictionPolicy` interface (REQ-CORE-052).
- [ ] `SetupGate.isAllowed(action)` returns the policy answer, except that first-run setup and its permission steps are allowed while no speed source has ever reported a state on this install (REQ-CORE-054).
- [ ] The "speed source seen" flag is set once, on the first non-Unknown state, and survives restarts (through the store interface) (REQ-CORE-054).
- [ ] The gate emits an event when an allowed action becomes blocked, so open screens can close (REQ-CORE-022, REQ-CORE-067, REQ-CORE-089).
- [ ] JVM tests with a fake policy cover every action, the exemption before and after the first state, and the event.

## Out of scope
Detecting driving state, the policy table defaults, the passenger override (system domain, REQ-SYS-120 to REQ-SYS-124). UI.

## Notes
Needs the system-domain driving-state and policy issue (REQ-SYS-120, REQ-SYS-123) in `depends_on` at synthesis. REQ-CORE-054 is a proposed decision (spec Open question 1); if the owner rejects it, the exemption is removed and only the registration remains.

## D-CORE-11 [core] Build the settings registry with depth check and search

```agent-meta
id: D-CORE-11
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-050, REQ-CORE-051]
depends_on: [T-001]
area: core
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/**/shell/settings/**
  - app/src/test/**/shell/settings/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SettingsRegistry*'
```

## Goal
Every setting is shallow, explained in place and findable by search, including settings added later by features and plugins.

## Acceptance criteria
- [ ] Entries carry id, section path, title, one-line explanation, synonyms and an owner (launcher feature or plugin id) (REQ-CORE-050, REQ-CORE-051).
- [ ] Registration rejects an entry deeper than two levels or without an explanation; a JVM test walks the registry (REQ-CORE-050).
- [ ] Search over title, explanation and synonyms, case- and diacritic-insensitive; searching an entry's title returns it first (REQ-CORE-051).
- [ ] Plugin entries are grouped under one plugins section and are searchable (REQ-CORE-051).

## Out of scope
Settings screens; value storage per setting.

## Notes
Reuse the D-CORE-09 normalizer if it has merged; otherwise extract it in whichever issue merges second. Evidence: `user-pain-points.md` Rank 8; `carwebguru.md` section 11.

## D-CORE-12 [core] Resolve feature permission and capability status

```agent-meta
id: D-CORE-12
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-041, REQ-CORE-045, REQ-CORE-053]
depends_on: [T-001]
area: core
size: M
risk: med
overnight: true
files_hint:
  - app/src/main/**/shell/permissions/**
  - app/src/test/**/shell/permissions/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*FeatureStatus*'
```

## Goal
For each feature the launcher knows whether it works, what is missing, and the exact next step, including when the unit cannot support it at all.

## Acceptance criteria
- [ ] A feature registry where each feature or plugin declares required permissions, required capabilities and a reason text (REQ-CORE-041).
- [ ] Resolver inputs: API level, low-RAM flag, capability flags, granted flags, enabled features, "returned from system screen" flag. Output per feature: Working, NeedsPermission(fix), Unsupported(reason) (REQ-CORE-053).
- [ ] Each notification-access case from REQ-CORE-045 has a JVM test: granted; not granted; low-RAM on API 29 or lower gives Unsupported; API 33+ not granted after return gives the restricted-settings guidance (REQ-CORE-045).
- [ ] Disabled features contribute no required permissions (REQ-CORE-041).

## Out of scope
Requesting permissions, opening system screens, UI.

## Notes
Evidence: `android-platform-headunits.md` 6.2, 6.6, 6.7. A restricted setting cannot be detected directly from sourced APIs; the resolver uses the "returned without grant on API 33+" heuristic. Plugin data-access grants are a separate model (D-PLUG-13); this registry covers Android permissions only.

## D-CORE-13 [core] Run first-run setup as a resumable step machine

```agent-meta
id: D-CORE-13
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-040, REQ-CORE-044, REQ-CORE-046, REQ-CORE-048]
depends_on: [D-CORE-12]
area: core
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/shell/setup/**
  - app/src/test/**/shell/setup/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SetupFlow*'
```

## Goal
Setup can be skipped at any step and resumes where it stopped after a restart or a sleep and wake, so a unit that sleeps mid-setup does not start over.

## Acceptance criteria
- [ ] Steps in order: default home, default apps, feature permissions (generated from the D-CORE-12 registry), unit step, performance Recommend (REQ-CORE-040, REQ-CORE-044, REQ-CORE-046, REQ-CORE-048).
- [ ] Each step can be completed or skipped; progress is persisted after each step through the store interface; a new instance restores the current step (REQ-CORE-040).
- [ ] Setup can be re-entered from settings; completed steps show their result (REQ-CORE-040).
- [ ] JVM tests: skip all; kill at step 3 and resume; re-entry.

## Out of scope
Screens and system prompts (D-CORE-34).

## Notes
Step order is a hypothesis for the designer (`_gap-check.md`, onboarding not researched).

## D-CORE-14 [core] Summarize unit check results for the setup unit step

```agent-meta
id: D-CORE-14
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-046, REQ-CORE-034]
depends_on: [D-CORE-12]
area: core
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/shell/setup/**
  - app/src/test/**/shell/setup/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*UnitSummary*'
```

## Goal
In setup, the owner reads in plain words what will and will not work on this unit, before blaming the launcher.

## Acceptance criteria
- [ ] Input: a unit report through an interface matching REQ-SYS-230 fields, plus "launcher shortcuts available"; output: a list of features with Working or Unavailable(reason id), using the D-CORE-12 resolver (REQ-CORE-046, REQ-CORE-034).
- [ ] JVM test: a low-RAM API 29 report lists every notification-access feature as unavailable with the "blocked on this unit" reason; an API 33 report does not (REQ-CORE-046).
- [ ] Reason ids map to plain-language string resources.

## Out of scope
Collecting the report and the unit check screen (REQ-SYS-230, system domain).

## Notes
Needs the system-domain unit check issue (REQ-SYS-230) in `depends_on` at synthesis; tests use a fake report.

## D-CORE-15 [core] Record vendor app package names on the owner's units

```agent-meta
id: D-CORE-15
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-004, REQ-CORE-047]
depends_on: [D-CORE-07]
area: core
size: S
risk: low
overnight: false
files_hint:
  - docs/specs/test-plans/**
  - app/src/main/assets/**
verify:
  - test -s docs/specs/test-plans/shell-hands-on.md
  - ./gradlew :app:testDebugUnitTest --tests '*LayoutSeeder*'
```

## Goal
Default seeding finds the unit's radio, phone, camera, projection and settings apps on the units the owner actually has.

## Acceptance criteria
- [ ] For each owned unit: model, firmware string, and the package and activity names of its radio, Bluetooth phone, camera, projection receiver and settings apps are recorded in `docs/specs/test-plans/shell-hands-on.md` (REQ-CORE-004).
- [ ] The vendor table gets those entries with the unit model as source; seeding tests still pass (REQ-CORE-004).
- [ ] Packages that would identify a vendor family for the COULD hint are noted, not yet used (REQ-CORE-047).

## Out of scope
Any behavior change other than table data.

## Notes
needs-human: requires the owner's head units and adb or a package-list app on each. Results go to the tester for recording and to the analyst for the spec assumptions.

## D-CORE-16 [system] Add the last Recommend result to the unit check report

```agent-meta
id: D-CORE-16
spec: docs/specs/shell-performance-level.md
requirements: [REQ-CORE-088]
depends_on: [D-CORE-26]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/shell/perf/**
  - app/src/test/**/shell/perf/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*RecommendReport*'
```

## Goal
The owner and tester can see and export what Recommend measured and why it proposed a level.

## Acceptance criteria
- [ ] The last Recommend run (frame statistics, signals read, proposed level, reason id, date) is stored and exposed as a section of the unit check report (REQ-CORE-088).
- [ ] The section appears in the plain-text export; JVM golden-file test (REQ-CORE-088).
- [ ] With no run yet, the section says so.

## Out of scope
The unit check screen and export flow (REQ-SYS-230).

## Notes
Needs the system-domain unit check issue (REQ-SYS-230) in `depends_on` at synthesis.

## D-CORE-17 [system] Define configuration schema v1 and round-trip it

```agent-meta
id: D-CORE-17
spec: docs/specs/shell-backup-and-sharing.md
requirements: [REQ-CORE-060, REQ-CORE-062, REQ-CORE-036]
depends_on: [D-CORE-02, D-CORE-03]
area: system
size: M
risk: med
overnight: true
files_hint:
  - app/src/main/**/shell/backup/**
  - app/src/test/**/shell/backup/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*ConfigSchema*'
```

## Goal
One versioned, data-only file holds the whole launcher configuration, so a unit can be restored after a reflash or replacement.

## Acceptance criteria
- [ ] Schema v1 covers pages, dock, slots, hidden apps, default apps, settings values, theme selection, performance level, enabled plugins with launcher-side settings, a type marker and the schema version (REQ-CORE-060).
- [ ] Encoder and decoder per the accepted D-CORE-02 ADR; JVM round-trip test: decode(encode(x)) equals x for randomized configurations (REQ-CORE-060).
- [ ] No field for launch history, permission grants or device identifiers; a test builds a configuration with history present and asserts the output contains none of it (REQ-CORE-036).
- [ ] App references are package and activity names only; no intent URIs (REQ-CORE-062).

## Out of scope
Import validation (D-CORE-18), migration (D-CORE-19), file picker (D-CORE-36).

## Notes
Evidence: CarWebGuru `.cwg` one-file backup (`carwebguru.md` section 2). Overnight only after D-CORE-02 is accepted; the dependency enforces it.

## D-CORE-18 [system] Validate, preview and atomically apply an imported configuration

```agent-meta
id: D-CORE-18
spec: docs/specs/shell-backup-and-sharing.md
requirements: [REQ-CORE-061, REQ-CORE-062]
depends_on: [D-CORE-17]
area: system
size: M
risk: high
overnight: false
files_hint:
  - app/src/main/**/shell/backup/**
  - app/src/test/**/shell/backup/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*ConfigImport*'
```

## Goal
An imported file, possibly from a stranger, either applies completely after the user sees what will change, or changes nothing.

## Acceptance criteria
- [ ] Validation rejects truncated input, input over the size cap, a wrong type marker, out-of-range values, intent URIs with extras and embedded binaries, each with a distinct message (REQ-CORE-061, REQ-CORE-062).
- [ ] Unknown fields are ignored (REQ-CORE-062).
- [ ] A preview lists pages, missing apps and differing settings without changing anything (REQ-CORE-061).
- [ ] Apply is all-or-nothing through the store interface; a fault injected mid-apply leaves the stored configuration equal to before (REQ-CORE-061).
- [ ] JVM tests for every rejection case and the fault injection.

## Out of scope
UI, file picker, snapshots.

## Notes
needs-human: risk high because it parses untrusted input (never overnight under the schema); the security-reviewer must pass the rejection rule set. Needs the system-domain store issue (REQ-SYS-004) at synthesis.

## D-CORE-19 [system] Migrate older file schemas and reject newer ones

```agent-meta
id: D-CORE-19
spec: docs/specs/shell-backup-and-sharing.md
requirements: [REQ-CORE-063]
depends_on: [D-CORE-17]
area: system
size: S
risk: med
overnight: true
files_hint:
  - app/src/main/**/shell/backup/migrate/**
  - app/src/test/**/shell/backup/migrate/**
  - app/src/test/resources/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*ConfigMigration*'
```

## Goal
Backups made months ago still import after the launcher has been updated.

## Acceptance criteria
- [ ] File migration reuses the step chain used for on-unit data (REQ-SYS-213) through an interface; one fixture file per released schema version is kept in test resources (REQ-CORE-063).
- [ ] A file with a schema version newer than supported is rejected with a message naming the version needed (REQ-CORE-063).

## Out of scope
On-unit migration at update time (REQ-SYS-213). Any schema v2 content.

## Notes
With only v1 the chain is the identity; the tests still cover the newer-version rejection and the fixture mechanism.

## D-CORE-20 [system] Reflow an imported layout onto a different unit

```agent-meta
id: D-CORE-20
spec: docs/specs/shell-backup-and-sharing.md
requirements: [REQ-CORE-064]
depends_on: [D-CORE-06, D-CORE-17]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/shell/backup/reflow/**
  - app/src/test/**/shell/backup/reflow/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*LayoutReflow*'
```

## Goal
A backup from one screen size restores on another without losing items silently.

## Acceptance criteria
- [ ] Reflow from any template fixture to any other keeps every slot in its original order (REQ-CORE-064).
- [ ] Slots that do not fit go to an extra page and are listed in the import summary (REQ-CORE-064).
- [ ] References to apps not installed become Missing slots via D-CORE-06 (REQ-CORE-064).
- [ ] JVM test: 1920x720 to 1024x600 and back.

## Out of scope
Widget area sizing inside a slot (widget domain).

## D-CORE-21 [system] Keep automatic configuration snapshots

```agent-meta
id: D-CORE-21
spec: docs/specs/shell-backup-and-sharing.md
requirements: [REQ-CORE-065]
depends_on: [D-CORE-18]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/shell/backup/snapshot/**
  - app/src/test/**/shell/backup/snapshot/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Snapshot*'
```

## Goal
A wrong import or reset can be undone on the unit without a computer.

## Acceptance criteria
- [ ] A snapshot is written before every import and every reset to defaults (REQ-CORE-065).
- [ ] Only the newest three are kept (REQ-CORE-065).
- [ ] Restoring uses the D-CORE-18 apply path; JVM test: import then restore gives the pre-import configuration (REQ-CORE-065).

## Out of scope
UI.

## D-CORE-22 [system] Export layout-only and theme-only share files

```agent-meta
id: D-CORE-22
spec: docs/specs/shell-backup-and-sharing.md
requirements: [REQ-CORE-066]
depends_on: [D-CORE-17]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/shell/backup/**
  - app/src/test/**/shell/backup/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*ShareFile*'
```

## Goal
Owners can share a layout or a theme with others without sharing their settings or app choices.

## Acceptance criteria
- [ ] Layout share and theme share files use the v1 schema with a share type marker and only the allowed sections (REQ-CORE-066).
- [ ] Importing a layout share file leaves settings, hidden apps and default apps unchanged (REQ-CORE-066).
- [ ] JVM test asserts the forbidden sections are absent from both share types (REQ-CORE-066).

## Out of scope
Theme file format (design and plugin domains).

## D-CORE-23 [system] Verify export and import through the system file picker on real units

```agent-meta
id: D-CORE-23
spec: docs/specs/shell-backup-and-sharing.md
requirements: [REQ-CORE-060, REQ-CORE-068]
depends_on: [D-CORE-36]
area: system
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/test-plans/**
verify:
  - test -s docs/specs/test-plans/shell-backup-hands-on.md
```

## Goal
Confirm that a full backup can be written to and read from a USB stick on the owner's units, or learn that a fallback is needed.

## Acceptance criteria
- [ ] On each owned unit the system file picker opens, shows the USB stick, and export and import complete (REQ-CORE-060).
- [ ] Same with networking off (REQ-CORE-068).
- [ ] If the picker is missing or cannot reach USB, the firmware version and failure are recorded and an architect question is raised for a fallback.
- [ ] Results recorded in `docs/specs/test-plans/shell-backup-hands-on.md`.

## Out of scope
Implementing a fallback.

## Notes
needs-human: real head units and a USB stick. Assumption under test: `shell-backup-and-sharing.md` Assumptions.

## D-CORE-24 [system] Model performance levels with a cumulative capability registry

```agent-meta
id: D-CORE-24
spec: docs/specs/shell-performance-level.md
requirements: [REQ-CORE-080, REQ-CORE-081, REQ-CORE-082, REQ-CORE-083]
depends_on: [T-001]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/shell/perf/**
  - app/src/test/**/shell/perf/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*PerformanceLevel*'
```

## Goal
One Low/Medium/High switch decides which costly features run, through one registry, and changes apply live.

## Acceptance criteria
- [ ] Levels Low, Medium, High; default Low (REQ-CORE-080).
- [ ] Registry maps capability id to minimum level and a provisional flag; an unknown capability resolves to High only (REQ-CORE-082).
- [ ] `isEnabled(capability)` is monotonic across levels; property test over the registry (REQ-CORE-081).
- [ ] A level change publishes an event; subscribers get the new level without a restart (REQ-CORE-083).
- [ ] Registry contents are placeholders marked provisional.

## Out of scope
Level contents (D-CORE-29). Plugin cost declaration format (plugin domain).

## D-CORE-25 [system] Combine level, reduce motion and the moving stop into one motion policy

```agent-meta
id: D-CORE-25
spec: docs/specs/shell-performance-level.md
requirements: [REQ-CORE-086]
depends_on: [D-CORE-24]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/shell/perf/**
  - app/src/test/**/shell/perf/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*MotionPolicy*'
```

## Goal
Every animation in the launcher asks one place whether it may run, so reduce motion and the moving rule can never be bypassed by a high performance level.

## Acceptance criteria
- [ ] `MotionPolicy` answers `transitionsAllowed` and `ambientMotionAllowed` from level, reduce-motion switch and a "moving stop" input (REQ-CORE-086).
- [ ] JVM table test over all combinations: ambient motion is never allowed while the moving stop is set; transitions are never allowed with reduce motion on (REQ-CORE-086).

## Out of scope
Deciding when the moving stop is set (REQ-SYS-125, system domain); applying the policy inside widgets.

## Notes
Needs the system-domain issue for REQ-SYS-125 at synthesis, or that issue consumes this policy; agree at synthesis which side owns the input.

## D-CORE-26 [system] Compute the Recommend proposal from measurements and signals

```agent-meta
id: D-CORE-26
spec: docs/specs/shell-performance-level.md
requirements: [REQ-CORE-084, REQ-CORE-085]
depends_on: [D-CORE-24]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/shell/perf/recommend/**
  - app/src/test/**/shell/perf/recommend/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Recommend*'
```

## Goal
Recommend proposes a level from what the unit actually does, not from what its seller claims.

## Acceptance criteria
- [ ] Pure function: (frame statistics, low-RAM flag, memory class, reported total memory, API level, thresholds) to (level, reason id, provisional flag) (REQ-CORE-084, REQ-CORE-085).
- [ ] Thresholds are a data object with placeholder values marked provisional (REQ-CORE-085).
- [ ] JVM tests: determinism; high reported RAM with poor frames gives Low; low-RAM flag caps at Medium (provisional rule) (REQ-CORE-085).
- [ ] Reason ids map to plain-language string resources (REQ-CORE-084).

## Out of scope
Running the workload (D-CORE-28). Calibrating thresholds (D-CORE-29).

## D-CORE-27 [system] Suggest a lower level after sustained jank

```agent-meta
id: D-CORE-27
spec: docs/specs/shell-performance-level.md
requirements: [REQ-CORE-087]
depends_on: [D-CORE-10, D-CORE-24]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/shell/perf/**
  - app/src/test/**/shell/perf/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*JankAdvisor*'
```

## Goal
When the unit struggles at the chosen level, the owner is offered a lower one while parked, never surprised by a silent change.

## Acceptance criteria
- [ ] Rolling window over frame samples: a sustained poor window yields one suggestion; a short spike yields none (REQ-CORE-087).
- [ ] Suggestions are held while the gate reports setup blocked and released when allowed (REQ-CORE-087).
- [ ] After dismissal, no new suggestion for the same level during the quiet period (named constant, provisional) (REQ-CORE-087).
- [ ] The advisor never changes the level itself; JVM tests with recorded series.

## Out of scope
Collecting frame samples in the UI (D-CORE-28).

## D-CORE-28 [system] Run the Recommend frame workload and collect frame timings

```agent-meta
id: D-CORE-28
spec: docs/specs/shell-performance-level.md
requirements: [REQ-CORE-084]
depends_on: [D-CORE-01, D-CORE-26]
area: system
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/shell/perf/probe/**
  - app/src/test/**/shell/perf/probe/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*FrameProbe*'
  - ./gradlew :app:assembleDebug
```

## Goal
Recommend measures the unit with a short fixed workload in the launcher's own UI on any supported Android version.

## Acceptance criteria
- [ ] A fixed workload (scripted scroll or page change) runs with progress and can be cancelled; cancel leaves the level unchanged (REQ-CORE-084).
- [ ] Frame durations come from the frame-timing API available from API 24, with no API that needs Android 12+ (REQ-CORE-084).
- [ ] Sample aggregation (percentiles, janky share) is pure and JVM-tested.
- [ ] The same collector feeds D-CORE-27 during normal use at a low sampling cost.

## Out of scope
Threshold values.

## Notes
needs-human: UI toolkit undecided (D-CORE-01). Emulator timings prove only the mechanism.

## D-CORE-29 [system] Calibrate Recommend thresholds and level contents on reference units

```agent-meta
id: D-CORE-29
spec: docs/specs/shell-performance-level.md
requirements: [REQ-CORE-082, REQ-CORE-085]
depends_on: [D-CORE-28, D-CORE-37]
area: system
size: M
risk: med
overnight: false
files_hint:
  - docs/specs/non-functional.md
  - app/src/main/**/shell/perf/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Recommend*'
```

## Goal
Low, Medium and High mean something measured: level contents and Recommend thresholds come from real units.

## Acceptance criteria
- [ ] Recommend and the cost of each registered capability are measured on every reference unit; numbers recorded by the tester (REQ-CORE-082).
- [ ] The architect sets registry minimum levels and thresholds from those numbers; provisional flags are cleared only for measured entries (REQ-CORE-082, REQ-CORE-085).
- [ ] Low meets every NFR-PERF budget on the weakest unit.

## Out of scope
New capabilities.

## Notes
needs-human: real head units and an architect decision recorded in `non-functional.md` NFR-PERF-010.

## D-CORE-30 [core] Render home slots with placeholders, missing-app state, recent slot and page control

```agent-meta
id: D-CORE-30
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-001, REQ-CORE-002, REQ-CORE-003, REQ-CORE-006, REQ-CORE-007, REQ-CORE-009]
depends_on: [D-CORE-01, D-CORE-06, D-CORE-08]
area: core
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/shell/home/**
  - app/src/test/**/shell/home/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*HomeScreen*'
  - ./gradlew :app:assembleDebug
```

## Goal
Home shows the driver's shortcuts in stable positions, one tap from each app, and nothing jumps when slower content arrives.

## Acceptance criteria
- [ ] One tap starts the target app (REQ-CORE-001).
- [ ] Pending slots show a final-size placeholder; no slot moves when content arrives (REQ-CORE-002).
- [ ] Missing slots are drawn unavailable and offer reassign or remove on tap (REQ-CORE-003).
- [ ] Automatic dock slot from D-CORE-08 (REQ-CORE-006); visible, tappable page control (REQ-CORE-007); UI scale applies (REQ-CORE-009).

## Out of scope
First-frame start path (REQ-SYS-001), default-home notice (REQ-SYS-010), widget content, edit mode (D-CORE-31).

## Notes
needs-human: UI toolkit undecided (D-CORE-01); needs the designer's home screen and tokens. Coordinate with the system-domain issue for REQ-SYS-001, which owns the start path into this screen.

## D-CORE-31 [core] Edit the home layout in place, parked only

```agent-meta
id: D-CORE-31
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-020, REQ-CORE-021, REQ-CORE-022, REQ-CORE-023]
depends_on: [D-CORE-04, D-CORE-10, D-CORE-30]
area: core
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/shell/home/edit/**
  - app/src/test/**/shell/home/edit/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*HomeEdit*'
  - ./gradlew :app:assembleDebug
```

## Goal
The owner arranges home where they see it, while parked, and a bump on the road never changes the layout.

## Acceptance criteria
- [ ] Visible Edit control and long-press both enter edit mode; add, replace, remove, reorder; Done commits through D-CORE-04; Cancel restores exactly (REQ-CORE-020, REQ-CORE-023).
- [ ] Outside edit mode no gesture changes the stored layout (REQ-CORE-021).
- [ ] When the gate blocks editing, the Edit control is dimmed with the parked message; a block during edit closes edit mode keeping completed edits (REQ-CORE-022).

## Out of scope
Widget picker (widget domain, D-PLUG-16 and D-PLUG-28).

## Notes
needs-human: UI toolkit undecided (D-CORE-01).

## D-CORE-32 [core] Show the app drawer with search, hidden apps and frequent strip

```agent-meta
id: D-CORE-32
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-030, REQ-CORE-031, REQ-CORE-032, REQ-CORE-033]
depends_on: [D-CORE-01, D-CORE-05, D-CORE-09, D-CORE-10]
area: core
size: M
risk: low
overnight: false
files_hint:
  - app/src/main/**/shell/drawer/**
  - app/src/test/**/shell/drawer/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Drawer*'
  - ./gradlew :app:assembleDebug
```

## Goal
Every app on the unit, vendor apps included, is one tap from home and findable by search while parked.

## Acceptance criteria
- [ ] Drawer opens from home with one tap and lists the catalog, updating live on package changes (REQ-CORE-030).
- [ ] Search filters per keystroke; when the gate blocks search the field is hidden or disabled and the list stays usable (REQ-CORE-031).
- [ ] Long-press offers hide; a hidden-apps list allows unhide (REQ-CORE-032).
- [ ] Frequent strip from D-CORE-08, one row (REQ-CORE-033).

## Out of scope
App shortcuts menu (D-CORE-33).

## Notes
needs-human: UI toolkit undecided (D-CORE-01).

## D-CORE-33 [core] List and pin app-published shortcuts

```agent-meta
id: D-CORE-33
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-034]
depends_on: [D-CORE-30, D-CORE-32]
area: core
size: S
risk: low
overnight: false
files_hint:
  - app/src/main/**/shell/shortcuts/**
  - app/src/test/**/shell/shortcuts/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*AppShortcut*'
  - ./gradlew :app:assembleDebug
```

## Goal
The driver can put an app's own shortcut (for example a playlist or a saved destination) on home.

## Acceptance criteria
- [ ] Long-press on an app lists its published shortcuts when the launcher is default home and the platform allows it (REQ-CORE-034).
- [ ] A listed shortcut can be pinned to a slot and launches its target (REQ-CORE-034).
- [ ] When shortcuts are unavailable (not default home, Go configuration), the menu shows only launcher actions and no error (REQ-CORE-034).

## Out of scope
Pin requests from other apps (REQ-CORE-035, COULD, not scheduled). Plugin shortcut providers (D-PLUG-29).

## Notes
needs-human: UI toolkit undecided (D-CORE-01).

## D-CORE-34 [core] Build the first-run setup screens

```agent-meta
id: D-CORE-34
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-040, REQ-CORE-041, REQ-CORE-042, REQ-CORE-044, REQ-CORE-045, REQ-CORE-046, REQ-CORE-049, REQ-CORE-054]
depends_on: [D-CORE-01, D-CORE-07, D-CORE-10, D-CORE-13, D-CORE-14]
area: core
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/shell/setup/**
  - app/src/test/**/shell/setup/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Setup*'
  - ./gradlew :app:assembleDebug
```

## Goal
A first-time owner or installer gets the launcher working in a few parked minutes, understands each permission, and can skip anything.

## Acceptance criteria
- [ ] Screens for each D-CORE-13 step, each skippable (REQ-CORE-040).
- [ ] An explanation before each system prompt, generated from the feature registry; no prompt for disabled features (REQ-CORE-041).
- [ ] Default-home step runs the REQ-SYS-011 fix route, reports the result, and never touches the stock launcher (REQ-CORE-042).
- [ ] Navigation and media app pickers seed home through D-CORE-07 (REQ-CORE-044).
- [ ] Notification-access step shows the D-CORE-12 case and next step (REQ-CORE-045); unit step shows the D-CORE-14 summary (REQ-CORE-046).
- [ ] Fresh install with location denied completes setup without the passenger override (REQ-CORE-054).
- [ ] Works on an emulator image without Play services and with networking off (REQ-CORE-049).

## Out of scope
Recommend screen (D-CORE-37, reused here as the last step).

## Notes
needs-human: UI toolkit undecided (D-CORE-01); needs designer screens. Needs the system-domain default-home route issue (REQ-SYS-011) at synthesis.

## D-CORE-35 [core] Build settings screens with search and the status list

```agent-meta
id: D-CORE-35
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-050, REQ-CORE-051, REQ-CORE-052, REQ-CORE-053, REQ-CORE-036]
depends_on: [D-CORE-01, D-CORE-10, D-CORE-11, D-CORE-12]
area: core
size: M
risk: low
overnight: false
files_hint:
  - app/src/main/**/shell/settings/**
  - app/src/test/**/shell/settings/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SettingsScreen*'
  - ./gradlew :app:assembleDebug
```

## Goal
The owner finds and changes any setting in a few taps while parked, and sees at once what is not working and why.

## Acceptance criteria
- [ ] Screens are generated from the registry; no entry deeper than two levels; explanations in place (REQ-CORE-050).
- [ ] Search opens the matching setting directly (REQ-CORE-051).
- [ ] Settings follow the gate: blocked controls dimmed with the message; a block closes settings keeping saved values (REQ-CORE-052).
- [ ] Status list at the top from D-CORE-12 (REQ-CORE-053).
- [ ] "Clear launch history" action (REQ-CORE-036).

## Out of scope
Unit check screen (REQ-SYS-230), backup screens (D-CORE-36), performance screens (D-CORE-37).

## Notes
needs-human: UI toolkit undecided (D-CORE-01).

## D-CORE-36 [system] Build backup, restore, snapshot and share screens

```agent-meta
id: D-CORE-36
spec: docs/specs/shell-backup-and-sharing.md
requirements: [REQ-CORE-060, REQ-CORE-061, REQ-CORE-065, REQ-CORE-066, REQ-CORE-067, REQ-CORE-068]
depends_on: [D-CORE-18, D-CORE-20, D-CORE-21, D-CORE-22, D-CORE-35]
area: system
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/shell/backup/ui/**
  - app/src/test/**/shell/backup/ui/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*BackupScreen*'
  - ./gradlew :app:assembleDebug
```

## Goal
While parked, the owner saves the configuration to a USB stick and restores it on this or another unit in a few taps.

## Acceptance criteria
- [ ] Export a full backup or a share file through the system file picker; no broad storage permission in the manifest (REQ-CORE-060, REQ-CORE-066).
- [ ] Import shows the D-CORE-18 preview, including reflow overflow and missing apps; confirm applies (REQ-CORE-061).
- [ ] Snapshot list with restore (REQ-CORE-065).
- [ ] Controls follow the gate (REQ-CORE-067).
- [ ] No network or account used (REQ-CORE-068).
- [ ] A stick that is not yet mounted gives a retry path, not a crash.

## Out of scope
Fallback when no file picker exists (pending D-CORE-23).

## Notes
needs-human: UI toolkit undecided (D-CORE-01, reached through D-CORE-35).

## D-CORE-37 [system] Build the performance level and Recommend screens

```agent-meta
id: D-CORE-37
spec: docs/specs/shell-performance-level.md
requirements: [REQ-CORE-080, REQ-CORE-083, REQ-CORE-084, REQ-CORE-089, REQ-CORE-048]
depends_on: [D-CORE-16, D-CORE-25, D-CORE-28, D-CORE-35]
area: system
size: S
risk: low
overnight: false
files_hint:
  - app/src/main/**/shell/perf/ui/**
  - app/src/test/**/shell/perf/ui/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*PerformanceScreen*'
  - ./gradlew :app:assembleDebug
```

## Goal
The owner picks Low, Medium or High, or presses Recommend and accepts or dismisses a proposal, while parked.

## Acceptance criteria
- [ ] Three-level control and reduce-motion switch; changes apply live (REQ-CORE-080, REQ-CORE-083).
- [ ] Recommend shows progress, can be cancelled, shows proposal and reason, applies only on accept; the run is stored for the unit check report (REQ-CORE-084).
- [ ] Controls follow the gate; the current level stays visible (REQ-CORE-089).
- [ ] The same Recommend screen is the last setup step (REQ-CORE-048).

## Out of scope
Threshold calibration (D-CORE-29).

## Notes
needs-human: UI toolkit undecided (D-CORE-01).

## D-CORE-38 [core] Check every layout template on head-unit emulator profiles

```agent-meta
id: D-CORE-38
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-005, REQ-CORE-008]
depends_on: [D-CORE-07, D-CORE-30]
area: core
size: S
risk: low
overnight: false
files_hint:
  - app/src/androidTest/**/shell/**
  - docs/specs/test-plans/**
verify:
  - ./gradlew :app:connectedDebugAndroidTest
```

## Goal
The seeded home fits 1024x600, 1280x720, 1920x720 and 1280x480 screens with no clipped label and no undersized or overlapping target, for both driver sides.

## Acceptance criteria
- [ ] Emulator profiles for the four sizes are defined in the test plan (REQ-CORE-005).
- [ ] Automated hit-area check: every clickable node is at least the NFR-UX-004 minimum and no two overlap, for left and right driver side (REQ-CORE-005, REQ-CORE-008).
- [ ] Screenshots stored as test artifacts.

## Out of scope
Physical size check on real units (tester head-unit checklist, `driver-ux-and-safety.md` DS-02).

## Notes
needs-human: UI toolkit undecided (D-CORE-01); head-unit emulator profiles are not defined yet (`_gap-check.md`, testing without hardware), and CI runs unit tests only (`docs/workflow/ci-cd.md`), so this needs a local emulator or a CI emulator job decided by the architect.
