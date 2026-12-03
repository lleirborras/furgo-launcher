# [system] Show safe-mode home with suspended items and re-enable actions

Labels: type:feature, area:system, size:M, risk:med, needs-human

```agent-meta
id: T-072
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-050, REQ-SYS-051, REQ-SYS-013]
depends_on: [T-013, T-018, T-057, T-067]
area: system
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/platform/safemode/**
  - app/src/main/**/ui/safemode/**
  - app/src/androidTest/**/safemode/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SafeMode*'
  - ./gradlew :app:assembleDebug
```

## Goal
In safe mode the driver sees a working home, a banner naming what was suspended, a way to re-enable each item, and the Leave action.

## Acceptance criteria
- [ ] The crash counter persists through T-013; N crashes from a component that throws during start lead to safe mode with that component named (REQ-SYS-050, REQ-SYS-051).
- [ ] Each suspended item has a re-enable action (REQ-SYS-050).
- [ ] The Leave action is reachable from safe mode (REQ-SYS-013).

## Contract with the detector (from #311)
- `reenableAll` is reachable only from an explicit user action in the safe-mode banner, never from a service, receiver, intent or plugin.
- Per-item re-enable under suspend-all is new work here: the detector only lifts suspend-all as a whole, so T-072 adds a per-item model (suspend-all names the third-party items it covers) without weakening the whole-lift rule.
- Component ids come from the system-resolved `ComponentName` (REQ-PLUG-112), never from plugin-supplied strings. The platform layer builds `ThirdPartyComponent` with the launcher's own application id taken from the system, not a literal.
- The production `CrashLoopStore` never throws from `load()` (missing or corrupt file gives an empty state) and keeps the suspension across reboot; it may drop only the start stamp and the counted crashes.
- `CrashLoopDetector.onStart` is the first call in `Application.onCreate`, before any crash handler or third-party work.
- Safe mode never throws out of the crash handler. Component names can be attacker-chosen (over 255 chars, non-ASCII class name). The platform layer builds them with `ThirdPartyComponent.ofOrNull`; a null is recorded with `recordCrash(null)`, an unattributed crash that leads to `SuspendAll`. A package equal to or under the launcher's own, ignoring case, is rejected and the crash is recorded unattributed.
- The unit of re-enable in the banner is the package. The banner calls `reenablePackage(packageName)`, which lifts every component of the package in one save, so the banner and the detector agree. The attributed suspension caps at 8 packages and 16 components (`CrashLoopConfig`). A loop escalates to `SuspendAll` only when a crash is unattributed or names a component that is already suspended; a second provider of a suspended package is added. A package that names a new class every loop reaches the component cap and escalates, so the set stays bounded.
- Follow-up: a valid package with an invalid class name is recorded unattributed and leads to `SuspendAll`; a package-level suspension would isolate it better.

## Out of scope
Crash-loop logic (T-018). Plugin crash attribution (follows T-142).

## Notes
needs-human: rendered UI. Evidence: `docs/research/user-pain-points.md` Rank 5.
