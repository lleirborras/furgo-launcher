# [media] Spike: transport-only fallback through media keys when session access is unavailable

Labels: type:spike, area:media, size:S, risk:med, needs-human

```agent-meta
id: T-098
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-017]
depends_on: [T-084]
area: media
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/spikes/media-key-fallback.md
verify:
  - grep -q 'REQ-MEDIA-017' docs/specs/spikes/media-key-fallback.md
```

## Goal
Find out whether an unprivileged launcher can play, pause and skip on a unit where it cannot read media sessions.

## Acceptance criteria
- [ ] `docs/specs/spikes/media-key-fallback.md` records the mechanism tried, the result on an emulator, and the result on the reference unit (REQ-MEDIA-017).
- [ ] The note states whether REQ-MEDIA-017 stays COULD, is promoted, or is cut.

## Out of scope
Production code.

## Notes
needs-human: needs the reference unit, ideally one that reports low-RAM. The requirement is a hypothesis (`docs/research/radio-integrations.md` section 13 only shows media keys used by a root-free FYT tool).
