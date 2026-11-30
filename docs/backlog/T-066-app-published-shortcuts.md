# [core] List and pin app-published shortcuts

Labels: type:feature, area:core, size:S, risk:low, needs-human

```agent-meta
id: T-066
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-034]
depends_on: [T-057, T-063, T-064]
area: core
size: S
risk: low
overnight: false
files_hint:
  - app/src/main/**/ui/shortcuts/**
  - app/src/main/**/platform/shortcuts/**
  - app/src/test/**/ui/shortcuts/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*AppShortcut*'
  - ./gradlew :app:assembleDebug
```

## Goal
The driver can put an app's own shortcut (for example a playlist or a saved destination) on home.

## Acceptance criteria
- [ ] In edit mode, the slot action bar and the "+" picker offer "App shortcuts" for the selected app, which lists its published shortcuts when the launcher is default home and the platform allows it (REQ-CORE-034).
- [ ] A listed shortcut can be pinned to a slot with taps only, no long-press, and launches its target (REQ-CORE-034).
- [ ] Long-press on an app opens the same list as an accelerator (REQ-CORE-034).
- [ ] When shortcuts are unavailable (not default home, Go configuration), the menu shows only launcher actions and no error (REQ-CORE-034).

## Out of scope
Pin requests from other apps (REQ-CORE-035, COULD, not scheduled). Plugin shortcut providers (T-154).

## Notes
needs-human: rendered UI needing designer review. Evidence: AGAMA 5.0.2 app shortcuts (`docs/research/agama.md`).
