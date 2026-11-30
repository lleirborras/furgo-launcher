# [design] Test token contrast, tiers and grid

Labels: type:feature, area:design, size:S, risk:low, overnight

```agent-meta
id: T-053
spec: docs/specs/design-language.md
requirements: [REQ-UX-002, REQ-UX-003, REQ-UX-007, REQ-UX-008]
depends_on: [T-052]
area: design
size: S
risk: low
overnight: true
files_hint:
  - app/src/test/**/ui/tokens/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*TokenContrast*'
```

## Goal
Machine-check the palette so a bad token or a theme plugin cannot ship unreadable text.

## Acceptance criteria
- [ ] A test computes the WCAG contrast ratio for every declared foreground and surface pair in night and day and fails below 4.5:1 for text and informational icons and below 3:1 for outline, focus and selection (REQ-UX-007).
- [ ] The test API accepts a theme plugin's token set and returns pass or fail (REQ-UX-007).
- [ ] A test asserts night background luminance is at most 0.01 and the night primary text is not `#FFFFFF` (REQ-UX-008).
- [ ] The output prints the computed ratios so the hand-computed column of tokens.md can be replaced (REQ-UX-003).

## Out of scope
Sunlight judgement (T-083); screenshots over real wallpapers.

## Notes
The designer updates tokens.md from the printed output.
