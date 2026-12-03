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
- Safe mode never throws out of the crash handler. Component names can be attacker-chosen (over 255 chars, non-ASCII class name, a package under the launcher's own). The platform layer builds them with `ThirdPartyComponent.ofOrNull`; a null is recorded with `recordCrash(null)`, an unattributed crash that leads to `SuspendAll`.
- The unit of re-enable in the banner is the package. The detector's attributed suspension caps at 8 packages and 16 components (`CrashLoopConfig`); one package that keeps naming new classes escalates to `SuspendAll` instead of growing the set. The banner lists packages and lifts every component of a package together, so the banner and the detector agree.

## Out of scope
Crash-loop logic (T-018). Plugin crash attribution (follows T-142).

## Notes
needs-human: rendered UI. Evidence: `docs/research/user-pain-points.md` Rank 5.
