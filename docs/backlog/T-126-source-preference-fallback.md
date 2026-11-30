# [plugins] Add per-signal source preference and fallback

Labels: type:feature, area:plugins, size:S, risk:low, overnight

```agent-meta
id: T-126
spec: docs/specs/widgets-and-plugin-platform-data-providers.md
requirements: [REQ-PLUG-223]
depends_on: [T-125]
area: plugins
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/signals/broker/**
  - app/src/test/**/core/signals/broker/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SourcePreference*'
```

## Goal
When GPS and OBD both supply speed, the driver gets the source they picked, with an automatic fallback and a visible source mark.

## Acceptance criteria
- [ ] With two fake providers for `vehicle.speed` and one preferred, delivered samples come from the preferred one and carry its source ID (REQ-PLUG-223).
- [ ] When the preferred provider reports source offline, delivery switches to the other and switches back when it returns (REQ-PLUG-223).

## Out of scope
The settings UI for choosing the source. The default order (T-188, T-191).

## Notes
Evidence: CarWebGuru "use OBD speed instead of GPS speed" (`docs/research/carwebguru.md` section 6).
