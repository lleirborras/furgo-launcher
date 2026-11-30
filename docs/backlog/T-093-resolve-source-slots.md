# [media] Resolve the Radio, Bluetooth-music and Bluetooth-phone slots from the shared vendor table

Labels: type:feature, area:media, size:S, risk:low, overnight

```agent-meta
id: T-093
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-020, REQ-MEDIA-021]
depends_on: [T-040, T-084]
area: media
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/media/slots/**
  - app/src/test/**/core/media/slots/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*SourceSlot*'
```

## Goal
Switching to this launcher does not cost the driver the radio or the Bluetooth apps.

## Acceptance criteria
- [ ] Resolution order: user assignment, then installed package from the shared vendor table, then unresolved (REQ-MEDIA-020).
- [ ] The resolver reads the T-040 table format; tests use fixture entries; an entry without an evidence label or source is rejected (REQ-MEDIA-021).
- [ ] An unresolved slot is reported as unresolved, never as an exception (REQ-MEDIA-020).

## Out of scope
The assignment picker (T-096). Real package names (T-076; media spec open question 8).

## Notes
Use fake installed-package sets; no package-visibility change. Missing-target handling after resolution is T-039.
