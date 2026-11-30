# Vehicle data: head-unit adapters (CAN/MCU) and steering wheel keys

Status: draft
Catalog ref: HW-01, HW-03, HW-05, PLUG-06. Parent spec: `vehicle-data-obd-can.md` (signal model, source table, simulator, cut list).
Hardware: CAN (decoder box behind the head-unit MCU, reached only through vendor firmware), steering-wheel keys (resistive KEY1/KEY2 learned by the MCU, or CAN keys from the decoder box). Device classes are named per requirement.

## Goal

Drivers expect the steering wheel buttons to keep working after they install a new launcher, and to control what they are listening to. User reports rank this second among head-unit pains: keys work under the stock launcher and stop under a third-party one, or work in one player and not another (user-pain-points rank 2; agama pain points). Installers want to know at a glance whether the unit's car data link and wheel keys reach the launcher at all, because units with the same chipset run unrelated firmware (canbus F7). This spec defines the adapter layer that hides per-family differences, the generic path that works without vendor access, steering wheel key delivery and mapping, and the guided learning that replaces per-car code tables nobody has published.

Evidence status, stated once: **no vendor-documented API exists for any firmware family** (canbus headline, F10). Every vendor identifier in canbus F3-F6 is reverse-engineered, several are self-declared unconfirmed by their only source, and the research notes that a small model summarised the pages. This spec therefore names families and mechanisms by research section only and puts every family-specific behaviour behind a spike on a real unit.

Phasing: CAN and head-unit adapters come after the launcher core (owner direction). The generic adapter and the key mapping engine are useful on every unit and come first.

## Boundaries with other specs

- Adapters are data-provider plugins (NFR-EXT-008); their signals use the contract in `widgets-and-plugin-platform-data-providers.md`. Plugin rebind back-off and quarantine are REQ-PLUG-134 and REQ-PLUG-135.
- Sending a captured media command to the displayed player is REQ-MEDIA-015 (`media-phone-navigation.md`). This spec captures and maps keys only.
- Standard key injection for tests is REQ-ENG-007; the vehicle-event timeline on an emulator is REQ-ENG-009.
- The unit check screen and capability report (system domain) may host the adapter status card of REQ-VEH-202.

## Requirements

### Adapter layer

- REQ-VEH-200 (MUST): Head-unit specific code lives in adapters behind one interface. An adapter declares, per capability (keys, ACC, reverse, handbrake, illumination, speed, voltage), one of `works`, `unverified`, `unsupported`, and the privilege it needs (`none`, `shell`, `root`). The launcher core contains no family-specific code.
  - Acceptance: a unit test registers the fake adapter with mixed capability states; the launcher reads them through the interface only; a build check finds no vendor package names outside adapter modules.
  - Evidence: NFR-EXT-008; canbus "What an adapter layer must abstract" items 1-9. Hardware: none.
- REQ-VEH-201 (MUST): The firmware family is detected from firmware markers (installed packages, system properties, registered binder names), never from the SoC name or the reported Android version. Detection rules are data, not code, so a rule fix ships without a launcher change.
  - Acceptance: a unit test runs the detector over synthetic snapshots for each rule and for a snapshot matching none, returning the expected family or `generic`; a snapshot with a FYT-style SoC string but no markers returns `generic`.
  - Evidence: canbus F7 (UIS7862 ships under FYT, TopWay and QF); F4 item 14 (units misreport Android version). The marker strings themselves are reverse-engineered and must be confirmed on a unit before a rule is enabled (spike). Hardware: none for the test.
- REQ-VEH-202 (MUST): A status card in settings shows the detected family, whether the vehicle data link is connected, whether wheel keys were received in this session, and each capability state in plain words.
  - Acceptance: with the fake adapter reporting each state combination, the card text matches the expected strings.
  - Evidence: canbus idea 1; carwebguru 9 (compatibility self-test with plain-language results); F8 (one launcher shows this). Hardware: none for the test.
- REQ-VEH-203 (MUST): Adapters are read-only. No adapter calls a vendor write path (for example the FYT module command call described in canbus F4 item 12) or sends anything to the decoder box. A write capability, if ever added, is a separate permission and a separate security review.
  - Acceptance: a contract test fails if the adapter interface gains a method that sends commands to the vehicle; security review of each adapter confirms no write call.
  - Evidence: canbus F4 item 12 (the vendor command call can actuate car functions), risk 2, idea 8; plugin 4.6 and F34. Hardware: none.
- REQ-VEH-204 (MUST): An adapter binding to a vendor service handles service-not-ready at boot, bind calls that succeed but never connect, null binders and binder death: it times out, retries with backoff, and reports `source-offline` meanwhile.
  - Acceptance: fake-adapter scenarios for each failure return to `connected` when the fake service becomes available, with no hang on the main thread.
  - Evidence: canbus F4 item 11 (silent bind failure, no reconnect after death); plugin F25. Hardware: none for the test.
- REQ-VEH-205 (MUST): The base launcher needs no root and no shell. Capabilities that need a shell are off by default, labelled with their privilege, and enabled per capability by the user.
  - Acceptance: on an emulator with no shell service, every adapter capability needing a shell reports `unsupported` with privilege `shell`, and the launcher runs normally.
  - Evidence: canbus F4 item 8 (FYT keys need a shell property), risk 4; radio 13 open question 2. Hardware: none.
- REQ-VEH-206 (SHOULD): Signals from a head-unit adapter feed the same signal ids as OBD (speed, voltage, outside temperature), so a widget works with either source.
  - Acceptance: with the fake adapter and a replayed OBD session both providing speed, the speed widget shows either according to REQ-VEH-008.
  - Evidence: canbus idea 7; obd2 4.1. Hardware: CAN via head-unit adapter (unit with decoder box).
- REQ-VEH-207 (SHOULD): A guided learning flow lets the user map a raw adapter code to a signal by operating the control (for example "open the driver door now", three times); the flow ranks codes that changed in step with the user's actions and asks for confirmation.
  - Acceptance: a unit test feeds a synthetic event stream in which one code toggles with each prompt and others change randomly; the toggling code ranks first and the confirmed mapping is stored.
  - Evidence: canbus idea 3, F4 item 5 (per-car codes conflict), F8 (one launcher's Signal Finder; no code may be reused). Hardware: CAN via head-unit adapter for real use.

### Family adapters

Each family adapter is a separate deliverable, gated by a spike on a real unit of that family. The spikes record logcat, installed packages, properties and broadcast traffic, and turn `unverified` capabilities into `works` or `unsupported`.

- REQ-VEH-210 (SHOULD): An FYT/SYU adapter reads ignition, reverse, speed and key events from the vendor toolkit service described in canbus F4, without shell, where the unit allows it.
  - Acceptance: on a real FYT unit (spike), the status card shows the family, at least one capability moves to `works`, and a replay of the recorded session passes the adapter's JVM tests.
  - Evidence: canbus F4 (best-documented family; all `web`, reverse-engineered; FYTCanbusMonitor has no licence, so identifiers only). Hardware: FYT/SYU unit (for example UIS7862 or UIS8581 with FYT firmware) and decoder box.
- REQ-VEH-211 (COULD): An MTC/HCT adapter receives key broadcasts as described in canbus F3, handling both broadcast forms reported until a device test shows which is live.
  - Acceptance: on a real MTC unit (spike), pressing a wheel key shows the key on the key test screen.
  - Evidence: canbus F3 items 1-3 (conflict between old and new broadcast; one form `unverified`). Hardware: MTCx/HCT unit (Rockchip PX5/PX6/PX30).
- REQ-VEH-212 (COULD): Adapters for TopWay, HCN, QF and Nowadays are added only after a spike on a real unit of that family confirms the path.
  - Acceptance: no adapter for these families is enabled without a recorded spike result in the backlog.
  - Evidence: canbus F5, F6 (single source, mostly self-declared unconfirmed). Hardware: unit of the named family.

### Steering wheel keys

- REQ-VEH-220 (MUST): The generic adapter (no vendor access) receives standard Android media key events delivered to the launcher while it is in front, and media button events routed to the launcher's media session if it holds one.
  - Acceptance: a Robolectric test dispatches `KEYCODE_MEDIA_NEXT`, `PREVIOUS`, `PLAY_PAUSE`, and volume keys to the home activity and sees each in the key stream. Whether real units deliver wheel keys this way is unknown (spike).
  - Evidence: canbus F10 ("whether any family delivers wheel keys as KeyEvent ... no source found"), gap list; radio 13 (FytHWOneKey injects media key events). Hardware: steering-wheel keys learned by the unit (any family) for real use.
- REQ-VEH-221 (MUST): A key test screen shows each key the launcher receives (source adapter, normalised key, raw code, press and release) so the user can see which keys arrive.
  - Acceptance: the fake adapter emits three keys; the screen lists them with raw codes in order.
  - Evidence: user-pain-points idea 2 (key test screen; users cannot tell why keys work in one app); carwebguru 9 (key compatibility check). Hardware: none for the test.
- REQ-VEH-222 (MUST): Raw key codes are normalised per adapter to a fixed set of logical keys (next, previous, play/pause, volume up, volume down, mute, mode, phone, voice). Raw codes that do not map are still shown on the key test screen and can be mapped by the user.
  - Acceptance: the fake adapter's code table maps known codes; an unknown code appears as raw and becomes mappable.
  - Evidence: canbus F3 item 2 (codes differ per unit), F2 (Hiworld key byte for one box). Hardware: steering-wheel keys for real use.
- REQ-VEH-223 (MUST): Wheel next, previous and play/pause captured by any adapter are handed to the media command routing of REQ-MEDIA-015 as logical commands, including while home is in front, unless the user mapped that key to another action.
  - Acceptance: with a fake media command sink, a wheel `next` from the fake adapter produces exactly one `next` command; after remapping `next` to an app, it produces none.
  - Evidence: user-pain-points idea 2 (media key routing to the active player); REQ-MEDIA-015. Hardware: steering-wheel keys.
- REQ-VEH-224 (SHOULD): The user can map each logical key, short and long press separately, to a launcher action (home, open app, next media source, voice) or to any installed app.
  - Acceptance: a unit test maps long-press `mode` to an app and short-press `mode` to home; the fake adapter's press durations trigger the right action. The long-press threshold is a setting.
  - Evidence: canbus idea 2 (stock remap maps only preset functions, F9); several tools exist only for this gap (canbus F3, F4 item 9). Hardware: steering-wheel keys.
- REQ-VEH-225 (MUST): When the firmware takes keys back (for example during projection sessions), the launcher does not fight for them by default; it shows on the status card that keys are not reaching the launcher.
  - Acceptance: the fake adapter reports key ownership lost; the status card shows the state and no re-take attempt is made.
  - Evidence: canbus F4 item 8 (keys reach both apps or are reclaimed during CarPlay; re-taking needs a shell), pain points. Hardware: FYT-class unit with projection for real use.

## Out of scope

- Talking to the decoder box over a serial port: no source shows it is possible without root or a spare port (canbus F2).
- Shell-based key capture on FYT (system property hand-over, canbus F4 item 8): deferred; needs shell, is lost on reboot and conflicts with Android Auto (canbus F4 item 8).
- Key learning in the MCU: internals unknown (canbus F9).
- Accessibility-service key capture: driver-ux says accessibility must not be core (_gap-check); permission lost on some units after sleep (platform 4.5).
- Climate, windows, or any vehicle control.

## Open questions

1. Which firmware family, decoder brand and car does the owner's unit have (canbus open question 1)? This decides the first spike.
2. Do wheel keys reach a default launcher as Android key events on that unit (canbus open question 2)?
3. Is a privileged path (Shizuku or root) acceptable as an opt-in for adapters at all (radio open question 2)?
4. Reverse engineering: legal position per jurisdiction and vendor licence was not researched (radio risks). Needs a human decision before family adapters ship.

## Assumptions

- Vendor identifiers in canbus F3-F6 are as reported; each is unverified until a spike on a real unit confirms it.
- Projects with no licence or restrictive licences (FYTCanbusMonitor, lanceur-308, Dashwheel after a named commit, VwRaiseCanbox GPL-3.0) are used for identifiers only; no code is copied (canbus F8, risk 6).
