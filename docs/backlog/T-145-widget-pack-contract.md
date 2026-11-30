# [plugins] Define the widget-pack declarative contract

Labels: type:feature, area:plugins, size:M, risk:med, needs-human

```agent-meta
id: T-145
spec: docs/specs/widgets-and-plugin-platform-sdk.md
requirements: [REQ-PLUG-102]
depends_on: [T-052, T-117, T-134]
area: plugins
size: M
risk: med
overnight: false
files_hint:
  - plugin-sdk/**
  - app/src/main/**/core/widgets/pack/**
verify:
  - ./gradlew :plugin-sdk:testDebugUnitTest
  - ./gradlew :app:testDebugUnitTest --tests '*WidgetPack*'
  - ./gradlew assembleDebug
```

## Goal
Third parties can ship gauges and tiles for any signal that look and behave like built-in widgets, with no code running on home.

## Acceptance criteria
- [ ] A widget-pack description binds signals or plugin values, range, zones, label, size class and optional icon assets, and the launcher renders it with its own components (REQ-PLUG-102).
- [ ] Colour, font-size, target-size or animation values in a description are ignored in favour of design tokens (REQ-PLUG-102).

## Out of scope
Free-form plugin drawing (deferred in the main spec).

## Notes
needs-human: the description format becomes public contract (asset packaging per ADR-0001, token names per T-052); the architect and designer review it before merge.
