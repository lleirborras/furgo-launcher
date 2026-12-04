# [core] Model home pages, dock, slots and layout templates

Labels: type:feature, area:core, size:M, risk:low, overnight

```agent-meta
id: T-036
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-005, REQ-CORE-007, REQ-CORE-008, REQ-CORE-020]
depends_on: [T-033]
area: core
size: M
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/state/layout/**
  - app/src/test/**/core/state/layout/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*HomeLayout*'
```

## Goal
A pure, immutable model of the home layout that the rest of the shell builds on: pages, dock, slots, templates by window size, and the edit operations.

## Acceptance criteria
- [ ] A template is data: regime, rows per column, cell sizes and dock size (a bottom bar at every size), keyed by the regime and k of T-033; fixtures exist for 1024x600, 1280x720, 1920x720, 2400x900 and 1280x480 class windows; selection uses measured window size only (REQ-CORE-005).
- [ ] Operations add, replace, remove and reorder return a new layout and never produce overlapping slots or slots outside the template; invalid operations return an error value, not an exception (REQ-CORE-020).
- [ ] An edit session supports begin, apply, cancel (returns the exact original layout) and commit (REQ-CORE-020).
- [ ] Layout holds 1 to N pages, N a named constant (proposed 3, spec open question 4) (REQ-CORE-007).
- [ ] Driver side (left or right) mirrors the widget columns and the centre slot; the dock is unchanged (REQ-CORE-008).
- [ ] JVM tests cover each operation, cancel equality and each template fixture.

## Out of scope
Persistence (T-037), rendering, widget content, seeding (T-040).

## Notes
Slot content types: app shortcut (package and activity), app-published shortcut (package and shortcut id), launcher action, widget area (opaque id owned by the widget domain, T-140). Evidence: `docs/research/other-launchers-and-oem-uis.md` (LiteDash, StradaOS, OpenLauncher templates).
