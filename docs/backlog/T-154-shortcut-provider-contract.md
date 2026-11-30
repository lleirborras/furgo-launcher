# [plugins] Add the shortcut-provider contract and placed shortcuts

Labels: type:feature, area:plugins, size:S, risk:med, needs-human

```agent-meta
id: T-154
spec: docs/specs/widgets-and-plugin-platform-sdk.md
requirements: [REQ-PLUG-103]
depends_on: [T-142, T-144]
area: plugins
size: S
risk: med
overnight: false
files_hint:
  - plugin-sdk/**
  - app/src/main/**/core/plugins/shortcut/**
verify:
  - ./gradlew :plugin-sdk:testDebugUnitTest
  - ./gradlew :app:testDebugUnitTest --tests '*ShortcutProvider*'
```

## Goal
A shortcut pack can expose hidden stock apps (radio, Bluetooth phone) that do not appear in the app list.

## Acceptance criteria
- [ ] A shortcut provider lists named actions; placed shortcuts start their target only on tap (REQ-PLUG-103).
- [ ] A missing target shows "not available" (REQ-PLUG-103).

## Out of scope
Discovering hidden stock components automatically.

## Notes
needs-human: public contract surface; the architect reviews it with T-142. Evidence: `docs/research/agama.md` section 2 (vendor shortcut pack for hidden stock apps).
