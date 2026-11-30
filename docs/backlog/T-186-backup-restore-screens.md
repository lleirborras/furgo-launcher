# [system] Build backup, restore, snapshot and share screens

Labels: type:feature, area:system, size:M, risk:med, needs-human

```agent-meta
id: T-186
spec: docs/specs/shell-backup-and-sharing.md
requirements: [REQ-CORE-060, REQ-CORE-061, REQ-CORE-065, REQ-CORE-066, REQ-CORE-067, REQ-CORE-068]
depends_on: [T-070, T-181, T-183, T-184, T-185]
area: system
size: M
risk: med
overnight: false
files_hint:
  - app/src/main/**/ui/settings/backup/**
  - app/src/test/**/ui/settings/backup/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*BackupScreen*'
  - ./gradlew :app:assembleDebug
```

## Goal
While parked, the owner saves the configuration to a USB stick and restores it on this or another unit in a few taps.

## Acceptance criteria
- [ ] Export a full backup or a share file through the system file picker; no broad storage permission in the manifest (REQ-CORE-060, REQ-CORE-066).
- [ ] Import shows the T-181 preview, including reflow overflow and missing apps; confirm applies (REQ-CORE-061).
- [ ] Snapshot list with restore (REQ-CORE-065).
- [ ] Controls follow the gate; a block closes the screen without a partial import (REQ-CORE-067).
- [ ] No network or account used (REQ-CORE-068).
- [ ] A stick that is not yet mounted gives a retry path, not a crash.

## Out of scope
Fallback when no file picker exists (pending T-187).

## Notes
needs-human: rendered UI needing designer review.
