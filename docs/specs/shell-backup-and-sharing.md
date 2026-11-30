# Configuration backup, restore and sharing

Status: draft
Catalog ref: SYS-02
Hardware: none required. Export and import to a USB stick need the unit's USB host port and a system file picker; whether every target firmware ships a working system file picker is `unverified` (see Assumptions).

Related: `shell-and-first-run.md` (layout model, launch history, settings), `shell-performance-level.md`. On-unit durability and migration of the launcher's own data are REQ-SYS-004 and REQ-SYS-213 (`boot-resume-and-system-behavior*.md`); this spec covers files that leave or enter the unit.

## Goal

Head units get reflashed, factory-reset, replaced, or reinstalled, and launchers lose their layout and settings on power cuts and on reinstall. The owner, or the installer who set the unit up, needs to save the whole launcher configuration to one file on a USB stick or internal storage, restore it on the same or another unit in a few taps while parked, and share a layout or a theme with other owners without sharing personal data. No account and no network are needed.

Evidence base: `user-pain-points.md` Rank 7 (settings, wallpaper and layout reset after restart or power loss; open backup request on OpenLauncher; switching builds of an FYT launcher wipes all data, all `web`); CarWebGuru one-file `.cwg` backup of all data, themes and cars added in 3.7.0, and theme import and export (`carwebguru.md` sections 2 and 4, `official`); AGAMA "settings save" added in 5.0.2, scope undocumented (`agama.md` section 5, `official`). `_gap-check.md` records that cross-unit export, layout sharing, cloud-free transfer, USB and QR import, restore after a firmware wipe and schema migration are not researched. Requirements below that go beyond the two competitor features are labelled hypothesis with the reasoning.

## Definitions

- **Full backup**: one file holding the launcher configuration: home pages, dock, slot contents, hidden apps, chosen default apps, settings values, theme selection, performance level, and which plugins are enabled with their launcher-side settings. It does not hold launch history (REQ-CORE-036), plugin-internal data, permission grants, or anything that identifies the unit.
- **Share file**: a file holding only a layout (pages, dock, slot types and app references) or only a theme selection and theme settings.
- **Snapshot**: a full backup that the launcher writes to its own private storage automatically.

## Requirements

- REQ-CORE-060 (MUST): The user can export a full backup to a single file at a location chosen in the system file picker, including a USB stick, without the launcher holding broad storage permissions.
  - Acceptance: On a head unit with a USB stick inserted, export a full backup to the stick; the file is there when the stick is read on a computer. The launcher manifest declares no all-files or legacy external storage permission.
  - Evidence: CarWebGuru one-file backup (`carwebguru.md` section 2, `official`); CarWebGuru needs `MANAGE_EXTERNAL_STORAGE` on Android 11 to 14 for theme import and export (`carwebguru.md` section 1, `official`), which this requirement avoids. USB stick as transfer medium is a hypothesis: head units are usually offline (`user-pain-points.md` positive signals) and USB sticks are already the medium for firmware and launcher installs on these units (`android-platform-headunits.md` 11.2, 11.3, `web`).
- REQ-CORE-061 (MUST): Importing a file first validates it completely and shows a summary of what will change (pages, apps that are missing on this unit, settings that differ). Nothing changes until the user confirms. Applying is all-or-nothing: if any part fails, the previous configuration stays in place.
  - Acceptance: JVM tests: a truncated file, a file over the size cap, a file with a wrong type marker, and a file with out-of-range values are each rejected with a message and no change. A valid file shows the summary; cancelling leaves the configuration byte-equal to before; a failure injected mid-apply leaves it byte-equal to before.
  - Evidence: hypothesis. Reasoning: an imported file comes from outside the unit (another owner, a forum) and must be treated as untrusted input; a half-applied layout is the same failure as Rank 7 in `user-pain-points.md`.
- REQ-CORE-062 (MUST): Backup and share files contain data only, never code, scripts, APKs or intents with extras. Unknown fields are ignored on import. App references are package and activity names only.
  - Acceptance: JVM test: a file with an unknown field imports and the field is ignored; a file whose slot carries an intent URI with extras, or an embedded binary, is rejected.
  - Evidence: hypothesis, security. CarWebGuru's plugin channel accepts unauthenticated broadcasts (`carwebguru.md` section 5, `official`), an example of an input path that trusted senders it should not have. Security-reviewer to confirm the rule set.
- REQ-CORE-063 (MUST): Every backup and share file carries a schema version. Files from older schema versions are migrated on import with the same migration steps the unit uses for its own data (REQ-SYS-213). Files from a newer schema than the installed launcher supports are rejected with a message that names the launcher version needed.
  - Acceptance: JVM tests with fixture files for every released schema version import to the current model; a file with version current+1 is rejected with the message.
  - Evidence: hypothesis. Schema migration of files is unresearched (`_gap-check.md`). Reasoning: backups are restored months later on units running a different launcher version. On-unit migration on update is REQ-SYS-213 in `boot-resume-and-system-behavior-update-privacy-diagnostics.md`.
- REQ-CORE-064 (MUST): Importing onto a different unit keeps every item it can and reports every item it cannot. App references whose app is not installed become unavailable slots (REQ-CORE-003). If the target unit uses a different layout template, slots are moved into the target template in their original order, and slots that do not fit are listed in the summary and placed on an extra page instead of being dropped.
  - Acceptance: JVM test: a backup from a 1920x720 template imported into a 1024x600 template keeps every slot, in order, with overflow on an extra page and listed in the summary. On an emulator, a backup referencing an app that is not installed shows that slot as unavailable after import.
  - Evidence: hypothesis grounded in `carwebguru.md` feature idea 12 (head units get reflashed and replaced) and the screen-size range in `other-launchers-and-oem-uis.md` feature idea 5 (800x480 to 1920x720 and 1280x480). Cross-unit transfer is unresearched (`_gap-check.md`).
- REQ-CORE-065 (SHOULD): Before every import and every reset to defaults, the launcher writes a snapshot. The newest three snapshots are kept and each can be restored from settings with the same flow as REQ-CORE-061.
  - Acceptance: Import a file, then restore the most recent snapshot: the configuration equals the one before the import. After four imports only three snapshots exist.
  - Evidence: hypothesis. Reasoning: a wrong import or reset on a head unit is otherwise unrecoverable for a user without a computer; Rank 7 in `user-pain-points.md` shows how users react to lost layouts.
- REQ-CORE-066 (SHOULD): The user can export a share file containing only the layout or only the theme. A share file never contains settings values outside the layout or theme, hidden-app lists, chosen default apps, launch history, or plugin settings.
  - Acceptance: Export a layout share file and a theme share file; JVM schema check confirms each contains only the allowed sections. Import a layout share file: settings and hidden apps are unchanged.
  - Evidence: CarWebGuru exports and imports themes and window layouts as separate files (`carwebguru.md` sections 4 and 7, `official`). Separating share content from personal data is a hypothesis; layout sharing is unresearched (`_gap-check.md`, "layout shar" returns zero hits).
- REQ-CORE-067 (MUST): Import, export, restore and reset are setup actions: allowed only in Parked or Unknown driving state (REQ-CORE-052).
  - Acceptance: With a fake driving state in Moving, the import, export, restore and reset controls are dimmed and show the parked message.
  - Evidence: `driver-ux-and-safety.md` DS-28.
- REQ-CORE-068 (MUST): Backup and restore work with no network, no account and no Google Play services.
  - Acceptance: On an emulator image without Play services and with networking off, export and re-import a full backup.
  - Evidence: offline units (`user-pain-points.md` positive signals); licence and account friction is a top complaint for AGAMA and CarWebGuru (`agama.md` Pain points, `carwebguru.md` Pain points).

## Out of scope

- Plugin-internal data and plugin backup: the plugin domain decides whether plugins get a backup hook.
- Theme file format and theme plugins: design and plugin domains. This spec only carries the theme selection and its settings.
- Trip logs and any vehicle data: other domains.
- Visual design of the flows.

## Open questions

1. File format and serialization (JSON or other, library or hand-written, compression): architect, D-CORE-02. Requirements above are format-neutral.
2. File extension and MIME type, and whether the launcher registers to open them from a file manager ("Open with", as CarWebGuru does for `.desktop`, `carwebguru.md` section 4): designer and architect.
3. Size cap for import files: architect, from the largest realistic layout.
4. Should wallpaper images be part of a full backup? They can be large; proposed: no, only the wallpaper choice. Product decision pending.

## Assumptions (with source or "unverified")

- A system file picker (Storage Access Framework UI) is present and can reach USB sticks on target firmware: `unverified`. No research covers it. Checked on real units in D-CORE-23; if absent, a fallback (fixed folder on the launcher's app-specific external directory, or an install-time location) needs an architect decision.
- USB storage may mount about 10 seconds after wake (`user-pain-points.md` Rank 1, ATOTO report, `web`); the import and export flows must tolerate a stick that is not yet mounted by letting the user retry.

## Cut or deferred

- **QR code transfer.** Deferred. Receiving a QR code needs a camera on the head unit; front cameras are not a known feature of these units and reverse-camera access by apps is unresearched (`_gap-check.md`, reverse camera). Showing a QR for a phone to scan only moves the file to the phone, which still needs USB or a network to reach another unit. A layout payload may also exceed QR capacity. Revisit if a phone companion app is ever in scope.
- **Cloud sync or account-based backup.** Cut for now: the owner's requirement is no cloud; account friction is a top competitor complaint (`agama.md`, `carwebguru.md` Pain points).
- **Scheduled automatic export to USB.** Deferred: hypothesis only; snapshots (REQ-CORE-065) cover the common recovery case on the same unit.
- **Wi-Fi or Bluetooth transfer between units.** Cut: no evidence of demand; adds a network service to a launcher.
