# [system] Fail the build when the launcher declares the record-audio permission

Labels: type:chore, area:system, size:S, risk:low, overnight

```agent-meta
id: T-004
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-030]
depends_on: [T-001, T-002]
area: system
size: M
risk: low
overnight: true
files_hint:
  - app/build.gradle*
  - app/src/test/**/hygiene/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*ManifestHygiene*'
```

## Goal
The launcher cannot ship the record-audio permission that mutes radio and background players on some units.

## Acceptance criteria
- [ ] A unit test reads the merged debug manifest and fails when it declares `android.permission.RECORD_AUDIO` (REQ-SYS-030).
- [ ] The test fails on a planted fixture manifest that declares it and passes on the clean build (REQ-SYS-030).
- [ ] The same test also fails when the merged `:app` manifest declares `SYSTEM_ALERT_WINDOW`, `RECEIVE_BOOT_COMPLETED` or any `FOREGROUND_SERVICE*` permission, or sets `android:allowBackup` to anything but `false` (ADR-0003 point 2a).
- [ ] The test reads the network security config and backup rule files the manifest references and fails on cleartext traffic permitted, user CAs trusted outside `debug-overrides`, or a missing backup rule file (ADR-0003 point 2a).
- [ ] Each failure above is shown on a planted fixture and passes on the clean build.

## Out of scope
Dependency denylist (T-005). CI workflow changes in `.github/`.

## Notes
No new dependency. Evidence: `docs/research/carwebguru.md` section 9 (8227L units). The "no audio focus on start" half of REQ-SYS-030 is verified in T-073.
