# Draft backlog: media, phone, navigation, voice

Status: draft, 2026-11-30. Owner: analyst. Source specs:
- `docs/specs/media-phone-navigation.md` (MEDIA 001-024)
- `docs/specs/media-phone-navigation-calls-voice.md` (MEDIA 040-047)
- `docs/specs/media-phone-navigation-guidance.md` (NAV 001-021)

Conventions for the synthesis step that turns these drafts into GitHub issues:
- Each `## D-MEDIA-NN` heading is one issue. Its title is the text after the id. The `##` sections that follow it, up to the next `## D-` heading, are the issue body sections of `docs/workflow/issue-schema.md`.
- `depends_on` lists draft ids; the synthesis step replaces them with issue numbers.
- Every issue's `requirements` come only from the file named in its `spec`.
- Verify commands assume one Gradle module `:app` with unit tests (JVM and Robolectric) in `testDebugUnitTest`, as in `docs/workflow/issue-schema.md`. If the architect chooses another module layout, remap the module path; the test filters stay.
- Cross-domain dependencies use the sibling draft ids in `docs/backlog/drafts/shell.md` (D-CORE-01 UI toolkit, D-CORE-07 vendor table and seeding, D-CORE-12 feature permission and capability status) and `docs/backlog/drafts/system.md` (D-SYS-06 state store, D-SYS-08 re-check on visible, D-SYS-12 resume decision, D-SYS-23 driving state, D-SYS-24 setup-action policy, D-SYS-25 split-screen stability, D-SYS-26 unit capability report). The repository bootstrap (issue #1, `docs/workflow/implementation-workflow.md` section 14) precedes everything and is not listed.
- `overnight: true` is set only for logic testable against fakes with no new library, no manifest or permission change, no UI rendering and no design input.
- D-MEDIA-03 and D-MEDIA-11 are intentionally unused: the access-state model belongs to REQ-CORE-045 and draft D-CORE-12; the audio guard belongs to REQ-SYS-030 and draft D-SYS-19.
- Requested change in another domain: the vehicle draft D-VEH-45 should depend on D-MEDIA-21 and send wheel commands through its entry point (see the main spec, open question 10).

Overnight-eligible and runnable once their in-domain and cross-domain dependencies close: D-MEDIA-02, 05, 06, 07, 08, 09, 10, 13, 14, 16, 18, 21, 22, 23, 26, 28, 30, 34.
Overnight-eligible but blocked behind a needs-human spike, so not expected in the first night: D-MEDIA-24 (behind 19), 25 (behind 20), 31 (behind 29).
Needs a human: D-MEDIA-01, 04, 12, 15, 17, 19, 20, 27, 29, 32, 33, 35.

## D-MEDIA-01 [media] Decide the media access path, module boundary and fake-session test approach in an ADR

```agent-meta
id: D-MEDIA-01
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-001, REQ-MEDIA-013]
depends_on: []
area: media
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/adr/**
verify:
  - grep -rq "D-MEDIA-01" docs/specs/adr
```

## Goal
The architect records how the launcher reaches media sessions (notification listener), where the media code lives, and how tests fake media sessions, so the logic issues below can run unattended.

## Acceptance criteria
- [ ] An ADR in `docs/specs/adr/` mentions `D-MEDIA-01` and states the media-session access path and the decision that accessibility is not used in this domain (REQ-MEDIA-001).
- [ ] The ADR names the fake-session approach: a launcher-owned interface over media sessions or framework shadows (REQ-MEDIA-013).
- [ ] The ADR names the package and module where media, phone, voice and guidance code live, so `files_hint` globs can be fixed.

## Out of scope
Code. UI toolkit choice (D-CORE-01). Storage mechanism (D-SYS-01).

## Notes
needs-human: an ADR must be accepted by a human before dependent issues run. Proposed decisions to confirm are listed in `docs/specs/media-phone-navigation.md`, "Proposed product decisions".

## D-MEDIA-02 [media] Add the fake media-session test kit and the seven regression scenarios

```agent-meta
id: D-MEDIA-02
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-013]
depends_on: [D-MEDIA-01]
area: media
size: M
risk: low
overnight: true
files_hint:
  - app/src/test/**/media/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*MediaRegression*'
```

## Goal
A reusable fake media-session kit lets every later media issue prove it does not regress known player behaviours.

## Acceptance criteria
- [ ] A fake session can publish or omit metadata, art, position, and each transport action, and can be destroyed and recreated (REQ-MEDIA-013).
- [ ] Seven named scenarios exist: no metadata, no art, no seek support, session destroyed and recreated, two players at once, player switch mid-track, listener disconnected and rebound (REQ-MEDIA-013).
- [ ] Scenarios that depend on later issues are present and assert only what exists; none is skipped or disabled.
- [ ] The test class name contains `MediaRegression` so the verify filter selects it.

## Out of scope
Production media code beyond interfaces the kit needs.

## Notes
Approach per the D-MEDIA-01 ADR. Later issues extend these scenarios rather than adding parallel fakes.

## D-MEDIA-04 [media] Register the notification listener and re-check access on resume and disconnect

```agent-meta
id: D-MEDIA-04
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-001, REQ-MEDIA-002]
depends_on: [D-MEDIA-01, D-CORE-12, D-SYS-08]
area: media
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/AndroidManifest.xml
  - app/src/main/**/media/access/**
  - app/src/test/**/media/access/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*NotificationListener*'
  - ./gradlew :app:assembleDebug
```

## Goal
The launcher holds notification access, notices when it is lost, and recovers from listener disconnects without the user doing anything.

## Acceptance criteria
- [ ] The listener service is declared and reports its enabled and connected state to the D-CORE-12 feature-status resolver (REQ-MEDIA-001).
- [ ] The re-check is registered with the D-SYS-08 coordinator, so it runs after the first frame on every visible event (REQ-MEDIA-002).
- [ ] Revoking access while backgrounded and then resuming moves the state to "not granted" within 1 s of resume in a Robolectric test (REQ-MEDIA-002).
- [ ] A simulated disconnect triggers exactly one rebind request (REQ-MEDIA-002).

## Out of scope
Notification classification (D-MEDIA-26, D-MEDIA-30). Card UI.

## Notes
needs-human: adds an exported, permission-protected service to the manifest; security-reviewer pass required. Listener behaviour: android-platform-headunits.md 6.5.

## D-MEDIA-05 [media] Select the controlled session and keep last-known state across player death

```agent-meta
id: D-MEDIA-05
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-005, REQ-MEDIA-007]
depends_on: [D-MEDIA-01, D-MEDIA-02]
area: media
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/**/media/session/**
  - app/src/test/**/media/session/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SessionSelection*'
  - ./gradlew :app:testDebugUnitTest --tests '*MediaRegression*'
```

## Goal
The card always controls the player the driver expects, and still shows the last track when the player was killed during sleep.

## Acceptance criteria
- [ ] Selection rule: pinned player first, then the playing session, then the session that played most recently (REQ-MEDIA-005).
- [ ] The most-recent choice is an input/output value that the persistence issue can save and restore; a test restores it after a simulated restart (REQ-MEDIA-005).
- [ ] When the selected session is destroyed, the state keeps title, artist and art reference and marks the player as not running (REQ-MEDIA-007).
- [ ] In "not running", the play action resolves to a launch of the player's package (REQ-MEDIA-007).
- [ ] The "session destroyed and recreated" and "two players at once" regression scenarios pass.

## Out of scope
Disk persistence (D-MEDIA-06). Pin UI (D-MEDIA-13).

## Notes
Evidence: user-pain-points.md rank 1; agama.md section 3.

## D-MEDIA-06 [media] Persist last-known media state and render it before the listener connects

```agent-meta
id: D-MEDIA-06
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-008]
depends_on: [D-MEDIA-05, D-SYS-06]
area: media
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/media/session/**
  - app/src/test/**/media/session/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*LastKnownMedia*'
```

## Goal
After a cold start or a wake into a fresh process, the card shows the last track at once instead of an empty box.

## Acceptance criteria
- [ ] Last-known state is written off the main thread when it changes and read off the main thread at start (REQ-MEDIA-008).
- [ ] With a listener that never connects, the state exposed to the card at start equals the persisted state (REQ-MEDIA-008).
- [ ] A corrupt or missing store yields an empty state, not a crash (REQ-MEDIA-008).

## Out of scope
First-frame measurement on hardware (tester, NFR-PERF-001).

## Notes
Use the launcher state store from D-SYS-06 (atomic writes, last-good copy). Do not add a library in this issue.

## D-MEDIA-07 [media] Build the now-playing card state presenter

```agent-meta
id: D-MEDIA-07
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-001, REQ-MEDIA-003, REQ-MEDIA-004]
depends_on: [D-CORE-12, D-MEDIA-05]
area: media
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/**/media/card/**
  - app/src/test/**/media/card/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*NowPlayingPresenter*'
  - ./gradlew :app:testDebugUnitTest --tests '*MediaRegression*'
```

## Goal
One toolkit-neutral UI state decides what the card shows in every case, so the rendering issue only draws it.

## Acceptance criteria
- [ ] Buttons in the UI state are exactly the actions the session advertises (REQ-MEDIA-003).
- [ ] No art gives the app-icon fallback; no title gives the app name; no metadata still gives a non-empty line (REQ-MEDIA-004).
- [ ] Each non-granted notification-access case from the D-CORE-12 resolver gives its own message and action in the UI state; the presenter does not derive the case itself (REQ-MEDIA-001).
- [ ] The "no metadata" and "no art" regression scenarios pass.

## Out of scope
Rendering (D-MEDIA-12). Progress and seek (D-MEDIA-09).

## Notes
UI state must not reference any toolkit type.

## D-MEDIA-08 [media] Send transport commands to the displayed session and reflect the reported state

```agent-meta
id: D-MEDIA-08
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-009]
depends_on: [D-MEDIA-02, D-MEDIA-05]
area: media
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/media/session/**
  - app/src/test/**/media/session/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*TransportDispatch*'
```

## Goal
A tap on play, next or previous always reaches the player the card shows and never another one.

## Acceptance criteria
- [ ] One tap sends exactly one command to the displayed session (REQ-MEDIA-009).
- [ ] With two sessions, the non-displayed one receives no command (REQ-MEDIA-009).
- [ ] The UI state updates only from the session's reported state, including when the report arrives 200 ms later (REQ-MEDIA-009).

## Out of scope
Touch-feedback timing on hardware (tester, NFR-PERF-003).

## Notes
StradaOS bug "media player controls doing nothing" (other-launchers-and-oem-uis.md section 2) is the failure this prevents.

## D-MEDIA-09 [media] Throttle progress and allow seek only while parked

```agent-meta
id: D-MEDIA-09
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-010]
depends_on: [D-MEDIA-07, D-SYS-23]
area: media
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/media/card/**
  - app/src/test/**/media/card/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*ProgressSeek*'
```

## Goal
Progress is visible without animating faster than once a second, and seeking is not offered while moving.

## Acceptance criteria
- [ ] Progress values in the UI state change at most once per second over a 10 s window (REQ-MEDIA-010).
- [ ] Seek is enabled only when the session supports it and the driving state is parked; moving disables it (REQ-MEDIA-010).

## Out of scope
The driving-state provider itself (D-SYS-23).

## Notes
Consume the D-SYS-23 driving state through its interface, with a fake in tests.

## D-MEDIA-10 [media] Load album art off the main thread, downscaled and cached

```agent-meta
id: D-MEDIA-10
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-012]
depends_on: [D-MEDIA-01]
area: media
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/media/art/**
  - app/src/test/**/media/art/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*AlbumArt*'
```

## Goal
Album art never stalls home or blows the memory budget on a 1 GB unit.

## Acceptance criteria
- [ ] A 3000x3000 source yields a bitmap no larger than the requested card size (REQ-MEDIA-012).
- [ ] Decoding runs off the main thread (REQ-MEDIA-012).
- [ ] The cache never exceeds its configured entry count (REQ-MEDIA-012).

## Out of scope
Performance-level behaviour (decided after measurement, NFR-PERF-010). No image-loading library.

## Notes
Plain platform decoding only; a library needs its own ADR.

## D-MEDIA-12 [media] Render the now-playing card and player picker from the presenter state

```agent-meta
id: D-MEDIA-12
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-003, REQ-MEDIA-004, REQ-MEDIA-006, REQ-MEDIA-008]
depends_on: [D-MEDIA-07, D-MEDIA-13, D-CORE-01]
area: media
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/media/card/**
  - app/src/main/res/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*NowPlayingCard*'
  - ./gradlew :app:assembleDebug
```

## Goal
The driver sees the card on home with large controls and a visible player-picker control.

## Acceptance criteria
- [ ] The card draws every presenter state from D-MEDIA-07, including the four access states (REQ-MEDIA-003, REQ-MEDIA-004).
- [ ] The player picker opens from a visible control, not a long-press (REQ-MEDIA-006).
- [ ] The first frame shows persisted state without waiting for the listener (REQ-MEDIA-008).

## Out of scope
Home layout placement.

## Notes
needs-human: needs the UI-toolkit decision (D-CORE-01), the designer's now-playing screen and tokens, and the resolution of the touch-target contradiction (48 dp vs 76 dp, `_gap-check.md`).

## D-MEDIA-13 [media] Pin a player and list picker candidates

```agent-meta
id: D-MEDIA-13
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-006]
depends_on: [D-MEDIA-05, D-MEDIA-14]
area: media
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/media/session/**
  - app/src/test/**/media/session/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*PlayerPicker*'
```

## Goal
The driver can choose which player the card controls, including the radio and Bluetooth apps.

## Acceptance criteria
- [ ] Candidates are apps with a current session plus resolved Radio and Bluetooth-music slots, without duplicates (REQ-MEDIA-006).
- [ ] Choosing a candidate pins it; unpinning returns to the automatic rule (REQ-MEDIA-006).

## Out of scope
Picker rendering (D-MEDIA-12).

## Notes
None.

## D-MEDIA-14 [media] Resolve the Radio, Bluetooth-music and Bluetooth-phone slots from the shared vendor table

```agent-meta
id: D-MEDIA-14
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-020, REQ-MEDIA-021]
depends_on: [D-MEDIA-01, D-CORE-07]
area: media
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/media/slots/**
  - app/src/test/**/media/slots/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SourceSlot*'
```

## Goal
Switching to this launcher does not cost the driver the radio or the Bluetooth apps.

## Acceptance criteria
- [ ] Resolution order: user assignment, then installed package from the shared vendor table, then unresolved (REQ-MEDIA-020).
- [ ] The resolver reads the D-CORE-07 table format; tests use fixture entries; an entry without an evidence label or source is rejected (REQ-MEDIA-021).
- [ ] An unresolved slot is reported as unresolved, never as an exception (REQ-MEDIA-020).

## Out of scope
The assignment picker (D-MEDIA-15). Adding real package names to the table (open question 8 in the spec).

## Notes
Use fake installed-package sets; no package-visibility change in this issue. Missing-target handling after resolution is D-CORE-06.

## D-MEDIA-15 [media] Let the user assign slots to vendor apps without a launcher entry

```agent-meta
id: D-MEDIA-15
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-022]
depends_on: [D-MEDIA-14, D-SYS-24]
area: media
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/AndroidManifest.xml
  - app/src/main/**/media/slots/**
  - app/src/test/**/media/slots/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SlotAssignment*'
```

## Goal
Stock radio and Bluetooth apps that do not appear in the app list can still be assigned and launched.

## Acceptance criteria
- [ ] A fake package with an exported activity and no launcher entry is listed and launchable (REQ-MEDIA-022).
- [ ] The picker is registered as a setup action in the D-SYS-24 policy and does not open when the policy blocks setup (REQ-MEDIA-022).

## Out of scope
Picker visuals.

## Notes
needs-human: package visibility (per-package query declarations or a broad query permission) is an architect and security-reviewer decision with store-policy cost (agama.md Risks). Hardware confirmation belongs to D-MEDIA-27.

## D-MEDIA-16 [media] Present the radio and Bluetooth-music cards in session or shortcut mode

```agent-meta
id: D-MEDIA-16
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-023, REQ-MEDIA-024]
depends_on: [D-MEDIA-07, D-MEDIA-14]
area: media
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/media/card/**
  - app/src/test/**/media/card/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SourceCard*'
```

## Goal
The radio card shows the station when the vendor app exposes it and is an honest shortcut when it does not.

## Acceptance criteria
- [ ] With a fake radio session, the state shows station text and only the advertised actions (REQ-MEDIA-023).
- [ ] Without a session, the state is a labelled shortcut with one open action and no transport buttons (REQ-MEDIA-023).
- [ ] The Bluetooth-music slot follows the same two modes (REQ-MEDIA-024).

## Out of scope
Direct tuner control (Tier 3).

## Notes
Whether stock apps publish sessions is checked in D-MEDIA-27.

## D-MEDIA-17 [media] Spike: transport-only fallback through media keys when session access is unavailable

```agent-meta
id: D-MEDIA-17
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-017]
depends_on: [D-MEDIA-01]
area: media
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/adr/**
verify:
  - grep -rq "D-MEDIA-17" docs/specs/adr
```

## Goal
Find out whether an unprivileged launcher can play, pause and skip on a unit where it cannot read media sessions.

## Acceptance criteria
- [ ] A short spike note in an ADR mentioning `D-MEDIA-17` records the mechanism tried, the result on an emulator, and the result on the reference unit (REQ-MEDIA-017).
- [ ] The note states whether REQ-MEDIA-017 stays COULD, is promoted, or is cut.

## Out of scope
Production code.

## Notes
needs-human: needs the reference unit, ideally one that reports low-RAM. The requirement is a hypothesis (radio-integrations.md section 13 only shows media keys used by a root-free FYT tool).

## D-MEDIA-18 [media] Supply "was playing at sleep" and execute the resume decision

```agent-meta
id: D-MEDIA-18
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-016]
depends_on: [D-MEDIA-05, D-MEDIA-06, D-SYS-12]
area: media
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/media/resume/**
  - app/src/test/**/media/resume/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*MediaResume*'
```

## Goal
When the driver has opted in, music they were listening to comes back after the unit wakes, and a paused player is never started.

## Acceptance criteria
- [ ] The media module reports "was playing at sleep" and the last player's package to the D-SYS-12 decision; a paused player reports false (REQ-MEDIA-016).
- [ ] A "resume" decision while "was playing" is false sends no launch and no play, whatever the decision says (REQ-MEDIA-016).
- [ ] On a "resume" decision with no live session, the module issues a launch of the player and then exactly one play command after the fake session appears (REQ-MEDIA-016).
- [ ] Two "resume" decisions in quick succession produce one play command (REQ-MEDIA-016).

## Out of scope
The opt-in setting, start-path classification and the decision itself (D-SYS-05, D-SYS-12). Hardware validation (D-MEDIA-27).

## Notes
The storage wait (about 10 s USB mount after wake on an ATOTO S8, user-pain-points.md rank 1) is handled by the system decision and autostart chain (REQ-SYS-022), not here.

## D-MEDIA-19 [media] Spike: find the call-state source and confirm the phone slot on the reference unit

```agent-meta
id: D-MEDIA-19
spec: docs/specs/media-phone-navigation-calls-voice.md
requirements: [REQ-MEDIA-040, REQ-MEDIA-041]
depends_on: [D-MEDIA-04]
area: media
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/adr/**
verify:
  - grep -rq "D-MEDIA-19" docs/specs/adr
```

## Goal
Learn whether the launcher can know that a call is ringing or active on the reference unit, and how.

## Acceptance criteria
- [ ] A spike note mentioning `D-MEDIA-19` records, for an incoming and an outgoing call with a paired phone: whether a standard call-state API reports it, whether the vendor Bluetooth app posts a notification (package, category, actions), and which package and activity the phone slot should open (REQ-MEDIA-040, REQ-MEDIA-041).
- [ ] The note states the call-state interface D-MEDIA-24 should implement, or that REQ-MEDIA-041 is cut for this unit family.

## Out of scope
Production code.

## Notes
needs-human: needs the reference unit and a paired phone. Research on phone is thin (`_gap-check.md`, "Phone and contacts").

## D-MEDIA-20 [media] Spike: identify voice-assistant handlers on the reference unit

```agent-meta
id: D-MEDIA-20
spec: docs/specs/media-phone-navigation-calls-voice.md
requirements: [REQ-MEDIA-043]
depends_on: []
area: media
size: S
risk: low
overnight: false
files_hint:
  - docs/specs/adr/**
verify:
  - grep -rq "D-MEDIA-20" docs/specs/adr
```

## Goal
Know which intents find a voice assistant on head units, including units without Google services.

## Acceptance criteria
- [ ] A spike note mentioning `D-MEDIA-20` lists the intents checked, which apps resolve on an emulator with and without Google services, and which resolve on the reference unit (REQ-MEDIA-043).

## Out of scope
Production code.

## Notes
needs-human: reference unit. Assistant availability was not researched (`_gap-check.md`, "Voice and assistants"); the researcher may close part of this first.

## D-MEDIA-21 [media] Route hardware media commands to the displayed session

```agent-meta
id: D-MEDIA-21
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-015]
depends_on: [D-MEDIA-08]
area: media
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/media/session/**
  - app/src/test/**/media/session/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*HardwareMediaCommand*'
```

## Goal
When the unit's keys reach the launcher, next and previous act on the player the driver sees.

## Acceptance criteria
- [ ] Play/pause, next and previous from a fake key source reach the displayed session and no other (REQ-MEDIA-015).

## Out of scope
Capturing keys from any vendor (HW-01).

## Notes
This issue provides the media command entry point; the vehicle domain's key pipeline (D-VEH-43 to D-VEH-45) calls it. Key delivery is unverified per family (PLAN.md open question 1a; spike D-VEH-49). Hardware check is in D-MEDIA-27.

## D-MEDIA-22 [media] Expose media facts to the unit check screen

```agent-meta
id: D-MEDIA-22
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-014]
depends_on: [D-CORE-12, D-MEDIA-14, D-SYS-26]
area: media
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/media/facts/**
  - app/src/test/**/media/facts/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*MediaFacts*'
```

## Goal
Each install can report what media integration works on that unit, so per-unit facts become hands-on records.

## Acceptance criteria
- [ ] The provider returns access state, low-RAM flag, packages with a session and their advertised actions, and slot results; a test checks every field against fakes (REQ-MEDIA-014).

## Out of scope
The unit check screen and report model (D-SYS-26, D-SYS-27).

## Notes
Provide facts in the D-SYS-26 report model's format.

## D-MEDIA-23 [media] Resolve the phone tile state and its launch target

```agent-meta
id: D-MEDIA-23
spec: docs/specs/media-phone-navigation-calls-voice.md
requirements: [REQ-MEDIA-040]
depends_on: [D-MEDIA-14]
area: media
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/phone/**
  - app/src/test/**/phone/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*PhoneTile*'
```

## Goal
The phone is one tap from home on any unit where the vendor Bluetooth app is found or assigned.

## Acceptance criteria
- [ ] Resolved slot: the tile state carries a launch target for that package (REQ-MEDIA-040).
- [ ] Unresolved slot: the tile state is dimmed with an assign action (REQ-MEDIA-040).

## Out of scope
Tile rendering (home domain). Call state.

## Notes
None.

## D-MEDIA-24 [media] Present the call strip from a call-state source

```agent-meta
id: D-MEDIA-24
spec: docs/specs/media-phone-navigation-calls-voice.md
requirements: [REQ-MEDIA-041, REQ-MEDIA-042]
depends_on: [D-MEDIA-19]
area: media
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/phone/**
  - app/src/test/**/phone/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*CallStrip*'
```

## Goal
A ringing or active call is visible on home in one line without hiding the next turn or the music controls.

## Acceptance criteria
- [ ] Ringing and active states from a fake source produce a strip state with caller and an "open call" action; idle removes it within 1 s (REQ-MEDIA-041).
- [ ] Answer and hang-up appear only when the source exposes them, and each sends one action (REQ-MEDIA-042).
- [ ] The strip state declares it must not overlap the guidance widget or transport buttons, as a layout constraint for the home domain (REQ-MEDIA-041).

## Out of scope
Overlay over other apps. Rendering.

## Notes
Implements the interface named by the D-MEDIA-19 spike. If the spike cuts REQ-MEDIA-041, close this issue.

## D-MEDIA-25 [media] Resolve the voice button target and the policy-gated chooser

```agent-meta
id: D-MEDIA-25
spec: docs/specs/media-phone-navigation-calls-voice.md
requirements: [REQ-MEDIA-043, REQ-MEDIA-044]
depends_on: [D-MEDIA-20, D-SYS-24]
area: media
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/voice/**
  - app/src/test/**/voice/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*VoiceTarget*'
```

## Goal
The voice button opens the driver's assistant, or is absent when the unit has none.

## Acceptance criteria
- [ ] With a fake handler the button state is visible with a launch target; with none it is hidden (REQ-MEDIA-043).
- [ ] The chooser lists all fake handlers, allows any installed app, persists the choice, and does not open when the D-SYS-24 policy blocks setup (REQ-MEDIA-044).

## Out of scope
Steering-wheel voice key (HW-01).

## Notes
Use the intents named in the D-MEDIA-20 spike note; do not choose intents in this issue.

## D-MEDIA-26 [media] Apply the notification policy: no mirrored content, own messages deferred while moving

```agent-meta
id: D-MEDIA-26
spec: docs/specs/media-phone-navigation-calls-voice.md
requirements: [REQ-MEDIA-045, REQ-MEDIA-046]
depends_on: [D-MEDIA-01, D-SYS-23]
area: media
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/notify/**
  - app/src/test/**/notify/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*NotificationPolicy*'
```

## Goal
The launcher adds nothing to read while driving.

## Acceptance criteria
- [ ] A classifier routes fake notifications: guidance from the chosen navigation app to the guidance pipeline, call state to the call pipeline, everything else to nowhere (REQ-MEDIA-045).
- [ ] The launcher's own messages in moving state produce only an indicator; switching to parked shows each full message once; no message has sound or scrolling (REQ-MEDIA-046).

## Out of scope
Interruption filter (REQ-MEDIA-047, COULD, not drafted). Listener registration (D-MEDIA-04).

## Notes
D-SYS-23 driving state through its interface, with a fake in tests.

## D-MEDIA-27 [media] Hands-on validation of media integration on the reference unit

```agent-meta
id: D-MEDIA-27
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-001, REQ-MEDIA-015, REQ-MEDIA-016, REQ-MEDIA-022, REQ-MEDIA-023, REQ-MEDIA-024]
depends_on: [D-MEDIA-12, D-MEDIA-15, D-MEDIA-16, D-MEDIA-18, D-MEDIA-21]
area: media
size: M
risk: med
overnight: false
files_hint:
  - docs/specs/test-plans/**
verify:
  - grep -rq "D-MEDIA-27" docs/specs/test-plans
```

## Goal
Turn the media assumptions into hands-on facts for the reference unit.

## Acceptance criteria
- [ ] Recorded: low-RAM flag and Android version, and the access state shown (REQ-MEDIA-001).
- [ ] Recorded: whether stock radio and Bluetooth apps publish sessions and with what metadata and actions (REQ-MEDIA-023, REQ-MEDIA-024).
- [ ] Recorded: whether stock apps can be assigned and launched (REQ-MEDIA-022).
- [ ] Recorded: whether hardware keys reach the launcher and control the displayed player (REQ-MEDIA-015).
- [ ] Recorded: resume-after-wake result for each wake outcome observed, and whether the unit already resumes by itself (REQ-MEDIA-016).

## Out of scope
Fixes. Findings go to the analyst and architect.

## Notes
needs-human: real head unit. Tester writes the checklist in `docs/specs/test-plans/` mentioning `D-MEDIA-27`; the user runs it.

## D-MEDIA-28 [nav] Choose the navigation app and open it without losing the route

```agent-meta
id: D-MEDIA-28
spec: docs/specs/media-phone-navigation-guidance.md
requirements: [REQ-NAV-001, REQ-NAV-002]
depends_on: [D-MEDIA-01, D-SYS-24]
area: nav
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/nav/**
  - app/src/test/**/nav/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*NavHandoff*'
```

## Goal
The driver's navigation app is one tap from home and comes back with its route.

## Acceptance criteria
- [ ] With a chosen fake package the tile state carries its launch target; with none it shows "choose navigation app" (REQ-NAV-001).
- [ ] Tapping the unset tile opens the REQ-CORE-044 chooser when the D-SYS-24 policy allows setup and not when it blocks setup (REQ-NAV-001).
- [ ] The launch intent uses the same flags as a normal launcher icon tap, asserted in a Robolectric test (REQ-NAV-002).

## Out of scope
The chooser itself and first-run flow (REQ-CORE-044, shell domain). The emulator route-preservation test (tester, acceptance source set).

## Notes
The emulator acceptance check in REQ-NAV-002 runs in the instrumented CI job, not in this issue's verify list.

## D-MEDIA-29 [nav] Spike: capture guidance notification fixtures from navigation apps

```agent-meta
id: D-MEDIA-29
spec: docs/specs/media-phone-navigation-guidance.md
requirements: [REQ-NAV-010, REQ-NAV-011]
depends_on: [D-MEDIA-04]
area: nav
size: M
risk: med
overnight: false
files_hint:
  - app/src/test/resources/nav-guidance/**
verify:
  - test -d app/src/test/resources/nav-guidance
```

## Goal
Get real examples of what navigation apps put in their guidance notifications, so extraction is built on data, not guesses.

## Acceptance criteria
- [ ] For each app in the agreed list, at least three guidance states (turn ahead, roundabout, arrival) and the "no guidance" state are recorded as fixture files with package, version, Android version, all text fields and the icon (REQ-NAV-010).
- [ ] Each fixture has the expected manoeuvre, distance and road written by the person who captured it (REQ-NAV-011).
- [ ] Apps that expose no usable guidance are listed as such.

## Out of scope
Parsing code.

## Notes
needs-human: needs real navigation apps driving a route (mock location on a device or a real drive) and the app list (guidance spec, open question 1). Remove personal location data from fixtures before commit.

## D-MEDIA-30 [nav] Model the guidance widget states, throttle and truncation

```agent-meta
id: D-MEDIA-30
spec: docs/specs/media-phone-navigation-guidance.md
requirements: [REQ-NAV-010, REQ-NAV-012, REQ-NAV-013, REQ-NAV-014, REQ-NAV-015]
depends_on: [D-CORE-12]
area: nav
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/**/nav/guidance/**
  - app/src/test/**/nav/guidance/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*GuidanceState*'
```

## Goal
The guidance widget always shows a state the driver can read in a glance, including when there is nothing to show.

## Acceptance criteria
- [ ] States: not connected, waiting for guidance, guiding, app does not provide guidance; transitions driven by a parsed-guidance input and the access state (REQ-NAV-010, REQ-NAV-012).
- [ ] Redraw-relevant updates are limited to one per second; text fields are single-line truncated (REQ-NAV-013).
- [ ] Removal of guidance leaves "guiding" within 2 s of simulated time; a tap in any state yields the navigation launch target (REQ-NAV-014).
- [ ] Guidance start and end emit "show guidance" and "restore" signals for the home area, suppressed when the setting is off (REQ-NAV-015).

## Out of scope
Extraction from notifications (D-MEDIA-31). Rendering (D-MEDIA-32).

## Notes
Parsed-guidance input is a plain data type defined here; D-MEDIA-31 produces it.

## D-MEDIA-31 [nav] Extract guidance with a versioned per-app rule set and a generic fallback

```agent-meta
id: D-MEDIA-31
spec: docs/specs/media-phone-navigation-guidance.md
requirements: [REQ-NAV-010, REQ-NAV-011]
depends_on: [D-MEDIA-29, D-MEDIA-30]
area: nav
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/**/nav/guidance/**
  - app/src/main/assets/**
  - app/src/test/**/nav/guidance/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*GuidanceExtraction*'
```

## Goal
Next-turn data comes from the navigation app's notification, and a format change is fixed by a rule update.

## Acceptance criteria
- [ ] Every fixture from D-MEDIA-29 yields its expected manoeuvre, distance and road (REQ-NAV-010).
- [ ] Rules are a versioned data file separate from code; a test shows a rule-only change fixing a deliberately broken fixture (REQ-NAV-011).
- [ ] An app without a rule goes through the generic rule or is reported as "does not provide guidance" (REQ-NAV-011).

## Out of scope
New fixtures. Rendering.

## Notes
Do not invent notification formats; use only D-MEDIA-29 fixtures.

## D-MEDIA-32 [nav] Render the guidance widget

```agent-meta
id: D-MEDIA-32
spec: docs/specs/media-phone-navigation-guidance.md
requirements: [REQ-NAV-010, REQ-NAV-012, REQ-NAV-013]
depends_on: [D-MEDIA-30, D-CORE-01]
area: nav
size: S
risk: low
overnight: false
files_hint:
  - app/src/main/**/nav/guidance/**
  - app/src/main/res/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*GuidanceWidget*'
  - ./gradlew :app:assembleDebug
```

## Goal
The next turn is readable at a glance on home.

## Acceptance criteria
- [ ] Every state from D-MEDIA-30 renders (REQ-NAV-010, REQ-NAV-012).
- [ ] Long road names render on one truncated line with no scrolling (REQ-NAV-013).

## Out of scope
Home layout placement.

## Notes
needs-human: needs the UI-toolkit decision (D-CORE-01) and the designer's guidance-widget screen and tokens.

## D-MEDIA-33 [nav] Make the home layout usable as a split-screen pane

```agent-meta
id: D-MEDIA-33
spec: docs/specs/media-phone-navigation-guidance.md
requirements: [REQ-NAV-020]
depends_on: [D-MEDIA-12, D-MEDIA-32, D-CORE-01, D-SYS-25]
area: nav
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/home/**
  - app/src/main/res/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SplitPaneLayout*'
```

## Goal
When the unit puts home beside the navigation app, the driver still has music controls and the next turn.

## Acceptance criteria
- [ ] At 1/2 and 1/3 of 1024x600 and 1920x720 widths, transport buttons and the guidance widget are fully visible with no overlapping targets (REQ-NAV-020).

## Out of scope
Starting split screen (D-MEDIA-34). Resize stability and loop prevention (D-SYS-25, REQ-SYS-130).

## Notes
needs-human: needs the designer's compact layout and the UI-toolkit decision (D-CORE-01); overlaps the home domain's files.

## D-MEDIA-34 [nav] Gate "open navigation beside" behind a per-unit capability check

```agent-meta
id: D-MEDIA-34
spec: docs/specs/media-phone-navigation-guidance.md
requirements: [REQ-NAV-021]
depends_on: [D-MEDIA-28]
area: nav
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/nav/split/**
  - app/src/test/**/nav/split/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*AdjacentLaunchCapability*'
```

## Goal
The split-view action appears only on units where it works.

## Acceptance criteria
- [ ] A failed first check hides the action and persists the result; "test again" clears it (REQ-NAV-021).
- [ ] A successful check keeps the action visible (REQ-NAV-021).

## Out of scope
The real multi-window check on hardware (D-MEDIA-35).

## Notes
The check result is an input from a fake in tests; how the check is performed on a device is the architect's choice. The generic gate (multi-window reported, not low-RAM or Go) is REQ-SYS-131 in the system domain, which has no draft issue yet; this issue only adds the per-unit first-use result on top of it. If the system domain drafts that gate, add its id to `depends_on`.

## D-MEDIA-35 [nav] Hands-on validation of navigation handoff, guidance and split view

```agent-meta
id: D-MEDIA-35
spec: docs/specs/media-phone-navigation-guidance.md
requirements: [REQ-NAV-002, REQ-NAV-010, REQ-NAV-021]
depends_on: [D-MEDIA-31, D-MEDIA-33, D-MEDIA-34]
area: nav
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/test-plans/**
verify:
  - grep -rq "D-MEDIA-35" docs/specs/test-plans
```

## Goal
Confirm on the reference unit that the route survives the handoff, guidance appears, and split view works or is hidden.

## Acceptance criteria
- [ ] Recorded: route preserved after home and tile tap (REQ-NAV-002).
- [ ] Recorded: guidance widget output for each navigation app installed on the unit (REQ-NAV-010).
- [ ] Recorded: adjacent-launch result and Android version (REQ-NAV-021).

## Out of scope
Fixes.

## Notes
needs-human: real head unit. Tester writes the checklist mentioning `D-MEDIA-35`; the user runs it.
