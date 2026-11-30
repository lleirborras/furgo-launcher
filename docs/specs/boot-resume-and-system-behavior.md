# Boot, resume and system behavior

Status: draft
Catalog ref: CORE-07, CORE-10, CORE-11, HW-02 (tolerance only), SYS-04 (local part only). New rows proposed: see "Catalog rows proposed" at the end.
Hardware: none for the requirements themselves. Verification of every start-path requirement needs a real head unit (see "Hardware-dependent verification"). Reverse-camera tolerance needs a unit with a rear camera wired to the reverse trigger.

Related specs: `boot-resume-and-system-behavior-display-and-driving.md` (day/night, brightness, driving state, multi-window), `boot-resume-and-system-behavior-update-privacy-diagnostics.md` (self-update, privacy, unit check). Budgets: `non-functional.md` (NFR-PERF-001, -002, -005, -007, -009). This spec adds no new numeric budget; numbers marked "proposal for architect" are not budgets until the architect accepts them.

## Goal

A head unit is switched on and off with the ignition, often several times a day. The driver expects the home screen to be there, usable, and in the state they left it, within seconds of turning the key, without touching anything they did not have to touch. Installers expect the launcher to stay the home app and never leave a unit in a state they cannot recover from. This spec covers what happens between "the screen lights up" and "the driver can use home", plus what happens when the launcher crashes, is killed, or is covered by the reverse camera.

## What was asked versus what competitors do

Asked by the project owner (task brief): super fast on weak hardware; real, useful features; smooth and glanceable. The brief names this domain explicitly: boot-to-usable, sleep/wake and instant resume, last-state restore, default-launcher persistence, autostart chain with delay, process-kill resilience, audio conflicts on resume, reverse-camera tolerance, crash recovery and safe mode.

Competitor behavior (sourced, not hands-on; labels as in the research files):
- AGAMA: up to five autostart apps, each with its own delay after launcher start, at least 5 s between launches advised; started apps come to the front, so users autostart the launcher itself last to end on home (`docs/research/agama.md` section 5, manual 4.14, `official`). "Run on top of all windows": for 30 s after boot or wake, if another app takes focus, AGAMA simulates Home; stops on first tap; only when AGAMA is default home (`agama.md` section 5, manual 4.10, `official`). Launcher sleep mode that drops GPS and services on power loss or screen off and refreshes on wake (manual 4.8, `official`). Owners praise the delayed autostart chain with automatic Bluetooth and music resume (`agama.md` section 8, DRIVE2, `web`).
- StradaOS: default-launcher helper with "pin now" and "open at power-on" for Android 4 to 9 units that boot to the factory menu (2.10.1); open a chosen app at power-on, then return to home (2.21.0); "Leave StradaOS" action added after a soft-brick report (2.14.0); crash and freeze log (freezes over 8 s) with exportable diagnostics (2.9.7, 2.38.0); guard against an endless window-resize loop caused by system bars (2.9.7) (`docs/research/stradaos.md`, "System, safety, and recovery", `official`).
- CarWebGuru: autostart list for companion apps; "Restart CWG" widget; keep-alive control for background services (3.7.0); "speed froze after sleep" and "GPS more stable after wake" fixes (`docs/research/carwebguru.md` sections 2, 8, 9, `official`). On 8227L units the user must revoke record-audio to avoid media service and audio-focus problems (`carwebguru.md` section 9, `official`).
- FCC and Kesh launcher: resume the last player after wake (`docs/research/other-launchers-and-oem-uis.md` section 1 and feature idea 12, `web`).

## Platform facts this spec depends on

- Three wake outcomes are reported: true resume with process intact; fast wake into a fresh state with processes killed and no cold boot; full cold boot after a long park. Documentation cannot tell them apart (`docs/research/android-platform-headunits.md` section 3, consequence; 3.2, 3.3, `web`).
- `BOOT_COMPLETED` is sent once at first boot (`android-platform-headunits.md` 2.1, `official`). A boot receiver alone does not run after a wake (2.7, `unverified` inference).
- ACC_ON broadcasts do not work on Android 8 and later on FYT units (`android-platform-headunits.md` 3.9, `web`). No ACC, wake or illumination broadcast is documented for any vendor family (`docs/research/radio-integrations.md` section 13, "No source found").
- Background activity starts are blocked from Android 10, silently, unless the app has a visible window or holds `SYSTEM_ALERT_WINDOW` (`android-platform-headunits.md` 2.4, `official`).
- `ROLE_HOME` exists from API 29 only; the default-home mechanism for Android 8 and 9 was not sourced (`android-platform-headunits.md` 1.1 and Gaps item 8; `docs/research/_gap-check.md`, "Contradictions", default launcher persistence).
- The home process has its own priority bucket but is killable while another app is in front (`docs/research/performance-low-end-android.md` 3.7 item 5, `web`). Whether this happens on 1–2 GB units under a navigation app is an open question (same file, 8, open question 8).
- Media-session access needs an enabled notification listener, which cannot be enabled on low-RAM devices up to Android 10 (`android-platform-headunits.md` 6.1, 6.2, `official`).
- The reverse view does not pass through the home app; on ATOTO units it takes the screen "before the full launcher has even finished waking" (`radio-integrations.md` section 4; `android-platform-headunits.md` 3.1, vendor `official`).

## Requirements

### Start paths and boot-to-usable

- REQ-SYS-001 (MUST): On every start path (cold boot, process restart after a sleep kill or low-memory kill, warm resume) home draws its first interactive frame from locally persisted layout and cached icons only, without waiting for widgets, plugins, media sessions, location, network or vendor services; each of those fills in later or shows a placeholder.
  - Acceptance: with every widget provider, plugin, notification listener and location source replaced by fakes that never answer, home becomes interactive (shortcuts tappable, Home and settings reachable) and an instrumented test confirms no provider bind completed before the first frame. Time is measured against NFR-PERF-001 (cold) and NFR-PERF-002 (warm) on the reference unit.
  - Evidence: `docs/research/user-pain-points.md` Rank 3 (black or dead home while something else loads; ih8mud and OzBargain reports) and feature idea 4; `performance-low-end-android.md` feature idea 3; NFR-PERF-007 and NFR-PERF-009.
- REQ-SYS-002 (MUST): After any start path, home shows the same pages, shortcuts, widget slots and selected home page that were visible before the unit slept or the process died; a process restart is a normal path, not an error path.
  - Acceptance: emulator test: arrange a non-default layout, select page 2, kill the process with `am kill` while another app is in front, return Home: identical layout and page. Repeat after an emulator reboot. Head-unit checklist repeats it for each wake outcome the unit produces.
  - Evidence: `android-platform-headunits.md` section 3 consequence and feature idea 2; `user-pain-points.md` Rank 1 and Rank 7 (layout and wallpaper reset after restart).
- REQ-SYS-003 (MUST): Each time home becomes visible, the launcher re-checks the services it depends on (widget host listening, notification-listener connection, active media sessions, granted permissions) and repairs what an app may repair (for example a listener rebind request) without blocking the first frame; a check that cannot repair produces a visible reason on the affected card, not a silent dead card.
  - Acceptance: JVM test with a fake listener reported disconnected: on the next "visible" event the coordinator requests a rebind once, and the media card state becomes "access lost" with a fix action if the rebind fails; the check runs after the first frame and is cancelled when home is hidden again.
  - Evidence: `android-platform-headunits.md` 3.2, 3.3 (apps and accessibility reset after wake), 6.5 (`requestRebind` after disconnect, `official`); `carwebguru.md` feature idea 8 (self-repair check for notification access, 3.6.4 changelog).
- REQ-SYS-004 (MUST): Launcher state (layout, settings, autostart list, last-known location used for day/night) is written so that a power cut at any moment leaves either the previous or the new complete state on disk, never a partial or reset one; on an unreadable primary copy the launcher loads the last good copy and records the event in the local log.
  - Acceptance: JVM test interrupts a write at every byte boundary of a sample state file and asserts that load returns either the old or the new state; a test with a corrupted primary file asserts fallback to the last good copy and one log entry.
  - Evidence: `user-pain-points.md` Rank 7 (menu returns to default after power-down; trip counter negative after shutdown; cause `unverified`); `android-platform-headunits.md` 3.1 (MCU cuts to hard power-off after a fixed number of days, vendor `official`).

### Default launcher

- REQ-SYS-010 (MUST): The launcher knows whether it is the current default home app and shows the result in settings and, when not default, as a non-modal notice on home while parked; the notice has one action that starts the fix route for the unit's API level.
  - Acceptance: on an API 29+ emulator with a second home app set as default, the notice appears and its action opens the system role request; after accepting, the notice disappears on the next visible event. While the driving state is "moving", the notice is not shown (driving state per REQ-SYS-120). On API 26–28 units the status may be "unknown" until spike D-SYS-03 reports a sourced detection method; "unknown" shows in settings and never shows the home notice.
  - Evidence: `user-pain-points.md` Rank 4 (stock launcher appears at startup; default cannot be set); `android-platform-headunits.md` 1.2, 1.3, feature idea 1; `stradaos.md` 2.10.1 ("pin now", status in settings); `agama.md` manual 4.9 (four documented routes).
- REQ-SYS-011 (MUST): On units reporting API 29 or higher, the fix route uses the system home-role request; on units reporting API 26 to 28 the fix route is defined by a spike, because no sourced mechanism exists in the research; until the spike reports, the API 26–28 route opens the unit's system home or default-apps settings if it resolves, and otherwise shows written instructions.
  - Acceptance: API 29 emulator: role request result OK or CANCELED is handled without crash and reflected in status. API 28 emulator: the action never crashes when no settings activity resolves, and shows the instructions text. Spike result recorded before this requirement moves to ready.
  - Evidence: `android-platform-headunits.md` 1.1 (`official (excerpt)`, API 29+) and Gaps item 8; `_gap-check.md` contradiction "Default launcher persistence". Spike: D-SYS-03.
- REQ-SYS-012 (SHOULD): An optional "return to home after power-on" setting brings the launcher to the front once after a start path when the stock launcher or another app came up first; it acts only within a limited window after the start, stops on the first user touch, and is off by default.
  - Acceptance: JVM test of the decision logic: acts once, never after the window, never after a touch, never when the user launched an app from home in the meantime. Head-unit checklist: on a unit where the stock launcher comes up first, the launcher appears within the window. On units where the platform blocks the start (API 29+ without overlay permission), the setting shows "not available on this unit" instead of failing silently.
  - Evidence: `agama.md` manual 4.10 (30 s window, stops on first tap, `official`); `stradaos.md` 2.10.1 ("open at power-on"); feasibility limit `android-platform-headunits.md` 2.4. Window length: AGAMA precedent 30 s, proposal for architect.
  - Safety note: bringing the launcher to the front can cover another app the driver needs. The launcher cannot detect the reverse camera on a unit without a vendor adapter (see REQ-SYS-041), so this feature stays off by default and the head-unit checklist must confirm it never covers the camera view.
- REQ-SYS-013 (MUST): Settings contain a "Leave this launcher" action, also reachable from safe mode, that lets the user switch the home app back to the factory launcher and offers uninstall, using only standard system screens.
  - Acceptance: emulator with a second home app installed: following the action makes the other app the home app without adb; the action works from safe mode with all plugins disabled.
  - Evidence: `stradaos.md` 2.14.0 and feature idea 1 (soft-brick report, issue #9; units often have no adb); catalog CORE-11.

### Autostart chain and resume of the driving setup

- REQ-SYS-020 (SHOULD): The user can define an ordered autostart list of apps, each with its own delay, that runs after a start path the launcher classifies as "boot" or "wake" and not after an ordinary Home press during a drive; the user chooses the end state (home or one app from the list) and does not need to add the launcher itself to reach home.
  - Acceptance: JVM test of the scheduler with a fake clock and a fake app starter: apps start in order at their configured delays; the chosen end state is requested last; a Home press with no preceding boot or wake does not start the chain. Maximum list length and minimum spacing are proposals for the designer and architect (AGAMA precedent: five apps, 5 s spacing advised).
  - Evidence: `agama.md` manual 4.14 (`official`) and section 8 praise (`web`); `carwebguru.md` feature idea 14; `stradaos.md` 2.21.0; `user-pain-points.md` Rank 1 and feature idea 1.
- REQ-SYS-021 (MUST): The autostart chain stops at once when the user touches the screen or opens an app themselves, and never starts an entry while the launcher is not in the state the platform requires for an activity start; each entry that the platform refused is recorded in the local log and shown in the autostart settings as "blocked by this unit".
  - Acceptance: JVM test: a fake touch at any time cancels all pending entries; a fake starter that reports "refused" produces one log entry and the per-entry "blocked" state. Head-unit checklist on an API 29+ unit records which entries after the first actually start (see Open questions).
  - Evidence: `android-platform-headunits.md` 2.4 (background starts blocked from Android 10, no exception thrown, only a log line, `official`). Spike: D-SYS-04.
- REQ-SYS-022 (SHOULD): The autostart chain can wait for external storage to be mounted before starting entries marked "needs storage", with a timeout after which it starts them anyway.
  - Acceptance: JVM test with a fake storage state: entry starts when "mounted" arrives; entry starts at the timeout when it never arrives. Timeout value is a proposal for the architect (reported mount delay about 10 s).
  - Evidence: `user-pain-points.md` Rank 1 (ATOTO S8: USB mounts about 10 s after wake, player loses playlist; reporter asked for a wake-up delay); `android-platform-headunits.md` 3.6 (`web (excerpt)`).
- REQ-SYS-023 (SHOULD): An opt-in "resume audio after start" setting sends play once to the media session that was last active before sleep, only after a boot or wake start path, and only when no other media session is playing at that moment; when media-session access is not available on the unit, the setting shows the reason and offers to add the player to the autostart list instead.
  - Acceptance: JVM test of the decision: play sent once; not sent when another session reports playing; not sent after an ordinary Home press; on a fake unit reporting "low-RAM, API 29" the setting shows "not available: notification access is blocked on this unit" and the autostart alternative.
  - Evidence: `user-pain-points.md` Rank 1 (music does not resume; Grom unit resumes only a live session, `web`); `other-launchers-and-oem-uis.md` feature idea 12 (FCC, Kesh); `android-platform-headunits.md` 6.1, 6.2 (`official`). The rule "do not send play when another source is playing" is a hypothesis: the research on audio-source conflicts did not run (`user-pain-points.md` Gaps; `_gap-check.md`, "Boot, ACC wake and state restore").

### Audio on start

- REQ-SYS-030 (MUST): The launcher process never requests audio focus, never plays sound and never holds the record-audio permission as part of starting, resuming or drawing home; any feature that needs one of these lives in an optional plugin or is started only by an explicit user action.
  - Acceptance: a unit test reads the merged manifest and fails if `RECORD_AUDIO` is declared by the launcher module; an instrumented test of the start sequence asserts no audio-focus request was made (audio manager fake or shadow).
  - Evidence: `carwebguru.md` section 9 (record-audio mutes radio and background players on 8227L units; fix is to revoke it, `official`) and Pain points. Broader audio-source conflict handling is unresearched and not specified here (see Cut or deferred).

### Process-kill resilience

- REQ-SYS-040 (MUST): When home is hidden or the system signals memory pressure, the launcher releases decoded image caches and other rebuildable memory and keeps only what it needs to redraw home from persisted state; a later return to home after a process kill is handled by REQ-SYS-001 and REQ-SYS-002.
  - Acceptance: Robolectric test: dispatching the "UI hidden" trim level empties every registered rebuildable cache; resident memory after 10 minutes with a navigation app in front is recorded on the reference unit against NFR-PERF-005 (head-unit checklist).
  - Evidence: `performance-low-end-android.md` 3.7 items 3 and 5, feature idea 6, Risks item 8.

### Reverse camera and being covered

- REQ-SYS-041 (MUST): The launcher stays correct when another full-screen surface covers it at any moment, including before its first frame and in the middle of its start sequence: no start step assumes the launcher has window focus or is visible, nothing is lost or reset when it is covered, and on uncover home shows current state within the warm-return budget.
  - Acceptance: emulator test with a fake "camera" activity started at 0 ms, 100 ms, 500 ms and 5 s after the launcher process starts, held for 1 s, 30 s and 5 min: no crash, no ANR, layout identical on uncover, and the autostart chain neither starts an entry while covered nor loses its remaining entries. Head-unit checklist: engage reverse during wake and during the autostart chain on a unit with a camera.
  - Evidence: `radio-integrations.md` section 4 (reverse view does not pass through the home app; "must tolerate being covered and uncovered at any moment") and Risks; `android-platform-headunits.md` 3.1 (ATOTO, vendor `official`). No source reports state loss after reverse on aftermarket units (`user-pain-points.md`, "Hypotheses ... no supporting evidence"), so this requirement is about tolerance only.
- REQ-SYS-042 (SHOULD): While home is not visible, the launcher stops its own periodic redraws, animations and polling, so that it adds no CPU or GPU load while the camera view or another app is in front.
  - Acceptance: instrumented test: after home is hidden, no frame callbacks and no scheduled refresh from launcher code run for 60 s (fake clock or frame counter); they resume when home is visible.
  - Evidence: `stradaos.md` Pain points (reverse camera delay or blank on an RK3326 Android 8.1 unit, suspected load from the live map, cause unconfirmed, `web`); `stradaos.md` Pain points "Polling waste" (2 s retry against a missing vendor service, `official`); NFR-PERF-006.

### Crash recovery and safe mode

- REQ-SYS-050 (MUST): The launcher detects a crash loop (repeated crashes shortly after start) and, on the next start, opens in safe mode: built-in home only, with third-party widgets, plugins, the autostart chain and the "return to home after power-on" setting suspended, and a banner that names what was suspended and lets the user re-enable each item.
  - Acceptance: JVM test of the detector with a fake clock: N crashes within the window trigger safe mode, crashes spread beyond the window do not, a stable run past the window resets the count. Instrumented test: a test plugin that throws during home start crashes the launcher N times, and the next start is in safe mode with that plugin suspended. N and the window are proposals for the architect.
  - Evidence: `user-pain-points.md` Rank 5 (crash on start on API 28, "keeps stopping", crashes while driving; fully launcher-controllable); `carwebguru.md` section 10 ("hard to recover when the app crashes while set as default launcher", `unverified` snippet); `stradaos.md` 2.14.0 (soft-brick). Safe-mode shape is a hypothesis: no competitor documents one.
- REQ-SYS-051 (SHOULD): When a crash or freeze can be attributed to a specific widget provider or plugin, safe mode suspends only that item and names it; when it cannot, safe mode suspends all third-party items.
  - Acceptance: instrumented test with two test plugins, one faulty: safe mode suspends only the faulty one and its name appears in the banner.
  - Evidence: `user-pain-points.md` feature idea 6 (crash containment); NFR-EXT-003. Attribution feasibility depends on the plugin host design in ADR-0001 (architect).
- REQ-SYS-052 (SHOULD): The launcher keeps a local, size-capped log of its own crashes, main-thread freezes over a threshold, start-path classifications, autostart refusals and state-file fallbacks, viewable in settings and exportable as a file to internal storage or USB; nothing is sent over the network.
  - Acceptance: Robolectric test: a forced exception and a simulated freeze each produce one entry; the log never exceeds its cap; export writes one file containing the entries. Freeze threshold: StradaOS precedent 8 s, proposal for architect.
  - Evidence: `stradaos.md` 2.9.7, 2.38.0 and feature idea 5 (maintainer resolves most issues with it; units rarely allow adb); `performance-low-end-android.md` feature idea 8. Privacy rules: `boot-resume-and-system-behavior-update-privacy-diagnostics.md`.

## Hardware-dependent verification

These requirements are testable in logic without hardware, but only a real unit shows whether they hold. They need the head-unit checklist and are never overnight work:
- Start paths (REQ-SYS-001, -002): which wake outcome each reference unit produces, and after how long parked (`android-platform-headunits.md` open question 1).
- Default home (REQ-SYS-010, -011, -012): whether the stock launcher reappears at boot or wake on each unit (open question 3); API 26–28 route.
- Autostart (REQ-SYS-020, -021): whether chained starts after the first one succeed on API 29+ units.
- Memory (REQ-SYS-040): whether the launcher is killed under a navigation app on 1–2 GB units (`performance-low-end-android.md` open question 8).
- Reverse camera (REQ-SYS-041): device class "unit with rear camera wired to the reverse trigger".

## Out of scope

- Detecting ACC on or off, reverse gear, or headlights through vendor broadcasts or the MCU. No documented mechanism exists; any such signal arrives later through a hardware-adapter plugin (NFR-EXT-008) and is specified with that adapter.
- Keeping other apps alive across sleep. Sleep-time killing is firmware behavior that a launcher cannot stop (`user-pain-points.md` Rank 1, Controllability).
- Restarting accessibility services after wake. No app-side fix exists (`android-platform-headunits.md` 4.4); no core function uses accessibility (feature idea 11).
- Startup volume. Covered in Cut or deferred.
- The settings backup and restore feature (catalog SYS-02) belongs to its own spec; REQ-SYS-004 covers only on-device durability.

## Open questions

1. Which wake outcome does each of the owner's units produce, and does the launcher get any signal on wake beyond becoming visible? Owner: tester with the user, via D-SYS-02.
2. What fix route exists for the default home app on API 26–28 units, and does the stock launcher come back at boot on the owner's units? Owner: researcher (sources) and tester (device), via D-SYS-03.
3. On API 29+ units, can the launcher start the second and later autostart entries once the first app is in front, without `SYSTEM_ALERT_WINDOW`? If not, is asking for the overlay permission acceptable (it is disabled on Go configurations, `android-platform-headunits.md` 7.1)? Owner: architect and security-reviewer, via D-SYS-04.
4. Which signals classify a start as "boot or wake" versus "Home press"? Candidates are a fresh process, time since the launcher was last visible, and a boot receiver; none is sourced for head units. Hypothesis to be checked in D-SYS-02. Known ambiguity: a launcher killed by low memory during a long drive starts as a fresh process after a long gap, so a Home press mid-drive could look like a wake and start the autostart chain, contrary to REQ-SYS-020. D-SYS-02 must look for a signal that separates the two.
5. Should the launcher run a foreground service to lower its kill risk (CarWebGuru ships a keep-alive control, `carwebguru.md` feature idea 17)? Cost against NFR-PERF-005/006 is unknown. Owner: architect.
6. Audio-source conflicts on resume (radio over a streaming app, two players fighting for focus): research did not run. Owner: researcher.

## Assumptions (with source or "unverified")

- The launcher can tell a fresh process start from a resume of an existing process. Platform behavior; how this maps to head-unit wake outcomes is `unverified`.
- Units report the API level the launcher actually runs on. `unverified`: firmware is known to falsify the displayed Android version (`android-platform-headunits.md` 11.5); whether `SDK_INT` itself is affected is unknown (same file, Risks). Fix routes must not crash when the reported level is wrong.
- Storage mount state is observable by an ordinary app. `unverified` on head units.
- The local log and safe-mode state live in app-private storage that survives an app update but not an uninstall. Platform behavior; head-unit firmware that wipes app data on update is `unverified` (`_gap-check.md`, "Update and distribution").

## Catalog rows proposed (analyst to add when the catalog is next edited)

- SYS-07 Start-path resilience (REQ-SYS-001 to -004), MUST.
- SYS-08 Autostart chain with delays and end state (REQ-SYS-020 to -022), SHOULD.
- SYS-09 Resume last audio after start (REQ-SYS-023), SHOULD.
- SYS-10 Safe mode and local crash log (REQ-SYS-050 to -052), MUST for -050, SHOULD for the rest.
- CORE-11 gains "home-role health check and Leave action" (REQ-SYS-010 to -013).

## Cut or deferred

Rejected or postponed candidates for this domain, with the reason.

- Startup volume (fixed or restored volume at power-on). Deferred: evidence is snippet-only (`user-pain-points.md` Rank 11), and no source shows a third-party launcher setting head-unit volume; on MCU-amplifier units Android stream volume has no effect (`radio-integrations.md` section 13; `agama.md` manual 4.6). Revisit with a hardware adapter.
- Audio-source conflict arbitration (pausing radio when a streaming app resumes, ducking for navigation). Deferred: research did not run, and the one radio-ducking report needs a vendor sysfs node (`radio-integrations.md` section 13, single `web (snippet)`). Only REQ-SYS-030 (the launcher does not cause conflicts) and the "no other session playing" check in REQ-SYS-023 remain.
- Launcher "sleep mode" that stops services on power loss (AGAMA manual 4.8). Cut as a separate feature: REQ-SYS-042 already stops launcher work whenever home is hidden, which covers the driver-visible effect without a power signal the launcher cannot read reliably.
- Reacting to ACC_ON or vendor wake broadcasts. Cut: does not work on Android 8+ on FYT (`android-platform-headunits.md` 3.9); no action strings documented for any family.
- Restoring the last foreground app (not only audio) after wake, as an automatic behavior. Deferred: covered by the user-defined autostart end state (REQ-SYS-020); restoring "whatever was in front" could reopen a video or settings screen while driving, and no source reports drivers asking for it beyond media and navigation.
- Restarting other apps' background services or accessibility after wake (Tasker helper-app approach). Cut: one owner's helper did not fully work (`user-pain-points.md` Rank 1), and no app-side fix exists for accessibility (`android-platform-headunits.md` 4.4).
- A privileged system-signed build to stay resident across sleep and own the boot screen. Deferred to architect and security-reviewer: depends on the public AOSP test key on some FYT firmware, fails on vendor-keyed firmware, and carries boot-failure risk (`android-platform-headunits.md` 11.1, 11.2, feature idea 12).
- "Restart launcher" home widget (CarWebGuru). Cut: vanity once safe mode and crash-loop recovery exist; a driver does not need a restart button on home.
- Remote crash reporting with automatic upload (catalog SYS-04 as written). Deferred: needs a backend, a consent flow and a privacy decision that nothing in the research covers (`_gap-check.md`, "Privacy and data handling"). The local log plus user export (REQ-SYS-052, REQ-SYS-222) gives support the same data without a network path.
- Embedded navigation or app windows inside home (picture-in-picture panes). Deferred: needs platform signing, root or Shizuku, and compatibility "varies heavily by head unit ROM" (`android-platform-headunits.md` 8.4; `user-pain-points.md` Risks). Highly requested, so it stays on the list for the architect's privileged-build assessment.
- Split screen driven by an accessibility service. Cut: manufacturer-dependent, slow on weak hardware, and switched off by units after reboot (`other-launchers-and-oem-uis.md` items 8 and Risks; `android-platform-headunits.md` 7.3). REQ-SYS-131 keeps only the standard best-effort request.
- Automatic thermal throttling of launcher effects. Deferred to the performance-level spec: the thermal API is absent below Android 10/11, which covers most likely target units (`performance-low-end-android.md` 3.8).
- Brightness by ambient light sensor. Deferred: no head-unit source on light sensors being present or readable; LiteDash claims it (`other-launchers-and-oem-uis.md` section 2) but nothing confirms it on the target families.
