# [media] Spike: identify voice-assistant handlers on the reference unit

Labels: type:spike, area:media, size:S, risk:low, needs-human

```agent-meta
id: T-101
spec: docs/specs/media-phone-navigation-calls-voice.md
requirements: [REQ-MEDIA-043]
depends_on: []
area: media
size: S
risk: low
overnight: false
files_hint:
  - docs/specs/spikes/voice-handlers.md
verify:
  - grep -q 'REQ-MEDIA-043' docs/specs/spikes/voice-handlers.md
```

## Goal
Know which intents find a voice assistant on head units, including units without Google services.

## Acceptance criteria
- [ ] `docs/specs/spikes/voice-handlers.md` lists the intents checked, which apps resolve on an emulator with and without Google services, and which resolve on the reference unit (REQ-MEDIA-043).

## Out of scope
Production code.

## Notes
needs-human: reference unit. Assistant availability was not researched (`_gap-check.md`, "Voice and assistants"); the researcher may close part of this first.
