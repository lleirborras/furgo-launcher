# [design] Build the accessibility and localization test harness

Labels: type:chore, area:design, size:M, risk:med, needs-human

```agent-meta
id: T-077
spec: docs/specs/design-language-inclusive.md
requirements: [REQ-UX-200, REQ-UX-202, REQ-UX-203, REQ-UX-210, REQ-UX-211, REQ-UX-212, REQ-UX-213, REQ-UX-214]
depends_on: [T-055]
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
- [ ] A traversal helper fails on an interactive node with no accessible name (REQ-UX-200).
- [ ] Key-only navigation reaches and activates every control on home, drawer and quick settings (REQ-UX-202).
- [ ] At font scale 1.3 no text clips and no target falls below its tier minimum (REQ-UX-203).
- [ ] A 40% expanded pseudo-locale shows no overlapping bounds and no label cut other than by ellipsis; a scan fails on hardcoded user-visible strings (REQ-UX-210, REQ-UX-211).
- [ ] Sample strings in ru, el, zh-CN and ja render with no missing-glyph box, and the APK contains no font file (REQ-UX-212).
- [ ] A scan finds no left or right layout attribute outside the REQ-UX-214 exception (REQ-UX-213).
- [ ] Transport order stays left to right under an RTL pseudo-locale (REQ-UX-214).

## Out of scope
Translations; real unit font coverage; per-app language (REQ-UX-215, deferred); RTL mirroring and ar/he glyph checks (REQ-UX-216, SHOULD, unscheduled until an RTL locale is named).

## Notes
needs-human: the glyph check renders on the emulator image, whose fonts may not match head-unit firmware (unverified). Localization was not researched (`_gap-check.md`).
