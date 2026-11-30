# Engineering enablement: distribution, licensing options and plugin SDK samples

Status: draft
Catalog ref: PLUG-01 (SDK with a sample per type), PLUG-07 (plugin distribution), SYS-03 (paid versus free tier), PLAN.md open question 4 (sideload or store). Proposed new row ENG-04 (see `engineering-enablement.md`).
Hardware: none. The once-per-release sample run on the reference unit (REQ-ENG-056) needs a real head unit.
Main spec: `engineering-enablement.md`. Performance: `engineering-enablement-performance.md`.

## Goal

An installer sideloads the launcher onto a radio that often has no Google Play Services and must be able to trust the file. If the launcher is ever paid, a driver must never retype a licence code on a 7-inch screen or pay twice after a firmware reset. A plugin author needs a working sample for each plugin type and needs the SDK not to break their plugin silently. This spec records the distribution and monetization options with their consequences for a human decision, states the constraints that hold whichever option is chosen, and defines the plugin SDK samples and the CI that keeps them working.

## Evidence base and what it does not establish

- Competitor behaviour: `agama.md` section 6 and pain points, `carwebguru.md` licensing and distribution rows, `stradaos.md` distribution and licence rows, `other-launchers-and-oem-uis.md` (Car Dashdroid, LiteDash, Dashline, StradaOS name confusion), `user-pain-points.md` Rank 6.
- Platform: `performance-low-end-android.md` 3.6 (Baseline Profiles on non-Play installs), `android-platform-headunits.md` 6.6, 6.7 and risks (Android 13 restricted settings for sideloads).
- Licences of reusable code: `obd2.md` 3.10 and risk 8, `canbus-and-mcu.md` risk 6 and F8, `other-launchers-and-oem-uis.md` risks.
- Plugin SDK: `plugin-and-widget-architecture.md` sections 4.3, 4.4 and 6; NFR-EXT-001, -005, -006, -007; ADR-0001 (proposed).
- Not established (`_gap-check.md` "Update and distribution", "Licensing and monetization"): self-update without Play Services, update channels, F-Droid rules, store policy for sensitive permissions, rollback on units that wipe app data, open-source licence choice, plugin marketplace economics. Nothing below depends on those; they are options for a human decision.

## Options for human decision (no option is chosen here)

### Distribution and update channel (needs-human, decided in draft D-SYS-28)

This table is input to the release-channel decision of D-SYS-28 (`boot-resume-and-system-behavior-update-privacy-diagnostics.md`, REQ-SYS-210 to 212).

| Option | Seen in | Consequences | Evidence |
|---|---|---|---|
| APK on GitHub Releases, optionally tracked with Obtainium | StradaOS, LiteDash | No Play Services needed. Updates are manual or through a third-party tracker. Baseline Profile waits for background dexopt. Android 13 sideloads hit "Allow restricted settings" for notification access. Users must be told which source is genuine. | stradaos.md distribution row (`official`); other-launchers LiteDash entry (`official`); performance 3.6 item 6; platform 6.6, 6.7; StradaOS name confusion (other-launchers risks, `official` project statement) |
| F-Droid main repository | StradaOS (submitted, closed under a three-month development rule) | Reaches users who avoid Google. Inclusion rules beyond the three-month rule were not researched (`unverified`), in particular any requirement on the project licence. | stradaos.md F-Droid row (`official`) |
| IzzyOnDroid repository | StradaOS ("on my list") | As F-Droid; rules not researched (`unverified`). | stradaos.md F-Droid row |
| Google Play | AGAMA, CarWebGuru, LiteDash | Profile applied at install. Many head units lack Play Services, so Play alone does not reach them. Store policy for permissions such as package visibility, overlay and location is not researched (`unverified`). AGAMA users report not being able to purchase on the unit itself. | agama.md section 6 and idea 14 (`official`, `web`); _gap-check "Licensing and monetization" |
| RuStore | AGAMA, CarWebGuru | Reaches the Russian-speaking user base. AGAMA users report the store refusing updates as "device not supported". | agama.md pain points (`web`); carwebguru.md distribution row (`official`) |
| Direct APK from the project's own website | CarWebGuru (zip on vendor site), AGAMA (website licence) | Same trust and update issues as GitHub Releases; the project must host and secure the download. | carwebguru.md distribution row (`official`) |
| In-app update check and installer | No competitor source | Would solve updates without a store. Mechanism, permission and user flow are not researched; needs research before it can be specified. | _gap-check "Update and distribution" |

### Project licence (needs-human, draft D-ENG-24)

| Option | Consequences | Evidence |
|---|---|---|
| GPL-3.0 | Code from StradaOS, LiteDash, Dashline, AndrOBD may be reused under its terms; the project's source must be published under GPL-3.0. Effect on a paid unlock is a legal question not researched (`unverified`). | stradaos.md licence risk; other-launchers risks; obd2 3.10 |
| Permissive (Apache-2.0 or MIT) | GPL code from those projects cannot be copied; Apache and MIT libraries (kotlin-obd-api, usb-serial-for-android) can be used. | obd2 3.10 and risk 8 |
| Proprietary | As permissive for reuse of others' code; source stays closed. | obd2 risk 8 |
| Any of the above | Code from Dashwheel (reuse forbidden after a named commit), lanceur-308 (all rights reserved) and FYTCanbusMonitor (no licence) must never be copied. | canbus F8 and risk 6 |
| Plugin SDK licence separate from the app licence | A permissive SDK lets third-party plugins use any licence; whether a GPL host can load plugins under other licences is a legal question (`unverified`). | hypothesis |

### Monetization (needs-human, draft D-ENG-24)

| Option | Seen in | Consequences and user reaction | Evidence |
|---|---|---|---|
| Free, no ads, no account | StradaOS | No licence code paths. Funding by donation only. | stradaos.md, other-launchers StradaOS entry (`official` claims) |
| Free with donation-unlocked themes | StradaOS (code tied to a screen ID, or an offline licence file over USB) | Small unlock code path; unlock works offline. | stradaos.md themes row (`official`) |
| Full trial, then one-time lifetime licence | AGAMA (30-day trial; website licence works without Google services, one device) | Users praise low price and no ads; complaints about missing credentials, re-payment after reinstall, and a trial notice that slows loading. | agama.md section 6, praise and pain points (`official`, `web`) |
| Licence codes with an activation limit | CarWebGuru (6 activations; re-activation after firmware update) | Vendor states nearly all support requests are mistyped codes. | carwebguru.md licensing rows (`official`) |
| Paid themes or add-ons with demo mode | CarWebGuru | Keeps core free; theme demo before purchase. | carwebguru.md themes (`official`) |
| Ads in a free tier | Car Launcher Pro (ads unless paid), CarWebGuru (sources conflict) | Complaint cluster: ads shown after a premium purchase (Car Dashdroid). Ads on a driver screen also raise distraction questions not researched here. | other-launchers Car Launcher Pro and Car Dashdroid entries (`web`); carwebguru.md conflicts |
| Subscription | Car Dashdroid (moved from lifetime to subscription) | Complaint cluster: lifetime purchase converted, purchases not restored. | other-launchers Car Dashdroid entry and pain point 13 (`web`) |

## Requirements

### A. Constraints that hold under every distribution option

Already specified elsewhere and not repeated here: no dependency on Google Play Services (REQ-SYS-200, draft D-SYS-32), an update keeps layout and settings (REQ-SYS-213), self-update signature check (REQ-SYS-211). Evidence for the Play Services rule that this spec adds: CarWebGuru syncs licences without Play Services (carwebguru.md 3.5.8, `official`); Dashline needs no Play Services (other-launchers, `official`); StradaOS has no Play listing (stradaos.md, `official`).

- REQ-ENG-041 (MUST): Every release APK is built by CI from a version tag, signed with one release key that agents cannot reach, and published together with its SHA-256 checksum and the signing-certificate fingerprint, so an installer can verify a sideloaded file.
  - Acceptance: `apksigner verify --print-certs` on the published APK prints the documented fingerprint, and `sha256sum` of the file equals the published checksum.
  - Evidence: two parties use the StradaOS name and an unaffiliated site sells a "Pro" APK under it; "no APK from either source should be treated as trusted" (other-launchers risks and StradaOS entry, `official` project statement; stradaos.md source confusion); signing secrets only in a tag-triggered release workflow (`docs/workflow/ci-cd.md` Releases).
- REQ-ENG-043 (SHOULD): Sideload install documentation states the command that forces Baseline Profile compilation and the Android 13 "Allow restricted settings" step needed for notification access.
  - Acceptance: `docs/install.md` contains `cmd package compile -r bg-dexopt` and the restricted-settings step; the documenter's review confirms both.
  - Evidence: forced compilation command (performance 3.6 item 6, `official`); restricted settings for sideloaded apps on Android 13 (platform 6.6, 6.7 and risks).

### B. Constraints that hold if any paid or unlockable option is chosen

These apply only when D-ENG-24 selects an option with a purchase or unlock. They are recorded now because the evidence is about what drivers and installers already complain about.

- REQ-ENG-044 (MUST, conditional on a paid or unlockable option): The licence state is never checked before home's first frame and never puts a notice or dialog over home at startup.
  - Acceptance: with the licence state set to trial and to unlicensed, the startup benchmark median is within the run-to-run spread of the licensed state, and a screenshot of home after cold start shows no licence notice.
  - Evidence: AGAMA's trial notice at startup "slows loading until the license is bought" (agama.md pain points, `web`).
- REQ-ENG-045 (MUST, conditional): A purchase is verified on the unit without Google Play Services and without a network connection after activation, and it survives uninstall, reinstall and a firmware reset without a second payment.
  - Acceptance: on an emulator image without Google APIs: activate, disable networking, restart: unlocked; uninstall and reinstall, restore the licence by the documented method: unlocked with no payment step.
  - Evidence: AGAMA re-payment prompts after reinstall and missing credentials (agama.md pain points, `web`); CarWebGuru re-activation after firmware update (carwebguru.md licensing, `official`); purchases not restoring (other-launchers Car Dashdroid, `web`); head units without Play services (agama.md idea 14).
- REQ-ENG-046 (MUST, conditional): Activation is possible without typing any code on the head unit.
  - Acceptance: a tester activates a licence on the emulator with zero characters typed on the unit.
  - Evidence: CarWebGuru: nearly all support requests come from mistyped licence codes (carwebguru.md, `official`); StradaOS unlocks by offline licence file over USB (stradaos.md, `official`); one AGAMA user had to buy on a phone because purchase on the unit failed (agama.md, `web (snippet)`).
- REQ-ENG-047 (MUST, conditional): A purchase never shrinks later and a paying user never sees ads.
  - Acceptance: with the licensed state, an automated walk of every screen finds no ad component; release notes review confirms no paid feature moved to a higher tier.
  - Evidence: ads after premium purchase, lifetime converted to subscription, changing what a paid tier includes (other-launchers Car Dashdroid entry and pain point 13, `web`); paywalls and paid apps that stop being updated (user-pain-points Rank 6).
- REQ-ENG-048 (MUST): Every runtime dependency's licence is recorded with its SPDX identifier and checked against an allow-list derived from the chosen project licence; code is never copied from repositories whose licence forbids it.
  - Acceptance: a generated report lists every runtime dependency with its SPDX identifier, and the check fails on an unknown or disallowed licence.
  - Evidence: GPL-3.0 projects that would bind this project (stradaos.md, other-launchers risks, obd2 risk 8); reuse forbidden or unlicensed (canbus F8, risk 6). Tool choice needs an ADR; the allow-list needs D-ENG-24.

### C. Plugin SDK samples and their CI

The samples themselves (one per plugin type, built in CI, used as test fixtures) are REQ-PLUG-100 and REQ-PLUG-161 (draft D-PLUG-23). This section adds how they are fed, consumed and kept compatible.

- REQ-ENG-051 (MUST): The data-provider sample produces its signals from the fake ELM327 over TCP or from a replay fixture, so it runs with no vehicle hardware, and it demonstrates the caller-identity check and the "why it is not working" state. Its values carry the simulated marking, so wherever they are shown, including on the reference unit (REQ-ENG-056), the widget shows the demo marker of REQ-ENG-015.
  - Acceptance: with the sample installed and granted on the emulator, a launcher signal widget shows `live` values from it with the demo marker; binding to it from a test app that is not the launcher is refused; stopping its fixture shows the sample's reason text in the widget.
  - Evidence: demo data source needed for CI and the SDK sample (obd2 feature idea 16); provider checks that the caller is the launcher and the SDK should do this for authors (plugin 4.6); compatibility state with a reason (plugin 4.3); spoofed values on a driver display are a safety issue (plugin 4.6).
- REQ-ENG-052 (MUST): Samples consume the SDK as an outside developer would: from the published artifact in a local Maven repository, in a separate Gradle build, never as a source dependency on the SDK module.
  - Acceptance: CI publishes the SDK to a local repository and builds the samples from it; removing a public class from the published artifact breaks the sample build.
  - Evidence: hypothesis. NFR-EXT-007 requires a published SDK; packaging mistakes (missing manifest entries such as the `<queries>` element the SDK must contribute, plugin 4.3) only show for external consumers.
- REQ-ENG-053 (MUST): An emulator integration test installs the launcher and each sample and checks: discovery without a launcher restart, the grant prompt, data or theme applied, disable and uninstall without a launcher restart, and an unchanged launcher process ID throughout.
  - Acceptance: the test passes on the API 29 emulator; making the launcher require a restart after plugin install makes it fail.
  - Evidence: NFR-EXT-005; discovery and lifecycle from package-change events (plugin 4.3); plugin manager idea (plugin feature idea 10).
- REQ-ENG-054 (MUST): CI fails when the SDK's public API or IPC contract changes incompatibly without a major version change: removed or changed public signatures, renumbered transaction codes, removed parcelable fields.
  - Acceptance: a pull request that deletes a public SDK method or renumbers a transaction code fails CI with the incompatible change listed; one that adds a method passes.
  - Evidence: NFR-EXT-001; pin transaction codes, append only, defaults for new fields (plugin 4.4); API lock-in risk (plugin section 7); deprecated plugin APIs strand existing plugins (plugin section 6). Tool choice needs an ADR.
- REQ-ENG-055 (SHOULD): From the second SDK release on, a CI job runs the samples built against the previous SDK release on the current launcher.
  - Acceptance: the job installs the previous release's sample APKs and the current launcher and the integration test of REQ-ENG-053 passes.
  - Evidence: NFR-EXT-001 (previous major supported for at least one release); Muzei kept its legacy API for several releases (plugin 4.4).
- REQ-ENG-056 (MUST): Once per release, each sample is installed and exercised on the reference head unit, and the result is recorded in the head-unit checklist.
  - Acceptance: the checklist has one row per sample per release with pass or fail and the unit model.
  - Evidence: NFR-EXT-007 says the sample "must build and run on the reference device in CI", which CI cannot do without hardware (`ci-cd.md` "What is not in CI"); this splits it into an emulator run in CI (REQ-ENG-053) and a recorded device run. Hardware: reference head unit.

## Out of scope

- The plugin contracts, permissions and lifecycle themselves (`widgets-and-plugin-platform-sdk.md`, ADR-0001).
- Choosing a distribution channel (needs-human, D-SYS-28), a licence or a monetization model (needs-human, D-ENG-24).
- The in-app update check and hand-off (REQ-SYS-210 to 212).
- Release workflow files under `.github/` and signing material (protected; human only).

## Open questions

1. Licence, SDK licence and monetization model: human decision (D-ENG-24). Record in PLAN.md Decisions.
2. Channels and update path: human decision (D-SYS-28); PLAN.md open question 4.
3. F-Droid and IzzyOnDroid inclusion rules, Play policy for sensitive permissions, and the self-update mechanism without Play Services are unresearched; research needed before any of them becomes a firm requirement.
4. NFR-EXT-007 wording conflicts with what CI can do; REQ-ENG-056 proposes the split. Architect to update `non-functional.md`.
5. REQ-PLUG-161 says samples build in CI from the project; REQ-ENG-052 adds that they must build from the published artifact. Synthesis to merge into one sample-build issue if the owners agree.

## Assumptions (with source or "unverified")

- Units without Play Services are a large share of the target base. `official` vendor statement for AGAMA's reasoning only (agama.md); share not measured.
- A permissive SDK licence allows plugins under any licence. `unverified`, legal question.
