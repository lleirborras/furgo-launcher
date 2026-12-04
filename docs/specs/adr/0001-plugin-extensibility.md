# 0001: Plugin contracts and transport

Status: accepted (owner, 2026-12-04). Revised by the architect on 2026-11-30; replaces the first draft of this file. Together with ADR-0004 (AppWidget hosting) and ADR-0005 (signal broker) it answers draft D-PLUG-01; the three are accepted together.

Context: NFR-EXT-001 to -008 and the plugin specs (`widgets-and-plugin-platform-sdk.md` REQ-PLUG-100 to -162, `widgets-and-plugin-platform-data-providers.md` REQ-PLUG-200 to -235) require separate-APK plugins of four types, a versioned contract, crash isolation, deadlines and per-plugin grants. The first draft said AppWidget "rendering happens in the provider's process". That is wrong: RemoteViews are inflated, laid out, drawn and hold their bitmaps in the host (launcher) process; only provider logic runs in the provider's process (`plugin-and-widget-architecture.md` F2, F7, `official`). AppWidgets are therefore handled in ADR-0004, not here.

Decision:
1. Packaging and discovery. Plugins are separate APKs, discovered by one intent action per plugin type, with type, protocol version range, data groups, declared signals and cost class in manifest metadata, read without starting the plugin (REQ-PLUG-110). The launcher declares one `<queries>` intent per action and no `QUERY_ALL_PACKAGES` (REQ-PLUG-111, F32). The launcher never loads plugin code: no class loading, no `CONTEXT_INCLUDE_CODE` (REQ-PLUG-101). Plugin resources are read as untrusted, size-capped data.
2. Transport per type:
   - Data provider: bound service with an AIDL interface. Launcher-to-provider calls are `oneway` or run off the main thread; samples come back through a `oneway` callback interface that the launcher passes at subscribe time (F25). Transaction codes are pinned explicitly and methods are only appended (F26, F28). Sample batches use a hand-written Parcelable with its own version field and fixed primitive arrays, not AIDL-declared parcelables, which need API 29 (F26; minSdk 26 per ADR-0003). The v1 surface is exactly handshake, list-signals, subscribe, unsubscribe, status and sample delivery (REQ-PLUG-233).
   - Widget pack: a static declarative description in the plugin's resources (bound signal IDs, range, zones, label, size class, icon assets). Live values come only from the broker; a pack that needs its own values ships a data provider in the same APK.
   - Theme: a static resource of design-token values (REQ-PLUG-104).
   - Shortcut provider: a static resource listing actions; each action is an explicit intent to an activity of the plugin, started only after a user tap (REQ-PLUG-103).
   - No broadcasts and no ContentProviders in the v1 contracts.
3. Versioning: the metadata range is checked before binding (REQ-PLUG-120); after binding a handshake returns protocol version and capability flags (REQ-PLUG-121). The launcher supports the previous major version for one release (NFR-EXT-001).
4. Identity and trust: a plugin is package plus component, bound to its signing-certificate digest at grant time (REQ-PLUG-112, -151, -155). The launcher checks the peer's UID and certificate digest on bind and before delivering any grant-gated data; no custom permission is relied on (F33). The SDK base classes check that the caller is the launcher by certificate digest (REQ-PLUG-153); the digest list per release channel depends on the signing decision (HD-11). Everything a plugin sends is range-checked and size-capped (REQ-PLUG-154).
5. Deadlines and binding (values proposed, unmeasured; all held in one injected config):
   - Default request deadline 500 ms (NFR-PERF-007).
   - Providers that feed a visible widget: `BIND_AUTO_CREATE | BIND_NOT_FOREGROUND`. Best-effort plugins (cost class `background`): add `BIND_WAIVE_PRIORITY` (F30, F31).
   - Idle unbind 15 s after no visible consumer (F31 suggests 5 to 30 s).
   - Rebind back-off 1, 2, 4, 8 … s, capped at 60 s.
   - Quarantine after 3 crashes, timeouts or malformed messages within 10 minutes (REQ-PLUG-135).
6. Threading: all plugin IPC runs on one launcher-owned plugin-host thread; results reach UI only as state updates.
7. Head-unit adapters are data-provider plugins that also implement the separate, read-only HU adapter contract of ADR-0010. The data-provider contract itself is not widened.

Alternatives:
- In-process class loading (DexClassLoader): fastest, but the only production example documents host crashes as inevitable and is debug-only (F21). Rejected.
- Broadcast push (CarWebGuru, Kustom shape): simplest for authors, but unauthenticated and without back-pressure; a spoofed speed is a safety issue (F17, `carwebguru.md` section 5). Rejected.
- ContentProvider pull (Muzei, Smartspacer): no long-lived plugin process, but a notify-then-query round trip per sample does not fit values that change several times a second (`plugin-and-widget-architecture.md` 4.7). Kept as a candidate for future snapshot data (trip summaries, fault-code lists).
- Messenger: simpler threading, but every message is an untyped Bundle and versioning relies on conventions.
- WebView plugins: higher memory and latency on 1 to 2 GB units. Not chosen for v1.

Consequences:
- Easier: crash isolation for all third-party code; one typed contract that OBD, CAN and test providers share; plugin authors get one base class per type (REQ-PLUG-162).
- Harder: AIDL allows only additive change, so the first contract must be small and right (F26, F28); IPC cost must be kept coarse (batches, ADR-0005).
- Needs: `:plugin-sdk` (ADR-0003), a sample per type built from the published artifact (REQ-ENG-052), the fault-injection plugin (REQ-ENG-012), an API-surface test for REQ-PLUG-233.
