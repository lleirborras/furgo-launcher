# [core] Resolve feature permission and capability status

Labels: type:feature, area:core, size:M, risk:med, overnight

```agent-meta
id: T-045
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-041, REQ-CORE-045, REQ-CORE-053]
depends_on: [T-001, T-002]
area: core
size: M
risk: med
overnight: true
files_hint:
  - app/src/main/**/core/state/features/**
  - app/src/test/**/core/state/features/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*FeatureStatus*'
```

## Goal
For each feature the launcher knows whether it works, what is missing, and the exact next step, including when the unit cannot support it at all.

## Acceptance criteria
- [ ] A feature registry where each feature or plugin declares required permissions, required capabilities and a reason text (REQ-CORE-041).
- [ ] Resolver inputs: API level, low-RAM flag, capability flags, granted flags, enabled features, "returned from system screen" flag. Output per feature: Working, NeedsPermission(fix), Unsupported(reason) (REQ-CORE-053).
- [ ] Each notification-access case from REQ-CORE-045 has a JVM test: granted; not granted; low-RAM on API 29 or lower gives Unsupported; API 33+ not granted after return gives the restricted-settings guidance; this branch and its test name are marked as a hypothesis (REQ-CORE-045).
- [ ] Disabled features contribute no required permissions (REQ-CORE-041).

## Out of scope
Requesting permissions, opening system screens, UI.

## Notes
Evidence: `docs/research/android-platform-headunits.md` 6.2, 6.6, 6.7. A restricted setting cannot be detected directly from sourced APIs; the resolver uses the "returned without grant on API 33+" heuristic. That notification-access applies to restricted settings rests on 6.7, a `web` excerpt that was not opened; the official source 6.6 names only accessibility. Hypothesis until checked hands-on (T-108). Plugin data-access grants are a separate model (T-133).
