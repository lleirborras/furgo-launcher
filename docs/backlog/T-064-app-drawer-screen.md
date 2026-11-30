# [core] Show the app drawer with search, hidden apps and frequent strip

Labels: type:feature, area:core, size:M, risk:low, needs-human

```agent-meta
id: T-064
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-030, REQ-CORE-031, REQ-CORE-032, REQ-CORE-033]
depends_on: [T-038, T-042, T-043, T-055]
area: core
size: M
risk: low
overnight: false
files_hint:
  - app/src/main/**/ui/drawer/**
  - app/src/test/**/ui/drawer/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Drawer*'
  - ./gradlew :app:assembleDebug
```

## Goal
Every app on the unit, vendor apps included, is one tap from home and findable by search while parked.

## Acceptance criteria
- [ ] Drawer opens from home with one tap and lists the catalog from the persisted snapshot first, then refreshes after the first frame, updating live on package changes (REQ-CORE-030).
- [ ] Search filters per keystroke; when the gate blocks search the field is hidden or disabled and the list stays usable (REQ-CORE-031).
- [ ] Long-press offers hide; a hidden-apps list allows unhide (REQ-CORE-032).
- [ ] Frequent strip from T-041, one row (REQ-CORE-033).

## Out of scope
App shortcuts menu (T-066). Paging design (T-065).

## Notes
needs-human: rendered UI needing designer review. Evidence: `docs/research/_gap-check.md` notes the drawer was barely researched; behaviour follows `docs/research/other-launchers-and-oem-uis.md` (Dashline, OpenLauncher).
