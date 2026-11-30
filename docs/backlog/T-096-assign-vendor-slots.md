# [media] Let the user assign slots to vendor apps without a launcher entry

Labels: type:feature, area:media, size:M, risk:med, needs-human

```agent-meta
id: T-096
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-022]
depends_on: [T-025, T-093]
area: media
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/AndroidManifest.xml
  - app/src/main/**/core/media/slots/**
  - app/src/test/**/core/media/slots/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SlotAssignment*'
```

## Goal
Stock radio and Bluetooth apps that do not appear in the app list can still be assigned and launched.

## Acceptance criteria
- [ ] A fake package with an exported activity and no launcher entry is listed and launchable (REQ-MEDIA-022).
- [ ] The picker is registered as a setup action in the T-025 policy and does not open when the policy blocks setup (REQ-MEDIA-022).

## Out of scope
Picker visuals.

## Notes
needs-human: listing non-launcher activities needs per-package `<queries>` or a broad query permission; architecture.md section 13 allows neither yet. Architect and security-reviewer decide (store-policy cost, `docs/research/agama.md` Risks). Hardware confirmation is T-108.
