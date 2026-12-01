# [design] Scan UI sources for literals, effects, layout animation, marquee and compliance claims

Labels: type:feature, area:design, size:S, risk:low, overnight

```agent-meta
id: T-054
spec: docs/specs/design-language.md
requirements: [REQ-UX-001, REQ-UX-006, REQ-UX-013, REQ-UX-014, REQ-UX-030]
depends_on: [T-052]
area: design
size: S
risk: low
overnight: true
files_hint:
  - app/src/test/**/ui/scan/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*UiScan*'
```

## Goal
Make the token and motion rules fail the build instead of relying on review.

## Acceptance criteria
- [ ] A test fails on a color, dp, sp or duration literal in `ui` sources or layout files outside the token source (REQ-UX-001).
- [ ] A test fails on a shadow, glow, blur or render-effect API in `ui` sources outside the glass surface component of REQ-UX-033 and the dim overlay of REQ-UX-013 (REQ-UX-152).
- [ ] A test fails on animation of padding, margin, width or height, and on any duration above 200 ms (REQ-UX-014).
- [ ] A test fails on a marquee or auto-scroll text property (REQ-UX-006).
- [ ] A text scan of string resources, `README.md` and store-listing text (if present) fails on the claims listed in REQ-UX-030; `docs/research/**` and `docs/specs/**` are not scanned, because they quote the banned phrases on purpose (REQ-UX-030).

## Out of scope
Runtime checks; label truncation (T-055).

## Notes
Scan patterns follow the toolkit (T-050) and the enforcement method stated in the T-051 ADR.
