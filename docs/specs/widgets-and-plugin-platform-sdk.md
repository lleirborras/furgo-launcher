# Widgets and plugin platform: plugin SDK, contracts, lifecycle and security

Status: draft
Catalog ref: PLUG-01, PLUG-02, PLUG-04, PLUG-05, PLUG-07 (only discovery of sideloaded plugins; store distribution is out of scope)
Hardware: none. Providers that use hardware are covered in `widgets-and-plugin-platform-data-providers.md`.

Part of the group led by `widgets-and-plugin-platform.md`. Citation keys are defined there (`PWA`, `CWG`, `AGAMA`, `APH`, `OBD`, `DUX`, `GAP`). Transport (bound service with AIDL, Messenger, ContentProvider, or a mix) is not chosen here: "the plugin IPC contract" below means whatever ADR-0001 accepts.

## Goal

Owners and installers add capabilities (a vehicle data source, a set of gauges, shortcuts to hidden stock apps, a theme) by installing a separate APK, without the launcher changing and without risking home. Third-party authors get a small, versioned contract they can rely on for years. The driver never sees a stalled or crashed home because of a plugin, always knows which plugin failed, and decides which plugin may read which vehicle data.

## What the user asked for versus what competitors do

- Asked by the owner: plugin types for visual widgets, data providers, shortcut providers and themes; a versioned SDK; manifest and permissions; crash isolation and timeouts; lifecycle; discovery; secure IPC.
- CarWebGuru (CWG section 5, official, read through summarising fetches): plugins are data-only; the launcher draws the widget; transport is plain broadcasts with action `CWG_PLUGINS_CLIENT`; the plugin-side receiver in the public SDK is exported on Android 13+, broadcasts carry no permission, and the only sender check reads a package name the sender writes itself and rejects nothing. Whether the closed-source launcher validates senders is unknown.
- AGAMA (AGAMA section 3 and idea 11): OBD and TPMS data come from the vendor's own companion apps running a background service; no third-party plugin contract is documented, and a user asks for third-party scanner support.
- Other shipping models (PWA 3.3): Muzei and Smartspacer use a ContentProvider per plugin discovered by intent action; Tasker negotiates capabilities and timeouts; Kustom accepts unauthenticated broadcasts; SystemUI loads plugins in process and documents host crashes as inevitable.

## Requirements

### Plugin types and contracts

- REQ-PLUG-100 (MUST): The SDK defines four plugin types, each with its own contract: widget pack (declarative widgets the launcher draws), data provider (signals, see the data-provider spec), shortcut provider (launchable actions), and theme (design-token values only).
  - Acceptance: The SDK's public API lists exactly these four types; the sample set (REQ-PLUG-161) contains one buildable sample per type; a plugin declaring an unknown type is listed as incompatible with the reason "unknown plugin type".
  - Source: NFR-EXT-006; PWA 4.1 (three roles), CWG section 5 (data-only plugins).
- REQ-PLUG-101 (MUST): No plugin code runs in the launcher process: the launcher never loads classes or native code from a plugin APK.
  - Acceptance: A static check in CI fails the build if launcher code references `DexClassLoader`, `PathClassLoader`, `createPackageContext` with `CONTEXT_INCLUDE_CODE`, or `System.load` on a plugin path; a fault-injection plugin that throws in every call leaves the launcher process ID unchanged.
  - Source: PWA F21 and 4.5 (in-process plugins crash the host by their own documentation); NFR-EXT-003; ADR-0001 alternatives. AppWidget rendering is handled separately (main spec, isolation options).
- REQ-PLUG-102 (MUST): A widget-pack widget is a declarative description (bound signals or plugin values, value range and zones, label, size class, optional icon assets) rendered by launcher components with design tokens; a plugin cannot set colours, font sizes, touch-target sizes or animations.
  - Acceptance: A sample widget pack that declares a colour or font size outside the token set renders with token values only; layout inspection shows the same target sizes as the built-in signal widget.
  - Source: PWA 4.1 Tier 1 and F17 (host renders, plugins supply values); CWG section 5 (launcher draws plugin widgets in its own styles); DUX section 5 (only launcher-drawn content can be guaranteed to meet DS-01 to DS-08); NFR-UX-008.
- REQ-PLUG-103 (SHOULD): A shortcut provider supplies named actions (label, icon, target component or intent) that the user can place on home like app shortcuts; the launcher starts them only after the user taps them and shows "not available" if the target is missing.
  - Acceptance: A sample shortcut provider exposing an activity not shown in the app list appears in the picker; tapping the placed shortcut starts it; after the target app is removed the shortcut shows "not available".
  - Source: AGAMA section 2 (official: stock radio and player missing from the app list; vendor ships a shortcut pack) and idea 8; CWG idea 15 (hidden-module explorer).
- REQ-PLUG-104 (SHOULD): A theme plugin supplies values for existing design tokens only; it cannot change layout or target sizes, and a theme whose colour pairs fall below the NFR-UX-003 contrast ratio is rejected with a reason.
  - Acceptance: Applying a sample theme changes token colours on home; applying a theme with a text/background pair below the contrast threshold is refused with the reason shown and the previous theme kept.
  - Source: NFR-UX-008, NFR-UX-003; catalog PLUG-05 (CWG themes, official CWG section 4).
- REQ-PLUG-105 (SHOULD): A plugin may declare that a widget or screen it supplies is usable while driving; content without that declaration is dimmed and not touchable while the driving-state input reports moving.
  - Acceptance: With the driving-state input simulated as moving, a sample widget without the declaration is dimmed and ignores taps; one with the declaration behaves normally.
  - Source: DUX idea 9 and section 5 (a declaration mirroring `distractionOptimized`; a flag is a declaration, not proof).

### Manifest, discovery and identity

- REQ-PLUG-110 (MUST): The launcher discovers plugins by one intent action per plugin type, and reads each plugin's type, supported protocol version range, declared data groups, declared signals and declared cost class from static metadata without starting the plugin.
  - Acceptance: Installing a sample plugin of each type makes it appear in the plugin manager with its metadata while `dumpsys activity processes` shows no process for that plugin.
  - Source: PWA 4.3 and F14, F16, F21 (discovery by intent action). Reading full metadata without starting the plugin is a hypothesis (PWA 4.3: the researcher's own suggestion; no source does exactly this).
- REQ-PLUG-111 (MUST): Plugin discovery works without the `QUERY_ALL_PACKAGES` permission: the launcher declares one package-visibility query per plugin action, and the SDK library manifest makes the launcher visible to plugins.
  - Acceptance: The merged launcher manifest has no `QUERY_ALL_PACKAGES` entry used for plugins; on an emulator at API 30 or higher, all sample plugins are discovered; a sample plugin built only with the SDK dependency can see the launcher package.
  - Source: PWA F32 (official: package visibility and the store restriction on `QUERY_ALL_PACKAGES`).
- REQ-PLUG-112 (MUST): A plugin is identified by package name plus component name; user configuration, grants and placed widgets are keyed by that identity, and a renamed package is treated as a new plugin.
  - Acceptance: Placing a widget from a sample plugin, then installing a copy of the plugin under a new package name, leaves the placed widget bound to the original and lists the copy as a separate, ungranted plugin.
  - Source: PWA F13 (Tasker: renaming the package breaks user configuration).

### Versioning

- REQ-PLUG-120 (MUST): Before binding, the launcher compares the plugin's declared protocol version range with its own; an incompatible plugin is never bound and is listed with a plain reason ("needs a newer launcher" or "too old for this launcher").
  - Acceptance: Fixture plugins declaring ranges below, overlapping and above the launcher's range produce "too old", compatible, and "needs newer launcher" respectively, and no bind attempt is made for the two incompatible ones.
  - Source: PWA 4.4 (version gate before binding; SystemUI and Smartspacer gate on versions, F16, F21); NFR-EXT-001.
- REQ-PLUG-121 (MUST): After binding, a handshake returns the plugin's protocol version and a list of capability flags; the launcher uses optional features only when the matching flag is present.
  - Acceptance: A sample plugin that omits an optional capability flag is never sent requests for that feature (verified by a request log in the test plugin); with the flag present, the feature is used.
  - Source: PWA F13 (Tasker `hostSupports...` negotiation over many versions) and 4.4.
- REQ-PLUG-122 (MUST): The plugin IPC contract evolves only by addition within a major version (append methods or fields with defaults, new constants, unknown enum values ignored), and the launcher supports the previous major version for at least one release.
  - Acceptance: A compatibility test runs the launcher against a sample plugin built with the previous published SDK minor version and the previous major version; both pass the handshake and deliver data.
  - Source: NFR-EXT-001; PWA F26, F28 (official AIDL compatibility rules; Gradle applicability of stable-AIDL version methods unverified), F15 (Muzei legacy removal).

### Lifecycle, timeouts and failure handling

- REQ-PLUG-130 (MUST): Installing, updating, disabling, enabling or removing a plugin takes effect without restarting the launcher; on removal, placed widgets from that plugin show "plugin removed" and its grants and subscriptions are released.
  - Acceptance: With the launcher in the foreground, install, update and uninstall a sample plugin; each change is reflected in the plugin manager and on home within the time of one package-change event, and the launcher process ID never changes.
  - Source: NFR-EXT-005; PWA 4.3. Delivery of package-change events on head-unit firmware: no source (PWA 4.3); REQ-PLUG-131 is the fallback.
- REQ-PLUG-131 (MUST): Each time the launcher returns to the foreground it re-scans installed plugins and reconciles the result with its stored list, so a missed package-change event is corrected without user action.
  - Acceptance: With package-change delivery disabled in a test build, uninstalling a sample plugin while another app is in front is reflected on home after the launcher returns to the foreground.
  - Source: Hypothesis. Reasoning: package-event delivery on head-unit firmware is unsourced (PWA 4.3, section 8) and vendor sleep logic is non-standard (APH section 4); a re-scan on resume is a cheap safety net.
- REQ-PLUG-132 (MUST): A plugin may declare a setup activity that must return success before the plugin is activated, and may report a compatibility state with a reason; the reason is shown in the plugin manager and on every widget that depends on the plugin.
  - Acceptance: A sample provider reporting "adapter not paired" shows that text in the plugin manager and on its placed signal widget; a plugin whose setup activity returns cancel stays inactive.
  - Source: PWA F14, F16 (setup activity and compatibility state), PWA idea 7.
- REQ-PLUG-133 (MUST): Every launcher-to-plugin request runs off the main thread and has a deadline held by the launcher; the plugin is told the deadline that applies; replies after the deadline are dropped and the widget falls back per REQ-PLUG-003. The default deadline follows NFR-PERF-007 (proposed 500 ms, architect confirms).
  - Acceptance: A fault-injection plugin that replies after twice the deadline has its reply discarded (request log), the dependent widget shows its placeholder or stale state, and StrictMode reports no plugin call on the main thread.
  - Source: PWA F13 (Tasker timeout negotiation), F25 (synchronous binder calls on the main thread cause ANRs), 4.5; NFR-PERF-007; ADR-0001 item 4.
- REQ-PLUG-134 (MUST): When a plugin process dies or disconnects, the launcher marks that plugin's data stale, keeps the last values with their age, and rebinds with increasing back-off.
  - Acceptance: Killing a sample provider process makes its widgets show stale with age; the provider is rebound automatically; rebind attempts against a provider that keeps dying are spaced by increasing intervals (request log).
  - Source: PWA F25 and 4.5.
- REQ-PLUG-135 (MUST): A plugin that crashes or times out repeatedly within a time window is quarantined: it is unbound, its widgets show "disabled after repeated failures", the user is told which plugin was disabled, and one action re-enables it. Thresholds are proposed by the architect.
  - Acceptance: With thresholds set to test values, a fault-injection plugin that crashes on every bind becomes quarantined after the threshold, the message names the plugin, no further bind attempts occur, and re-enable resets the counter.
  - Source: PWA F21 (SystemUI disables the offending plugin), PWA idea 5, PWA pain point "users cannot tell which add-on caused a failure".
- REQ-PLUG-136 (SHOULD): The launcher releases plugin bindings that no visible widget needs after an idle period (not per call), and binds best-effort plugins without raising their process priority. Values and bind flags are set by the architect.
  - Acceptance: With the idle period set to a test value, moving the only widget of a sample plugin off screen unbinds it after the idle period; repeated widget refreshes within the period cause no unbind/rebind cycles (request log).
  - Source: PWA F30, F31 (official: bindings pin memory; per-call rebind thrashes; priority-waiving flags).
- REQ-PLUG-137 (SHOULD): Each plugin declares a cost class and its intended update rate; the performance level may cap the number of active plugins of each cost class and their rates. The caps per level are undefined until measured.
  - Acceptance: With a test level configuration that allows one high-cost plugin, enabling a second high-cost sample plugin leaves it inactive with the reason "limited by performance level"; raising the level activates it.
  - Source: PWA idea 11 and F16 (refresh period as a host-enforced rate limit); NFR-PERF-010 open item "how widgets and plugins declare their cost".

### Permissions and IPC security

- REQ-PLUG-150 (MUST): A plugin declares the data groups it reads (for example location-like vehicle motion, engine values, vehicle identity) in its metadata; the user grants or revokes each group per plugin in a launcher screen; the broker checks the grant on every subscription and a revoke takes effect without restart.
  - Acceptance: A sample widget pack requesting the engine group receives no samples before the grant and receives them after; revoking stops delivery within one sample period and the widget shows "permission needed".
  - Source: NFR-EXT-004; PWA 4.6 and F34 (Android Automotive treats speed as user-granted and like location; mileage and vendor data stricter). The exact group list is open question 2.
- REQ-PLUG-151 (MUST): The launcher authenticates every plugin peer by its UID and signing-certificate digest, compared with the identity recorded at grant time; it does not rely on a custom permission name alone to protect any plugin contract.
  - Acceptance: A test app that copies a granted sample plugin's component names but is signed with a different certificate (installed after uninstalling the original) is treated as a new, ungranted plugin; no data group is delivered to it.
  - Source: PWA F33 (official: custom permissions can be squatted or redefined; signature checks preferred), 4.6.
- REQ-PLUG-152 (MUST): The launcher accepts no plugin data and no plugin commands through exported broadcast receivers or any other entry point that does not verify the sender per REQ-PLUG-151.
  - Acceptance: A manifest check in CI lists every exported component of the launcher and fails if one is a plugin entry point without sender verification; an instrumented test that sends a forged broadcast claiming a speed value causes no change in any widget.
  - Source: CWG section 5 security observation and CWG risks (plugin-side receiver exported with no sender check; launcher side unknown); PWA F17 (Kustom broadcasts have no sender authentication), F13 (Tasker added message IDs to stop spoofed queries); PWA 4.6 ("a spoofed speed or warning value on a driver display is a safety issue").
- REQ-PLUG-153 (MUST): The SDK's provider base implementation verifies that the caller is the launcher (package plus signing certificate) before serving any data, so that other apps cannot read a provider through the SDK.
  - Acceptance: A test app bound to a sample provider receives a rejection and no samples; the launcher bound to the same provider receives samples.
  - Source: PWA 4.6 ("providers should check that the binding caller is the launcher; the SDK should do this check for the author").
- REQ-PLUG-154 (MUST): Everything a plugin sends is treated as untrusted: numeric values are range-checked against the signal metadata, strings are length-bounded, batches are size-capped, unknown enum values are ignored, and a malformed message is dropped and counted toward quarantine (REQ-PLUG-135).
  - Acceptance: A fault-injection provider sending out-of-range values, a 100 kB label and an oversized batch has each message dropped; the widget keeps its last valid value; the failure counter increases.
  - Source: PWA F27, F28, F29 (official: range-check parcelables, ignore unknown enums, 1 MB shared binder buffer), 4.6.
- REQ-PLUG-155 (MUST): Grants are bound to the package plus signing-certificate identity; if a plugin is reinstalled with a different certificate, all its grants are reset and the user is asked again.
  - Acceptance: Uninstall a granted sample plugin and install a build signed with another key under the same package name; the plugin manager shows it as ungranted and it receives no data.
  - Source: PWA F33 (squatting after uninstall), derived.

### Plugin manager and SDK

- REQ-PLUG-160 (MUST): A plugin manager screen lists every installed plugin with type, version, compatibility, declared data groups, declared cost class and state (active, disabled, quarantined, incompatible, needs setup), and allows enable, disable and re-enable without restart.
  - Acceptance: With one sample plugin in each state, the screen shows all six fields and the correct state for each; disable and enable take effect on home without restart.
  - Source: PWA idea 10, F16, F21; NFR-EXT-005.
- REQ-PLUG-161 (MUST): The SDK ships as a versioned library with a sample plugin per type; every sample builds in CI, and the samples are also used as the fixtures for the launcher's plugin tests.
  - Acceptance: CI builds all four sample APKs on every change to the SDK; the launcher's plugin tests install them on the CI emulator.
  - Source: NFR-EXT-007; PWA F16 (Smartspacer SDK split into modules with a sample). Running the samples on the reference head unit is a needs-human item.
- REQ-PLUG-162 (SHOULD): A minimal plugin of each type needs one subclass of an SDK base class and one manifest entry; the base class owns caller verification, version handshake, batching and any file access path checks.
  - Acceptance: Each sample plugin's own code (excluding SDK) is a single class plus manifest entry; the base classes contain the caller check of REQ-PLUG-153.
  - Source: PWA pain points (Tasker authoring effort versus Muzei and Smartspacer one-subclass shape; that it is less work is an inference, no author feedback sourced), F35 (path traversal in `openFile()`).

## Out of scope

- Choosing the IPC transport, bind flags, module layout and package names (ADR-0001, architect).
- A plugin store or marketplace, payments and licensing (catalog PLUG-07 store part, SYS-03).
- Vehicle write access (CAN transmit, OBD service 04): see the data-provider spec; not in the v1 contract.
- WebView or script plugins (ADR-0001 alternatives; CWG script widget is unsourced).

## Open questions

1. Transport per plugin type: bound service, ContentProvider for snapshot data, or both (PWA 4.7)? Architect, ADR-0001.
2. The list of data groups for grants and their sensitivity levels (PWA F34 gives a precedent only). Security-reviewer and architect.
3. Do the target firmwares keep a bound plugin process alive while another app is in front, and across sleep (PWA open question 2)? Needs a device.
4. Is the SDK published as a public artifact, and under which license (GAP "Licensing and monetization")? Human decision.
5. Plugin update compatibility and rollback when a firmware wipes app data (GAP "Update and distribution"). Not researched.
6. REQ-PLUG-153 needs the SDK to know the launcher's signing-certificate digest. How it is distributed (built into the SDK, or one digest per release channel) depends on the signing decision, which is a human decision (`docs/workflow/preflight-checklist.md`).

## Assumptions

- The CarWebGuru SDK observations come from summarising fetches, not line-by-line reading (CWG section 5). They are used only as a negative example.
- Gradle-built AIDL may not expose stable-AIDL version methods (PWA F28, unverified); the handshake in REQ-PLUG-121 therefore carries its own version field.
- Android 9 units are exposed to the custom-permission escalation described in PWA F33 (CVE-2019-2200 below Android 10, official).
