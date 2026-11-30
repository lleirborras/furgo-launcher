# [infra] Run the dependency, harness and APK-size guards in CI

Labels: type:chore, area:infra, size:S, risk:low, needs-human

```agent-meta
id: T-252
spec: docs/specs/engineering-enablement.md
requirements: [REQ-ENG-014]
depends_on: [T-005, T-006, T-007]
area: infra
size: S
risk: low
overnight: false
files_hint:
  - .github/workflows/ci.yml
verify:
  - grep -q 'checkDependencyDenylist' .github/workflows/ci.yml
  - grep -q 'checkReleaseApkSize' .github/workflows/ci.yml
```

## Goal
Release builds can never carry trackers, test harness code or an oversized APK, because every pull request runs the guards, not only the first build.

## Acceptance criteria
- [ ] The CI job runs the T-005, T-006 and T-007 tasks on every pull request, and a planted violation fails `ci-ok` (REQ-ENG-014; also REQ-SYS-220 and REQ-ENG-028 in their own specs).

## Out of scope
New checks.

## Notes
needs-human: `.github/` is protected. Added 2026-11-30 (critique): without this the three guards run only in the driver's one-time verify. Use the task names the three issues actually merged.
