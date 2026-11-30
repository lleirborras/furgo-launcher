# [media] Spike: find the call-state source and confirm the phone slot on the reference unit

Labels: type:spike, area:media, size:S, risk:med, needs-human

```agent-meta
id: T-100
spec: docs/specs/media-phone-navigation-calls-voice.md
requirements: [REQ-MEDIA-040, REQ-MEDIA-041]
depends_on: [T-086]
area: media
size: S
risk: med
overnight: false
files_hint:
  - docs/specs/spikes/call-state-source.md
verify:
  - grep -q 'REQ-MEDIA-041' docs/specs/spikes/call-state-source.md
```

## Goal
Learn whether the launcher can know that a call is ringing or active on the reference unit, and how.

## Acceptance criteria
- [ ] `docs/specs/spikes/call-state-source.md` records, for an incoming and an outgoing call with a paired phone: whether a standard call-state API reports it, whether the vendor Bluetooth app posts a notification (package, category, actions), and which package and activity the phone slot should open (REQ-MEDIA-040, REQ-MEDIA-041).
- [ ] The note states the call-state interface T-105 should implement, or that REQ-MEDIA-041 is cut for this unit family.

## Out of scope
Production code.

## Notes
needs-human: needs the reference unit and a paired phone. Research on phone is thin (`_gap-check.md`, "Phone and contacts").
