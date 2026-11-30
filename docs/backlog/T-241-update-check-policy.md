# [system] Decide when the launcher may check for updates

Labels: type:feature, area:system, size:S, risk:low, overnight

```agent-meta
id: T-241
spec: docs/specs/boot-resume-and-system-behavior-update-privacy-diagnostics.md
requirements: [REQ-SYS-210]
depends_on: [T-015]
area: system
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/system/update/**
  - app/src/test/**/core/system/update/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*UpdateCheckPolicy*'
```

## Goal
The launcher never makes an update request the user did not allow, and never shows an update while the car moves.

## Acceptance criteria
- [ ] No check when update checks are disabled (REQ-SYS-210).
- [ ] At most one check per start path, only while Parked (REQ-SYS-210).
- [ ] Version comparison handles equal, newer, older and malformed versions without throwing (REQ-SYS-210).

## Out of scope
Network fetch, feed parsing, install hand-off (T-242).

## Notes
Pure logic; independent of the release channel.
