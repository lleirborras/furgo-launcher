# [plugins] Validate incoming plugin samples and batches

Labels: type:feature, area:plugins, size:S, risk:med, overnight

```agent-meta
id: T-129
spec: docs/specs/widgets-and-plugin-platform-sdk.md
requirements: [REQ-PLUG-154]
depends_on: [T-120]
area: plugins
size: S
risk: med
overnight: true
files_hint:
  - app/src/main/**/core/plugins/validation/**
  - app/src/test/**/core/plugins/validation/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*PluginSampleValidator*'
```

## Goal
A buggy or hostile provider cannot show a false value or flood home.

## Acceptance criteria
- [ ] Values outside the signal's valid range are dropped (REQ-PLUG-154).
- [ ] Strings above an injected length limit and batches above an injected size cap are dropped (REQ-PLUG-154).
- [ ] Unknown enum values are ignored, not fatal (REQ-PLUG-154).
- [ ] Each dropped message increments a per-plugin failure counter that T-131 can read (REQ-PLUG-154).

## Out of scope
Transport-level checks (parcel class loaders), caller identity (T-143).

## Notes
Evidence: `docs/research/plugin-and-widget-architecture.md` F27 to F29. Defaults from architecture.md section 15 (64 samples, 16 kB, text 256 chars).
