# [design] Build the Tier D component set

Labels: type:feature, area:design, size:M, risk:med, needs-human

```agent-meta
id: T-055
spec: docs/specs/design-language.md
requirements: [REQ-UX-003, REQ-UX-005, REQ-UX-006, REQ-UX-009, REQ-UX-016, REQ-UX-017]
depends_on: [T-052]
area: design
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/ui/components/**
  - app/src/test/**/ui/components/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Components*'
  - ./gradlew :app:assembleDebug
```

## Goal
Shared components that every screen uses: button, tile, card, label, toggle, notice, and the dimmed-and-locked control, all from tokens.

## Acceptance criteria
- [ ] Each interactive component inflates at 80 dp default with at least a 76 dp hit area and 24 dp default gaps (REQ-UX-003).
- [ ] The label truncates at 120 characters with an ellipsis and has no marquee (REQ-UX-006).
- [ ] Text uses only type tokens of 24 sp or more (REQ-UX-005).
- [ ] Pressed state shows in the first frame after touch without animation; selected state is an accent outline plus a glyph; blocked state is dimmed with a lock glyph and has no pressed state (REQ-UX-009, REQ-UX-017).
- [ ] A tap injected during a running 120 ms fade is delivered (REQ-UX-017).
- [ ] Every component state that a color change marks (selected, disabled, warning, error) also shows a glyph, outline or text; a test renders each state in grayscale and finds the marker (verifies REQ-UX-201 of `docs/specs/design-language-inclusive.md`).
- [ ] Components read durations only through motion tokens resolved by the motion policy; with the policy at "no motion" every duration is 0 and the component is complete (REQ-UX-016).

## Out of scope
Screens; Tier P variants beyond the 80 dp row and 64 dp floor.

## Notes
needs-human: first rendered UI; the designer reviews it on the emulator before screenshot tests (T-058) exist, and touch-to-feedback timing is measured on a unit.
