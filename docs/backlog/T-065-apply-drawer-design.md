# [core] Apply the drawer design: tiles, paging, voice entry

Labels: type:feature, area:core, size:M, risk:med, needs-human

```agent-meta
id: T-065
spec: docs/specs/design-language-screens.md
requirements: [REQ-UX-110, REQ-UX-111, REQ-UX-112]
depends_on: [T-027, T-035, T-064]
area: core
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/ui/drawer/**
  - app/src/test/**/ui/drawer/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*DrawerDesign*'
  - ./gradlew :app:assembleDebug
```

## Goal
The drawer of T-064 uses Tier D tiles, pages with visible controls when restricted, and removes text entry then.

## Acceptance criteria
- [ ] Tiles are 160 x 120 dp with a 64 dp icon, and the first page at 1024x600 shows 10 tiles (REQ-UX-110).
- [ ] When restricted: no search field and no editable node, a Voice button only if an assistant resolves, and Previous and Next controls (REQ-UX-110, REQ-UX-111).
- [ ] All fake launchable activities, including factory-style radio, Bluetooth, camera and projection entries, appear; hide works only when not restricted (REQ-UX-112).

## Out of scope
Search matching and ranking (T-042); catalog and hide model (T-038); icon packs; folders.

## Notes
needs-human: rendered UI needing designer review. The 200 ms search figure needs a unit.
