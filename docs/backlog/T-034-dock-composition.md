# [core] Compute dock capacity and composition

Labels: type:feature, area:core, size:S, risk:low, overnight

```agent-meta
id: T-034
spec: docs/specs/design-language-screens.md
requirements: [REQ-UX-106]
depends_on: [T-001, T-002]
area: core
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/state/dock/**
  - app/src/test/**/core/state/dock/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*DockComposition*'
```

## Goal
A pure function returns the dock quick-link capacity and the dock item list for a given window width, the pinned apps, the Recent app, the page count, and whether a voice assistant resolves. The dock is one 96 dp bottom bar at every size (home grid option A).

## Acceptance criteria
- [ ] Quick-link capacity at target size t is `max(0, floor((free + 24) / (t + 24)))` with `free = (W - 80) - 160 - (160 + t + 24) - 48` (REQ-UX-106).
- [ ] Capacity at 80 dp and at 76 dp: 1024 wide 4 and 5; 1280 wide 7 and 7; 1920 wide 13 and 13; 2400 wide 18 and 18; 683 wide 1 and 1; 853 wide 3 and 3; 1600 wide 10 and 10; 1200 wide 6 and 6; 800 wide 2 and 2 (REQ-UX-106).
- [ ] Shown quick links are `min(capacity, 6)`: 4, 6, 6, 6, 1, 3, 6, 6, 2 for the same widths in the same order; links beyond the shown count are returned as dropped, from the end (REQ-UX-106). The cap of 6 is provisional (the mock's render limit).
- [ ] Exactly one Apps item, a Mute item and a Quick settings item are present in every result at every size, including 683 and 800 wide, which are formula values only (positions not asserted); no result contains a Day/Night item; capacity is never negative (REQ-UX-106).
- [ ] Voice is absent when no assistant resolves (REQ-UX-106).
- [ ] Open, not asserted until the owner maps the dock items (`design-language-screens.md` open item 12 C): the positions of Mute, Quick settings, Voice, Recent, the page switcher and the compact transport of REQ-UX-145; the drop order of Recent, Voice and the page switcher; the old guarantee of at least 3 pinned apps at 1024 wide. The mock's two 160 dp items are the Mute and Quick settings buttons (owner decision 2026-12-04), so the capacity numbers above hold.

## Out of scope
Drawing; the launch history behind Recent (T-041); the dock data model (T-036).

## Notes
Order and drop rule are hypotheses from the designer (`docs/specs/design/screens.md`). Capacity numbers follow the approved option A mock (2026-12-04, issue #299); the shown cap of 6 is the mock's render limit.

Unsupported sizes: 683, 800 and 853 wide are unsupported for now (owner decision 2026-12-04, open item 12 I closed in `docs/specs/design-language-screens.md`). Their capacity and shown-link numbers stay asserted as formula values only; no test or doc claims support for them. Supported sizes start at 1024 wide.

Open in part: the dock item positions wait for open item 12 C; the cap of 6 is asserted as provisional, and its final value is open item 12 C.
