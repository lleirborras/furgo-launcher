# [core] Apply edit mode by tap-to-place with undo and reset

Labels: type:feature, area:core, size:M, risk:med, needs-human

```agent-meta
id: T-063
spec: docs/specs/design-language-screens.md
requirements: [REQ-UX-120, REQ-UX-121, REQ-UX-122, REQ-UX-123]
depends_on: [T-027, T-062]
area: core
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/ui/home/edit/**
  - app/src/test/**/ui/home/edit/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*EditDesign*'
  - ./gradlew :app:assembleDebug
```

## Goal
In T-062's edit mode, moving and resizing use tap-to-place with 76 dp actions, with undo, reset and a picker that labels widgets covered while driving.

## Acceptance criteria
- [ ] Edit mode opens by long-press and by Settings > Home layout > Edit when not restricted; when restricted a long-press shows only the notice (REQ-UX-120).
- [ ] A slot is moved, resized and removed with no drag gesture; Done saves and Cancel discards (REQ-UX-121).
- [ ] One undo and a reset with confirmation work (REQ-UX-122).
- [ ] The picker labels widgets without a drive-safe declaration and omits oversized widgets (REQ-UX-123).

## Out of scope
Drag and drop; durable commit (T-037); widget host and the drive-safe declaration (plugins domain).

## Notes
needs-human: rendered UI needing designer review. The session-ends-when-restricted rule is REQ-UX-026 and REQ-CORE-022.
