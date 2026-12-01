# Draft backlog: design language and interaction (areas design and core)

Source specs: `docs/specs/design-language.md`, `docs/specs/design-language-screens.md`, `docs/specs/design-language-inclusive.md`. Design: `docs/specs/design/`.

Conventions in this file:
- `id` is a draft id, `D-UX-NN`. `depends_on` lists draft ids; the synthesis step maps them to issue numbers.
- The shell, system and vehicle domains own behavior and build most screens (`docs/backlog/drafts/shell.md`, `system.md`, `vehicle.md`). Issues here are design-system work (tokens, geometry, formatting, interaction rules, components) and "apply the design" issues that depend on the shell issue that builds the screen. They never duplicate a shell or system issue: day and night resolution is D-SYS-20 and D-SYS-21, the driving state is D-SYS-23, setup-action gating is D-SYS-24 and D-CORE-10, the level registry and motion policy are D-CORE-24 and D-CORE-25, the default-home route is D-SYS-03 and D-SYS-16, and the toolkit decision is D-CORE-01.
- `T-001` in `depends_on` is the bootstrap issue (empty `app` module, green CI) from `scripts/gh-bootstrap.sh`, as in the shell drafts. It is listed on the pure-function issues; the toolkit-dependent ones reach it through D-CORE-01.
- REQ-UX IDs with no issue of their own, and where they are built: REQ-UX-004, 019, 020 and 025 are checked by the per-screen issues D-UX-15 to D-UX-20 and the navigation-graph tests in D-CORE-35; REQ-UX-015 and 016 by D-CORE-25 (motion policy) plus the checks in D-UX-14; REQ-UX-026 by D-CORE-31 and D-UX-18; REQ-UX-027 by the plugin domain's declaration issue and D-UX-18; REQ-UX-103 by D-CORE-07 (seeding) using screens.md section 3; REQ-UX-109 by D-CORE-03 and D-UX-21; REQ-UX-011 and 012 by D-SYS-21, D-SYS-36 and D-UX-16; REQ-UX-215 by a later per-app language issue after the architect picks the mechanism; REQ-UX-200 and 201 by D-UX-21 and D-UX-14; REQ-UX-016, 028 by D-CORE-24 and D-UX-03 and D-UX-14; REQ-UX-021 by D-UX-16; REQ-UX-031 by D-UX-23.
- Gradle task names follow the schema example (`:app:testDebugUnitTest`). The module layout is the architect's; adjust at issue creation.
- `overnight: true` is used only for pure functions with JVM tests: no UI toolkit, no new dependency, no hardware. Such an issue runs only after the stack ADRs are accepted and the scaffold is merged (`docs/workflow/implementation-workflow.md` section 13). Everything else is `overnight: false`, with the reason in Notes.

## D-UX-01 [design] Decide the token source format and generation

```agent-meta
id: D-UX-01
spec: docs/specs/design-language.md
requirements: [REQ-UX-001, REQ-UX-013, REQ-UX-014]
depends_on: [D-CORE-01]
area: design
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/adr/**
verify:
  - ls docs/specs/adr/*-token-source-format.md
```

## Goal
Propose one token source format and the generator that produces toolkit resources from it, so tokens are defined once.

## Acceptance criteria
- [ ] A proposed ADR names the format and what it generates for the toolkit chosen in the D-CORE-01 ADR. (REQ-UX-001)
- [ ] It states how "no literals outside tokens" (REQ-UX-001), "no shadow, glow or blur API outside the glass surface component of REQ-UX-033 and the dim overlay of REQ-UX-013" (REQ-UX-013) and "no layout animation, 200 ms ceiling" (REQ-UX-014) are enforced in that toolkit: lint, scan test, or not possible.
- [ ] The ADR chooses nothing by itself; the architect accepts it.

## Out of scope
Choosing the toolkit, minSdk, applicationId, libraries.

## Notes
Needs-human: depends on the unaccepted toolkit ADR and a dependency decision for any generator. Tokens: `docs/specs/design/tokens.md`.

## D-UX-02 [design] Tokens as data with generated platform resources

```agent-meta
id: D-UX-02
spec: docs/specs/design-language.md
requirements: [REQ-UX-001, REQ-UX-002, REQ-UX-005]
depends_on: [D-UX-01]
area: design
size: M
risk: low
overnight: false
files_hint:
  - design/tokens/**
  - app/src/**/ui/theme/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*TokenData*'
  - ./gradlew :app:assembleDebug
```

## Goal
The values of `docs/specs/design/tokens.md` exist as one data source for night and day, and platform resources or constants are generated from it.

## Acceptance criteria
- [ ] The data holds every color role, spacing, size, type, radius and motion token of tokens.md for night and day. (REQ-UX-001)
- [ ] A test fails when a spacing or size value is not a multiple of 8, apart from the listed exceptions. (REQ-UX-002)
- [ ] A test fails when a text style is below 24 sp or below weight 400. (REQ-UX-005)
- [ ] Generated output is rebuilt by the build and not edited by hand.

## Out of scope
Components, screens, theme plugin loading.

## Notes
Overnight false: depends on the unaccepted token-format ADR.

## D-UX-03 [design] Token contrast, tier and grid tests

```agent-meta
id: D-UX-03
spec: docs/specs/design-language.md
requirements: [REQ-UX-002, REQ-UX-003, REQ-UX-007, REQ-UX-008]
depends_on: [D-UX-02]
area: design
size: S
risk: low
overnight: false
files_hint:
  - app/src/test/**/tokens/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*TokenContrast*'
```

## Goal
Machine-check the palette so a bad token or a theme plugin cannot ship unreadable text.

## Acceptance criteria
- [ ] A test computes the WCAG contrast ratio for every declared foreground and surface pair in night and day and fails below 4.5:1 for text and informational icons and below 3:1 for outline, focus and selection. (REQ-UX-007)
- [ ] The test API accepts a theme plugin's token set and returns pass or fail. (REQ-UX-007)
- [ ] A test asserts night background luminance is at most 0.01 and the night primary text is not `#FFFFFF`. (REQ-UX-008)
- [ ] The output prints the computed ratios so the hand-computed column of tokens.md can be replaced. (REQ-UX-003)

## Out of scope
Sunlight judgement; screenshots over real wallpapers.

## Notes
Overnight false: reads token data whose format waits on D-UX-01. The designer updates tokens.md from the output.

## D-UX-04 [design] UI source scan tests for literals, effects, layout animation, marquee and compliance claims

```agent-meta
id: D-UX-04
spec: docs/specs/design-language.md
requirements: [REQ-UX-001, REQ-UX-006, REQ-UX-013, REQ-UX-014, REQ-UX-030]
depends_on: [D-UX-01]
area: design
size: S
risk: low
overnight: false
files_hint:
  - app/src/test/**/scan/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*UiScan*'
```

## Goal
Make the token and motion rules fail the build instead of relying on review.

## Acceptance criteria
- [ ] A test fails on a color, dp, sp or duration literal in UI source or layout files outside the token source. (REQ-UX-001)
- [ ] A test fails on a shadow, glow, blur or render-effect API in UI source outside the glass surface component of REQ-UX-033 and the dim overlay of REQ-UX-013. (REQ-UX-013)
- [ ] A test fails on animation of padding, margin, width or height, and on any duration above 200 ms. (REQ-UX-014)
- [ ] A test fails on a marquee or auto-scroll text property. (REQ-UX-006)
- [ ] A text scan of string resources and `docs/` fails on the claims listed in REQ-UX-030.

## Out of scope
Runtime checks; the label truncation test (D-UX-14).

## Notes
Overnight false: scan patterns depend on the toolkit and token format.

## D-UX-05 [core] Window class and Home grid calculator

```agent-meta
id: D-UX-05
spec: docs/specs/design-language-screens.md
requirements: [REQ-UX-100, REQ-UX-101]
depends_on: [T-001]
area: core
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/java/**/ux/layout/**
  - app/src/test/java/**/ux/layout/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*HomeGrid*'
```

## Goal
A pure function turns a window size in dp into the height class, column count, cell size and region bounds for Home.

## Acceptance criteria
- [ ] For 1024x600, 1280x720 and 1920x720 at 160 dpi it returns the columns and cells of `docs/specs/design/screens.md` section 2 (4, 5, 6 columns; 226 x 176, 227 x 236, 292 x 236). (REQ-UX-100)
- [ ] For 683x400, 853x480 and 1280x480 dp it returns 2, 3, 5 columns and the compact class with a side rail. (REQ-UX-100, REQ-UX-101)
- [ ] Over a sweep of heights from 400 dp and widths from 640 dp no returned cell is under 200 x 136 dp. (REQ-UX-100)
- [ ] A window under 400 dp tall returns an explicit "unsupported" result. (REQ-UX-101)

## Out of scope
Rendering; slot data model and templates (D-CORE-03).

## Notes
Pure JVM. Window sizes and density are assumptions; the real density of units is unverified (driver-ux 3.7). D-CORE-30 and D-CORE-38 consume this function; D-CORE-03 owns the slot model it lays out.

## D-UX-06 [core] Dock capacity and composition function

```agent-meta
id: D-UX-06
spec: docs/specs/design-language-screens.md
requirements: [REQ-UX-106]
depends_on: [T-001]
area: core
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/java/**/ux/dock/**
  - app/src/test/java/**/ux/dock/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*DockComposition*'
```

## Goal
A pure function returns the dock item list for a given length, the pinned apps, the Recent app, the page count, and whether a voice assistant resolves.

## Acceptance criteria
- [ ] Capacity is `floor((length + 24) / 104)` capped at 9; for the six sizes in screens.md section 2 it returns 9, 9, 9, 3, 3, 3 slots. (REQ-UX-106)
- [ ] Apps, Mute and Quick settings are present in every result; the page switcher is present at regular sizes when there is more than one page, and at compact sizes the result routes it to quick settings. (REQ-UX-106)
- [ ] When space is short, items drop in the order pinned apps from the end, Recent, Voice, Day/Night. (REQ-UX-106)
- [ ] Voice is absent when no assistant resolves; dropped pinned apps are returned so Home can show them as cells. (REQ-UX-106)

## Out of scope
Drawing; the launch history behind Recent (D-CORE-08); the dock data model (D-CORE-03).

## Notes
Pure JVM. Order and drop rule are hypotheses.

## D-UX-07 [core] Drawer page calculator

```agent-meta
id: D-UX-07
spec: docs/specs/design-language-screens.md
requirements: [REQ-UX-110]
depends_on: [D-UX-05]
area: core
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/java/**/ux/layout/**
  - app/src/test/java/**/ux/layout/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*DrawerPaging*'
```

## Goal
A pure function returns the drawer tile grid and tiles per page for a window.

## Acceptance criteria
- [ ] It returns 10, 18, 30, 2, 6 and 12 tiles per page for the six sizes in screens.md section 2. (REQ-UX-110)
- [ ] Tile size is 160 x 120 dp with 24 dp gaps and the grid height is window height minus 304 (regular) or 184 (compact). (REQ-UX-110)
- [ ] With the frequent strip enabled the first page loses one row of tiles; page order itself is the shell's (REQ-CORE-030). (REQ-UX-110)

## Out of scope
Rendering; search; hidden apps (D-CORE-05, D-CORE-09).

## Notes
Pure JVM. The 2-tile page at 683x400 is a known weak case (screens.md section 2).

## D-UX-08 [core] Restricted-value adapter over the driving state

```agent-meta
id: D-UX-08
spec: docs/specs/design-language.md
requirements: [REQ-UX-024]
depends_on: [D-SYS-23]
area: core
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/java/**/ux/restriction/**
  - app/src/test/java/**/ux/restriction/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*RestrictedValue*'
```

## Goal
One function gives the single "restricted" value every screen reads, from the driving state and the manual Driving switch.

## Acceptance criteria
- [ ] A table test over Parked, Stopped, Moving, Unknown x the Unknown mapping (as Parked, as Moving) x manual switch (off, on) returns the expected value for all 16 rows, with Stopped giving false. (REQ-UX-024)
- [ ] The manual switch on forces true in every row. (REQ-UX-024)
- [ ] A scan test shows no screen module reads the driving state directly. (REQ-UX-024)

## Out of scope
Computing the driving state, hysteresis and the Unknown default (D-SYS-23); the setup-action policy (D-SYS-24).

## Notes
Pure JVM. Stopped counts as not restricted by a designer exception to REQ-SYS-123 (language.md section 6). Unresolved with the system spec: REQ-SYS-120 does not say what a speed-only unit reports at zero speed, and REQ-CORE-089 allows setup only in Parked or Unknown. If the owner overrules the exception, one table row changes. The manual Driving switch is new behavior the system owner must confirm.

## D-UX-09 [core] Gesture and text-entry policy for the restricted state

```agent-meta
id: D-UX-09
spec: docs/specs/design-language.md
requirements: [REQ-UX-018, REQ-UX-022]
depends_on: [D-UX-08]
area: core
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/java/**/ux/restriction/**
  - app/src/test/java/**/ux/restriction/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*GesturePolicy*'
```

## Goal
A pure policy table says which gestures are accepted and which entry points are removed in the restricted state.

## Acceptance criteria
- [ ] Tap and flick are accepted when restricted; long-press, drag, slider drag, double-tap, multi-touch, edge swipe and swipe-to-dismiss are rejected, and a rejected long-press on a slot returns the "Available when parked" notice. (REQ-UX-018)
- [ ] Text entry, search and list filtering are removed when restricted; a voice entry is offered only when an assistant resolves. (REQ-UX-022)
- [ ] An unlisted gesture defaults to rejected when restricted, shown by a test. (REQ-UX-018)

## Out of scope
Feature blocking (D-SYS-24, D-CORE-10); instrumented injection tests (in the screen issues).

## Notes
Pure JVM. Each screen issue consumes this table and adds its own gesture-injection test.

## D-UX-10 [core] Passenger override confirmation sequence

```agent-meta
id: D-UX-10
spec: docs/specs/design-language.md
requirements: [REQ-UX-032]
depends_on: [D-SYS-24]
area: core
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/java/**/ux/restriction/**
  - app/src/test/java/**/ux/restriction/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*PassengerOverride*'
```

## Goal
A pure state machine for the two-step override: "I am not driving", then "Unlock until the car stops".

## Acceptance criteria
- [ ] One tap on the first target leaves blocking in place and requests the confirmation. (REQ-UX-032)
- [ ] The second target lifts blocking through the D-SYS-24 override call; long-press and double-tap on either target do nothing. (REQ-UX-032)
- [ ] With a fake clock, leaving the confirmation or waiting 10 s cancels it. (REQ-UX-032)

## Out of scope
The blocking policy and override lifetime (D-SYS-24); drawing.

## Notes
Pure JVM. Whether two taps is enough friction is unverified; it cannot stop a determined driver.

## D-UX-11 [design] Unit conversion and number formatter

```agent-meta
id: D-UX-11
spec: docs/specs/design-language-inclusive.md
requirements: [REQ-UX-220, REQ-UX-221, REQ-UX-222, REQ-UX-224]
depends_on: [T-001]
area: design
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/java/**/ux/format/**
  - app/src/test/java/**/ux/format/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*UnitFormat*'
```

## Goal
One shared formatter converts canonical signal values into display strings for the user's units and locale.

## Acceptance criteria
- [ ] Speed, distance, temperature, pressure and fuel consumption convert from canonical units to every unit in REQ-UX-220 with a table test and round-trip error under 0.01%. (REQ-UX-220, REQ-UX-221)
- [ ] Regional defaults come from a data table and match the table in REQ-UX-220 for US, GB, DE and RU. (REQ-UX-220)
- [ ] Whole numbers for speed and temperature, one decimal for distance and consumption; stale, unsupported, missing or NaN returns "--" with the unit, never zero. (REQ-UX-222)
- [ ] Separators and digit sets for en-US, de-DE, ru-RU, fr-FR and ar-EG are pinned by tests, recording the JDK version. (REQ-UX-224)
- [ ] A scan test shows conversion constants appear only in this module. (REQ-UX-221)

## Out of scope
The units settings screen; the clock formatter (D-UX-12); smoothing of readings (vehicle spec).

## Notes
Pure JVM. Canonical units are those of REQ-VEH-005. The regional default table is the hypothesis table in REQ-UX-220; the builder does not extend it.

## D-UX-12 [design] Clock and date formatter

```agent-meta
id: D-UX-12
spec: docs/specs/design-language-inclusive.md
requirements: [REQ-UX-223]
depends_on: [T-001]
area: design
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/java/**/ux/format/**
  - app/src/test/java/**/ux/format/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*ClockFormat*'
```

## Goal
The home clock and date strings follow the 12 or 24 hour setting, the date order and a launcher override, without seconds.

## Acceptance criteria
- [ ] For 00:05, 12:00 and 23:59 in en-US and ru-RU, both hour settings return the expected strings. (REQ-UX-223)
- [ ] A launcher override beats the system setting. (REQ-UX-223)
- [ ] The formatter has no seconds field. (REQ-UX-223)

## Out of scope
Time zone and daylight saving handling; the clock widget.

## Notes
Pure JVM.

## D-UX-13 [core] Card state model: media card fields and generic placeholder states

```agent-meta
id: D-UX-13
spec: docs/specs/design-language-screens.md
requirements: [REQ-UX-102, REQ-UX-104, REQ-UX-105]
depends_on: [T-001]
area: core
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/java/**/ux/cards/**
  - app/src/test/java/**/ux/cards/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*CardState*' --tests '*MediaCard*'
```

## Goal
Pure functions map provider results to what a card shows, so no card is blank, resizes or shows a dialog.

## Acceptance criteria
- [ ] The media function maps full metadata, title only, no art, no progress, no metadata, no session and no access to the field set and the single action of screens.md section 4. (REQ-UX-104)
- [ ] Every media result has at least one Tier D action or an explicit "no action". (REQ-UX-104)
- [ ] The generic function returns loading, empty, no permission, no data source, timeout and error, each with a name, a reason string key and at most one action. (REQ-UX-105)
- [ ] With a fake clock, a provider silent for 500 ms moves from loading to timeout, and a later result replaces the timeout with the same slot size. (REQ-UX-102, REQ-UX-105)
- [ ] No state carries a dialog or modal flag. (REQ-UX-105)

## Out of scope
Rendering; media session access (media domain); cover-art decode.

## Notes
Pure JVM. The drop-out order of media fields is a hypothesis to tune on real sources. D-CORE-30 renders slot placeholders and consumes this model.

## D-UX-14 [design] Tier D component set

```agent-meta
id: D-UX-14
spec: docs/specs/design-language.md
requirements: [REQ-UX-003, REQ-UX-005, REQ-UX-006, REQ-UX-009, REQ-UX-017]
depends_on: [D-UX-02, D-CORE-01]
area: design
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/java/**/ui/components/**
  - app/src/test/java/**/ui/components/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Components*'
  - ./gradlew :app:assembleDebug
```

## Goal
Shared components that every screen uses: button, tile, card, label, toggle, notice, and the dimmed-and-locked control, all from tokens.

## Acceptance criteria
- [ ] Each interactive component inflates at 80 dp default with at least a 76 dp hit area and 24 dp default gaps. (REQ-UX-003)
- [ ] The label truncates at 120 characters with an ellipsis and has no marquee. (REQ-UX-006)
- [ ] Text uses only type tokens of 24 sp or more. (REQ-UX-005)
- [ ] Pressed state shows in the first frame after touch without animation; selected state is an accent outline plus a glyph; blocked state is dimmed with a lock glyph and has no pressed state. (REQ-UX-009, REQ-UX-017)
- [ ] A tap injected during a running 120 ms fade is delivered. (REQ-UX-017)

## Out of scope
Screens; Tier P variants beyond the 80 dp row and 64 dp floor, which the settings issue adds.

## Notes
Overnight false: toolkit undecided. Touch-to-feedback timing is measured on a unit (needs-human).

## D-UX-15 [core] Apply the Home design to the slot renderer

```agent-meta
id: D-UX-15
spec: docs/specs/design-language-screens.md
requirements: [REQ-UX-100, REQ-UX-101, REQ-UX-102, REQ-UX-105]
depends_on: [D-CORE-30, D-UX-05, D-UX-13, D-UX-14]
area: core
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/java/**/home/**
  - app/src/test/java/**/home/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*HomeDesign*'
  - ./gradlew :app:assembleDebug
```

## Goal
Home shows the status strip, grid, cards and states of `docs/specs/design/screens.md` section 4 on the slot renderer of D-CORE-30.

## Acceptance criteria
- [ ] At 1024x600, 1280x720 and 1920x720 (Robolectric or emulator qualifiers) strip, grid and cell bounds match D-UX-05. (REQ-UX-100, REQ-UX-101)
- [ ] With all providers pending, slot bounds equal the bounds after each provider resolves. (REQ-UX-102)
- [ ] Each built-in card renders each of the six states without a blank area or dialog. (REQ-UX-105)
- [ ] Home bounds are identical with the restricted value on and off. (REQ-UX-102; rule REQ-UX-025 in design-language.md)

## Out of scope
Slot model, seeding, durable layout (D-CORE-03, D-CORE-07); dock (D-UX-16); real providers.

## Notes
Overnight false: toolkit undecided and the shell screen issue is not built. Cold-start timing is a unit measurement (needs-human).

## D-UX-16 [core] Dock and quick settings panel

```agent-meta
id: D-UX-16
spec: docs/specs/design-language-screens.md
requirements: [REQ-UX-106, REQ-UX-107, REQ-UX-108]
depends_on: [D-UX-06, D-UX-09, D-UX-14, D-CORE-03, D-CORE-08]
area: core
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/java/**/dock/**
  - app/src/test/java/**/dock/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Dock*' --tests '*QuickSettings*'
  - ./gradlew :app:assembleDebug
```

## Goal
The dock and the one-level quick settings panel with steps instead of sliders.

## Acceptance criteria
- [ ] The dock shows the D-UX-06 composition at the reference sizes. (REQ-UX-106)
- [ ] The Recent slot shows the latest non-pinned launched app, and no string claims system recents. (REQ-UX-107)
- [ ] The panel opens with one tap, has no slider, hides controls the unit cannot perform, and every control is at least 76 dp with 24 dp gaps. (REQ-UX-108)
- [ ] Open navigation, play or pause, next, previous, Apps, Mute and Quick settings are each one tap from Home. (REQ-UX-106; rule REQ-UX-021 in design-language.md)

## Out of scope
Real volume and brightness integration (hardware domain, REQ-SYS-110); Settings screens.

## Notes
Overnight false: toolkit undecided. Volume and brightness control on aftermarket units is unverified (HW-04); the issue uses fakes. Day/Night uses D-SYS-21 through a fake.

## D-UX-17 [core] Apply the drawer design: tiles, paging, voice entry

```agent-meta
id: D-UX-17
spec: docs/specs/design-language-screens.md
requirements: [REQ-UX-110, REQ-UX-111, REQ-UX-112]
depends_on: [D-CORE-32, D-UX-07, D-UX-09, D-UX-14]
area: core
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/java/**/drawer/**
  - app/src/test/java/**/drawer/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*DrawerDesign*'
  - ./gradlew :app:assembleDebug
```

## Goal
The drawer built in D-CORE-32 uses Tier D tiles, pages with visible controls when restricted, and removes text entry then.

## Acceptance criteria
- [ ] Tiles are 160 x 120 dp with a 64 dp icon, and the first page at 1024x600 shows 10 tiles. (REQ-UX-110)
- [ ] When restricted: no search field and no editable node, a Voice button only if an assistant resolves, and Previous and Next controls. (REQ-UX-110, REQ-UX-111)
- [ ] All fake launchable activities, including factory-style radio, Bluetooth, camera and projection entries, appear; hide works only when not restricted. (REQ-UX-112)

## Out of scope
Search matching and ranking (D-CORE-09); catalog and hide model (D-CORE-05); icon packs; folders.

## Notes
Overnight false: toolkit undecided and D-CORE-32 is not built. The 200 ms search figure needs a unit.

## D-UX-18 [core] Edit mode by tap-to-place and widget picker labels

```agent-meta
id: D-UX-18
spec: docs/specs/design-language-screens.md
requirements: [REQ-UX-120, REQ-UX-121, REQ-UX-122, REQ-UX-123]
depends_on: [D-CORE-31, D-UX-09, D-UX-14]
area: core
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/java/**/home/edit/**
  - app/src/test/java/**/home/edit/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*EditDesign*'
  - ./gradlew :app:assembleDebug
```

## Goal
In D-CORE-31's edit mode, moving and resizing use tap-to-place with 76 dp actions, with undo, reset and a picker that labels widgets covered while driving.

## Acceptance criteria
- [ ] Edit mode opens by long-press and by Settings > Home layout > Edit when not restricted; when restricted a long-press shows only the notice. (REQ-UX-120)
- [ ] A slot is moved, resized and removed with no drag gesture; Done saves and Cancel discards. (REQ-UX-121)
- [ ] One undo and a reset with confirmation work. (REQ-UX-122)
- [ ] The picker labels widgets without a drive-safe declaration and omits oversized widgets. (REQ-UX-123)

## Out of scope
Drag and drop; durable commit (D-CORE-04); widget host and the drive-safe declaration (plugins domain).

## Notes
Overnight false: toolkit undecided; the widget host choice (ADR-0001) is proposed, not accepted. The session-ends-when-restricted rule is REQ-UX-026 and REQ-CORE-022.

## D-UX-19 [core] Apply the settings root and row design

```agent-meta
id: D-UX-19
spec: docs/specs/design-language-screens.md
requirements: [REQ-UX-130, REQ-UX-131, REQ-UX-132, REQ-UX-133]
depends_on: [D-CORE-35, D-CORE-37, D-UX-14]
area: core
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/java/**/settings/**
  - app/src/test/java/**/settings/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SettingsDesign*'
  - ./gradlew :app:assembleDebug
```

## Goal
The settings screens of D-CORE-35 and the Performance screen of D-CORE-37 use 80 dp rows, an explanation per row, the root order of REQ-UX-130, and the capability list from the registry.

## Acceptance criteria
- [ ] Depth from Home is 2 for every setting, there are at most 8 categories plus the plugins section, rows are at least 80 dp, and the search field is absent when restricted. (REQ-UX-130)
- [ ] A test over the settings registry fails when a row lacks a description string. (REQ-UX-131)
- [ ] Selecting each level shows the capability list from a fake registry with provisional entries marked; a fake recommender result shows Apply and Keep and the level changes only on Apply. (REQ-UX-132)
- [ ] About and diagnostics shows "reported by device" next to RAM and Android version. (REQ-UX-133)

## Out of scope
What Recommend measures and what each level enables (D-CORE-26, D-CORE-29); the diagnostics contents (D-SYS-27).

## Notes
Overnight false: toolkit undecided and level contents are intentionally undefined until measured on real units. The category list is a proposal.

## D-UX-20 [core] Apply the setup step layout

```agent-meta
id: D-UX-20
spec: docs/specs/design-language-screens.md
requirements: [REQ-UX-140, REQ-UX-141, REQ-UX-142, REQ-UX-143]
depends_on: [D-CORE-34, D-UX-14]
area: core
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/java/**/setup/**
  - app/src/test/java/**/setup/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SetupDesign*'
  - ./gradlew :app:assembleDebug
```

## Goal
The setup screens of D-CORE-34 show one decision per screen, an "n of N" indicator, Skip and Next at 80 dp, and the distinct permission states.

## Acceptance criteria
- [ ] Every step screen has the indicator, Skip and Next at 80 dp and at most one decision control group; skipping all steps lands on a working Home. (REQ-UX-140)
- [ ] The default-home step and Settings show the stock-launcher instructions, and no code disables or hides other packages. (REQ-UX-141)
- [ ] The four notification-access states render distinct screens, including a permanent "not supported on this unit" with no action. (REQ-UX-142)
- [ ] The home default-home notice appears when not restricted, is absent when restricted, and its dismissal is remembered. (REQ-UX-143)

## Out of scope
Step logic, the unit check and Recommend steps (D-CORE-13, D-CORE-14, D-CORE-26); default-home detection (D-SYS-03, D-SYS-16).

## Notes
Overnight false: toolkit undecided, and step behavior on real units is unverified. The location wording must match the privacy decision when it exists.

## D-UX-21 [design] Accessibility and localization test harness

```agent-meta
id: D-UX-21
spec: docs/specs/design-language-inclusive.md
requirements: [REQ-UX-200, REQ-UX-202, REQ-UX-203, REQ-UX-210, REQ-UX-211, REQ-UX-212, REQ-UX-213, REQ-UX-214]
depends_on: [D-UX-14]
area: design
size: M
risk: med
overnight: false
files_hint:
  - app/src/test/**/a11y/**
  - app/src/androidTest/**/i18n/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Accessibility*' --tests '*Localization*'
```

## Goal
Reusable tests that every screen runs for accessible names, key focus, font scale, pseudo-locale expansion, right-to-left mirroring and glyph coverage.

## Acceptance criteria
- [ ] A traversal helper fails on an interactive node with no accessible name. (REQ-UX-200)
- [ ] Key-only navigation reaches and activates every control on Home, drawer and quick settings. (REQ-UX-202)
- [ ] At font scale 1.3 no text clips and no target falls below its tier minimum. (REQ-UX-203)
- [ ] A 40% expanded pseudo-locale shows no overlapping bounds and no label cut other than by ellipsis; a scan fails on hardcoded user-visible strings. (REQ-UX-210, REQ-UX-211)
- [ ] Sample strings in ru, zh-CN, ja, ar and he render with no missing-glyph box on the emulator image, and the APK contains no font file. (REQ-UX-212)
- [ ] Under an RTL pseudo-locale lists, back control and dock mirror, the four RTL by driver-side cases place Media as in screens.md section 11, and transport order stays left to right. (REQ-UX-213, REQ-UX-214)

## Out of scope
Translations; real unit font coverage (needs-human); per-app language (REQ-UX-215).

## Notes
Overnight false: toolkit undecided, and the emulator image fonts may not match head-unit firmware (unverified).

## D-UX-22 [design] Calibration card for the UI scale setting

```agent-meta
id: D-UX-22
spec: docs/specs/design-language.md
requirements: [REQ-UX-029]
depends_on: [D-UX-19]
area: design
size: S
risk: med
overnight: false
files_hint:
  - app/src/main/java/**/settings/display/**
  - app/src/test/java/**/settings/display/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*DisplayScale*'
```

## Goal
Let the user check the physical size of a 76 dp target and choose 115% or 130% on the UI scale of REQ-CORE-009.

## Acceptance criteria
- [ ] At 130% every target is at least 76 x 1.3 dp and the layout holds at the reference sizes. (REQ-UX-029)
- [ ] The calibration card is reachable from Settings in two taps. (REQ-UX-029)

## Out of scope
The UI scale setting itself (D-CORE-30 applies REQ-CORE-009); shrinking below 100%; changing the system density.

## Notes
Overnight false: toolkit undecided and the 12 mm check needs a ruler on a real unit. Hypothesis feature: cut it if the first reference units report density correctly (D-UX-23 records that).

## D-UX-23 [design] Spike: head-unit legibility and glance checklist run

```agent-meta
id: D-UX-23
spec: docs/specs/design-language.md
requirements: [REQ-UX-007, REQ-UX-031]
depends_on: [D-UX-15, D-UX-16]
area: design
size: M
risk: med
overnight: false
files_hint:
  - docs/specs/test-plans/**
verify:
  - test -f docs/specs/test-plans/design-glance-and-legibility.md
```

## Goal
Run the checks the sources require and automation cannot do, and record results per reference unit.

## Acceptance criteria
- [ ] For each reference unit the result file records the reported density and a ruler measurement of the 76 dp target in millimetres. (REQ-UX-007)
- [ ] It records night and direct-sun legibility of both palettes with photographs and a recommendation on the day palette and on a black-day alternative. (REQ-UX-007)
- [ ] It records the 2-second flash test and the occlusion-style task test with at least 5 participants for the tasks in REQ-UX-020, with pass or fail per task. (REQ-UX-031)
- [ ] It records touch accuracy problems seen on each unit.

## Out of scope
Fixes; any claim of compliance (REQ-UX-030).

## Notes
Needs-human: real units, people, sunlight. The tester owns the test-plan file; the designer updates tokens from the result.
