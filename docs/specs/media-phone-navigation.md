# Media: now playing, transport, sources and radio

Status: draft   (transitions and owners: see PLAN.md)
Catalog ref: MED-01 (now-playing widget), MED-02 and MED-03 (cut or moved, see last section); proposed new rows MED-06, MED-07, MED-08, MED-09 and NAV-04 (see "Proposed catalog changes")
Hardware: none for the core card. Radio and Bluetooth-music cards depend on the unit's vendor apps (Tier 2, see below). Resume-after-wake and hardware-key routing need a real head unit; device classes are named per requirement.

Related spec files in this domain:
- `docs/specs/media-phone-navigation-calls-voice.md` (Bluetooth phone, call strip, voice entry, notification policy while driving; prefix MEDIA from 040).
- `docs/specs/media-phone-navigation-guidance.md` (navigation app handoff, guidance mini widget, split view; prefix NAV).
- Draft backlog: `docs/backlog/drafts/media-phone-nav.md`.

## Goal

The driver sees what is playing and controls it with one tap from home, whatever app produces the audio: a streaming app, a USB player, the vendor radio app or the vendor Bluetooth-music app. The card must keep working when players are killed during sleep, restarted, or updated, and it must say plainly why it cannot work when the unit does not allow it. Glanceable while driving, set up while parked.

## Integration tiers used in this spec

Taken from `docs/research/radio-integrations.md` ("Integration tiers used below"):
- Tier 1: standard Android API, no per-unit knowledge.
- Tier 2: the vendor app as a black box, started by package name or controlled through its media session.
- Tier 3: vendor-private access (MCU, system UID, root). Not in this spec; belongs to hardware-adapter plugins (NFR-EXT-008).

## Constraint that shapes this spec

An unprivileged launcher reads and controls other apps' media sessions only through an enabled notification listener (`docs/research/android-platform-headunits.md` 6.1, official). That path is closed on low-RAM devices running Android 10 or lower (6.2, official) and sits behind "Allow restricted settings" for sideloaded apps on Android 13 and later (6.6 official, 6.7 web excerpt). The budget profile in `non-functional.md` (about 1 GB, Android 9, unverified) is exactly the exposed combination. Whether real target units report low-RAM is unknown (`_gap-check.md`, android-platform gap 4). Every requirement below therefore defines what happens when access is unavailable.

## Driving state

Requirements that differ between parked and moving use the launcher's single driving state (REQ-SYS-120 in `docs/specs/boot-resume-and-system-behavior-display-and-driving.md`), consumed through an interface. In this domain "moving" means the Moving state, plus Unknown when the global Unknown setting (REQ-SYS-121) maps Unknown to Moving. This domain supports the recommendation in that file to default Unknown to Moving: the only things withheld here are seek-by-drag and choosers, so a wrong "moving" costs little, while a wrong "parked" allows a precise drag while driving (`docs/research/driver-ux-and-safety.md` DS-24, DS-52).

Related system requirements this domain relies on and does not repeat: REQ-SYS-001 (first frame from persisted state), REQ-SYS-003 (re-check dependent services when home becomes visible), REQ-SYS-023 (resume-audio decision), REQ-SYS-030 (the launcher never requests audio focus, plays sound or holds the record-audio permission), REQ-SYS-130 and REQ-SYS-131 (split-screen stability and "open beside"), REQ-CORE-004 and REQ-CORE-044 (vendor package table, navigation and media app choice in setup).

Touch-target size and text size are not set here. They follow NFR-UX-003 and NFR-UX-004, whose values conflict with the 76 dp / 24-32 dp car guidance (`_gap-check.md`, "Touch target size"). The architect and designer resolve that once for all driving screens.

## Requirements

### Access to media sessions

- REQ-MEDIA-001 (MUST): The now-playing card shows the notification-access case determined by the shell's feature-status resolver (REQ-CORE-045, REQ-CORE-053: granted, not granted, unsupported on a low-RAM unit on Android 10 or lower, restricted settings on Android 13 or later) and, for each non-granted case, a distinct message and the matching next step on the card itself.
  - Acceptance: With a fake feature-status source set to each case in turn, the card shows four different states; for "not granted" its button opens the system notification-access settings screen; for "unsupported" it shows no button and names the reason; the card never derives the case itself.
  - Evidence: android-platform-headunits.md 6.1, 6.2, 6.6, 6.7 and feature idea 3 ("Now-playing card that explains itself"); other-launchers-and-oem-uis.md section 5 (three open-source launchers name the manual grant as setup friction). The case logic is owned by the shell spec so that setup, settings and the card agree.
- REQ-MEDIA-002 (MUST): Each time the launcher becomes visible, and each time its notification listener is disconnected, the launcher re-checks the media-access state and requests a listener rebind when access is still granted.
  - Acceptance: In a Robolectric test, revoking access while the launcher is in the background and then resuming it moves the card to "not granted" within 1 s of resume; simulating a listener disconnect triggers exactly one rebind request.
  - Evidence: media-specific implementation of REQ-SYS-003; android-platform-headunits.md 6.5 (after disconnect only `requestRebind` works); carwebguru.md section 8 changelog 3.6.4 "checking and restoring of notification access" and section 10 (cover art lost until notification access was toggled; vendor claim and user reports).

### Now-playing card

- REQ-MEDIA-003 (MUST): The now-playing card shows title, artist, album art and the transport buttons play/pause, previous and next for the selected session, and shows a button only when the session advertises the matching action.
  - Acceptance: A fake session that advertises only play/pause renders a card with a play/pause button and no previous or next button; a session advertising all three renders all three.
  - Evidence: other-launchers-and-oem-uis.md section 4 (AAOS media card hides views when data is missing, official) and section 2 Dashline (controls drop out in a defined order).
- REQ-MEDIA-004 (MUST): When the session gives no album art the card shows the source app's icon, and when it gives no title the card shows the source app's name; the card is never blank while a session exists.
  - Acceptance: Fake sessions with (a) no art, (b) no title and no artist, (c) no metadata at all each render a card with a visible app icon and a non-empty text line.
  - Evidence: other-launchers-and-oem-uis.md "Patterns to avoid" 4 and section 2 StradaOS (Bluetooth audio gives no album art; open bugs on missing cover art); agama.md section 3 (players that post no media notification do not work in AGAMA's music widget, vendor claim).
- REQ-MEDIA-005 (MUST): The card controls the session that is currently playing; when none is playing, it controls the session that played most recently (remembered across process death); when the user has pinned a player (REQ-MEDIA-006), the pin wins.
  - Acceptance: JVM test of the selection rule with fake sessions: playing beats paused; with two paused sessions the last one that played is chosen; after a simulated process restart the remembered choice is restored; a pinned player is chosen even when another session is playing.
  - Evidence: agama.md section 3 ("a default player is used only when no player is active", vendor claim); other-launchers-and-oem-uis.md section 5 (sessions are returned in priority order, official).
- REQ-MEDIA-006 (SHOULD): A visible control on the card (not a hidden long-press) opens a player picker listing apps that currently have a media session plus the assigned Radio and Bluetooth-music apps (REQ-MEDIA-020), and the chosen player is pinned until the user unpins it.
  - Acceptance: With three fake sessions and an assigned radio app, the picker lists four entries; choosing one pins it and the card switches to it; the picker opens from a control that is visible without any gesture.
  - Evidence: carwebguru.md section 2 (long-press Play/Pause to choose the player, vendor claim) and section 11 (users cannot find features hidden behind long-press); user-pain-points.md rank 8.
- REQ-MEDIA-007 (MUST): When the controlled session disappears (player killed, unit slept), the card keeps the last-known title, artist and art, marks the player as not running, and its play button launches that player app.
  - Acceptance: Fake session publishes metadata, then is destroyed; the card still shows the last title with a "not running" indicator; pressing play produces a launch intent for that player's package.
  - Evidence: user-pain-points.md rank 1 (players killed or frozen across sleep; Grom unit resumes only from a live session); android-platform-headunits.md 3.2, 3.3, 3.5.
- REQ-MEDIA-008 (MUST): On launcher start the card renders from the persisted last-known state before the notification listener connects; nothing on the first-frame path waits for media-session binding, art decoding or disk reads on the main thread.
  - Acceptance: Instrumented or Robolectric start-up test with a listener that never connects: the card shows the cached title in the first frame; StrictMode in the debug build reports no disk read on the main thread from the media code.
  - Evidence: media-specific part of REQ-SYS-001; NFR-PERF-009; user-pain-points.md feature idea 3 and "What users ask for or praise" (music controls available immediately at start, OzBargain); rank 3.
- REQ-MEDIA-009 (MUST): A transport tap is sent to the session the card shows, the button gives visual feedback within the NFR-PERF-003 budget, and the card reflects the new playback state reported by the session without the user re-opening the card.
  - Acceptance: With a fake session that reports state 200 ms after a command, tapping play/pause sends exactly one command to that session and the card's state changes after the session reports; tapping while two sessions exist never sends to the non-displayed one.
  - Evidence: other-launchers-and-oem-uis.md section 2 StradaOS open bug "media player controls doing nothing while radio or music plays" (user report); carwebguru.md section 10 (skip does not work with one player, user report).
- REQ-MEDIA-010 (SHOULD): When the session reports position and duration the card shows progress updated at most once per second; seeking is offered only when the session supports it and only while parked, and is withheld while moving.
  - Acceptance: Fake session with seek support: in parked state a seek gesture sends a seek command; in moving state the progress is shown and the seek gesture does nothing; progress redraws are at most 1 per second over a 10 s window.
  - Evidence: user-pain-points.md "What users ask for" (a seek bar that actually seeks, openlauncher issues); carwebguru.md section 2 (external player seek since 3.6.3, vendor claim); driver-ux-and-safety.md DS-24 (no precise drag while driving) and DS-26 (more than 1 fps counts as video).
REQ-MEDIA-011 is not used: launcher audio is governed by REQ-SYS-030 (no audio focus, no sound, no record-audio permission). Supporting evidence from this domain: carwebguru.md section 9 (the visualizer's record-audio permission mutes radio and background players on some units; 8227L units need the built-in player disabled to avoid audio-focus problems; vendor FAQ). The system domain's build guard (draft D-SYS-19) should also fail on audio-focus requests; see open question 7.
- REQ-MEDIA-012 (SHOULD): Album art is decoded off the main thread, scaled down to the card's displayed pixel size, and held in a bounded cache; at the lowest performance level (SYS-05) the card may show the app icon instead of art.
  - Acceptance: Unit test: a 3000x3000 source image yields a bitmap no larger than the card size; the decode runs on a background dispatcher; the cache never holds more than its configured entry count. Whether Low disables art is decided when level contents are measured (NFR-PERF-010).
  - Evidence: NFR-PERF-005, NFR-PERF-009; other-launchers-and-oem-uis.md feature idea 20 and Risks (StradaOS performance switch; GPU and memory cost of visuals). The Low-level behaviour is a hypothesis.
- REQ-MEDIA-013 (MUST): The media integration has an automated regression suite of fake-session scenarios that runs in CI: no metadata, no art, no seek support, session destroyed and recreated, two players at once, player switch mid-track, listener disconnected and rebound.
  - Acceptance: The suite exists in the unit-test source set, names each of the seven scenarios, runs in the CI `android-unit` job, and fails when any card-state assertion fails.
  - Evidence: carwebguru.md section 10 (regressions after updates: player vanished from main screen, cover art vanished, launcher stopped starting players after 3.6.2; user reports); hypothesis that a fake-session suite catches this class of regression before release.
- REQ-MEDIA-014 (SHOULD): The media module exposes its detected facts (media-access state, low-RAM flag, packages seen with a media session and the actions each advertises, slot resolution results) to the unit check screen owned by the system domain.
  - Acceptance: A unit test calls the facts provider with fake sessions and slots and receives every listed field; the values match the fakes.
  - Evidence: radio-integrations.md feature idea 12 (compatibility self-report turns each install into a hands-on record); android-platform-headunits.md feature idea 4; carwebguru.md feature idea 9.

### Hardware keys and wake

- REQ-MEDIA-015 (SHOULD): When a hardware-key source delivers a media command (play/pause, next, previous) to the launcher, the launcher sends it to the session the card shows.
  - Acceptance: JVM test with a fake key source: each of the three commands reaches the displayed session and no other. Hardware check on a unit with steering-wheel keys: the same commands control the displayed player while the launcher is in front.
  - Hardware: steering-wheel or panel keys delivered to Android apps. Device class: aftermarket unit whose firmware delivers keys to third-party apps; which families do this is unverified (canbus-and-mcu.md, PLAN.md open question 1a). Key capture itself belongs to HW-01.
  - Evidence: user-pain-points.md rank 2 and feature idea 2; carwebguru.md section 9 (keys used only for CWG's own player, vendor FAQ).
- REQ-MEDIA-016 (SHOULD): The media module records whether the last controlled player was playing when the unit went to sleep and supplies that fact and the player's package to the resume decision of REQ-SYS-023; on a "resume" decision it refuses to act when that player was not playing, and otherwise launches the player if it has no session and sends exactly one play command once its session appears.
  - Acceptance: JVM test: a "resume" decision with "was playing" false sends no launch and no play; with "was playing" true and no live session it issues a launch and then one play after the fake session appears; two "resume" decisions in quick succession produce one play. Hardware check on one unit per wake outcome (resume, fresh state, cold boot) records whether playback resumed once and only once.
  - Hardware: a head unit with ACC sleep. The wake signal source is unverified: ACC broadcasts do not work on Android 8+ on FYT (android-platform-headunits.md 3.9); the system domain owns start-path classification and the opt-in setting.
  - Evidence: user-pain-points.md rank 1 (strongest complaint) and feature idea 1; other-launchers-and-oem-uis.md feature idea 12 (FCC paid feature, listing mirror; Kesh launcher claim); driver-ux-and-safety.md section 3.3 MA-1 and DS-31 (no autoplay unless resuming). The "was playing" condition is added by this domain so that a paused player is never started; REQ-SYS-023 does not contain it yet (open question 9); some units already resume by themselves (android-platform-headunits.md 3.5, 3.7), so a double start is possible (open question 3).
- REQ-MEDIA-017 (COULD): When media-session access is unavailable, the card offers transport-only buttons (play/pause, next, previous) that act on whatever app the system routes media keys to, and says that track information is unavailable on this unit.
  - Acceptance: Spike result recorded first (draft D-MEDIA-17). If the spike confirms the mechanism on the reference unit, a test player on an emulator without notification access responds to the three buttons.
  - Evidence: hypothesis. Reasoning: on low-RAM units up to Android 10 the card is otherwise dead (android-platform-headunits.md 6.2); FytHWOneKey resumes and pauses the active player with simulated media keys (radio-integrations.md section 13, web). That an unprivileged launcher can dispatch media keys to other apps on target units is unverified.

### Sources: radio, Bluetooth music and vendor apps

- REQ-MEDIA-020 (MUST): The launcher has named source slots Radio, Bluetooth music and Bluetooth phone, each resolved to an installed app in this order: the user's assignment, then the shell lookup of REQ-CORE-004 (vendor table, standard intent handler, label match), then unresolved; an unresolved slot is shown dimmed with an "assign" action and never crashes or disappears.
  - Acceptance: JVM test: with a user assignment the assignment wins; without one, the result of a fake REQ-CORE-004 lookup is used; with neither, the slot reports unresolved. UI test: an unresolved Radio slot renders dimmed with an assign action.
  - Evidence: radio-integrations.md feature idea 3 (vendor-app shortcut slots discovered per unit) and Pain points (switching launcher costs access to radio); other-launchers-and-oem-uis.md section 2 CleanDash (vendor packages first, then name match, then standard handler; missing tiles dimmed) and Dash Car Launcher (missing apps dim instead of crashing); agama.md section 2 and 9 (stock radio and player missing from the app list, vendor manual admits it).
- REQ-MEDIA-021 (MUST): Slot resolution reads the shared vendor package table of REQ-CORE-004 (no second table), and every entry used for a media slot carries its evidence label and source in docs/research.
  - Acceptance: JVM test: the slot resolver reads fixture entries from the shared table format; an entry without a label or source is rejected by the loader. Review check: the only sourced media entry at the time of writing is the FYT radio `com.syu.radio/com.syu.radio.Launch` (community-reported, web); whether it ships is open question 8.
  - Evidence: radio-integrations.md section 1 (FYT radio package, web) and Gaps (Bluetooth, DVR, EQ, TPMS package names not found).
- REQ-MEDIA-022 (SHOULD): The slot-assignment picker, registered as a setup action under the driving policy of REQ-SYS-123, can list and launch vendor apps that have no entry in the normal app list, including an explicit activity of an installed package.
  - Acceptance: Robolectric test with a fake package that exposes an exported activity but no launcher entry: the picker lists it and launching the slot starts that activity. Hardware check: on the reference unit, the stock radio and Bluetooth apps can be assigned.
  - Evidence: agama.md section 2 (stock radio and player cannot be assigned; vendor ships a shortcut pack); other-launchers-and-oem-uis.md section 2 OpenLauncher (app library lists hidden system apps). Package-visibility approach (query declarations or a broad query permission) is a policy decision for the architect and security-reviewer.
- REQ-MEDIA-023 (MUST): The radio card launches the assigned radio app on tap; when that app publishes a media session, the card shows its station or frequency text and the next and previous actions it advertises; otherwise the card is a labelled shortcut with no inactive transport buttons.
  - Acceptance: JVM test with a fake radio session: station text and advertised actions appear. Without a session: the card shows the app name and a single open action. Hardware check: record on the reference unit whether the stock radio publishes a session and what metadata it carries.
  - Hardware: vendor radio app on the unit (Tier 2). Whether stock radio apps on FYT, MTC or TopWay publish a usable session is unverified (radio-integrations.md section 1 and Gaps).
  - Evidence: radio-integrations.md section 1 and feature idea 2 (Open Launcher mirrors the vendor radio through its session); agama.md section 3 (radio frequency shown only if the radio app posts to the notification system, vendor claim); user-pain-points.md rank 10.
- REQ-MEDIA-024 (SHOULD): The Bluetooth-music source is shown through the vendor Bluetooth app's media session when it publishes one, and as a labelled shortcut to the assigned Bluetooth-music app when it does not.
  - Acceptance: Same fake-session test pattern as REQ-MEDIA-023 for the Bluetooth slot. Hardware check: record whether the vendor Bluetooth app publishes a session and whether next and previous work through it.
  - Hardware: Bluetooth, vendor Bluetooth app. Session publication per vendor is unverified (radio-integrations.md section 8).
  - Evidence: radio-integrations.md section 8; carwebguru.md section 10 (skip and stop do not work for phone Bluetooth music on one unit, user report); other-launchers-and-oem-uis.md section 2 StradaOS stated limitations (no album art over Bluetooth; leaving the Bluetooth app with Back stops music).

## Out of scope

- Playing audio, a built-in player, a visualizer or an equalizer (see REQ-SYS-030 and Cut or deferred).
- The resume-audio setting and start-path decision (REQ-SYS-023) and split-screen stability (REQ-SYS-130): system domain.
- Direct tuner control (band, presets, RDS) through the MCU: Tier 3, a hardware-adapter plugin after the reference unit family is chosen (radio-integrations.md section 1; NFR-EXT-008).
- Volume and mute control: depends on whether the unit's master volume follows Android stream volume, which is unverified per family (radio-integrations.md section 13). Owned by HW-04.
- Wake detection, start-path classification and boot autostart chains: system domain. This spec acts only on the REQ-SYS-023 resume decision.
- Capturing steering-wheel keys: HW-01. This spec only routes commands it is given.
- Hosting third-party music-app AppWidgets: widget-host domain (PLUG-03).

## Open questions

1. Do the user's units report low-RAM (`isLowRamDevice()`), and on which Android version? If yes on the weakest unit, the card on that unit is limited to REQ-MEDIA-017 at best. Needs a device check.
2. Do the stock radio and Bluetooth apps on the reference unit publish media sessions, and with what metadata? Decides how useful REQ-MEDIA-023 and REQ-MEDIA-024 are.
3. Does the reference unit resume playback by itself after wake? If yes, the REQ-SYS-023 setting should stay off on that unit to avoid a double resume.
4. Notification-listener access is the base of this domain. Product decision proposed below; the security-reviewer must confirm the listener reads only what this spec and the guidance spec need.
5. Package visibility for REQ-MEDIA-022: query declarations per known package, or a broad package-query permission (store-policy cost noted in agama.md Risks). Architect and security-reviewer.
6. Audio-source conflicts (radio playing over a streaming app) were never researched (user-pain-points.md Gaps). No requirement is written for them; researcher.
7. The system build guard (draft D-SYS-19) covers forbidden permissions. Should it also fail on audio-focus API calls, which REQ-SYS-030 forbids? System-domain owner.
8. The shell spec's vendor table (REQ-CORE-004, draft D-CORE-07) ships with no real entries, while this spec has one sourced but community-reported entry (FYT radio). Ship it with its `web` label, or keep the table empty until a hands-on check? Product owner; this analyst recommends shipping it labelled, because a wrong entry only fails to resolve and falls back to "assign".
9. REQ-SYS-023 should add "only if the last player was playing at sleep" to its conditions, so the decision and the media executor (REQ-MEDIA-016) agree. Change request to the system-domain owner.
10. Wheel-key routing: the vehicle draft D-VEH-45 (REQ-VEH-223) routes keys to "the active media session". It should call the media command entry point of REQ-MEDIA-015 (draft D-MEDIA-21), which targets the session the card shows, and depend on it. Change request to the vehicle-domain owner.
11. The unit capability report is drafted twice (D-CORE-16 and D-SYS-26). This domain feeds D-SYS-26; the two owners must merge them.
12. "Playing but silent" after wake: `user-pain-points.md` Rank 1 reports a session that shows playing after ignition on while no audio plays (XTRONS, Spotify). The card trusts the reported state, so it would show a Pause button for a dead player. T-108 checks whether the session position advances in that case. If it does not, a follow-up requirement is proposed: when the session reports playing after a wake but its position does not advance for N seconds, the card shows a "not responding, reopen" state. N and the detection are unverified until T-108 reports.

## Assumptions (with source or "unverified")

- Notification-listener access is the only unprivileged path to other apps' sessions. Source: android-platform-headunits.md 6.1 (official).
- Target units may be low-RAM on Android 10 or lower. Unverified (non-functional.md early notes; android-platform-headunits.md gap 4).
- Stock radio and Bluetooth apps publish media sessions on some units. Unverified; Open Launcher's approach suggests they do on at least some (radio-integrations.md section 1, web).
- Reported Android version may be false on some units, so access-state logic must not trust the version string alone. Source: android-platform-headunits.md 11.5 (web); whether `SDK_INT` itself is spoofed is unverified.
- Module layout: draft issues assume a single `:app` module for verify commands. The architect may change it; the issue synthesis step remaps the commands.

## Proposed product decisions (to be recorded in PLAN.md Decisions by its owner; this run may not edit PLAN.md)

- 2026-11-30: Notification-listener access is accepted as the media and guidance data path for the base launcher; accessibility is not used for any function in this domain. Reason: it is the only unprivileged path to sessions (android-platform-headunits.md 6.1), and accessibility is switched off after wake on several units (7.3) and restricted on Android 13 (6.6).
- 2026-11-30: Default the global Unknown driving state (REQ-SYS-121) to Moving. This domain supports the system file's recommendation; reason given under "Driving state".
- 2026-11-30: NAV-02 (guidance mini widget) raised from COULD to SHOULD; NAV-03 (route guidance inside launcher) and MED-02 (built-in player and visualizer) cut. Reasons in "Cut or deferred".

## Proposed catalog changes (for the catalog owner to apply; this run did not edit feature-catalog.md)

| Row | Change |
|---|---|
| MED-01 | Status idea → draft. Spec: this file. |
| MED-02 | Cut. See below. |
| MED-03 | Move to the widget-host domain (PLUG-03); not media-specific. |
| MED-04 | Status idea → draft. Split: Bluetooth phone tile (SHOULD) and call strip (COULD, needs spike). Spec: media-phone-navigation-calls-voice.md. |
| MED-05 | Status idea → draft. Spec: media-phone-navigation-calls-voice.md. HW: microphone plus an installed assistant. |
| MED-06 (new) | Source slots for Radio, Bluetooth music, Bluetooth phone with vendor lookup and manual assignment. MUST. Seen in: CleanDash, StradaOS, OpenLauncher, AGAMA (shortcut pack). Source: web. HW: vendor apps. |
| MED-07 (new) | Radio card through the vendor radio app's media session, shortcut fallback. SHOULD. Seen in: Open Launcher, AGAMA. Source: web. HW: vendor radio app. |
| MED-08 (new) | Resume last player after wake, opt-in; decision in REQ-SYS-023, execution in REQ-MEDIA-016. SHOULD. Seen in: FCC (listing mirror), Kesh. Source: web. HW: ACC sleep unit. Coordinate with the system domain's catalog row if it adds one. |
| NAV-01 | Status idea → draft. HW column: none (GPS is the navigation app's, not the launcher's). Spec: media-phone-navigation-guidance.md. |
| NAV-02 | Priority COULD → SHOULD; status idea → draft. |
| NAV-03 | Cut. |
| NAV-04 (new) | Split view nav plus launcher, capability-gated (navigation-specific use of the generic REQ-SYS-131 action, which the system file rates COULD). SHOULD. Seen in: CarWebGuru (vendor-dependent), DuoPanel, FYT-Launcher-Mod (privileged). Source: web. HW: firmware multi-window support. |
| MED-09 (new) | Notification policy while driving (no third-party content mirrored; own messages deferred while moving). MUST. Source: general (driver-ux-and-safety.md). HW: speed source for driving state. |

## Cut or deferred

Candidates rejected or postponed. Each was checked against "would a driver or installer notice and care?" and against the evidence.

| Candidate | Decision | Reason |
|---|---|---|
| Built-in music player and visualizer (MED-02, CarWebGuru) | Cut | Duplicates the player apps the driver already uses. The visualizer needs RECORD_AUDIO, which mutes radio and background players on some units and shows random values when audio runs through the MCU (carwebguru.md sections 2 and 9). |
| Album-art colour extraction for theming (AGAMA dynamic theme, Android Auto) | Cut | Vanity. CPU and GPU cost on weak units (other-launchers-and-oem-uis.md Risks) for no driving benefit. |
| Music apps' own AppWidgets as the media solution (MED-03) | Moved to widget-host domain | Not media-specific; Spotify's widget is reported broken on non-system hosts (android-platform-headunits.md 5.3). |
| Direct tuner control: band, presets, RDS, AF (Open Launcher on szchoiceway, FYT-Launcher-Mod, NavRadio+) | Deferred | Tier 3 per vendor family; no public API (radio-integrations.md section 0 and 1). Needs the reference unit family (PLAN.md open question 1) and an adapter plugin. |
| Projection-aware media card (OpenLauncher switches its player to a shortcut during CarPlay/Android Auto) | Deferred | Driver would notice duplicate controls, but how OpenLauncher detects projection is not documented (radio-integrations.md section 11, other-launchers-and-oem-uis.md section 2). Researcher to find the mechanism first. |
| Speed-dependent volume, fixed start-up volume, separate navigation-prompt volume (FCC, AGAMA owner report, Tesla) | Deferred to HW-04 | Whether Android volume reaches the amplifier is unverified per family; one source shows `setStreamVolume` having no effect (radio-integrations.md section 13). |
| Lowering media volume during voice input (FCC claim) | Cut | The assistant app manages its own audio focus; the launcher must not request focus (REQ-SYS-030). |
| Audio-source conflict handling (radio over streaming) | Deferred | Not researched (user-pain-points.md Gaps). No requirement can be written without evidence. |
| Poweramp "direct integration" and other per-player integrations (AGAMA) | Cut | Per-app maintenance for one player; the session path covers it (agama.md section 3 lists Poweramp among tested players). |
| Phone features, voice, notifications, navigation | Not cut | Specified in the two related files; their own cut lists are in those files. |
