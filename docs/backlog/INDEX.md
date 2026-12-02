# Backlog index

Status: consolidated 2026-11-30 by the analyst from `docs/backlog/drafts/*.md`, the specs, `docs/specs/architecture.md` and ADR proposals 0001 to 0016. Drafts are kept for traceability; the `T-NNN-*.md` files in this directory are the backlog.

## File format and conventions

- One file per issue: `docs/backlog/T-NNN-<slug>.md`. Line 1 is the issue title (`# [<area>] <imperative sentence>`); the `Labels:` line lists the labels the issue creator applies; everything from the `agent-meta` block down is the issue body, in the shape of `docs/workflow/issue-schema.md`.
- `depends_on` holds T-ids. T-001 to T-249 were numbered in dependency order. Issues added on 2026-11-30 (T-250 to T-258) and two corrected edges (T-001 needs T-002; T-160 needs T-251) break that: some dependencies now have a higher id. The graph is still acyclic (checked by hand for every new edge). The issue creator must therefore create issues in topological order of `depends_on`, not in id order, and map each T-id to the issue number it gets.
- Cross-spec citations: `requirements` lists only IDs of the issue's own `spec` (the driver checks this). Where an issue also verifies a requirement of another spec, the acceptance item says "verifies REQ-X-NNN of `<spec file>`". Reviewers hold the PR to those items as well.
- `overnight: true` means: once every issue in `depends_on` is closed, the verify list runs unattended on the run machine and in CI with no hardware, no human decision and no unsettled stack choice. Every human gate (ADR acceptance, owner decision, spike on a unit) is an explicit issue in `depends_on`, so an overnight issue cannot start before its gate closes.
- `overnight: false` issues carry the `needs-human` label and a `needs-human:` line in Notes giving the reason.
- Issues whose verify list contains `connectedDebugAndroidTest` or a device command are `overnight: false`: preflight item 2 reports no Android Virtual Device on the run machine. They become eligible only if the owner creates an API 29 AVD and the driver starts it before the run.
- Package root is undecided (HD-01). `files_hint` uses `app/src/main/**/core/<domain>/**`, `…/platform/<domain>/**` and `…/ui/<screen>/**` per `architecture.md` section 3. Rewrite the hints with the literal package path once the applicationId is known (see Concerns).

## Counts

- Issues: 258 (T-001 to T-258).
- `overnight: true`: 134 (T-004, T-005, T-006, T-007, T-058 and T-207 were set to false on 2026-11-30: they edit build files, which the driver always sends to a human).
- Runnable on night one: 0 until T-001 is closed by a supervised run. HD-01 to HD-03 were answered and T-002 was accepted on 2026-11-30, so T-001 is unblocked; it is still supervised. The earlier figures (52 reachable after T-001 and T-002; 67 with T-012 and T-117 accepted; 70 with HD-10) were not recomputed after the 2026-11-30 changes. Direction of change: T-120 and T-130 to T-133 now wait for T-117 (ADR-0001, 0004, 0005), so without T-117 the first figure drops; T-250 (shared seams) is a new first step for most M1 logic; T-160 waits for the sun fixture T-251. Accepting T-012 and T-117 before night one, as HD-03 recommends, remains the main lever.
- These are reachable sets, not a night's output: the driver stops at `max-prs` (25 recommended for night one) and, while all `files_hint` share the `app/src/main/` prefix, runs `:app` issues one at a time.

## Milestones

### M0 Foundation: the launcher can be built and checked without a car
Goal for the driver: nothing below reaches a unit untested. The build exists, the stack decisions are accepted, and release builds cannot carry trackers, test code or the permission that mutes the radio.
Order: T-002 (done 2026-11-30), T-001, T-250, T-003, T-004, T-005, T-006, T-007, T-252, T-008, T-009, T-010, T-011 (done 2026-11-30).
Overnight-eligible (3): T-250, T-003, T-008. T-004 to T-007 edit build files and are supervised. T-009 is supervised because the builder allowlist cannot run `tools/` scripts. T-252 (wire the T-005 to T-007 guards into `ci.yml`) is human work because `.github/` is protected.

### M1 Home survives every ignition
Goal for the driver: after any ignition cycle, crash or power cut the same home comes back, the unit restarts the driver's apps if asked, and the launcher never invites setup work while the car moves. All logic, tested on the JVM.
Order: T-012 to T-048.
Overnight-eligible (32): T-013, T-014, T-015, T-016, T-017, T-018, T-019, T-020, T-021, T-022, T-024, T-025, T-026, T-027, T-028, T-029, T-033, T-034, T-035, T-036, T-037, T-038, T-039, T-040, T-041, T-042, T-043, T-044, T-045, T-046, T-047, T-048.

### M2 A fast, glanceable home on the unit
Goal for the driver: home, dock, drawer, settings and first-run setup appear on the unit, readable at a glance and quick to start, and the owner can always get back to the stock launcher.
Order: T-049 to T-083, plus T-253 (home goldens, after T-060).
Overnight-eligible (5): T-052, T-053, T-054, T-059, T-078.

### M3 Music, navigation, phone and voice one tap away
Goal for the driver: the now-playing card always controls the player shown and survives sleep, wheel keys that arrive as standard keys control it too, the driver can see which keys reach the launcher, the radio and Bluetooth apps are one tap away, and the next turn is visible on home.
Order: T-236 (spike, run early next to T-030 and T-031), T-084 to T-116, then T-231, T-232, T-255 (moved from M7 on 2026-11-30: `user-pain-points.md` Rank 2).
Overnight-eligible (23): T-085, T-087, T-088, T-089, T-090, T-091, T-092, T-093, T-094, T-097, T-099, T-102, T-103, T-104, T-105, T-106, T-107, T-109, T-111, T-112, T-115, T-231, T-232.

### M4 Widgets and plugins that never show a false value
Goal for the driver: widgets show live values, a visible age, or a reason, never a blank or invented number; a broken widget or plugin cannot take home down.
Order: T-117 to T-159, plus T-258 (locale number formatting, after T-121).
Overnight-eligible (20): T-120, T-121, T-122, T-123, T-124, T-125, T-126, T-127, T-128, T-129, T-130, T-131, T-132, T-133, T-134, T-135, T-136, T-137, T-146, T-258.

### M5 Comfortable day and night, a performance level, hands-free start, safe backup
Goal for the driver: the screen dims at night by itself, the launcher runs smoothly at a level the owner picks or Recommend proposes, chosen apps start after ignition, and a layout survives a reflash or a unit swap.
Order: T-251 (sun reference fixture, human), T-160 to T-187.
Overnight-eligible (14): T-160, T-161, T-162, T-166, T-167, T-168, T-169, T-170, T-171, T-180, T-182, T-183, T-184, T-185.

### M6 Honest engine data from a cheap OBD adapter
Goal for the driver: with an ELM327-class adapter the driver sees engine values with their age, gets one clear alert for overheating or a weak battery, and every drive is logged with no start button.
Order: T-188 to T-226, plus T-257 (fake ELM327 defect profiles, after T-209) and T-256 (OBD add-on entries in the picker, after T-206).
Overnight-eligible (30): T-190, T-191, T-192, T-193, T-194, T-195, T-196, T-198, T-199, T-200, T-201, T-202, T-203, T-204, T-208, T-209, T-210, T-211, T-212, T-213, T-214, T-215, T-216, T-217, T-218, T-219, T-220, T-221, T-256, T-257.

### M7 Head-unit integration beyond standard keys
Goal for the driver: wheel buttons that arrive through vendor paths also control the player on screen, and installers see at a glance what the unit gives the launcher.
Order: T-227 to T-230, T-233 to T-235, T-237 to T-239, T-254. (T-231, T-232 and T-236 moved to M3.)
Overnight-eligible (6): T-227, T-228, T-229, T-230, T-233, T-254.

### M8 Verified releases and a stable plugin SDK
Goal for the driver: installers get an APK they can verify and updates without Play services; plugin authors get an SDK that does not break their plugins.
Order: T-240 to T-249.
Overnight-eligible (1): T-241.

## Critical path

The longest chain to a usable home on a real unit runs through hardware and human decisions, not code:

HD-01, HD-02, HD-03 answered and T-002 (accept ADR-0003, ADR-0012) done on 2026-11-30 → T-001 (bootstrap, supervised, now unblocked) → T-009 (emulator profiles) → T-010 (adb measurement script, needs a device) → T-049 (toolkit prototypes) → T-050 (measure on R1, accept ADR-0002; needs HD-07, a named weakest unit) → T-051 (token format ADR) → T-052 (tokens) → T-055 (components) → T-057 (home render) → T-060 (home design) → T-083 (glance checklist on units).

T-057 also needs T-033, T-039 and T-041 from M1, which are overnight work and finish well before T-050 on any realistic schedule. First-run setup (T-068) additionally waits for spike T-030 (default-home route on an API 26 to 28 unit). Every UI issue in M2 to M7 waits for T-050; until a reference unit is named, no UI is built.

## All issues

| id | title | area | size | risk | overnight | depends_on |
|---|---|---|---|---|---|---|
| T-001 | Bootstrap Android project and green CI | infra | M | low | false | T-002 |
| T-002 | Accept ADR-0003 and ADR-0012: build baseline, modules and dependency policy (done 2026-11-30) | infra | S | med | false | |
| T-003 | Fail the build on Android imports in core packages | infra | S | low | true | T-001, T-002 |
| T-004 | Fail the build when the launcher declares the record-audio permission | system | M | low | false | T-001, T-002 |
| T-005 | Fail the build on Play services, analytics, advertising and crash-reporting artifacts | system | S | med | false | T-001, T-002 |
| T-006 | Keep harness code out of release builds | infra | S | med | false | T-001, T-002 |
| T-007 | Fail the build when the release APK exceeds the size budget | infra | S | low | false | T-001, T-002 |
| T-008 | Require a provenance header on every fixture | infra | S | low | true | T-001, T-002 |
| T-009 | Add head-unit emulator profile definitions and an AVD creation script | infra | S | low | false | T-001 |
| T-010 | Add the adb-only measurement script | infra | M | low | false | T-009 |
| T-011 | Accept ADR-0016: benchmark and Baseline Profile modules (done 2026-11-30) | infra | S | med | false | |
| T-012 | Accept ADR-0011: launcher state persistence and config file format | system | S | med | false | T-002 |
| T-013 | Store launcher state with atomic writes and a last-good copy | system | M | med | true | T-001, T-002, T-012, T-250 |
| T-014 | Version the state schema and migrate older versions forward | system | S | med | true | T-013 |
| T-015 | Classify each launcher start as boot, wake, process restart or resume | system | S | low | true | T-001, T-002, T-250 |
| T-016 | Re-check dependent services each time home becomes visible | system | S | low | true | T-001, T-002, T-250 |
| T-017 | Release rebuildable caches when home is hidden or memory is low | system | S | low | true | T-001, T-002 |
| T-018 | Detect crash loops and decide what safe mode suspends | system | S | low | true | T-001, T-002, T-250 |
| T-019 | Keep a capped local log of crashes, freezes and start events with file export | system | M | low | true | T-015 |
| T-020 | Schedule the autostart chain with delays, storage wait and cancel on touch | system | M | low | true | T-015 |
| T-021 | Decide when to resume the last audio session after start | system | S | low | true | T-015 |
| T-022 | Decide when to bring home back to front after power-on | system | S | med | true | T-015 |
| T-023 | Decide the Unknown driving-state policy, the first-run exemption and the Stopped treatment | system | S | med | false | |
| T-024 | Compute driving state with hysteresis and an Unknown policy | system | M | med | true | T-001, T-002, T-250 |
| T-025 | Gate setup actions while moving and add the passenger override | system | S | low | true | T-024 |
| T-026 | Give every screen one restricted value from the driving state | core | S | low | true | T-023, T-024 |
| T-027 | Define the gesture and text-entry policy for the restricted state | core | S | low | true | T-026 |
| T-028 | Model the two-step passenger override confirmation | core | S | low | true | T-025 |
| T-029 | Evaluate default-home status and choose the fix route | system | S | low | true | T-001, T-002 |
| T-030 | Spike: confirm default-home detection on API 26 to 28 units and accept ADR-0008 | system | S | med | false | |
| T-031 | Record start-path, wake, default-home and cover behavior on the reference units | system | M | low | false | |
| T-032 | Add reusable wake-scenario commands | system | M | med | false | T-009 |
| T-033 | Compute window class and home grid geometry | core | S | low | true | T-001, T-002 |
| T-034 | Compute dock capacity and composition | core | S | low | true | T-001, T-002 |
| T-035 | Compute drawer pages | core | S | low | true | T-033 |
| T-036 | Model home pages, dock, slots and layout templates | core | M | low | true | T-033 |
| T-037 | Commit an edit session as one durable write | core | S | med | true | T-013, T-036 |
| T-038 | Build the installed-app catalog model with hide and sort | core | S | low | true | T-001, T-002 |
| T-039 | Resolve slot targets to available, disabled or missing | core | S | low | true | T-036, T-038 |
| T-040 | Seed the first-run layout from default apps and found vendor apps | core | M | low | true | T-036, T-038 |
| T-041 | Record launch history for the recent slot and frequent strip | core | S | low | true | T-036 |
| T-042 | Match and rank drawer search results | core | S | low | true | T-038, T-041 |
| T-043 | Register shell setup actions with the driving policy and add the first-run exemption | core | S | med | true | T-023, T-025 |
| T-044 | Build the settings registry with depth check and search | core | M | low | true | T-001, T-002 |
| T-045 | Resolve feature permission and capability status | core | M | med | true | T-001, T-002 |
| T-046 | Run first-run setup as a resumable step machine | core | S | low | true | T-045 |
| T-047 | Build the unit capability report model and export text | system | S | low | true | T-001, T-002, T-250 |
| T-048 | Summarize unit check results for the setup unit step | core | S | low | true | T-045, T-047 |
| T-049 | Build the Views and Compose toolkit prototypes | infra | M | med | false | T-001 |
| T-050 | Measure the toolkit prototypes on the weakest unit and accept ADR-0002 | infra | S | high | false | T-010, T-049 |
| T-051 | Decide the token source format and generation | design | S | med | false | T-050 |
| T-052 | Generate platform resources from one token data source | design | M | low | true | T-051 |
| T-053 | Test token contrast, tiers and grid | design | S | low | true | T-052 |
| T-054 | Scan UI sources for literals, effects, layout animation, marquee and compliance claims | design | S | low | true | T-052 |
| T-055 | Build the Tier D component set | design | M | med | false | T-052 |
| T-056 | Decide the JVM screenshot-test library | infra | S | med | false | T-050 |
| T-057 | Render home slots with placeholders, missing-app state, recent slot and page control | core | M | med | false | T-033, T-039, T-041, T-055 |
| T-058 | Add the screenshot test rule for every head-unit profile in day and night themes | infra | M | med | false | T-009, T-056, T-057 |
| T-059 | Check touch-target and label sizes at every profile and driver side | infra | S | low | true | T-058 |
| T-060 | Apply the home design to the slot renderer | core | M | med | false | T-057 |
| T-061 | Build the dock and quick settings panel | core | M | med | false | T-027, T-034, T-036, T-041, T-055 |
| T-062 | Edit the home layout in place, parked only | core | M | med | false | T-037, T-043, T-057 |
| T-063 | Apply edit mode by tap-to-place with undo and reset | core | M | med | false | T-027, T-062 |
| T-064 | Show the app drawer with search, hidden apps and frequent strip | core | M | low | false | T-038, T-042, T-043, T-055 |
| T-065 | Apply the drawer design: tiles, paging, voice entry | core | M | med | false | T-027, T-035, T-064 |
| T-066 | List and pin app-published shortcuts | core | S | low | false | T-057, T-063, T-064 |
| T-067 | Add the Android default-home adapter, home notice and Leave action | system | M | med | false | T-029, T-030, T-055 |
| T-068 | Build the first-run setup screens | core | M | med | false | T-040, T-043, T-046, T-048, T-055, T-067 |
| T-069 | Apply the setup step layout | core | M | med | false | T-068 |
| T-070 | Build settings screens with search and the status list | core | M | low | false | T-043, T-044, T-045, T-055 |
| T-071 | Probe Android capabilities and show the unit check screen | system | M | low | false | T-047, T-070 |
| T-072 | Show safe-mode home with suspended items and re-enable actions | system | M | med | false | T-013, T-018, T-057, T-067 |
| T-073 | Draw home from persisted state before any provider binds, on every start path | system | M | med | false | T-013, T-032, T-057 |
| T-074 | Survive being covered at any moment and stop work while hidden | system | M | med | false | T-020, T-073 |
| T-075 | Keep home stable under system resize and split screen | system | M | med | false | T-057 |
| T-076 | Record vendor app package names on the owner's units | core | S | low | false | T-040 |
| T-077 | Build the accessibility and localization test harness | design | M | med | false | T-055 |
| T-078 | Add performance fields to the unit check report | system | S | low | true | T-047 |
| T-079 | Add startup and frame-timing benchmarks | infra | M | med | false | T-011, T-057 |
| T-080 | Package the Baseline Profile and report compilation state | infra | M | med | false | T-078, T-079 |
| T-081 | Enable StrictMode in debug builds and test startup for violations | core | S | low | false | T-057 |
| T-082 | Write the head-unit performance checklist and results template | infra | S | low | false | T-010 |
| T-083 | Run the head-unit legibility and glance checklist | design | M | med | false | T-060, T-061 |
| T-084 | Accept ADR-0006: notification access and fallbacks for media and guidance | media | S | med | false | |
| T-085 | Add the fake media-session test kit and the seven regression scenarios | media | M | low | true | T-001, T-002, T-084 |
| T-086 | Register the notification listener and re-check access on resume and disconnect | media | M | med | false | T-016, T-045, T-084 |
| T-087 | Select the controlled session and keep last-known state across player death | media | M | low | true | T-085 |
| T-088 | Persist last-known media state and render it before the listener connects | media | S | low | true | T-013, T-087 |
| T-089 | Build the now-playing card state presenter | media | M | low | true | T-045, T-087 |
| T-090 | Send transport commands to the displayed session and reflect the reported state | media | S | low | true | T-087 |
| T-091 | Throttle progress and allow seek only while parked | media | S | low | true | T-024, T-089 |
| T-092 | Load album art off the main thread, downscaled and cached | media | S | low | true | T-001, T-002, T-084 |
| T-093 | Resolve the Radio, Bluetooth-music and Bluetooth-phone slots from the shared vendor table | media | S | low | true | T-040, T-084 |
| T-094 | Pin a player and list picker candidates | media | S | low | true | T-087, T-093 |
| T-095 | Render the now-playing card and player picker from the presenter state | media | M | med | false | T-055, T-089, T-094 |
| T-096 | Let the user assign slots to vendor apps without a launcher entry | media | M | med | false | T-025, T-093 |
| T-097 | Present the radio and Bluetooth-music cards in session or shortcut mode | media | S | low | true | T-089, T-093 |
| T-098 | Spike: transport-only fallback through media keys when session access is unavailable | media | S | med | false | T-084 |
| T-099 | Supply "was playing at sleep" and execute the resume decision | media | S | low | true | T-021, T-087, T-088 |
| T-100 | Spike: find the call-state source and confirm the phone slot on the reference unit | media | S | med | false | T-086 |
| T-101 | Spike: identify voice-assistant handlers on the reference unit | media | S | low | false | |
| T-102 | Route hardware media commands to the displayed session | media | S | low | true | T-090 |
| T-103 | Expose media facts to the unit check report | media | S | low | true | T-045, T-047, T-093 |
| T-104 | Resolve the phone tile state and its launch target | media | S | low | true | T-093 |
| T-105 | Present the call strip from a call-state source | media | S | low | true | T-100 |
| T-106 | Resolve the voice button target and the policy-gated chooser | media | S | low | true | T-025, T-101 |
| T-107 | Apply the notification policy: no mirrored content, own messages deferred while moving | media | S | low | true | T-024, T-084 |
| T-108 | Validate media integration hands-on on the reference unit | media | M | med | false | T-095, T-096, T-097, T-099, T-102 |
| T-109 | Choose the navigation app and open it without losing the route | nav | S | low | true | T-025, T-084 |
| T-110 | Spike: capture guidance notification fixtures from navigation apps | nav | M | med | false | T-086 |
| T-111 | Model the guidance widget states, throttle and truncation | nav | M | low | true | T-045, T-084 |
| T-112 | Extract guidance with a versioned per-app rule set and a generic fallback | nav | M | low | true | T-110, T-111 |
| T-113 | Render the guidance widget | nav | S | low | false | T-055, T-111 |
| T-114 | Make the home layout usable as a split-screen pane | nav | M | med | false | T-075, T-095, T-113 |
| T-115 | Gate "open navigation beside" behind a per-unit capability check | nav | S | low | true | T-047, T-109 |
| T-116 | Validate navigation handoff, guidance and split view hands-on | nav | S | med | false | T-112, T-114, T-115 |
| T-117 | Accept ADR-0001, ADR-0004 and ADR-0005: plugin transport, AppWidget hosting, signal broker | plugins | S | med | false | |
| T-118 | Accept ADR-0015: signal recording and replay format | plugins | S | low | false | |
| T-119 | Spike: AppWidget failure containment and bind-grant persistence on Android 9 and 10 | widgets | M | med | false | T-001 |
| T-120 | Add the signal declaration schema and its validator | plugins | S | low | true | T-001, T-002, T-117 |
| T-121 | Build the unit conversion module | design | M | low | true | T-001, T-002 |
| T-122 | Build the clock and date formatter | design | S | low | true | T-001, T-002 |
| T-123 | Add the v1 signal catalogue with IDs, canonical units and ranges | plugins | S | med | true | T-117, T-120, T-121 |
| T-124 | Add the broker last-value cache and staleness state machine | plugins | S | low | true | T-120, T-250 |
| T-125 | Add broker subscription fan-out, visibility-driven subscribe and rate coalescing | plugins | M | low | true | T-124 |
| T-126 | Add per-signal source preference and fallback | plugins | S | low | true | T-125 |
| T-127 | Add the simulated provider with deterministic scenarios | plugins | M | low | true | T-125 |
| T-128 | Add a replay provider for recorded signal logs | plugins | S | low | true | T-118, T-127 |
| T-129 | Validate incoming plugin samples and batches | plugins | S | med | true | T-120 |
| T-130 | Add the plugin protocol version compatibility check | plugins | S | low | true | T-001, T-002, T-117 |
| T-131 | Add plugin quarantine policy and rebind back-off | plugins | S | low | true | T-001, T-002, T-117, T-250 |
| T-132 | Add the request deadline tracker that drops late replies | plugins | S | low | true | T-001, T-002, T-117, T-250 |
| T-133 | Add the plugin grant model keyed by package and signing certificate | plugins | S | med | true | T-001, T-002, T-117 |
| T-134 | Map broker quality and provider status to widget display states | widgets | S | low | true | T-124, T-127 |
| T-135 | Map widget and media states to card presentation and placeholder timing | core | M | low | true | T-089, T-134 |
| T-136 | Add multi-state slot cycling and automatic priority switching | widgets | S | low | true | T-001, T-002, T-250 |
| T-137 | Build the widget picker source model with AppWidget feature gating | widgets | S | low | true | T-130 |
| T-138 | Host AppWidgets: ID allocation, bind and refusal flow, configuration outcomes | widgets | M | med | false | T-057, T-117, T-119, T-137 |
| T-139 | Contain failing AppWidgets and enforce the per-widget image limit | widgets | M | high | false | T-138 |
| T-140 | Restore widget layout after process death and rebind on every resume | widgets | M | med | false | T-013, T-134, T-138 |
| T-141 | Discover plugins by intent action, read metadata, rescan on resume | plugins | M | med | false | T-117, T-130 |
| T-142 | Implement plugin IPC contract v1 and its handshake | plugins | M | high | false | T-117, T-125 |
| T-143 | Authenticate plugin peers and forbid unverified entry points | plugins | M | high | false | T-133, T-142 |
| T-144 | Add SDK base classes with launcher caller verification | plugins | M | high | false | T-142 |
| T-145 | Define the widget-pack declarative contract | plugins | M | med | false | T-052, T-117, T-134 |
| T-146 | Add the read-only API-surface test for the data-provider contract | plugins | S | med | true | T-142 |
| T-147 | Add one sample plugin per type and build them in CI | plugins | M | med | false | T-142, T-144, T-145 |
| T-148 | Add the built-in GPS speed provider | vehicle | S | med | false | T-123, T-125 |
| T-149 | Render the built-in clock widget | widgets | S | low | false | T-055, T-122, T-134 |
| T-150 | Render the built-in signal and speed widgets | widgets | M | low | false | T-121, T-123, T-134, T-149, T-258 |
| T-151 | Build the plugin manager screen | plugins | M | med | false | T-070, T-131, T-141 |
| T-152 | Build the per-plugin data-access grant screen | plugins | S | med | false | T-133, T-151 |
| T-153 | Gate widget editing and apply AppWidget driving treatment by driving state | widgets | S | med | false | T-025, T-062, T-138 |
| T-154 | Add the shortcut-provider contract and placed shortcuts | plugins | S | med | false | T-142, T-144 |
| T-155 | Build the shared fault-injection test plugin | plugins | M | med | false | T-142 |
| T-156 | Mark demo and simulated values on every widget | widgets | S | med | false | T-058, T-127, T-150 |
| T-157 | Feed the data-provider sample from a replay fixture and test it end to end | plugins | M | med | false | T-128, T-147, T-156 |
| T-158 | Test plugin discovery, grant and removal end to end on the emulator | plugins | M | med | false | T-141, T-147, T-152 |
| T-159 | Device test: provider survival, widget restore and bind grant across sleep | plugins | S | med | false | T-140, T-147 |
| T-160 | Compute sunrise and sunset offline | system | S | low | true | T-001, T-002, T-250, T-251 |
| T-161 | Resolve day or night from the chosen source with delay and override | system | M | low | true | T-160 |
| T-162 | Round stored location and redact it from diagnostics exports | system | S | low | true | T-019 |
| T-163 | Apply day and night brightness with a verified write or launcher-only dimming | system | M | med | false | T-070, T-161 |
| T-164 | Switch day and night in place without reloading home | system | S | low | false | T-057, T-161 |
| T-165 | Accept ADR-0013: performance level registry and Recommend inputs | system | S | med | false | |
| T-166 | Model performance levels with a cumulative capability registry | system | S | low | true | T-001, T-002, T-165 |
| T-167 | Combine level, reduce motion and the moving stop into one motion policy | system | S | low | true | T-166 |
| T-168 | Compute the Recommend proposal from measurements and signals | system | S | low | true | T-166 |
| T-169 | Add misleading-unit fixtures and threshold provenance to the Recommend tests | system | S | low | true | T-168 |
| T-170 | Suggest a lower level after sustained jank | system | S | low | true | T-043, T-166 |
| T-171 | Add the last Recommend result to the unit check report | system | S | low | true | T-047, T-168 |
| T-172 | Run the Recommend frame workload and collect frame timings | system | M | med | false | T-050, T-168 |
| T-173 | Build the performance level and Recommend screens | system | S | low | false | T-070, T-167, T-171, T-172 |
| T-174 | Apply the settings root, row and performance screen design | core | M | med | false | T-055, T-070, T-173 |
| T-175 | Calibrate Recommend thresholds and level contents on reference units | system | M | med | false | T-082, T-172, T-173 |
| T-176 | Apply driving state to home: stop decorative motion and show what is not restricted | system | S | low | false | T-024, T-057, T-167 |
| T-177 | Spike: test chained app starts on API 29+ units for the autostart chain | system | S | high | false | T-031 |
| T-178 | Wire the autostart chain to Android and add its settings screen | system | M | med | false | T-020, T-025, T-070, T-177 |
| T-179 | Bring home to front after power-on on units that allow it | system | S | high | false | T-022, T-177 |
| T-180 | Define configuration schema v1 and round-trip it | system | M | med | true | T-012, T-036, T-041 |
| T-181 | Validate, preview and atomically apply an imported configuration | system | M | high | false | T-013, T-180 |
| T-182 | Migrate older file schemas and reject newer ones | system | S | med | true | T-014, T-180 |
| T-183 | Reflow an imported layout onto a different unit | system | S | low | true | T-039, T-180 |
| T-184 | Keep automatic configuration snapshots | system | S | low | true | T-181 |
| T-185 | Export layout-only and theme-only share files | system | S | low | true | T-180 |
| T-186 | Build backup, restore, snapshot and share screens | system | M | med | false | T-070, T-181, T-183, T-184, T-185 |
| T-187 | Verify export and import through the system file picker on real units | system | S | med | false | T-186 |
| T-188 | Decide the vehicle defaults: speed source, alert limits, trip retention | vehicle | S | med | false | |
| T-189 | Accept ADR-0007 and ADR-0010: vehicle state sources and head-unit adapter contract | vehicle | S | med | false | |
| T-190 | Map vehicle source states to unavailability reasons | vehicle | S | low | true | T-123, T-127 |
| T-191 | Declare bounded smoothing and the default source for vehicle speed | vehicle | S | low | true | T-123, T-124, T-126 |
| T-192 | Feed speed, gear and handbrake into the driving state | vehicle | S | med | true | T-024, T-123, T-125 |
| T-193 | Publish the unit.awake proxy signal | vehicle | S | low | true | T-123, T-125, T-189 |
| T-194 | Add vehicle scenarios to the simulated provider | vehicle | M | low | true | T-123, T-127 |
| T-195 | Extend recordings with raw OBD lines and adapter events | vehicle | S | low | true | T-128 |
| T-196 | Record sessions on the unit with VIN masking | vehicle | S | med | true | T-195 |
| T-197 | Verify vehicle signals recover after process death without a boot broadcast | vehicle | S | med | false | T-032, T-193, T-194 |
| T-198 | Evaluate threshold alerts with hysteresis and stale suppression | vehicle | M | med | true | T-123, T-124 |
| T-199 | Apply the default coolant and voltage alert limits | vehicle | S | low | true | T-188, T-194, T-198 |
| T-200 | Segment trips automatically from driving state and unit.awake | vehicle | M | low | true | T-024, T-193, T-194 |
| T-201 | Persist trips so they survive power loss | vehicle | M | med | true | T-013, T-200 |
| T-202 | Show trip fuel only where the vehicle supports a valid method | vehicle | S | low | true | T-200 |
| T-203 | Offer only supported vehicle signals in the widget picker | vehicle | S | low | true | T-123, T-137 |
| T-204 | Model the warning-light tile and its parked-only code list | vehicle | S | low | true | T-024, T-123, T-194 |
| T-205 | Render the warning-light tile, code list and alert presentation | vehicle | M | med | false | T-055, T-198, T-204 |
| T-206 | Accept ADR-0009: OBD provider packaging, process and memory budget | vehicle | S | med | false | T-117 |
| T-207 | Create the :vehicle-obd module and parse ELM327 responses | vehicle | M | low | false | T-001, T-002, T-206 |
| T-208 | Decode standard PIDs and adapter voltage | vehicle | S | low | true | T-207 |
| T-209 | Build the fake ELM327 core | vehicle | M | low | true | T-207 |
| T-210 | Enforce the read-only command allow-list | vehicle | S | med | true | T-207 |
| T-211 | Decode PID support masks and trouble codes | vehicle | S | low | true | T-207 |
| T-212 | Serialize requests on the adapter link | vehicle | S | low | true | T-209, T-210 |
| T-213 | Initialise, probe and classify the adapter | vehicle | M | low | true | T-212, T-257 |
| T-214 | Cache the vehicle profile: protocol and supported PIDs | vehicle | S | low | true | T-211, T-213 |
| T-215 | Schedule polling by subscription and rate class | vehicle | M | med | true | T-211, T-212 |
| T-216 | Learn expected response counts and disable them on anomaly | vehicle | S | med | true | T-214, T-215 |
| T-217 | Recover the adapter link after resets and drops | vehicle | M | med | true | T-213, T-214, T-257 |
| T-218 | Stop polling on sleep or engine off, and release the adapter on request | vehicle | S | med | true | T-217 |
| T-219 | Rank paired devices and build the OBD setup hints | vehicle | S | low | true | T-207 |
| T-220 | Expose the fake ELM327 over TCP | vehicle | S | low | true | T-209 |
| T-221 | Audit simulator requests against the read-only allow-list | vehicle | S | low | true | T-209 |
| T-222 | Package the OBD provider as an isolated, caller-checked service | vehicle | M | high | false | T-142, T-143, T-206, T-215, T-218 |
| T-223 | Implement the Bluetooth Classic transport | vehicle | M | med | false | T-212, T-222 |
| T-224 | Implement the USB serial transport with a remembered grant | vehicle | M | med | false | T-212, T-222 |
| T-225 | Spike: measure OBD-active CPU and memory on the weakest unit | vehicle | S | med | false | T-222, T-223 |
| T-226 | Spike: OBD link behaviour on the owner's unit and car | vehicle | M | med | false | T-196, T-223 |
| T-227 | Define the head-unit adapter interface and capability model | vehicle | M | med | true | T-123, T-189 |
| T-228 | Build the fake head-unit adapter | vehicle | S | low | true | T-227 |
| T-229 | Detect the firmware family from rule data | vehicle | S | low | true | T-227 |
| T-230 | Make vendor-service binding resilient | vehicle | S | low | true | T-131, T-228 |
| T-231 | Normalise wheel keys and map short and long presses | vehicle | M | low | true | T-102, T-189 |
| T-232 | Receive standard media key events on home and feed the key stream | vehicle | S | low | true | T-231 |
| T-233 | Build the adapter status model, including key ownership | vehicle | S | low | true | T-047, T-229, T-231 |
| T-234 | Add key-event injection helpers and a test key recorder | infra | S | low | false | T-009 |
| T-235 | Play vehicle-event timelines on debug builds | vehicle | M | med | false | T-006, T-228 |
| T-236 | Spike: wheel key delivery and firmware markers on the owner's unit | vehicle | M | med | false | |
| T-237 | Add the adapter status card and adapter sources to the key test screen | vehicle | M | low | false | T-233, T-255 |
| T-238 | Decide on privileged opt-ins and reverse-engineered vendor interfaces | vehicle | S | med | false | |
| T-239 | Implement the FYT/SYU adapter (read-only) | vehicle | M | high | false | T-230, T-236, T-238 |
| T-240 | Accept ADR-0014 and decide the release channel and signing-key custody | system | S | med | false | |
| T-241 | Decide when the launcher may check for updates | system | S | low | true | T-015 |
| T-242 | Verify update APK signatures and hand off to the installer | system | M | high | false | T-240, T-241 |
| T-243 | Decide the project licence, SDK licence and monetization model | infra | S | high | false | |
| T-244 | Report dependency licences and enforce the allow-list | infra | S | med | false | T-243 |
| T-245 | Add the tag-triggered signed release with checksum and fingerprint | infra | M | high | false | T-240 |
| T-246 | Build samples from the published SDK artifact | plugins | S | med | false | T-147 |
| T-247 | Fail CI on incompatible SDK API or IPC changes | plugins | M | med | false | T-142, T-246 |
| T-248 | Document sideload install steps for fast start and notification access | infra | S | low | false | T-001 |
| T-249 | Add the per-release sample checklist and the previous-SDK compatibility job spec | plugins | S | low | false | T-158 |
| T-250 | Add the shared core seams and their test fakes | infra | M | low | true | T-001, T-002 |
| T-251 | Commit sunrise and sunset reference values from a published almanac | system | S | low | false | |
| T-252 | Run the dependency, harness and APK-size guards in CI | infra | S | low | false | T-005, T-006, T-007 |
| T-253 | Record and approve the home screen golden images | infra | S | low | false | T-058, T-060 |
| T-254 | Add the confirmed firmware-family rule from the owner's unit recording | vehicle | S | low | true | T-229, T-236 |
| T-255 | Show which keys the launcher receives on a key test screen | vehicle | S | low | false | T-055, T-070, T-232 |
| T-256 | List OBD widgets in a "needs the OBD add-on" state when no provider is installed | vehicle | S | low | true | T-137, T-203, T-206 |
| T-257 | Add clone defect profiles and recording replay to the fake ELM327 | vehicle | S | low | true | T-209 |
| T-258 | Format numbers with the locale's separators and digits | design | S | low | true | T-121 |

## Human gates, by what they unblock

| Gate | Decision | Unblocks directly |
|---|---|---|
| T-002 | Accept ADR-0003, ADR-0012 (HD-01, HD-02 answered; done 2026-11-30) | every code issue, starting with T-001 (supervised) |
| T-012 | Accept ADR-0011 | state store, layout commit, backup format |
| T-236 | Wheel-key spike on the owner's unit (adb only, no launcher code) | confirmed family rule (T-254), FYT adapter; tells M3 whether standard keys arrive |
| T-251 | Sun reference values from a published almanac | sunrise and sunset (T-160) |
| T-252 | Wire the T-005 to T-007 guards into `ci.yml` | guards run on every PR |
| T-253 | Designer approves the home goldens | home screenshot regression |
| T-023 | HD-10 Unknown policy, first-run exemption, Stopped | restricted value, setup gate |
| T-030 | Spike API 26 to 28 default home, accept ADR-0008 | default-home adapter, setup screens |
| T-050 | ADR-0002 toolkit by measurement on R1 (needs HD-07) | every UI issue |
| T-084 | Accept ADR-0006 | all media and guidance logic |
| T-117 | Accept ADR-0001, 0004, 0005 | signal schema (T-120) and everything after it, plugin compat, quarantine, deadline and grant models (T-130 to T-133), plugin IPC, AppWidget host |
| T-118 | Accept ADR-0015 | replay provider, recordings |
| T-165 | Accept ADR-0013 | performance level and Recommend logic |
| T-188 | HD-15 vehicle defaults | default alert limits |
| T-189 | Accept ADR-0007, 0010 | `unit.awake`, head-unit adapter interface, the key pipeline (T-231, now in M3) |
| T-206 | Accept ADR-0009 | `:vehicle-obd` chain |
| T-238 | HD-12, HD-13 privileged paths and reverse-engineered interfaces | FYT adapter |
| T-240 | ADR-0014, HD-11 release channel and key custody | update hand-off, signed release |
| T-243 | HD-08, HD-17 licence and monetization | licence check |

## Merged, split, dropped and deferred drafts

| Draft | Outcome | Reason |
|---|---|---|
| D-CORE-01 | Split into T-049 (prototypes) and T-050 (measure on R1, accept ADR-0002) | ADR-0002 now defines the protocol; building and measuring need different people and hardware |
| D-CORE-02, D-SYS-01 | Merged into T-012 | ADR-0011 closes both |
| D-PLUG-01 | Became T-117 | ADR-0001, 0004 and 0005 exist and are accepted together |
| D-MEDIA-01, D-VEH-19, D-ENG-14, D-SYS-28 | Became acceptance issues T-084, T-206, T-011, T-240 | The ADRs now exist (0006, 0009, 0016, 0014); the remaining work is acceptance |
| D-SYS-03 | T-030, now also accepts ADR-0008 | The spike confirms the ADR's API 26 to 28 mechanism |
| D-PLUG-30, D-VEH-01 | Merged into T-123 | Same signal list; ADR-0005 owns canonical units |
| D-PLUG-03 conversion part | Moved to T-121 | REQ-UX-221 requires one conversion module; two would drift |
| D-CORE-38 | Merged into T-059 | Same target-size and clipping check; the JVM screenshot run covers all profiles and both driver sides without an emulator |
| D-UX-13 media part | Narrowed in T-135 to field drop-out on top of T-089 | D-MEDIA-07 already builds media card state |
| D-ENG-35 | Split into T-248 (documenter) and T-249 (tester) | Different owners; neither is builder work |
| D-UX-22 | Deferred | Hypothesis feature; the draft itself says cut it if units report density correctly. Re-enter after T-083 records reported density against a ruler |
| D-VEH-45 | Deferred | Guided learning maps raw adapter codes; no adapter delivers raw codes until a family spike (T-236) succeeds |
| D-ENG-22, 25, 26, 27, 31 | Stay withdrawn | Covered by T-172, T-240, T-005, T-014, T-147 |
| D-MEDIA-03, D-MEDIA-11 | Unused ids | Covered by T-045 and T-004 |
| T-058 (2026-11-30) | Split into T-058 (rule and fixture, overnight) and T-253 (home goldens, designer approval) | A builder must not approve its own goldens; host-OS font rendering differs |
| T-209, T-121 (2026-11-30) | Split off T-257 (defect profiles) and T-258 (locale formatting) | Both were likely to exceed the driver's 800-line M limit |
| T-236, T-237 (2026-11-30) | Detection rule moved to T-254; raw key list moved to T-255 | The spike needs no launcher code; the key test screen ships in M3 |
| New (2026-11-30) | T-250, T-251, T-252, T-256 | Shared seams, sun reference fixture, CI wiring of the guards, OBD add-on entries |
| New | T-002, T-003, T-023, T-118, T-165, T-189 | Gates required by the architecture: build-baseline acceptance, the core-package import rule of ADR-0003, the HD-10 decision, and acceptance of ADR-0015, 0013, 0007 and 0010 |

Draft references to vehicle ids were resolved by content, not number: the media and ENG drafts used an older vehicle numbering (for example "D-VEH-25" for the fake ELM327, which is D-VEH-22 and now T-209).

## Requirements verified by issues of another spec

These requirement IDs are verified by issues whose `spec` is another file, so they are cited in acceptance items ("verifies REQ-X-NNN of `<file>`") instead of `requirements:` lines. Since 2026-11-30 every MUST in this table is cited in at least one acceptance item of the named issues (critique: coverage existed only in this table).

| Requirement | Built or checked by |
|---|---|
| REQ-UX-004 (one tier per screen), REQ-UX-019 (visible control for every function), REQ-UX-020 (3-tap driving tasks), REQ-UX-025 (no layout change on restriction) | T-060 and T-174 (acceptance items for REQ-UX-004 and -019); T-061, T-063, T-065, T-069 (per-screen tests); T-083 (tap counts on units) |
| REQ-UX-010 (night default, user choice), REQ-UX-011 (Day, Night, Auto choice), REQ-UX-012 (in-place switch) | T-052 (REQ-UX-010 on its requirements line), T-161 (REQ-UX-010, -011 modes), T-164 (in-place switch), T-061 (Day/Night as a quick-settings control, REQ-UX-011) |
| REQ-UX-015, REQ-UX-016, REQ-UX-028 (motion through one policy) | T-167 (acceptance items for all three), T-055 (REQ-UX-016 on its requirements line), T-166 (level), T-054 (scan checks) |
| REQ-UX-021 (one-tap actions from home) | T-061 |
| REQ-UX-023 (setup functions blocked when restricted) | T-043 (acceptance item), T-062, T-070, T-186 (screens follow the gate) |
| REQ-UX-201 (state never by color alone) | T-055 (acceptance item), T-077 |
| REQ-UX-026 (no time-outs while editing) | T-062, T-063 |
| REQ-UX-027 (third-party widgets without a drive-safe declaration) | T-063 (picker label); the declaration itself (REQ-PLUG-105) is not sliced |
| REQ-UX-103 (visual default templates) | T-040 (seeding, using `screens.md` section 3) |
| REQ-UX-109 (driver-side mirroring) | T-036 (model), T-059 (both sides checked); the RTL by driver-side cases moved to REQ-UX-216 (unscheduled) |
| REQ-PLUG-201 (canonical units and conversion) | T-121 (conversion module), T-123 (canonical units) |
| REQ-SYS-222 (logs leave the unit only by user export) | T-019 |

## Requirements with no issue yet

| Requirement | Reason |
|---|---|
| REQ-PLUG-012 (first-run widget-access step) | Needs the AppWidget host (T-138) and a step in the setup flow; slice after T-138 |
| REQ-PLUG-104 (theme plugin) | Needs the token set (T-052) and contrast test (T-053) first |
| REQ-PLUG-105 (drive-safe declaration) | Slice after T-142 together with T-153 |
| REQ-PLUG-136 (idle unbind, bind priority) | Needs the transport (T-142) |
| REQ-PLUG-137, REQ-PLUG-224 (level caps for plugins and broker) | Level contents are undefined until T-175 measures them |
| REQ-CORE-035 (pin requests from other apps) | COULD; no evidence of demand |
| REQ-CORE-047 (vendor-family hint) | COULD; package names recorded by T-076 first |
| REQ-SYS-131 (open beside, generic gate) | COULD; T-115 covers the navigation case |
| REQ-MEDIA-047 (quiet while driving) | COULD |
| REQ-VEH-122, REQ-VEH-123 (BLE, Wi-Fi adapters) | COULD; wait for demand |
| REQ-VEH-207 (guided signal learning) | Deferred with D-VEH-45 |
| REQ-VEH-211, REQ-VEH-212 (MTC and other families) | Wait for a unit of that family and T-238 |
| REQ-UX-029 (UI scale calibration) | Deferred with D-UX-22 |
| REQ-UX-215 (per-app language) | Deferred 2026-11-30 to match `shell-and-first-run.md`; architect has not chosen the mechanism |
| REQ-UX-216 (RTL mirroring, Arabic and Hebrew glyphs) | SHOULD; waits for an owner or market decision that names an RTL locale |
| REQ-CORE-087 (jank advisor) | Now COULD; T-170 stays in M5 but is scheduled after the MUST and SHOULD work |
| REQ-SYS-223 (identifier redaction in diagnostics exports) | Added 2026-12-02. The unit check export already redacts; the local log export and the shared sample test still need an issue |

## Decisions to record in PLAN.md (analyst; this run could not write PLAN.md)

- 2026-11-30: Backlog consolidated into 249 issues in nine milestones (`docs/backlog/INDEX.md`). Overnight means "eligible once `depends_on` closes"; every human gate is an explicit issue.
- 2026-11-30: Deferred D-UX-22 (UI scale calibration card) and D-VEH-45 (guided signal learning) until their preconditions exist; reasons in the table above.
- 2026-11-30: Unit conversion lives in one module (T-121); the signal schema issue (T-120) no longer converts units.
- 2026-11-30 (critique pass, details in `docs/backlog/CHANGELOG.md`): Wheel-key work on the standard-key path (T-231, T-232, key test screen T-255) and spike T-236 move to M3, because steering-wheel keys are pain point Rank 2 and the standard path needs no vendor code.
- 2026-11-30: Clock removed from the default Home templates; the status strip is the one clock. WID-01 and REQ-PLUG-040 lowered from MUST to SHOULD.
- 2026-11-30: Day/Night override lives only in Quick settings (no dock slot). On compact windows the page control stays on Home, never inside Quick settings. The Recent slot is SHOULD and frozen while restricted.
- 2026-11-30: Stopped is restricted for setup until T-023 decides (DS-51); the designer's "Stopped not restricted" is recorded as an option, not as the default.
- 2026-11-30: App shortcuts get a visible path in edit mode; long-press is an accelerator only.
- 2026-11-30: REQ-VEH-125 added: if the OBD provider ships as a separate APK, OBD widgets show a "needs the OBD add-on" entry (T-256).
- 2026-11-30: WID-12 is MUST only if WID-08 ships. REQ-CORE-087 lowered to COULD. RTL mirroring split into REQ-UX-216 (SHOULD). REQ-UX-215 deferred.

## Concerns

- `scripts/check-specs.sh` and `scripts/check-agents.sh` were not executed in the 2026-11-30 critique pass either (no shell in that run). The spec check was emulated with Grep: two new requirements (REQ-VEH-125, REQ-UX-216), each followed by an `Acceptance:` line on the next line; no duplicate IDs found. A human or the next run with a shell must run both scripts.
- Blocker for loading the backlog: no issue-creator script exists, and the driver's `validateMeta` rejects T-ids in `depends_on`. A human must add `scripts/create-backlog-issues.sh` (scripts/ is guarded). It must: run as a dry run by default; skip `T-001-*.md` and seed the T-id map with T-001's real issue number from `gh-bootstrap.sh`; create issues in topological order of `depends_on` (not id order, see conventions); search for an existing issue whose body contains `id: T-NNN` before creating, so reruns are idempotent; rewrite `depends_on` with the mapped issue numbers; apply the `Labels:` line; refuse to run if any dependency target is missing; and pass every generated body through `parseIssue` of `scripts/overnight/lib/issue.mjs` before creating anything.
- `scripts/overnight/lib/yaml-lite.mjs` rejects an unquoted list item containing `: `. ADR-gate verify lines therefore use `'^Status:.accepted'` instead of `'^Status: accepted'`.
- The builder allowlist (`scripts/overnight/lib/claude.mjs`) permits `./gradlew`, `git`, `ls`, `cat`, `find`, `grep` and `test` only. Every overnight issue verifies with `./gradlew`; issues whose verify runs a `tools/` script are supervised.
- T-001 fixed in `docs/backlog/T-001-*.md` on 2026-11-30: no UI toolkit, `depends_on: [T-002]`. The copy in `scripts/gh-bootstrap.sh` still asks for "the UI toolkit" and cannot close until a human applies the same change there (with the T-002 dependency as a Notes line, because T-002 is not yet an issue when the bootstrap runs).
- `scripts/overnight/lib/guardrails.mjs` fails closed on build and supply-chain files (`*.gradle*`, catalogs, `verification-metadata.xml`, `gradle.properties`, wrapper, `gradlew*`, `buildSrc/`, `build-logic/`, `tools/`, `.gitattributes`, binaries, lint and R8 configs). Issues that edit those files are `overnight: false`. Open: builder and reviewer sessions still run `./gradlew` on the host with write access; they need a sandbox or a fresh `GRADLE_USER_HOME` per lane before an unattended night.
- `scripts/check-specs.sh` reads only `docs/specs/*.md` and only `- REQ-` bullets; requirements in `docs/specs/design/` or written as `* REQ-` escape it, and backlog references are not checked. Human fix: glob `docs/specs/**/*.md`, accept `[-*] ` bullets, add a backlog pass.
- `docs/workflow/issue-schema.md` says `requirements` needs at least one ID, but `issue.mjs` allows an empty list for `area: infra` and spikes (T-001, T-002, T-003, T-250 use it). A human should document the exception in the schema.
- Preflight (human): pre-download the Robolectric android-all jars for every SDK level the tests use, so the first unattended night needs no network for them (T-078).
- `scripts/gh-bootstrap.sh` creates T-001 itself. The issue creator must skip `T-001-*.md`, or the bootstrap issue is created twice.
- CI `android-unit` runs `testDebugUnitTest`, which does not include the `:vehicle-obd:test` task of a Kotlin JVM module. T-207 adds a `testDebugUnitTest` alias task in `:vehicle-obd` so CI covers it without a `.github/` change; if the reviewer rejects the alias, a human must add the task to `ci.yml`.
- Until HD-01 fixes the package root, every `files_hint` starts with `app/src/main/` or `app/src/test/`, so the driver's overlap check serialises all `:app` issues. Rewrite the hints with the package path after HD-01.
- The OBD allow-list differs between REQ-VEH-103 (T-210) and REQ-ENG-011 (T-221) for services 02 and 22 (OBD spec open question 7). Both issues implement their own requirement; the builder must not reconcile them.
