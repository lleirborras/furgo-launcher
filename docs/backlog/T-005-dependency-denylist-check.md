# [system] Fail the build on Play services, analytics, advertising and crash-reporting artifacts

Labels: type:chore, area:system, size:S, risk:med, needs-human

```agent-meta
id: T-005
spec: docs/specs/boot-resume-and-system-behavior-update-privacy-diagnostics.md
requirements: [REQ-SYS-200, REQ-SYS-220]
depends_on: [T-001, T-002]
area: system
size: S
risk: med
overnight: false
files_hint:
  - app/build.gradle*
  - build-logic/**
verify:
  - ./gradlew :app:checkDependencyDenylist
```

## Goal
The launcher stays usable on units without Google services and cannot ship a tracker by accident.

## Acceptance criteria
- [ ] A Gradle task fails when the launcher's runtime classpath contains a group on the denylist of ADR-0012 point 4: `com.google.android.gms`, `com.google.firebase`, and the analytics, advertising, attribution and remote crash-reporting groups the ADR names (REQ-SYS-200, REQ-SYS-220).
- [ ] The task fails on a planted test configuration and passes on the clean build (REQ-SYS-220).
- [ ] The denylist is read from one place, so adding an entry is a one-line change.

## Out of scope
Plugin APKs (separate packages). CI workflow changes (a human adds the task to `ci.yml`).

## Notes
The draft marked this needs-human because no list existed; ADR-0012 now provides it, and T-002 accepts it. The task name is a proposal.

Not overnight: it edits build or supply-chain files, which the driver always sends to a human (ADR-0012, fail closed). Relax once CI verifies dependencies.
