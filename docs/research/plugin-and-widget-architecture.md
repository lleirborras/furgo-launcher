# Research: plugin and widget extensibility patterns

Date: 2026-11-30. Owner: researcher. Feeds: analyst (feature catalog), architect (ADR-0001).

## 1. Question

Which proven Android extensibility designs fit a car head-unit launcher in which OBD/CAN data providers and visual widgets ship as separate APKs, third parties can add both, and the home screen must stay fast on weak hardware?

## 2. Method

- Web research only (search plus page fetch). No device was available, so nothing here is `hands-on`.
- Evidence labels:
  - `official`: a vendor, platform, or project-owner page that was opened and read in this pass.
  - `web`: a blog, forum, or listing claim, or an official page seen only as a search snippet and not opened.
  - `unverified`: no usable source.
  - `inference`: a conclusion drawn by the researcher from the labelled findings. Inferences are not facts.
- Search queries were generic and contained no project or personal details.
- Pages that could not be opened are listed in section 8. Nothing was filled in from memory.

## 3. Findings

### 3.1 AppWidget host and RemoteViews

| # | Finding | Label | Source |
|---|---|---|---|
| F1 | RemoteViews supports only these layouts: AdapterViewFlipper, FrameLayout, GridLayout, GridView, LinearLayout, ListView, RelativeLayout, StackView, ViewFlipper. Supported widgets: AnalogClock, Button, Chronometer, ImageButton, ImageView, ProgressBar, TextClock, TextView. From API 31 also CheckBox, RadioButton, RadioGroup, Switch. Descendants of these classes are not supported, so no custom views. | official | https://developer.android.com/reference/android/widget/RemoteViews |
| F2 | The widgets guide repeats that custom views and subclasses cannot be used, and states that widgets "run inside the home screen launcher process". The Glance guide adds that the provider's code lives in a different process and sends RemoteViews to the host. Net effect: provider logic runs in the provider's process, but inflation, layout, drawing, and bitmap memory are in the launcher process. | official | https://developer.android.com/develop/ui/views/appwidgets , https://developer.android.com/develop/ui/compose/glance/glance-app-widget |
| F3 | Host obligations: a host ID unique in the package; `allocateAppWidgetId()` on add and `deleteAppWidgetId()` on remove; persist size and position per widget ID; launch the widget's configuration activity when required and handle the case where it never returns or fails; lay the widget out at no less than its declared minimum size; pass size options through the options bundle. | official | https://developer.android.com/develop/ui/views/appwidgets/host |
| F4 | Binding needs the `BIND_APPWIDGET` manifest entry plus a user grant at runtime. `bindAppWidgetIdIfAllowed()` returns false until the user allows it; the host must then start `ACTION_APPWIDGET_BIND`, which offers "allow" or "always allow". | official | https://developer.android.com/develop/ui/views/appwidgets/host |
| F5 | A provider may supply at most 16 size-specific RemoteViews (`MAX_INIT_VIEW_COUNT`). | official | https://developer.android.com/develop/ui/views/appwidgets/host |
| F6 | Update cadence: `updatePeriodMillis` delivers at most one update every 30 minutes; WorkManager is suggested for about every 15 minutes; guidance is to update no more than once an hour. Faster updates happen only when the provider app is awake and pushes them itself. Receiver callbacks are bound by a 10-second limit. | official | https://developer.android.com/develop/ui/compose/glance/glance-app-widget , https://developer.android.com/develop/ui/compose/glance/create-app-widget |
| F7 | Bitmap memory on devices running Android 17: the system budget for image data in one widget update is `6 * width * height` bytes of the display (1.5 full-screen ARGB_8888 buffers). Apps targeting API 37 get an `IllegalArgumentException` when they exceed it; apps targeting API 36 or lower only get a log warning. URI-backed images do not count toward that cap, but the host process decodes them at full resolution into its own heap. The page does not describe behaviour on earlier Android versions. | official | https://developer.android.com/about/versions/17/behavior-changes-17 |
| F8 | `partiallyUpdateAppWidget` appends to the cached RemoteViews in `system_server` without releasing earlier image allocations. | official | https://developer.android.com/develop/ui/views/appwidgets |
| F9 | Stateful controls (CheckBox, Switch, RadioButton) need API 31. The widget itself stays stateless; the provider stores state. | official | https://developer.android.com/develop/ui/views/appwidgets |
| F10 | `AppWidgetHostView` (AOSP main) contains failures from widget content: a `RuntimeException` during apply, layout, or draw is caught and logged, and the bad view is replaced by an error view (a text view with an "error inflating" message). It also supports asynchronous inflation: `setExecutor(Executor)` moves inflation and image loading to that executor while updates are still applied on the UI thread. Behaviour on the Android 9 to 13 framework versions shipped on head units was not checked. | official (AOSP source, main branch) | https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/java/android/appwidget/AppWidgetHostView.java |
| F11 | A newer RemoteViews form built from "DrawInstructions" exists, with a 21 MB payload cap and rules against mixing with XML-based RemoteViews. The API level was not confirmed in this pass. | official (existence), unverified (API level) | https://developer.android.com/reference/android/widget/RemoteViews |

Consequence for this project (inference): the RemoteViews path cannot draw a custom gauge, needle, or graph except as a bitmap, and the platform's own update channel is far too slow for live vehicle data. A widget APK can still push RemoteViews frequently while its process is alive, but each push is a full cross-process update through `system_server`, and any bitmap it sends is held in the launcher's memory.

This also corrects a statement in the proposed ADR-0001, item 1 ("the rendering happens in the provider's process"). Per F2 and F7, rendering and image memory are in the launcher process. That bears on NFR-PERF-005 (memory budget with 6 widgets) and on NFR-EXT-003 (isolation). The architect owns the ADR; this document only reports the conflict.

### 3.2 Out-of-process view embedding

| # | Finding | Label | Source |
|---|---|---|---|
| F12 | `SurfaceControlViewHost` (added in API 30) embeds a view hierarchy from one process into another. The embedded side creates the host, sends a `SurfacePackage`, and the host process attaches it with `SurfaceView.setChildSurfacePackage()`. The embedded view receives input based on its on-screen position. A host token is used for ANR reporting. Touch-gesture transfer to the host arrived in API 34 and was replaced in API 35. | official | https://developer.android.com/reference/android/view/SurfaceControlViewHost |

Consequence (inference): this is the only platform mechanism found that lets a third-party APK draw arbitrary content at full frame rate inside the launcher while staying in its own process. It is unavailable on Android 9 and 10, which `non-functional.md` lists (unverified) as the budget head-unit range. Its memory and compositing cost on weak head units is unmeasured.

### 3.3 Extension models in shipping apps

| # | App and model | What the source shows | Label | Source |
|---|---|---|---|---|
| F13 | Tasker / Locale plugins: activities plus broadcasts | Plugins are separate apps. An edit activity returns a Bundle with the user's configuration; a fire receiver gets that Bundle when the action runs; a query receiver answers condition checks. The host and plugin negotiate optional features at run time through `hostSupports...` checks (synchronous execution, variable return, variable replacement, key encoding). A plugin can request a timeout (example value 3000 ms); the host may ignore it, and from Tasker 4.7 the plugin can read the timeout the host actually applies. `RESULT_CODE_PENDING` plus `signalFinish` covers long work. Event plugins attach a pass-through message ID so the plugin can reject spoofed queries. Plugins are identified by type, package name, and edit-activity class; renaming the package breaks user configurations. From 5.1.5b the host calls plugins through IntentServices where available. Bundle values are limited to primitives, String, String[], and ArrayList. | official | https://tasker.joaoapps.com/plugins-intro.html , https://tasker.joaoapps.com/plugins.html |
| F14 | Muzei 3.x: ContentProvider per plugin | A source is a `MuzeiArtProvider` (a ContentProvider) declared with an intent filter action `com.google.android.apps.muzei.api.MuzeiArtProvider`, which the host uses for discovery. Access is protected with `com.google.android.apps.muzei.api.ACCESS_PROVIDER`, described as a signature permission only Muzei can hold. Optional `settingsActivity` and `setupActivity` metadata; the setup activity must return `RESULT_OK` before the provider is activated. The host calls `onLoadRequested(initial)` when it needs more content, and the plugin is told to do the actual loading through WorkManager or JobScheduler. `openFile()` failures are split into retryable (`IOException`) and permanent. | official (project source KDoc) | https://raw.githubusercontent.com/muzei/muzei/main/muzei-api/src/main/java/com/google/android/apps/muzei/api/provider/MuzeiArtProvider.kt |
| F15 | Muzei migration history | The older service-based source API became "legacy" in 3.0, was incompatible with apps targeting API 26 or higher, lost direct support in 3.2, and was removed in API 3.4. The 3.0 announcement itself returned HTTP 403, so the stated reasons were not read. | web (search snippets) | https://medium.com/muzei/muzei-3-0-and-legacy-sources-8261979e2264 , https://medium.com/muzei/muzei-3-4-33fb5c2b6b88 |
| F16 | Smartspacer: ContentProvider plugins with an SDK | A target is a ContentProvider subclass (`SmartspacerTargetProvider`) declared exported, with action `com.kieronquinn.app.smartspacer.TARGET` and permission `com.kieronquinn.app.smartspacer.permission.ACCESS_SMARTSPACER_TARGETS`. The plugin calls `notifyChange` when its data changes; the host then pulls. A `Config` object declares label, icon, setup and config activities, a refresh period in minutes (documented as a rate limit, not a guarantee), `refreshIfNotVisible` (documented as a battery risk), and a `compatibilityState` that lets the plugin say why it cannot work. Plugins receive visibility-changed broadcasts. Backups must stay small because of the 1 MB Binder limit. The docs warn plugins not to block in the data callback. A minimum host version can be declared per plugin. The SDK is split into core, client, and plugin modules with a sample. | official (project wiki and README) | https://github.com/KieronQuinn/Smartspacer/wiki/3.-SDK:-Creating-a-Target , https://github.com/KieronQuinn/Smartspacer |
| F17 | Kustom (KWGT/KLWP): host renders, third parties send values | Since version 2.09 any app can send values with a broadcast, action `org.kustom.action.SEND_VAR`, extras `org.kustom.action.EXT_NAME` (sender name, required), `VAR_NAME` / `VAR_VALUE`, or `VAR_NAME_ARRAY` / `VAR_VALUE_ARRAY`. A preset reads the value with a formula that names the sender and the variable. The page documents no sender authentication and no permission. | official | https://docs.kustom.rocks/docs/developers/send_variables_broadcast/ |
| F18 | Kustom update reliability | Users report widgets that stop updating after Android 14 and 15 upgrades unless the app keeps a persistent notification, and that stop again after a restart. Vendor docs tell users to exempt the app from battery optimisation. | web (search snippets of vendor forum and docs) | https://forum.kustom.rocks/t/android-15-kwgt-widgets-no-longer-update/9835 , https://docs.kustom.rocks/docs/common_issues/widget_not_udpating/ |
| F19 | Torque Pro: AIDL service plus broadcasts | The developer wiki points plugin authors to an example plugin and to `ITorqueService.aidl` as the API documentation. It lists broadcasts `org.prowl.torque.OBD_CONNECTED`, `OBD_DISCONNECTED`, `APP_LAUNCHED`, `APP_QUITTING`, `ALARM_TRIGGERED` (with name, type, current value, trigger value, unit) and a quit request. The wiki does not document discovery, permissions, or limits. | official | https://wiki.torque-bhp.com/view/PluginDocumentation |
| F20 | Torque details | A forum thread mentions `getValueForPID` and `isConnectedToECU()`, and that plugins can add or update a PID keyed by name. A third-party project states that Torque's "full plugin access" setting must be enabled or the client sees no data. A Torque widget add-on listing says some third-party launchers update the widget slowly. The AIDL file itself was not read. | web (search snippets) | https://torque-bhp.com/community/main-forum/new-plugin-support3rd-party-add-ons-pids-etc/paged/3/ , https://github.com/divacky/mqb-pm |
| F21 | SystemUI plugins (AOSP): in-process class loading | Plugin APKs are found by service intent filter and loaded into SystemUI with a PathClassLoader. They work only on debuggable builds, must be signed with the platform certificate, and must hold a signature permission. Interfaces carry a version; a plugin compiled against a different version is ignored. The document states that plugins "will inevitably cause SysUI to crash"; on a crash the manager disables the plugin whose package appears in the stack trace, or all plugins if none can be identified. | official | https://android.googlesource.com/platform/frameworks/base/+/0ceafa69dad7/packages/SystemUI/docs/plugins.md |
| F22 | DashClock extension API | The wiki page now reads only "NO LONGER AVAILABLE/SUPPORTED". No protocol details were retrievable. | official (status only) | https://github.com/romannurik/dashclock/wiki/API |
| F23 | Zooper Widget | Last release reported as 2.60 in March 2015; removed from and restored to the store in December 2017; its creator reportedly said he no longer owned it and pointed users to Kustom. It displayed values set by Tasker. No developer API documentation was found. | web (search snippets) | https://www.androidpolice.com/2017/12/15/popular-zooper-widget-removed-play-store/ , https://www.xda-developers.com/zooper-widget-removed-play-store/ |
| F24 | Nova and Lawnchair widget features | User reports mention a widget-overlap option in both and sub-grid (half-cell) placement in Nova. No official documentation of their widget-host internals or of any third-party plugin API was found. | web (search snippets) | https://androidcentral.com/subgrid-positioning-why-i-keep-coming-back-nova-launcher |

Pattern summary (inference from F13 to F21): four distinct shapes are in production use.

1. Host renders, plugins only supply values (Kustom, Zooper, Torque PIDs). Fast and visually consistent; plugins cannot break layout.
2. Plugin is a ContentProvider the host pulls from after a change notification (Muzei 3, Smartspacer). No long-lived plugin process is required; both projects moved to or chose this over a service.
3. Plugin is a bound or broadcast-driven component with negotiated capabilities and timeouts (Tasker, Torque).
4. Plugin code is loaded into the host process (SystemUI). Its own documentation treats host crashes as expected and restricts it to debug builds.

### 3.4 Binder, AIDL, and bound services

| # | Finding | Label | Source |
|---|---|---|---|
| F25 | Remote AIDL calls arrive on a binder thread pool in the receiving process; implementations must be thread-safe. Calls are synchronous by default; a slow service called from the client's main thread can cause an ANR. `oneway` makes a remote call return immediately. Clients must always trap `DeadObjectException` and also `SecurityException`. `onServiceDisconnected` signals that the remote process crashed. | official | https://developer.android.com/develop/background-work/services/aidl |
| F26 | AIDL compatibility for app developers: after first release every change must stay backward compatible. Transaction codes default to the method index, "which makes versioning difficult"; a code can be pinned per method (`void method() = 10;`). Constants such as `const int VERSION = 1;` can be declared in the interface. Parcelables can be declared directly in AIDL from API 29. Marshalling is expensive, so directional tags should be minimal. | official | https://developer.android.com/develop/background-work/services/aidl |
| F27 | Incoming Parcelable data must be range-checked by the receiver. A Bundle that carries Parcelables needs its class loader set before reading, or it throws `ClassNotFoundException`. | official | https://developer.android.com/develop/background-work/services/aidl |
| F28 | Platform "stable AIDL" rules: allowed changes are methods appended to an interface, fields appended to a parcelable with defaults, new constants, new enumerators. Old peers drop unknown parcelable fields. Calling a method the older side lacks returns `UNKNOWN_TRANSACTION`; a default implementation is not used for oneway calls. Receivers should ignore unknown enum values instead of aborting. `getInterfaceVersion()` and `getInterfaceHash()` let peers compare versions. This page describes the platform build flow; whether the generated version methods are available to an SDK built with Gradle was not verified. | official (rules), unverified (Gradle applicability) | https://source.android.com/docs/core/architecture/aidl/stable-aidl |
| F29 | The Binder transaction buffer is 1 MB and is shared by all in-flight transactions of a process, so many moderate transactions can fail together. On failure the client cannot tell whether the request or the reply was lost. Guidance: keep transactions small, avoid bitmaps and large arrays, page results. | official | https://developer.android.com/reference/android/os/TransactionTooLargeException |
| F30 | Binding raises the service's process priority to match the client. A process bound by the TOP app is "Bound Top" (`oom_score_adj` about 100). When the client leaves TOP, both drop (about 700 in the documented example). The launcher has its own slot (`HOME_APP_ADJ`, typically 600), which the system prefers to keep alive over the previous app. Bind flags: `BIND_WAIVE_PRIORITY` gives the service no priority boost; `BIND_NOT_FOREGROUND` raises memory priority but not CPU scheduling priority; `BIND_ABOVE_CLIENT` protects the service over the client. | official | https://developer.android.com/topic/performance/memory/guide/service-bindings |
| F31 | Documented anti-patterns: never-released bindings pin plugin memory; a bound "plugin service that the system or launcher binds to" in the same process as a heavy UI keeps that whole process from being trimmed (remedy: put the service in its own lightweight process); binding with `BIND_AUTO_CREATE` alone promotes best-effort services to Bound Top; unbinding and rebinding per call causes thrashing (remedy: an idle timer of 5 to 30 seconds). Each bound process is one the low-memory killer cannot easily reclaim, which brings the "performance cliff" closer. | official | https://developer.android.com/topic/performance/memory/guide/service-bindings |

### 3.5 Discovery, permissions, and vehicle-data sensitivity

| # | Finding | Label | Source |
|---|---|---|---|
| F32 | Apps targeting API 30 or higher see other packages only if declared in `<queries>`: by package name, by intent signature (exactly one action per `<intent>`; wildcards allowed for the action name), or by provider authority. A library that binds to a host app should declare the host's package; the caller then becomes visible to the host automatically. `QUERY_ALL_PACKAGES` is discouraged and policy-restricted on the store. | official | https://developer.android.com/training/package-visibility/declaring |
| F33 | Custom permissions: `normal` and `dangerous` levels "provide little security" for protecting components. If app A that defines a signature permission is uninstalled, or a malicious app B is installed first, B can define the same name at a weaker level and gain access to every component guarded by it. Below Android 10 a related privilege escalation (CVE-2019-2200) applies. Permissions used but defined by no installed APK ("orphaned") can be claimed by anyone. Google recommends signature checks over custom permissions where possible. | official | https://developer.android.com/privacy-and-security/risks/custom-permissions |
| F34 | Android Automotive treats vehicle data by sensitivity: `CAR_SPEED` is `dangerous` (user-granted, grouped with location) because current speed is sensitive; `CAR_MILEAGE` and vendor extensions are `signature|privileged`; controls such as HVAC and windows should be limited to system apps; the vehicle HAL validates messages and can rate-limit to stop an app flooding the CAN bus. | official | https://source.android.com/docs/automotive/security/vehicle_system_isolation |
| F35 | ContentProvider pitfalls: exported providers without permission checks expose data; `openFile()` implementations are open to `../` path traversal unless the canonical path is checked against the intended directory. | web (search snippets of security write-ups) | https://oversecured.com/blog/content-providers-and-the-potential-weak-spots-they-can-have , https://developer.android.com/privacy-and-security/risks/content-resolver |

### 3.6 Head-unit widget hosting

| # | Finding | Label | Source |
|---|---|---|---|
| F36 | A head-unit owner reports that all widgets failed to load after the car was off overnight, on more than one launcher; no clean fix was found. The thread returned HTTP 403 and was not read in full. | web (search snippet) | https://xdaforums.com/t/widgets-disabling-after-every-boot.4464641/ |
| F37 | In a car-launcher support thread, one user never received the "allow widget access" prompt; the launcher's guidance is to tick "always allow" during first setup. | web (search snippet) | https://xdaforums.com/t/fcc-car-launcher-official-thread.3639659/page-459 |
| F38 | On one Allwinner head unit a third-party launcher was reverted to the stock launcher on every Home press, and system widgets did not show. | web (search snippet) | https://xdaforums.com/t/9-android-head-unit-k2501-launcher-issue.4343039/ |

No source was found for how FYT, MTCx, or other head-unit firmwares treat `BIND_APPWIDGET`, background processes of plugin APKs, or bound services across sleep and cold boot.

## 4. Recommended design (inference, for the architect to accept or reject)

Everything in this section is the researcher's inference from the findings named in brackets. It offers options and their evidence; it is not a decision and not a spec.

### 4.1 Three roles, three contracts

1. **Data providers (separate APKs, no UI on home).** OBD, CAN, TPMS, and OEM adapters. Contract: a bound service with an AIDL interface, subscription-based. The launcher subscribes to a set of signals with a maximum rate and hands over a callback; the provider pushes batched samples through that `oneway` callback. All launcher-to-provider calls are `oneway` or made off the main thread [F25]. Samples are small fixed-shape records (signal ID, numeric value, unit, timestamp, quality flag), batched, never bitmaps or large arrays [F29].
2. **Signal broker (inside the launcher, or in a separate launcher-owned process).** The broker is the only component that talks to providers. It keeps the last value and its age for each signal, enforces rate caps, and applies user grants. Widgets read from the broker, never from a provider. This matches the "host caches, plugin supplies values" shape of Kustom and Torque [F17, F19] and the brokered permission model of Android Automotive [F34].
3. **Visual widgets.** Three tiers, in order of cost:
   - **Tier 1, launcher-rendered widgets bound to signals.** Gauges, bars, numeric tiles, and warning tiles are drawn by the launcher's own components from a declarative description (which signal, range, zones, label). A third-party "widget pack" APK ships descriptions and assets only, with no code running on home. This is the Kustom shape [F17] and is the only tier that guarantees frame rate, token-only theming (NFR-UX-008), and zero third-party code in the launcher process.
   - **Tier 2, standard AppWidgets.** For the existing ecosystem (media, navigation, weather). Suitable for slow-changing content only [F1, F6]. Rendering cost and bitmap memory land in the launcher [F2, F7].
   - **Tier 3, out-of-process surfaces through `SurfaceControlViewHost`.** For plugins that need free-form drawing. API 30 and later only [F12]; a later addition, to be measured before any commitment.

### 4.2 Fallbacks by Android version

| Mechanism | Minimum API | Below that |
|---|---|---|
| Tier 1 launcher-rendered widgets, AIDL data providers | none found | not applicable |
| AIDL-declared parcelables | 29 [F26] | hand-written Parcelable or a Bundle with primitive values (Tasker's choice [F13]) |
| `<queries>` declaration | needed when targeting 30+ [F32] | not needed |
| Stateful RemoteViews controls | 31 [F9] | buttons with pending intents |
| `SurfaceControlViewHost` | 30 [F12] | Tier 1 or Tier 2 only |
| RemoteViews bitmap cap enforced by exception | device runs Android 17 and provider targets 37 [F7] | on Android 17 with older-target providers, a warning only; on earlier Android versions, not sourced. In both cases the launcher would have to set its own cap |

### 4.3 Discovery and lifecycle

- Discover plugins by intent-filter action per plugin type. This is the common pattern in Muzei, Smartspacer, and SystemUI [F14, F16, F21].
- Add manifest metadata for SDK version range, declared signals, and declared cost, readable through the package manager without starting the plugin. This part is the researcher's own suggestion: none of the sources read does it this way. Muzei's metadata names only settings and setup activities, Smartspacer declares a minimum host version in a separate update file, and SystemUI compares versions after instantiating the plugin.
- Declare one `<queries><intent>` per plugin action in the launcher manifest; publish the reverse `<package>` entry in the plugin SDK's AAR manifest so plugin authors do not have to [F32].
- Identify a plugin by package plus component name and never reuse an identifier; Tasker documents that a rename breaks user configuration [F13].
- Support an optional setup activity that must return OK before activation, and a "compatibility state" with a reason string, so a provider can say "adapter not paired" instead of showing nothing [F14, F16].
- Install, update, and removal are handled from package-change events, so no launcher restart is needed (NFR-EXT-005). No source in this pass covers how reliably head-unit firmwares deliver these events.

### 4.4 Versioning

- Two version numbers: a manifest metadata range (minimum and target SDK protocol version) checked before binding, which is the researcher's suggestion (SystemUI and Smartspacer both gate on a version, but by other means [F16, F21]), and a run-time handshake that returns the provider's protocol version and a capability list, as Tasker's `hostSupports...` checks do [F13].
- AIDL discipline: pin transaction codes explicitly, only append methods, give every new parcelable field a default, and ignore unknown enum values [F26, F28].
- Prefer capability flags to version comparisons for optional features. Tasker has kept one protocol compatible across many host versions this way [F13].
- Plan for a contract replacement. Muzei kept its legacy API alive for several releases, then removed it [F15]; NFR-EXT-001 already requires one major version of overlap.

### 4.5 Isolation, timeouts, and failure handling

- No plugin code in the launcher process. The one production example of in-process loading documents host crashes as inevitable and is limited to debug builds [F21].
- Home never waits on a plugin: first frame draws from the broker's cached values, or a placeholder (NFR-PERF-007, NFR-PERF-009). Binding starts after first frame.
- Every request has a deadline held by the launcher, and the plugin is told the deadline that applies, as Tasker does [F13]. Late replies are dropped.
- On `DeadObjectException` or `onServiceDisconnected`, mark the plugin's signals stale, keep the last value with its age, and rebind with back-off [F25].
- Quarantine a plugin after repeated crashes or timeouts and tell the user which plugin was disabled; SystemUI disables the offending plugin automatically [F21].
- Bind flags by role: a provider the driver is looking at needs normal priority; best-effort plugins should be bound with a priority-waiving flag so they do not shrink the pool of reclaimable memory on a 1 to 2 GB unit [F30, F31].
- A provider's priority follows the launcher's. When the driver opens a navigation app, the launcher leaves TOP and its bound providers drop with it [F30]. A provider that must keep an adapter connection or log continuously therefore needs its own foreground service; the launcher's binding alone will not keep it alive. This needs a device test.
- Recommend in the SDK that a provider's bound service runs in its own lightweight process, separate from the provider's settings UI [F31].
- Unbind idle plugins after a short idle timer instead of per call [F31].
- For Tier 2 widgets: inflate off the first frame and off the main thread where the framework's executor option is available [F10], cap bitmap bytes per widget in the launcher (the only platform cap found applies on Android 17, and there only as a warning unless the provider targets API 37 [F7]), keep an error view for failed inflation [F10], and treat a missing or failing configuration activity as a normal case [F3].

### 4.6 Permission and trust model

- Vehicle data is granted per plugin and per signal group in a launcher-owned screen, and the broker checks the grant on every subscription (NFR-EXT-004). Android Automotive's split is a usable precedent: speed is user-grantable and treated like location; odometer-class and vendor data are restricted further; actuation is kept to system apps [F34].
- Do not rely on a custom permission name alone to protect the provider and widget contracts. A launcher-defined signature permission would lock out third-party plugins, and a `normal` or `dangerous` one can be squatted or redefined by another app [F33]. Verify the caller by UID and signing certificate against the user's recorded grant.
- Providers should check that the binding caller is the launcher (package plus signing certificate), so that another app cannot bind to an OBD provider directly and read or write the bus. The SDK should do this check for the author.
- Writing to the vehicle (CAN transmit, OBD commands beyond read-only requests) should be a distinct capability, never implied by read access, and rate-limited by the broker [F34].
- Do not accept vehicle values over an unauthenticated broadcast. Kustom's broadcast input documents no sender check [F17]; Tasker had to add a message ID to stop spoofed queries [F13]. A spoofed speed or warning value on a driver display is a safety issue.
- Treat everything a plugin sends as untrusted input: range-check values, bound string lengths, cap batch sizes, and set the Bundle class loader before reading Parcelables [F27, F29].
- If any contract uses a ContentProvider, the SDK's base class should own `openFile()` and path checks, as Muzei's and Smartspacer's base classes do [F14, F16, F35].

### 4.7 Why not the alternatives alone

- AppWidget only: cannot draw gauges, updates too slowly for live data, and puts bitmap memory in the launcher [F1, F6, F7].
- ContentProvider pull only (Muzei, Smartspacer shape): good for slow data such as trip summaries or fault codes, and avoids a long-lived process, but a notify-then-query round trip per sample is a poor fit for values that change several times a second. It remains a reasonable second transport for snapshot data.
- Broadcast push only (Kustom shape): simplest for authors, but unauthenticated and with no back-pressure [F17].
- In-process loading: rejected by its own reference implementation for production use [F21].

## 5. Feature ideas that matter to users

Each item names the user benefit. Priority is the analyst's call.

1. **Live gauges drawn by the launcher from any installed data source.** The driver gets smooth, consistent, themed gauges regardless of who wrote the OBD adapter code. Evidence: F1, F6, F17 (inference).
2. **One vehicle connection shared by every widget.** Widgets subscribe to the broker, so adding a second gauge does not open a second adapter session or double polling. Evidence: F19, F34 (inference). Whether common OBD adapters accept only one connection was not sourced (unverified).
3. **Existing Android widgets on home.** Media, navigation, and weather widgets the user already owns work on day one. Evidence: F3, F4 (official).
4. **Home that never stalls on a plugin.** Stale values are shown with their age, or a placeholder, instead of a frozen or blank screen. Evidence: F25, F13 (inference); NFR-PERF-007.
5. **Automatic quarantine of a misbehaving plugin, with a plain message and one-tap re-enable.** The driver is not left guessing why home is slow or a tile is empty. Evidence: F21 (official pattern).
6. **Vehicle-data permission screen per plugin and per signal group, with revoke.** The user sees which add-on can read speed, location-like data, or VIN-class data, and which can write to the car. Evidence: F33, F34 (official).
7. **Plugin setup and "why it is not working" state.** A provider can report "adapter not paired" or "ignition off"; the widget shows that reason. Evidence: F14, F16 (official pattern).
8. **Widgets that come back after every ignition cycle.** Head units often cold boot; the launcher restores layout immediately from its own state and rebinds in the background. Evidence: F36 (web), F3 (official).
9. **First-run widget-access grant.** A guided "always allow" step so adding widgets never fails silently later. Evidence: F4 (official), F37 (web).
10. **Plugin manager.** Lists installed providers and widget packs with version, compatibility, declared cost, and enable or disable, without a restart. Evidence: F16, F21 (official patterns); NFR-EXT-005.
11. **Plugin cost tied to the performance level.** Each plugin declares its update rate and cost class; the Low, Medium, and High setting caps subscription rates and disables the costlier tiers. Evidence: F16 (refresh period as a host-enforced rate limit), F30, F31 (inference). This addresses the open question in NFR-PERF-010.
12. **Bridge provider for an existing OBD app.** A provider plugin that reads from Torque Pro's service would give users with that app live data without new adapter code. Evidence: F19 (official, existence of the AIDL API), F20 (web). The contract was not read, so feasibility is unverified.
13. **Read-only by default.** Any plugin that can send to the vehicle is flagged, separately granted, and rate-limited. Evidence: F34 (official).

## 6. Pain points

- Users report third-party live-data widgets that update slowly or stop updating [F18, F20, web]. A likely cause (inference) is that RemoteViews updates depend on the provider process staying alive and on platform rate limits [F6].
- Widgets fail to load after the unit powers down and up [F36, web].
- The widget-bind prompt can be missed or absent, leaving widgets unusable [F4, F37].
- Some head units undo the default-launcher choice [F38, web]. This is outside the plugin topic but affects any widget host.
- A Tasker plugin author must supply an edit activity, one or more receivers, and manual capability checks [F13]. Muzei and Smartspacer ask for one subclass with a few overrides plus a manifest entry [F14, F16]. That the second shape is less work for authors is an inference; no author feedback was sourced.
- Users cannot tell which add-on caused a failure unless the host attributes it [F21].
- Deprecated plugin APIs strand existing plugins (DashClock gone, Muzei legacy sources removed, Zooper abandoned) [F15, F22, F23].

## 7. Risks

- **Memory on weak units.** Each bound plugin process is hard for the low-memory killer to reclaim; several providers plus Tier 2 widgets can exceed what a 1 GB unit tolerates [F30, F31]. NFR-PERF-005 counts only launcher memory; total device memory with plugins is unbudgeted.
- **RemoteViews memory lands in the launcher.** A third-party widget that sends large bitmaps or full-resolution image URIs inflates launcher memory. The only platform cap found is on Android 17 and is enforced only for providers targeting API 37; no cap was sourced for the Android 9 to 13 range that head units are reported to run [F2, F7].
- **Provider lifetime.** A provider kept alive only by the launcher's binding loses priority when the driver is in another app [F30]. Data gaps on return to home are likely unless providers run their own foreground service.
- **Head-unit firmware behaviour is unknown.** No source covers background killing, bind permission handling, or package-event delivery on FYT, MTCx, or similar units. All lifecycle assumptions need a device test.
- **Spoofed or malformed vehicle data.** Any unauthenticated input path lets another app show false speed or warnings [F13, F17].
- **Permission squatting.** A custom permission is not a sufficient gate, especially on Android 9 units [F33].
- **Vehicle write access.** A plugin that can transmit on CAN can affect the vehicle; platform precedent restricts this to system apps and rate-limits it [F34].
- **API lock-in.** AIDL allows only additive change; a wrong first contract is costly [F26, F28]. Tasker's capability negotiation is the mitigation with the longest track record [F13].
- **Tier 3 availability.** `SurfaceControlViewHost` is absent below API 30 and unmeasured on head units [F12].
- **Binder buffer.** High-rate, unbatched samples from several providers share one 1 MB buffer per process and fail together [F29].

## 8. Gaps

- StradaOS: not covered by this topic and still without a source. No claim is made.
- Torque `ITorqueService.aidl`: the file was not retrieved (forum page returned HTTP 500). Method names, permissions, and the "full plugin access" behaviour are unconfirmed.
- DashClock protocol: documentation removed. No source found.
- Muzei 3.0 design rationale: the announcement returned HTTP 403. The reasons for moving from a service to a ContentProvider are unconfirmed.
- Nova, Lawnchair: no official documentation of widget-host behaviour (async inflation, error handling, restore) and no plugin API found.
- `AppWidgetHostView` error handling and async inflation were read on the AOSP main branch only; the same behaviour on Android 9 to 13 was not checked. Launcher3's own host code was not read.
- Zooper: no developer documentation found.
- CarWebGuru, AGAMA, and other car launchers: no source found on whether they accept third-party data sources or widgets.
- Head-unit firmwares: no source on `BIND_APPWIDGET` grants, background limits, bound-service survival across sleep, or package broadcasts. The XDA thread on widgets failing after boot returned HTTP 403.
- Stable-AIDL version methods in a Gradle-built SDK: not verified.
- `linkToDeath` and oneway buffer accounting: no official page was read.
- API level of RemoteViews "DrawInstructions": not confirmed.
- RemoteViews bitmap memory limits on Android versions before 17: not sourced.
- Whether typical OBD adapters accept more than one simultaneous client: not sourced.
- No measurements: IPC latency, per-plugin memory, `SurfaceControlViewHost` cost, and RemoteViews update cost on a real head unit are all unknown.

## 9. Verified behaviours and open questions

Verified from official pages read in this pass:

1. RemoteViews cannot host custom views; the allowed view list is fixed [F1].
2. Widget views and their bitmaps live in the launcher process; provider logic lives in the provider's process [F2, F7].
3. Platform-scheduled widget updates top out at one per 30 minutes [F6].
4. Hosting widgets needs a one-time user grant, and the host must handle configuration activities and their failures [F3, F4].
5. `SurfaceControlViewHost` embeds another process's views from API 30 [F12].
6. Remote AIDL calls are synchronous unless `oneway`; clients must handle `DeadObjectException`; AIDL changes must be additive; transaction codes can be pinned [F25, F26].
7. A bound plugin's process priority follows the launcher's, and bind flags can waive that [F30].
8. Package discovery by intent action requires a `<queries>` entry when targeting API 30 or higher [F32].
9. Custom permissions can be squatted or redefined; signature checks are preferred [F33].
10. Muzei and Smartspacer plugins are ContentProviders discovered by intent action; Tasker plugins negotiate capabilities and timeouts; Kustom accepts values by unauthenticated broadcast; SystemUI's in-process plugins are debug-only and crash-prone by its own documentation [F13, F14, F16, F17, F21].

Open questions:

1. Which Android versions do the target head units run? This decides whether Tier 3 and AIDL-declared parcelables are available at all.
2. Do the target firmwares keep a bound provider process alive while another app is in front, and across sleep?
3. Does the widget-bind grant survive reboot and sleep on the target units?
4. What sample rate do gauges need to feel live, and what does that cost over Binder on the weakest unit?
5. Should the broker live in the launcher process or in its own process, given the memory budget?
6. Is CAN or OBD write access in scope at all, and under what grant?
7. Is a Torque bridge wanted, given its contract is unread?
8. Should ADR-0001 item 1 be reworded, given that RemoteViews rendering happens in the launcher process?

Next owner: analyst — turn section 5 into catalog rows; route section 4 and open question 8 to the architect for ADR-0001.
