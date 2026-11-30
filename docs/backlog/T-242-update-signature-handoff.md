# [system] Verify update APK signatures and hand off to the installer

Labels: type:feature, area:system, size:M, risk:high, needs-human

```agent-meta
id: T-242
spec: docs/specs/boot-resume-and-system-behavior-update-privacy-diagnostics.md
requirements: [REQ-SYS-211, REQ-SYS-212]
depends_on: [T-240, T-241]
area: system
size: M
risk: high
overnight: false
files_hint:
  - app/src/main/**/platform/update/**
  - app/src/test/**/platform/update/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*UpdateSignature*'
  - ./gradlew :app:assembleDebug
```

## Goal
The user can update from the release page, a phone-scanned QR code, or a USB file, and the launcher refuses an APK that is not genuinely from this project.

## Acceptance criteria
- [ ] Fixture APKs: same signer passes; different signer and different package are refused with a plain reason (REQ-SYS-211).
- [ ] The QR code decodes to the configured release URL; "install from file" reaches the signature check (REQ-SYS-212).

## Out of scope
Silent install.

## Notes
needs-human: risk high (security-sensitive); adds `INTERNET` and `REQUEST_INSTALL_PACKAGES` per architecture.md section 13; signing material is human-only.
