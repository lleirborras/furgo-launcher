# [media] Accept ADR-0006: notification access and fallbacks for media and guidance

Labels: type:adr, area:media, size:S, risk:med, needs-human

```agent-meta
id: T-084
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-001, REQ-MEDIA-013]
depends_on: []
area: media
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/adr/0006-notification-access-media-nav.md
verify:
  - grep -q '^Status:.accepted' docs/specs/adr/0006-notification-access-media-nav.md
```

## Goal
The owner accepts how the launcher reaches media sessions and guidance (notification listener, no accessibility), where the code lives and how tests fake sessions, so the media logic can run unattended.

## Acceptance criteria
- [ ] ADR-0006 has `Status: accepted`; it states the access path and that accessibility is not used (REQ-MEDIA-001).
- [ ] It names the fake-session approach (`MediaSessionSource` interface, architecture.md section 14) (REQ-MEDIA-013).
- [ ] The proposed product decisions in `media-phone-navigation.md` are confirmed or changed by the owner.

## Out of scope
Code. UI toolkit (T-050). Storage (T-012).

## Notes
needs-human: owner acceptance of an ADR. Replaces draft D-MEDIA-01. Evidence: `_gap-check.md` contradiction "Notification access as the main data path".
