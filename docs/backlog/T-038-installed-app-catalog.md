# [core] Build the installed-app catalog model with hide and sort

Labels: type:feature, area:core, size:S, risk:low, overnight

```agent-meta
id: T-038
spec: docs/specs/shell-and-first-run.md
requirements: [REQ-CORE-030, REQ-CORE-032]
depends_on: [T-001, T-002]
area: core
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/**/core/state/apps/**
  - app/src/test/**/core/state/apps/**
  - app/src/main/**/platform/packages/**
  - app/src/main/AndroidManifest.xml
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*AppCatalog*'
  - ./gradlew :app:assembleDebug
```

## Goal
One source of truth for the apps the driver can start, including vendor and system apps, kept current as apps change.

## Acceptance criteria
- [ ] The catalog takes entries (package, activity, label, isSystem, enabled) from the `PackageCatalog` interface and sorts by label with a locale-aware collator; Cyrillic and Latin fixtures sort correctly (REQ-CORE-030).
- [ ] Package events (added, removed, changed, enabled, disabled) update the catalog incrementally; JVM tests feed events through a fake source (REQ-CORE-030).
- [ ] Hidden set: hide, unhide, list hidden; hidden apps are excluded from the visible list but stay resolvable for home slots (REQ-CORE-032).
- [ ] An Android `PackageCatalog` adapter that queries launcher activities, including system apps, compiles; the manifest declares `<queries>` for `MAIN`/`LAUNCHER` only, never `QUERY_ALL_PACKAGES` (architecture.md section 13).

## Out of scope
Drawer UI, search, icons.

## Notes
Manifest change: the security-reviewer checks the `<queries>` entry. The drawer opens from a persisted catalog snapshot (architecture.md section 8); the snapshot is written through T-013 by the screen issue (T-064).
