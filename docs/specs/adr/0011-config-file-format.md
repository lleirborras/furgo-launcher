# 0011: Launcher state persistence and config file format

Status: proposed (architect, 2026-11-30). Closes drafts D-SYS-01 (launcher state persistence) and D-CORE-02 (backup and share file format).

Context: Users report layouts, settings and trip counters reset or going negative after power-down (`user-pain-points.md` Rank 7, partly `unverified`); some MCUs cut power hard (`android-platform-headunits.md` 3.1). REQ-SYS-004 requires that a power cut at any byte leaves the old or the new state, with a last-good copy. REQ-SYS-213 and REQ-CORE-063 require schema versions and tested forward migrations; REQ-CORE-060 to REQ-CORE-068 require a single, data-only backup file chosen through the system file picker. State logic must be testable on the JVM (ADR-0003).

Decision:
1. Encoding: JSON, UTF-8, through kotlinx-serialization-json with compile-time generated serializers (no reflection; ADR-0012). The same encoding is used for on-unit state, backup files and share files, so one migration chain serves both (REQ-CORE-063).
2. Envelope on every file: `type` (for example `layout`, `settings`, `widgets`, `plugin-grants`, `media-last`, `autostart`, `recovery`, `backup`, `share-layout`, `share-theme`), `schemaVersion` (integer), `appVersion`, `writtenAt` (epoch ms), `data`. Unknown fields are ignored; missing fields take defaults.
3. On-unit store: one small file per aggregate in app-private `filesDir`, so each write is small and a fault in one aggregate does not touch the others. Trips: the current trip in its own file, rewritten each persist interval; finished trips appended to a JSON Lines file, compacted when retention trims it.
4. Atomic write without a library: write `<name>.tmp`, flush and `FileDescriptor.sync()`, rename the current file to `<name>.bak`, rename `<name>.tmp` to `<name>`, then sync the directory where the platform allows it. Load order: `<name>`; if missing or unparsable, a complete `<name>.tmp`; then `<name>.bak` (last-good copy) with one local log entry (REQ-SYS-004, REQ-SYS-052). The file system is behind an interface so a JVM test can cut the write at every byte (REQ-SYS-004 acceptance).
5. Writes run on one background writer, coalesced (proposed 500 ms debounce), except an edit-session commit (draft D-CORE-04), which writes at once, and the trip persist interval (proposed 30 s; REQ-VEH-042). No state read or write on the main thread (NFR-PERF-009).
6. Migrations: one pure function per step `vN -> vN+1` over the JSON tree, in `core.state`; a fixture file per released schema version; a failing migration leaves the original untouched and returns "migration failed", which opens safe mode (REQ-SYS-213).
7. Backup and share files: one JSON file with the same envelope, created and opened through the Storage Access Framework (`ACTION_CREATE_DOCUMENT`, `ACTION_OPEN_DOCUMENT`), so no storage permission is needed (REQ-CORE-060). Extension `.json`, MIME type `application/json`; the `type` field, not the extension, identifies the file. Import size cap 1 MB (proposed; a layout of 3 pages with widget and plugin settings is expected to be a few tens of kB, not measured). Data only: app references are package and activity names; no intents with extras, no code (REQ-CORE-062). Three pre-import snapshots kept in `filesDir/snapshots` (REQ-CORE-065).
8. Platform backup off: `android:allowBackup="false"`, because location and trip data stay on the unit (REQ-SYS-221) and the launcher has its own backup.
9. Not persisted as state: icon cache (binary files in `cacheDir`, rebuildable), decoded images, driving state (always starts Unknown), broker values other than the media last-known state.

Alternatives:
- Jetpack DataStore (Preferences or Proto): adds dependencies; Proto files are binary, so share files would need a second format.
- SharedPreferences: no multi-key atomicity, asynchronous `apply()` can lose writes at a power cut.
- Room or SQLite: heavier first open on the startup path and schema migrations for kilobytes of data. Reconsider only for trip history if it grows large.
- Hand-written JSON or the platform `android.util.JsonReader`: no new dependency, but more code, and the platform parser is stubbed in plain JVM tests.
- Protocol Buffers: compact, but not readable or diffable by users and support staff.

Consequences:
- Easier: one format, readable files in bug reports, all state code testable on the JVM.
- Harder: the first JSON decode at startup runs unprofiled on sideloaded installs; it is measured as trace section `startup.state` (architecture.md startup budget) and included in the Baseline Profile.
- Needs: ADR-0012 accepted (kotlinx-serialization).
