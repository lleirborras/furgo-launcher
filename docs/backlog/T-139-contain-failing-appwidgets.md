# [widgets] Contain failing AppWidgets and enforce the per-widget image limit

Labels: type:feature, area:widgets, size:M, risk:high, needs-human

```agent-meta
id: T-139
spec: docs/specs/widgets-and-plugin-platform.md
requirements: [REQ-PLUG-014, REQ-PLUG-015, REQ-PLUG-001]
depends_on: [T-138]
area: widgets
size: M
risk: high
overnight: false
files_hint:
  - app/src/main/**/platform/appwidget/**
  - app/src/androidTest/**/appwidget/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*WidgetHost*'
  - ./gradlew :app:connectedDebugAndroidTest
  - ./gradlew :app:assembleDebug
```

## Goal
A broken or oversized Android widget shows an error tile naming its app, and home keeps running.

## Acceptance criteria
- [ ] Fault-injection provider that throws during apply: home keeps the same process ID and shows the error state naming the provider (REQ-PLUG-014).
- [ ] Oversized image: the "too large" state is shown and heap growth stays under the ADR-0004 limit (REQ-PLUG-015).
- [ ] A provider that blocks on bind does not delay the first frame; inflation is one widget per frame after the first frame (REQ-PLUG-001).

## Out of scope
Choosing the mechanism (ADR-0004, T-117).

## Notes
needs-human: risk high (home stability); instrumented verify needs an emulator. Evidence: `docs/research/plugin-and-widget-architecture.md` F2, F7, F10.
