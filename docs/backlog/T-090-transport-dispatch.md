# [media] Send transport commands to the displayed session and reflect the reported state

Labels: type:feature, area:media, size:S, risk:low, overnight

```agent-meta
id: T-090
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-009]
depends_on: [T-087]
area: media
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/media/session/**
  - app/src/test/**/core/media/session/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*TransportDispatch*'
```

## Goal
A tap on play, next or previous always reaches the player the card shows and never another one.

## Acceptance criteria
- [ ] One tap sends exactly one command to the displayed session (REQ-MEDIA-009).
- [ ] With two sessions, the non-displayed one receives no command (REQ-MEDIA-009).
- [ ] The UI state updates only from the session's reported state, including when the report arrives 200 ms later (REQ-MEDIA-009).

## Out of scope
Touch-feedback timing on hardware (NFR-PERF-003).

## Notes
StradaOS bug "media player controls doing nothing" (`docs/research/other-launchers-and-oem-uis.md` section 2) is the failure this prevents.
