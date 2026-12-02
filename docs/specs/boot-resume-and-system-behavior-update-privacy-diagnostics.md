# System behavior: self-update, privacy, unit check

Status: draft
Catalog ref: SYS-04 (crash reporting: local and user-initiated export only), PLUG-07 (distribution, partly). New rows proposed in `boot-resume-and-system-behavior.md`.
Hardware: none. USB export needs a unit with a USB storage port.

Main spec and the "Cut or deferred" list for this domain: `boot-resume-and-system-behavior.md`.

## Goal

Head units are often offline, often have no Google Play services, and are often sold with false specs. The driver and the installer need a launcher that works with no network and no Google account, that can be updated without a store and without losing the layout, that tells them in one screen what this unit really allows, and that keeps location and vehicle data on the unit.

## What was asked versus what competitors do

Asked (task brief): self-update without Play Services; privacy and telemetry stance, opt-in and local-first.

Competitor behavior (sourced, not hands-on):
- StradaOS: in-app update notice with changelog and a QR code for units that cannot download; updates verified against the official repository and the installed signature (2.12.0); no accounts, ads or analytics; location stays on the device; exportable diagnostics zip; in-app compatibility table by Android version and brand (2.9.2) (`docs/research/stradaos.md`, "System, safety, and recovery", `official`).
- LiteDash: Play build compiled without the internet permission; GitHub build uses the network only to check for updates (`docs/research/other-launchers-and-oem-uis.md` section 2, `official` project claim).
- AGAMA: Firebase Analytics listed by a tracker site; an Exodus report with Crashlytics and Firebase Analytics seen only in a search summary (`docs/research/agama.md` section 1, `web` and `web (snippet)`). Website license path works without Google services (section 6). Paid users could not update through one store for months (section 9, cause a hypothesis).
- CarWebGuru: compatibility check for volume and steering-wheel keys; hardware test that gates its 3D theme (`docs/research/carwebguru.md` section 11 and feature ideas 9, 10).

Research gaps that apply to this whole file: self-update without Play Services, update channels, signed-APK verification, rollback, telemetry stance and consent were not researched (`docs/research/_gap-check.md`, "Update and distribution" and "Privacy and data handling"). Requirements below rest on the precedents above or are marked hypothesis.

## Requirements

### Offline and no Google services

- REQ-SYS-200 (MUST): Every home function, settings, safe mode and the unit check work with no network connection and on a firmware without Google Play services; no launcher code path requires a Google account or Play services library.
  - Acceptance: emulator test on an AOSP image without Play services in airplane mode: home, app grid, settings, day/night Automatic and the unit check work; a build check fails when a Play services or Firebase artifact is on the launcher's runtime classpath.
  - Evidence: `docs/research/user-pain-points.md` "What users ask for" (launcher designed for units offline most of the time) and feature idea 10; `agama.md` section 6 (separate license path for units without Google services); `stradaos.md` feature idea 15.

### Self-update

- REQ-SYS-210 (SHOULD): When the user has enabled update checks, the launcher checks the project's release channel at most once per start path while Parked, and shows the new version and its changelog; the user installs through the system package installer; with update checks disabled, the launcher makes no network request for updates.
  - Acceptance: JVM test of the check policy with a fake clock and fake release feed: at most one check per start path, none while Moving, none when disabled. Emulator test: the install hand-off opens the system installer for a test APK. Release channel and host are decided in the distribution decision (`PLAN.md` open question 4).
  - Evidence: `stradaos.md` 2.12.0; `other-launchers-and-oem-uis.md` section 2 (LiteDash update-only network use). Release channel choice: needs the owner's decision.
- REQ-SYS-211 (MUST): Before handing a downloaded or USB-supplied APK to the installer, the launcher verifies that the package name matches and that the APK's signing certificate matches the installed launcher's certificate, and refuses otherwise with a plain reason.
  - Acceptance: Robolectric or instrumented test with three fixture APKs (same signer, different signer, different package): only the first passes.
  - Evidence: `stradaos.md` 2.12.0 (verified against the installed signature) and Pain points "Impersonation" (look-alike domain selling the app). The check is a hypothesis about the threat; the Android installer also rejects a mismatched signature on update, so this check exists to give a clear message before the user tries.
- REQ-SYS-212 (SHOULD): For units without a usable connection, the update notice offers a QR code or short URL of the release page for download on a phone, and settings offer "install from file" for an APK on USB or internal storage, subject to REQ-SYS-211.
  - Acceptance: instrumented test: the QR code decodes to the configured release URL; choosing a fixture APK from a file picker reaches the signature check.
  - Evidence: `stradaos.md` 2.12.0 (QR code for units that cannot download).
- REQ-SYS-213 (MUST): An update keeps layout, settings, autostart list, safe-mode state and the default-home role; persisted data carries a schema version, every older version migrates forward with a tested migration, and a failed migration keeps the previous data and opens safe mode instead of resetting.
  - Acceptance: JVM test: fixtures of every released schema version migrate to the current version with no field lost; a fixture that makes a migration throw leaves the original file untouched and returns "migration failed" to the start sequence.
  - Evidence: `user-pain-points.md` Rank 7 (switching launcher builds wipes all data; settings reset); `android-platform-headunits.md` 11.2; `carwebguru.md` section 10 (regressions after updates).

### Privacy

- REQ-SYS-220 (MUST): The launcher ships no analytics, advertising, tracking or remote crash-reporting SDK, and makes no network request except for a feature the user has turned on that needs the network; settings list each network-using feature and whether it is on.
  - Acceptance: build check fails on a denylist of analytics, advertising and crash-reporting artifacts; an instrumented test with all optional features off records zero network connections from the launcher process over a 5-minute session (network traffic counter or a test network interceptor, mechanism decided by the architect).
  - Evidence: `stradaos.md` (no accounts, ads or analytics); `other-launchers-and-oem-uis.md` section 2 (LiteDash, network only for update checks); contrast `agama.md` section 1 (Firebase Analytics, `web`). Whether drivers choose a launcher for this is a hypothesis: no user complaint about trackers was found.
- REQ-SYS-221 (MUST): Location used by the launcher (for example the last known position for sunrise and sunset) is stored only on the unit, at the precision the feature needs, and is excluded from diagnostics exports unless the user ticks an include option in the export screen.
  - Acceptance: JVM test: the persisted location is rounded to the precision set by the architect; the default export contains no coordinates; with the option ticked it does.
  - Evidence: `stradaos.md` (location stays on the device); `docs/research/obd2.md` item 11 (speed, VIN and trip logs are personal data once stored or shared). Precision value: proposal for architect.
- REQ-SYS-222 (MUST): Crash logs and diagnostics leave the unit only by an explicit user export to a file, USB or the system share sheet; there is no automatic upload.
  - Acceptance: review and test: the log module has no network dependency; export writes a file only after a user action.
  - Evidence: `stradaos.md` 2.38.0 (exportable diagnostics, no analytics); catalog SYS-04 narrowed to local and user-initiated export (see main spec, Cut or deferred).
- REQ-SYS-223 (MUST): Diagnostics exports (the unit check export and the local log export) redact VINs, email addresses and phone numbers on a best-effort basis, including variants hidden with combining marks, look-alike letters or non-ASCII digits. Location is excluded unless the user ticks the include option of REQ-SYS-221. Redaction is a backstop: producers pass typed values, not free text, and never write the known-limit identifiers (MAC addresses, ANDROID_ID and serials, coordinates) into free text. Known limits of the redaction include: MAC addresses, 16-hex serials, VINs written with separators that need the I/O/Q swap, look-alike letters that are not folded, integer coordinates, plus codes, geohashes and the other coordinate forms listed in issue #332. The local log export passes entries that match the typed log grammar (numbers, enums, allow-listed names) unchanged, and also removes a short dotted prefix before two decimals such as "v1.48.85" from other text. These limits apply to the free-text backstop only; typed location stays excluded per REQ-SYS-221.
  - Acceptance: JVM tests run both exports over one fixed set of positive and negative samples. Positive samples (VINs, email addresses and phone numbers, plain and hidden with combining marks, look-alike letters or non-ASCII digits) come out redacted. Negative samples (for example short dotted versions such as "10.0.19.1", frequencies and sizes with units, ISO dates) come out unchanged. Review check: producers of export content pass typed values and write no free text carrying a known-limit identifier.
  - Evidence: `docs/research/obd2.md` item 11 (VIN and trip logs are personal data once shared); `stradaos.md` 2.38.0 (exportable diagnostics). Hypothesis: that identifiers hidden with marks, look-alikes or other digit sets reach an export; no case was found in the research.

### Unit check

- REQ-SYS-230 (SHOULD): A unit check screen, reachable from settings and from safe mode, shows what this unit reports and allows: Android API level as seen by the app, low-RAM flag, total memory as reported, app-widget feature present, notification access state, overlay permission state, multi-window support, window size and density, default-home state, the last start-path classification, and brightness write result; it can be exported with the diagnostics.
  - Acceptance: Robolectric test of the capability probe with shadowed values for each field; instrumented test renders the screen on an API 26 and an API 34 emulator with no crash and every field filled or marked "unknown".
  - Evidence: `android-platform-headunits.md` feature idea 4 and 5.1, 6.2, 7.1, 11.5 (reported versions unreliable; capabilities differ per firmware); `carwebguru.md` feature idea 9; `stradaos.md` 2.9.2 and feature idea 5; `performance-low-end-android.md` feature idea 8. It is also the input the planned performance Recommend button will read (catalog SYS-06), without deciding how Recommend works.

## Out of scope

- Choosing the distribution channel (sideload, F-Droid, store). `PLAN.md` open question 4; owner decision.
- Silent or automatic installation of updates. Needs privileged install rights that an ordinary app does not have.
- Plugin data access rules. Owned by the plugin spec and NFR-EXT-004.
- License checks, accounts and payment. Not researched beyond competitor pain points (`_gap-check.md`, "Licensing and monetization").

## Open questions

1. Release channel and host for update checks (REQ-SYS-210, -212). Depends on `PLAN.md` open question 4. Owner: product owner.
2. Should update checks be offered as on or off in first-run? Analyst recommendation: ask once in first-run with "off" preselected, because a check is a network request that reveals the unit's address to the release host. Needs the owner's confirmation.
3. Do head units that wipe app data on firmware update exist among the reference units? Not researched. Owner: researcher, then tester.

## Assumptions (with source or "unverified")

- An ordinary app can hand an APK to the system installer after the user allows installs from this source. Platform behavior; behavior of vendor firmware that hides this setting is `unverified`.
- Reported total memory may be false on some units (`performance-low-end-android.md` 3.9 items 2 and 3, `unverified` whether the API value is also spoofed). The unit check shows it as "reported", not as fact.
