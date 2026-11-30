# [widgets] Build the widget picker source model with AppWidget feature gating

Labels: type:feature, area:widgets, size:S, risk:low, overnight

```agent-meta
id: T-137
spec: docs/specs/widgets-and-plugin-platform.md
requirements: [REQ-PLUG-010, REQ-PLUG-020]
depends_on: [T-130]
area: widgets
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/widgets/picker/**
  - app/src/test/**/core/widgets/picker/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*WidgetPickerSource*'
```

## Goal
The picker shows every widget the unit can use, grouped by source, and explains the ones it cannot.

## Acceptance criteria
- [ ] Given an injected capability flag for AppWidgets and lists of built-in, plugin and AppWidget entries, the model returns groups built-in, plugin and Android widget (REQ-PLUG-020).
- [ ] With the capability flag false, the Android widget group is absent and a single reason key is present (REQ-PLUG-010).
- [ ] An incompatible plugin entry (per T-130) is present, marked not addable, with its reason (REQ-PLUG-020).

## Out of scope
Querying the package or AppWidget managers (T-138, T-141). UI.

## Notes
The real capability source is `hasSystemFeature(FEATURE_APP_WIDGETS)`, wired in T-138. Some firmwares may lack the feature (`docs/research/android-platform-headunits.md` 5.5).
