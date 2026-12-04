# 0010: Head-unit adapter contract

Status: accepted (owner, 2026-12-04). Proposed by the architect, 2026-11-30. Defines the interface that REQ-VEH-200 to -225 and NFR-EXT-008 require; draft D-VEH-40 implements it.

Context: Every vendor identifier in the research is reverse-engineered, and units with the same chipset run unrelated firmware (`canbus-and-mcu.md` F7, F10). The research lists what an adapter layer must abstract: family detection, transport, code space, signal presence, scaling, lifecycle, privilege, direction, and ignition events ("What an adapter layer must abstract" items 1 to 9). Wheel keys are events: a press must never be coalesced the way the broker coalesces samples (ADR-0005), and the v1 data-provider contract has no event channel (REQ-PLUG-233).

Decision:
1. Launcher-side interface `HeadUnitAdapter` in `core.hu` (no Android types):
   - identity: family ID, adapter version;
   - capabilities: for each of keys, ACC, reverse, handbrake, illumination, speed, voltage, a state (`works`, `unverified`, `unsupported`) and the privilege it needs (`none`, `shell`, `root`) (REQ-VEH-200);
   - status: connected, connecting, or source-offline with a reason (REQ-VEH-204);
   - key events: an ordered stream of raw key events (raw code, adapter key-table ID, down or up, event time), never coalesced, bounded queue of 64, oldest dropped and counted;
   - key ownership: held or lost (REQ-VEH-225).
   Vehicle values (speed, voltage, ACC, reverse, handbrake, illumination) are not part of this interface; the adapter publishes them as broker signals through the data-provider path.
2. Implementations:
   - Generic adapter, built into the launcher, public APIs only: key events dispatched to the home activity (REQ-VEH-220) and the `unit.awake` proxy (ADR-0007). No vendor code.
   - Family adapters: separate APKs. Each is a data-provider plugin (ADR-0001) that also implements a second, read-only AIDL contract `IHeadUnitAdapter` in `:plugin-sdk` (capabilities, status, key-event callback). A launcher-side proxy turns it into a `HeadUnitAdapter`. The data-provider contract is not widened.
   - Fake adapter for tests (REQ-VEH-018), in `:app` test sources.
3. Family detection (REQ-VEH-201): rules are data, never SoC names or reported Android versions. The launcher ships a baseline rule file used only for hints (REQ-CORE-047); each family adapter declares its own markers in metadata, so a rule fix ships with the adapter. The launcher reads installed packages (through declared `<queries>`) and `Build` fields; reading system properties with `getprop` is a hypothesis to confirm in spike D-VEH-46. Binder names and hidden APIs are used only inside family adapters.
4. Key pipeline in `core.hu.keys`: raw event, then normalisation by the adapter's key table (data) to a logical key (next, previous, play/pause, volume up and down, mute, mode, phone, voice; REQ-VEH-222), then the user's mapping for short and long press (default long-press threshold: the platform long-press timeout; REQ-VEH-224), then an action or the media command entry of REQ-MEDIA-015 (REQ-VEH-223). The key test screen reads the raw stream (REQ-VEH-221).
5. Read-only: neither interface has a method that sends anything to the vehicle, MCU or decoder; an API-surface test enforces it (REQ-VEH-203).
6. Privilege: v1 ships only `none` capabilities. Shell (Shizuku) and root capabilities wait for the owner decision HD-12 and REQ-VEH-205's opt-in rules.
7. Lifecycle: bind timeouts, null binders and binder death reuse the plugin host back-off and quarantine (ADR-0001, REQ-VEH-204).
8. Family adapters ship only after a spike on a real unit of that family and the owner decision on reverse-engineered interfaces (HD-13; REQ-VEH-210 to -212).

Alternatives:
- Family code as modules inside the launcher APK: easier install, but every new unit means a launcher release and vendor code in the launcher (NFR-EXT-008). Rejected.
- Keys as broker signals: coalescing would drop presses and lose press duration. Rejected.
- A fifth plugin type "adapter": cleaner naming, but REQ-PLUG-100 fixes four types; the extension contract on a data provider avoids changing that requirement. The analyst confirms (see architecture.md open items).

Consequences:
- Easier: the launcher has one key pipeline and one signal path for every unit; adapters are testable on the JVM with the fake.
- Harder: two contracts to version in `:plugin-sdk`; family adapters are per-family work gated by hardware spikes.
