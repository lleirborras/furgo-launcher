# [media] Validate media integration hands-on on the reference unit

Labels: type:spike, area:media, size:M, risk:med, needs-human

```agent-meta
id: T-108
spec: docs/specs/media-phone-navigation.md
requirements: [REQ-MEDIA-001, REQ-MEDIA-015, REQ-MEDIA-016, REQ-MEDIA-022, REQ-MEDIA-023, REQ-MEDIA-024]
depends_on: [T-095, T-096, T-097, T-099, T-102]
area: media
size: M
risk: med
overnight: false
files_hint:
  - docs/specs/test-plans/media-hands-on.md
verify:
  - test -s docs/specs/test-plans/media-hands-on.md
```

## Goal
Turn the media assumptions into hands-on facts for the reference unit.

## Acceptance criteria
- [ ] Recorded: low-RAM flag and Android version, and the access state shown (REQ-MEDIA-001).
- [ ] Recorded: whether stock radio and Bluetooth apps publish sessions and with what metadata and actions (REQ-MEDIA-023, REQ-MEDIA-024).
- [ ] Recorded: whether stock apps can be assigned and launched (REQ-MEDIA-022).
- [ ] Recorded: whether hardware keys reach the launcher and control the displayed player (REQ-MEDIA-015).
- [ ] Recorded: resume-after-wake result for each wake outcome observed, and whether the unit already resumes by itself (REQ-MEDIA-016).
- [ ] Recorded: on an API 33+ unit with the launcher sideloaded, whether the notification-access screen is blocked as a restricted setting, and what the user must do (REQ-MEDIA-001; checks the T-045 hypothesis).
- [ ] Recorded: after wake, whether any player's session reports playing while its position does not advance and no audio is heard, for at least Spotify where installed (`docs/research/user-pain-points.md` Rank 1, XTRONS report). If seen, the analyst opens a REQ-MEDIA follow-up (media spec open question on "playing but silent") (REQ-MEDIA-016).

## Out of scope
Fixes. Findings go to the analyst and architect.

## Notes
needs-human: real head unit. The tester writes the checklist; the user runs it.
