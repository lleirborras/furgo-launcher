# [widgets] Spike: AppWidget failure containment and bind-grant persistence on Android 9 and 10

Labels: type:spike, area:widgets, size:M, risk:med, needs-human

```agent-meta
id: T-119
spec: docs/specs/widgets-and-plugin-platform.md
requirements: [REQ-PLUG-011, REQ-PLUG-014, REQ-PLUG-015]
depends_on: [T-001]
area: widgets
size: M
risk: med
overnight: false
files_hint:
  - spike/**
  - docs/specs/spikes/appwidget-host.md
verify:
  - test -s docs/specs/spikes/appwidget-host.md
```

## Goal
Find out, on the API levels head units actually run, whether a misbehaving AppWidget can take down or stall home, and whether the bind grant survives sleep.

## Acceptance criteria
- [ ] A throwaway host and fake provider show whether an exception during RemoteViews apply or draw is contained on API 28 and API 29 emulators (REQ-PLUG-014).
- [ ] The spike measures launcher heap growth for a provider sending one large bitmap and one full-resolution image URI, and says whether a per-widget limit is enforceable before apply (REQ-PLUG-015).
- [ ] It records whether "always allow" binding survives a reboot on the emulator and, run by the user, a sleep and wake cycle on one real head unit (REQ-PLUG-011).
- [ ] The results file states device, API level, and each outcome as observed, not inferred.

## Out of scope
Production host code. The decision itself (T-117).

## Notes
needs-human: needs an emulator and a real head unit for the sleep and bind-grant part. Research gaps: `plugin-and-widget-architecture.md` F10 checked on AOSP main only; `android-platform-headunits.md` 5.5.
