# 0015: Signal recording and replay format

Status: proposed (architect, 2026-11-30). Answers data-provider open question 3 and `vehicle-data-obd-can.md` open question 5; unblocks draft D-PLUG-08.

Context: The research contains no recorded session from any unit (`_gap-check.md` "Testing without hardware"). REQ-PLUG-232 needs a replay provider; REQ-VEH-016 requires that a recording also carries raw OBD lines and head-unit adapter events with a format version; REQ-VEH-019 requires opt-in recording on a real unit with the VIN masked; REQ-ENG-013 requires a provenance header on every fixture.

Decision:
1. Format: JSON Lines, UTF-8, one record per line, optionally gzip-compressed (`.jsonl` or `.jsonl.gz`). Encoded with the same library as ADR-0011.
2. Line 1 is the header: `format` (`signal-log`), `version` (`major.minor`), `provenance` (`synthetic`, `captured` or `recorded`, with the fields REQ-ENG-013 lists), `createdAt`, `launcherVersion`, and optional `unit`, `adapter`, `vehicle` objects.
3. Records carry `t` (milliseconds since the start of the recording, from a monotonic clock) and `k` (kind):
   - `s`: signal sample, with `id`, `v` (number, boolean, enum or short text), `q` (quality) and `src` (source ID);
   - `obd`: raw ELM327 line, with `dir` (`tx` or `rx`) and `line`;
   - `hu`: head-unit adapter event, with `ev` (`key`, `awake`, `bind`, `capability`) and its fields (for keys: raw code, `down` or `up`);
   - `st`: provider status change.
4. Compatibility: a reader rejects an unknown major version with a clear error, and ignores unknown fields and unknown record kinds within a known major version.
5. Privacy: the VIN is masked by default to its first three characters (the manufacturer identifier) followed by asterisks; recording is opt-in and writes only to the launcher's own storage or a user-chosen file (REQ-VEH-019, REQ-VEH-044). Location is not recorded unless the user ticks it, as for diagnostics (REQ-SYS-221).
6. Replay timing is driven by the test's fake clock; on a device, by the monotonic clock.

Alternatives:
- Binary format (Protocol Buffers or a custom one): smaller files, but not readable in a bug report or diffable in a pull request.
- CSV: cannot mix samples, raw lines and events with different fields without empty columns, and has no typed header.

Consequences:
- Easier: fixtures are reviewable text; field recordings from the owner's unit become CI tests directly.
- Harder: a long recording at the fast class is large uncompressed; gzip is the answer, and the recorder caps file size (value set with D-VEH-09).
