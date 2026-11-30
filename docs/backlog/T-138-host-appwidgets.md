# [widgets] Host AppWidgets: ID allocation, bind and refusal flow, configuration outcomes

Labels: type:feature, area:widgets, size:M, risk:med, needs-human

```agent-meta
id: T-138
spec: docs/specs/widgets-and-plugin-platform.md
requirements: [REQ-PLUG-010, REQ-PLUG-011, REQ-PLUG-013]
depends_on: [T-057, T-117, T-119, T-137]
area: widgets
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/platform/appwidget/**
  - app/src/androidTest/**/appwidget/**
  - app/src/main/AndroidManifest.xml
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*WidgetHost*'
  - ./gradlew :app:connectedDebugAndroidTest
  - ./gradlew :app:assembleDebug
```

## Goal
The user can put existing Android widgets on home, and a refused or abandoned setup leaves no broken widget behind.

## Acceptance criteria
- [ ] `FEATURE_APP_WIDGETS` is read at run time and feeds the T-137 picker model (REQ-PLUG-010).
- [ ] Add flow allocates an ID, tries silent bind, launches the system bind prompt when needed, and deletes the ID on refusal, showing the retry state (REQ-PLUG-011).
- [ ] Configuration cancel, failure and no-result all delete the ID and revert the area (REQ-PLUG-013).
- [ ] Instrumented tests cover each path on the API 29 emulator, run with label `ci:instrumented` (REQ-PLUG-011, REQ-PLUG-013).

## Out of scope
Failure containment and memory limit (T-139). Layout persistence (T-140). First-run grant step (REQ-PLUG-012, not yet sliced).

## Notes
needs-human: instrumented verify needs an emulator; manifest change (`BIND_APPWIDGET`) needs the security-reviewer; rendered host UI needs designer review. Evidence: `docs/research/plugin-and-widget-architecture.md` F2, F7.
