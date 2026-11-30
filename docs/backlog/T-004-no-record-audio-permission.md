# [system] Fail the build when the launcher declares the record-audio permission

Labels: type:chore, area:system, size:M, risk:low, needs-human

```agent-meta
id: T-004
spec: docs/specs/boot-resume-and-system-behavior.md
requirements: [REQ-SYS-030]
depends_on: [T-001, T-002]
area: system
size: M
risk: low
overnight: false
files_hint:
  - app/build.gradle*
  - app/src/main/AndroidManifest.xml
  - app/src/main/res/xml/**
  - app/src/test/**/hygiene/**
verify:
  - ./gradlew :app:processReleaseManifest
  - ./gradlew :app:testDebugUnitTest --tests '*ManifestHygiene*'
```

## Goal
The launcher cannot ship the record-audio permission that mutes radio and background players on some units.

## Acceptance criteria
- [ ] A unit test reads the merged debug manifest and fails when it declares `android.permission.RECORD_AUDIO` (REQ-SYS-030).
- [ ] The test fails on a planted fixture manifest that declares it and passes on the clean build (REQ-SYS-030).
- [ ] The task sets the ADR-0003 point 2a attributes in the `:app` manifest: `android:usesCleartextTraffic="false"`, `android:networkSecurityConfig`, `android:allowBackup="false"`, `android:dataExtractionRules` and `android:fullBackupContent` (ADR-0003 point 2a).
- [ ] The task creates `app/src/main/res/xml/network_security_config.xml` (cleartext not permitted, system CAs only, user CAs only inside `debug-overrides`), a data-extraction-rules file and a full-backup-content file, each as ADR-0003 point 2a describes (ADR-0003 point 2a).
- [ ] The same test also fails when the merged `:app` manifest declares `SYSTEM_ALERT_WINDOW`, `RECEIVE_BOOT_COMPLETED` or any `FOREGROUND_SERVICE*` permission, or sets `android:allowBackup` to anything but `false` (ADR-0003 point 2a).
- [ ] The test reads the network security config and backup rule files the manifest references and fails on cleartext traffic permitted, user CAs trusted outside `debug-overrides`, or a missing backup rule file (ADR-0003 point 2a).
- [ ] The test also fails when the data-extraction-rules file lacks a `<cloud-backup>` or a `<device-transfer>` section, when any section contains an `<include>`, or when either section lacks `<exclude path="."/>` for any of the `root`, `file`, `database`, `sharedpref`, `external`, `device_root`, `device_file`, `device_database` and `device_sharedpref` domains (ADR-0003 point 2a).
- [ ] The test applies the same checks to the full-backup-content file: it fails on any `<include>`, or when `<exclude path="."/>` is missing for any of the `root`, `file`, `database`, `sharedpref`, `external`, `device_root`, `device_file`, `device_database` and `device_sharedpref` domains (ADR-0003 point 2a).
- [ ] The test also fails when the merged release manifest sets `android:debuggable="true"` (ADR-0003 point 4).
- [ ] Each failure above is shown on a planted fixture and passes on the clean build.

## Out of scope
Dependency denylist (T-005). CI workflow changes in `.github/`.

## Notes
No new dependency. Evidence: `docs/research/carwebguru.md` section 9 (8227L units). The "no audio focus on start" half of REQ-SYS-030 is verified in T-073.

Not overnight: it edits build or supply-chain files, which the driver always sends to a human (ADR-0012, fail closed). Relax once CI verifies dependencies.
