# Decisions only the owner can make

Status: open, 2026-11-30. Owner of this list: architect. Each entry gives the architect's recommendation and the cost of being wrong. Entries are ordered by what blocks the first unattended night (`docs/workflow/implementation-workflow.md` section 14, `docs/workflow/preflight-checklist.md`). Record each answer in `PLAN.md` Decisions (orchestrator for process items, architect for accepted ADRs).

## Answers recorded 2026-11-30

The owner answered HD-01 to HD-14 and HD-16. Items marked "recommendation" mean the owner said to follow the recommendation under that entry.

| Item | Answer |
|---|---|
| HD-01 applicationId | `com.furgo.launcher`; OBD provider `com.furgo.launcher.obd`. Proposed by the orchestrator; confirmed by the owner 2026-11-30. Follows the owner's `com.furgo.nostartstop` convention. |
| HD-02 minSdk | API 26 |
| HD-03 stack ADRs | ADR-0003, 0012 and 0016 accepted 2026-11-30 (backlog T-002). Owner also confirmed targetSdk 35 and compileSdk 36. ADR-0001, 0004, 0005, 0007, 0009 and 0010 accepted by the owner 2026-12-04 (backlog T-117, T-189, T-206); ADR-0009 keeps one open point, the foreground-service start from the background on targetSdk 31+, to be resolved in T-206. ADR-0011 is still proposed (backlog T-012). |
| HD-04 visibility | Public. Licence file must exist before the first push (HD-08). |
| HD-05 spend | Chosen by the orchestrator: $60 total per night, $6 per builder run, $2 per reviewer run, `--max-prs 25` on night one. Not enforceable until `smoke.sh` confirms the cost field. |
| HD-06 reviewer identity | Recommendation: one identity with the verdict gate; GitHub App before wider use. |
| HD-07 reference units | The owner's other repo (`android-start-stop`) validates one real unit: a Topway TS18-class unit, Android 10, 1920x720 at 240 dpi, in a Citroen Jumpy. RAM is not recorded there. Every FYT, Microntek and other-vendor profile in that repo is emulator-only. Measured on the owner unit, 2026-12-03 (adb-free Termux): 1920x720 px at 240 dpi (1280x480 dp), 5.9 GB RAM (MemFree about 340 MB at idle, /proc/meminfo), Unisoc SC9863A (sp9863a), 8 cores, Android 10; table in `non-functional.md` (Reference unit). The earlier owner report of 2026-12-02 (2400x900 QLED, 12 GB RAM, 256 GB, from the vendor table) was wrong for the screen and RAM; the 256 GB figure is withdrawn as unverified. Storage is not measured. The earlier R2 entry is withdrawn: its values came from the vendor table, and the measured unit is the only known unit. Still owed: whether a second unit exists, and whether this unit is R1 (the slowest). The 2400x900 rows in `design/tokens.md` section 2 are hypothetical classes with no known unit. |
| HD-08 licence | Apache-2.0 for launcher and SDK. |
| HD-09 toolkit | Recommendation: run the ADR-0002 prototype protocol on R1 and accept its outcome. |
| HD-10 Unknown driving state | Recommendation: Unknown counts as Moving for setup surfaces only, with passenger override and first-run exemption. |
| HD-11 release | Recommendation: GitHub Releases, published checksums and fingerprint, self-update off by default, one release key held by the owner only. |
| HD-12 privileged paths | Recommendation: none in v1. |
| HD-13 reverse-engineered adapters | Recommendation: read-only, identifiers only, each gated by a spike on a real unit. |
| HD-14 vehicle writes | Read only. No CAN transmit, no OBD service 04. |
| HD-16 telemetry | Recommendation: confirmed, none. |

Not answered, so the entry's recommendation stands as a default and nothing blocks on them: HD-15, HD-17 to HD-20.

Note: the owner's start-stop app does send a CAN command (it switches stop-start). HD-14 says the launcher contracts stay read-only; that app is separate and out of scope here.

## A. Blocks the first night

### HD-01 applicationId
- Decide: the permanent package name of the launcher (and its prefix for `:obd-provider` and plugin samples).
- Recommendation: reverse-DNS under a domain you control, with a neutral product word (for example `<your-domain-reversed>.carlauncher`), and the OBD provider as `<applicationId>.obd`. Never `com.example`.
- Cost of being wrong: after the first public release a change makes a new app: users lose layout, grants and default-home role, plugins keyed to the old package (REQ-PLUG-112, -153) stop trusting it, and update feeds break.

### HD-02 minSdk
- Decide: lowest Android version supported.
- Recommendation: API 26 (Android 8.0). Units in the research are mostly 8.1 to 10 in reality (`performance-low-end-android.md` 3.9); 26 gives hardware bitmaps and the adaptive-icon and background-service rules the design assumes.
- Cost of being wrong: too high excludes the cheapest units, which are the hardest test of "fast on weak hardware"; too low (API 21 to 25, Android 5 to 7 units exist per `android-platform-headunits.md` 3.9 and StradaOS's Android 4 to 9 helper) adds old code paths and an emulator profile per level, and slows every issue.

### HD-03 Accept the stack ADRs needed by the bootstrap and overnight issues
- Decide: accept, change or reject ADR-0003 (language, build, modules), ADR-0012 (dependency policy and allow-list) and ADR-0016 (benchmark module); then ADR-0011 (persistence) and ADR-0005 (broker) for the state and signal issues.
- Recommendation: accept 0003, 0012 and 0016 before night one; accept 0011 and 0005 if you want state and broker logic built that night. ADR-0006, 0008 and 0013 to 0015 can wait a day without blocking JVM work. (ADR-0001, 0004, 0005, 0007, 0009 and 0010 were accepted 2026-12-04.)
- Cost of being wrong: unaccepted, every draft marked `overnight: true` must be flipped to `needs-human` at synthesis (drafts assume JUnit, Robolectric and `:app` under an accepted ADR), and the first night builds nothing. Accepted with a mistake: a library or module change later costs a remap of verify commands and some rework, not a rewrite.

### HD-04 Repository visibility
- Decide: private or public repository.
- Recommendation: private until HD-08 (licence) is decided, then public before the first release if you accept ADR-0014 (self-update from GitHub Releases needs a public download).
- Cost of being wrong: public too early publishes code under no licence (all rights reserved by default, which also confuses contributors); private forever means no CodeQL or dependency review on most plans (`docs/workflow/ci-cd.md`) and no self-update channel.

### HD-05 Spend limits for unattended runs
- Decide: total budget per night and per-agent caps (`--budget-usd`, `--max-budget-usd`).
- Recommendation: a hard total you are comfortable losing, a per-builder cap about one tenth of it (preflight recommendation), and `--max-prs` 25 for the first night.
- Cost of being wrong: too low stops the run after a few issues; too high lets a stuck review loop burn money until the circuit breaker trips.

### HD-06 Reviewer identity
- Decide: one GitHub identity with the label and verdict gate, or a second account or App for real approvals.
- Recommendation: one identity with the verdict gate for the first nights (preflight recommendation); a GitHub App before the repository goes public.
- Cost of being wrong: a single identity cannot give a real GitHub approval, so branch protection runs with 0 approvals and the gate depends on the driver; a second identity set up badly blocks every merge.

### HD-07 Reference units
- Decide: which head units you own and will test on; give model, SoC if known, real RAM and Android version (as shown by a diagnostics app, not the settings screen), screen resolution, and whether adb works.
- Recommendation: name at least the weakest unit (R1). If you own a second, mainstream unit, name it R2. If you can, include one unit of the family you want supported first (FYT/UIS7862 is the best documented in the research, `canbus-and-mcu.md` F4).
- Cost of being wrong: without R1 no budget can pass, the UI toolkit cannot be chosen (ADR-0002), and every hardware spike (D-SYS-02, D-SYS-03, D-PLUG-02, D-VEH-46) stays blocked. A non-representative R1 makes the budgets pass on a unit drivers do not have.

## B. Blocks UI work or a domain

### HD-08 Licence of the launcher and of the plugin SDK
- Decide: project licence; SDK licence (may differ).
- Recommendation: Apache-2.0 for the SDK in any case, so plugin authors can use any licence. For the launcher, Apache-2.0 unless you want to reuse GPL-3.0 code (StradaOS, AndrOBD; `engineering-enablement-distribution.md`) or plan a closed paid product (then proprietary).
- Cost of being wrong: choosing permissive then wanting GPL code means rewriting it; choosing GPL then wanting a paid closed tier needs every contributor's consent to relicense. Until decided, ADR-0012 allows only permissive licences.

### HD-09 Accept the UI toolkit after the benchmark (ADR-0002)
- Decide: accept the result of the prototype protocol run on R1.
- Recommendation: run the protocol as written in a supervised session; accept the rule's outcome even if it differs from preference.
- Cost of being wrong: the toolkit is the most expensive choice to reverse; a toolkit that misses the cold-start budget on R1 is felt at every ignition.

### HD-10 Driving state when unknown (REQ-SYS-121) and first-run exemption (REQ-CORE-054)
- Decide: whether Unknown counts as Parked or Moving for setup surfaces; whether a fresh install with no speed source ever seen may complete first-run setup.
- Recommendation: Unknown counts as Moving for setup surfaces only (the only surfaces the policy restricts, REQ-SYS-123), with the passenger override (REQ-SYS-124) and the first-run exemption (REQ-CORE-054). On stock units Unknown is common (no handbrake or gear source, ADR-0007), so the exemption and override carry the parked case. The designer recommends failing open instead (`design-language.md` open question 2); both are defensible.
- Cost of being wrong: fail open lets setup open while driving whenever GPS is lost; fail closed without the exemption blocks setup in garages and on units without GPS fix, and every user meets the override.

### HD-11 Distribution, release channel and signing key custody
- Decide: where releases are published; who holds the release key; whether self-update ships (ADR-0014).
- Recommendation: GitHub Releases of the public repository, checksum and certificate fingerprint published with each APK (REQ-ENG-041), self-update off by default and opt-in; one release key held by you only, used only by a tag-triggered workflow. Add F-Droid or IzzyOnDroid later once their rules are researched.
- Cost of being wrong: a lost or leaked key means users must uninstall (losing data) to move to a new key, and plugins that trust the old certificate digest break (REQ-PLUG-153). No channel means sideloaded units stay on old versions.

### HD-12 Privileged paths
- Decide: whether the project ever offers a system-signed build, Shizuku or root opt-ins, or asks for the overlay permission.
- Recommendation: none in v1. Revisit the overlay permission after spike D-SYS-04 shows whether chained autostart needs it; revisit Shizuku per capability after a family spike.
- Cost of being wrong: a system-signed build works only on firmware signed with the public test key, wipes data when switching builds, and a wrong privileged-permission allowlist can stop an Android 9+ unit from booting (`android-platform-headunits.md` 11.1, 11.2). Refusing all privileged paths forever gives up embedded navigation panes and resident launchers on FYT units, which users ask for.

### HD-13 Adapters built on reverse-engineered vendor interfaces (draft D-VEH-48)
- Decide: whether read-only family adapters that use reverse-engineered identifiers may ship, after your own legal check for your jurisdiction.
- Recommendation: allow read-only adapters that use identifiers only, never copied code, each gated by a spike on a real unit (REQ-VEH-210 to -212).
- Cost of being wrong: shipping without a check carries a legal risk not researched here; refusing means wheel keys and CAN data work only where the generic path works, which is unknown for every family.

### HD-14 Vehicle write access
- Decide: whether any contract may ever send commands to the vehicle (CAN transmit, OBD service 04).
- Recommendation: no for v1; the contracts are read-only by design (REQ-PLUG-233, REQ-VEH-103, ADR-0010).
- Cost of being wrong: write access invites safety and liability problems (`obd2.md` risk 5); adding it later is a new contract and a new review, not a change to the existing one.

## C. Product defaults the specs leave to you

### HD-15 Defaults in the vehicle and media domains
- Speed source order (REQ-VEH-008): recommendation GPS first, user can prefer OBD. Cost: wrong default shows a laggier or a less available speed.
- Default alert limits for coolant and battery voltage (REQ-VEH-032): no source gives values; recommendation: take them from your vehicle's handbook, or ship the alerts off until values exist. Cost: false alarms teach drivers to ignore alerts.
- Trip retention (REQ-VEH-044): recommendation 90 days. Cost: longer keeps more personal data on the unit.
- Update checks in setup (REQ-SYS-210): recommendation off preselected. Cost: on reveals the unit's address to the release host without the user noticing.
- Vendor app table entries labelled `web` (media spec open question 8): recommendation ship them labelled; a wrong entry only fails to resolve.
- Navigation apps for guidance fixtures (guidance spec open question 1): name the apps you and your drivers use.

### HD-16 Telemetry and crash reporting
- Decide: confirm that the launcher ships no analytics or remote crash reporting (REQ-SYS-220).
- Recommendation: confirm; diagnostics leave the unit only by user export (REQ-SYS-222).
- Cost of being wrong: none technical; adding telemetry later needs a consent design and a privacy review.

### HD-17 Monetization
- Decide: free, donation unlock, one-time licence, or later.
- Recommendation: free for v1, no licence code; the constraints REQ-ENG-044 to -047 apply if that changes.
- Cost of being wrong: a licence check added late must still meet "never before the first frame" (REQ-ENG-044); a paid tier changed later is a known complaint pattern (`engineering-enablement-distribution.md`).

### HD-18 Factory-integrated units in v0.1 (PLAN.md open question 2)
- Decide: whether units with factory signal or CAN access are in scope for v0.1, or aftermarket units only.
- Recommendation: aftermarket only for v0.1. The architecture already admits factory-integrated units later as a head-unit adapter APK (ADR-0010) without launcher changes, and no source in the research documents a factory unit's interface.
- Cost of being wrong: in scope now means spikes on hardware nobody has named; out of scope costs nothing structural, because the adapter contract is the entry point either way.

### HD-19 Publish the plugin SDK as a public artifact (SDK spec open question 4)
- Decide: whether `:plugin-sdk` is published (for example to Maven Central or a public GitHub Packages registry) for third-party authors, and when.
- Recommendation: publish after the first launcher release that ships a stable data-provider contract, under the SDK licence of HD-08; until then samples consume it from a local repository (REQ-ENG-052).
- Cost of being wrong: publishing too early freezes a contract that AIDL lets you change only by addition (ADR-0001); publishing late leaves NFR-EXT-007 ("a published SDK") unmet and third-party OBD or CAN providers unwritten.

### HD-20 OBD hardware for spikes
- Decide: which OBD adapter (Bluetooth Classic, USB or BLE; brand if known) and which car you will test with.
- Recommendation: one Bluetooth Classic ELM327-class adapter first (`obd2.md` 3.2), plus a USB one only if your unit's Bluetooth stack cannot pair.
- Cost of being wrong: none until the OBD feature starts; without it spikes D-VEH-36 and D-VEH-37 cannot run.
