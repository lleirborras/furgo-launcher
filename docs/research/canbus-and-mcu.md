# CAN bus and head-unit MCU integration

Research pass: 2026-11-30. Owner: researcher. Consumer: analyst (then architect for the adapter design).

## Question

How do aftermarket Android car radios obtain vehicle data (doors, handbrake, reverse, ACC, illumination, speed) and steering wheel keys, and through which interfaces can a third-party launcher reach that data on each firmware family? Which parts are vendor-documented, which are reverse-engineered by the community, and which are unknown? What variance must a hardware adapter layer hide from the rest of the launcher?

## Method

- Web research only: about 20 searches and about 35 page fetches on 2026-11-30. Sources are GitHub repositories (READMEs and raw source files), one owner forum thread, AOSP documentation, and decoder manuals surfaced by search.
- No device was tested. Nothing in this document is `hands-on`. A third party's "confirmed on my unit" remains `web`.
- Fetched pages were summarised by a small model before I read them. Every identifier below (intent actions, binder descriptors, codes, property names) must be re-checked against the linked source before it is used in a spec or in code.
- Three XDA threads returned HTTP 403 and were not read. Two planned searches did not run because the session search budget was exhausted (MTC CAN-data broadcasts; FYT key delivery as Android key events). These are listed under Gaps.
- No personal or project details were used in queries.

Evidence labels (first axis): `official` (platform or vendor documentation), `web` (repository, forum, blog, manual listing), `unverified` (search snippet only, page not opened, or a source's own "unconfirmed" status). `hands-on` is not used in this pass.

Provenance labels (second axis): `vendor-documented`, `reverse-engineered` (community decompilation or sniffing), `unknown`.

Headline result: **no vendor-documented third-party API was found for any firmware family.** Everything known about MTCx, FYT/SYU, TopWay, HCN, and QF integration is reverse-engineered. The only `official` source in this document is AOSP, and no source shows that these units implement the AOSP Vehicle HAL.

## Findings

### F1. Physical architecture: car, decoder box, MCU, Android

1. The head unit does not sit on the car's CAN bus. An external decoder box ("canbox") sits between the car and the radio. It speaks the car's CAN (or VAN) on one side and a UART serial link on the other. `web`, `reverse-engineered`.
   - A user's description of a Teyes CC3 (FYT firmware): the decoder exposes a serial interface; an Android system service passes commands to a native (JNI) layer that holds the serial port; state changes travel back the same way and are dispatched to subscribed apps. https://forum.ih8mud.com/threads/looking-for-a-picture-of-the-lx470-climate-control-screen.1305009/post-14826155
   - Decoder manuals describe a UART TX/RX pair on the harness, crossed to the head unit's RX/TX. `unverified` (search snippet of manuals.plus listings, pages not opened). https://manuals.plus/ae/1005008973382155
2. The decoder brand and car profile are selected in the head unit's factory settings (for example "LZ > TOYOTA > LEXUS IS" on Teyes, "127. PSA(Rzc)" or "Volkswagen Raise" on an MTK 8227L unit). The selection tells the firmware which serial protocol to parse. A wrong selection breaks keys, parking sensors, or sound. `web`. Sources: ih8mud thread above; https://www.github.com/morcibacsi/JunsunPSARemote ; https://github.com/icarome/VwRaiseCanbox ; Hiworld manual snippet `unverified` https://manuals.plus/ae/1005009702878514
3. Besides serial data, the decoder drives discrete wires. Open firmware for AliExpress canboxes powers Android on ignition, powers the rear camera, and toggles the backlight; the Hiworld Jeep firmware documents an ACC output plus hardwired illumination and reverse lines. `web`, `reverse-engineered`. https://github.com/smartgauges/canbox ; https://github.com/latonita/hiworld-custom-canbox
   - Consequence: ACC, illumination, and reverse can reach the head unit either as a wire level read by the MCU or as a serial status bit, or both. Which one the firmware exposes to apps is per family (see F3 to F7).
4. An on-board MCU supervises power, sleep, and wake independently of Android. `web` (vendor marketing page, snippet only, `unverified` for specifics). https://www.atotodirect.com/blogs/guides/atoto-car-stereo-bgsleep-with-instant-wake-backup-priority . The XDA MCU thread describes the MCU as the bridge between head-unit hardware and Android (`unverified`, snippet). https://forum.xda-developers.com/t/comprehensive-updated-mcu-list-for-mtcd-head-units.3476880/post-86781311
5. Contrast, `official`: in Android Automotive OS, steering and hardware keys reach Android through the Vehicle HAL property `HW_KEY_INPUT` and `CarInputService`. https://source.android.com/docs/automotive/displays/key_input . No source found that any aftermarket family below implements this path; treat `android.car` APIs as absent until a device test shows otherwise.

### F2. Decoder-to-head-unit serial protocols (Raise, Hiworld, others)

All `web`, `reverse-engineered`. No vendor protocol document was found for any decoder brand.

| Protocol | Link | Frame | Checksum | Source |
|---|---|---|---|---|
| Raise, VW profile | 38400 8N1 | `2E`, type, length, payload, checksum | Sum of type + length + payload, then XOR `0xFF` (from source code) | https://github.com/icarome/VwRaiseCanbox |
| Raise "RZC", PSA CAN profile | 19200 8N1 | `FD`, length (counts itself, data, checksum), data, checksum | Sum of bytes after the header | https://www.github.com/morcibacsi/JunsunPSARemote |
| PSA VAN profile ("Peugeot206/207/307") | 38400 8N1 | `2E`, function id, length, payload, checksum | README says `0xFF` minus sum | same repo |
| Hiworld, Jeep JPF2 box | 38400 | `AA 55`, length, command, payload, checksum | Low byte of (length + command + payload sum − 1) | https://github.com/latonita/hiworld-custom-canbox |

Notes:
- The README example frame `2E 01 02 01 01 DB` in both the VW and PSA repositories does not satisfy the stated checksum (the formula gives `0xFA`). The VW library's source code implements sum-then-invert. The README example is unresolved; do not treat it as a test vector.
- A single decoder brand uses different framing per car profile (Raise: `2E` at 38400 for VW, `FD` at 19200 for PSA CAN). The brand name does not identify the protocol.
- Raise VW message types carry: version, button (code + press/release), car status (RPM, speed ×100, voltage ×100, temperature ×10, mileage, fuel), doors (one bit-field byte that also includes handbrake, washer fluid, seat belt), AC status, wheel angle, parking status, front and rear radar (4 sensors each). Numeric type IDs were not in the fetched excerpt.
- Hiworld Jeep command `0x72` payload: bit 0 ACC, bit 1 illumination, bit 2 reverse; a steering-wheel key byte (`0x01`/`0x02` volume up/down, `0x08`/`0x09` next/previous, `0x03` mute, `0x05` phone, `0x07` voice, `0x0B` mode); steering angle. Command `0x12` carries door bits. These values are for one box model and one car.
- Open canbox firmware emulates "Raise VW (PQ)", "Raise VW (MQB)", a BMW NBT Evo protocol, and "HiWorld VW (MQB)", at 38400 baud. https://github.com/smartgauges/canbox
- "Simple" (Simple Soft) decoders and any "OEM" protocol: **no source found.**

Relevance to a launcher: a launcher normally never sees these frames. The vendor's CAN app or service owns the serial port (stated explicitly for HCN and TopWay in F6 and F5). The protocols matter only if a future plugin talks to a decoder directly, which no source shows to be possible without root or a spare serial port.

### F3. Microntek MTCB / MTCD / MTCE and HCT (Rockchip PX3, PX5, PX6, PX30)

All `web`, `reverse-engineered`. No vendor SDK found.

1. Key broadcasts. Hardware and steering wheel keys are announced as a broadcast with action `com.microntek.irkeyDown` and an int extra `keyCode`; `com.microntek.irkeyUp` also exists. Source: an Xposed module that hooks `android.microntek.service.MicrontekServer` and intercepts the broadcast. https://github.com/mvg-v70/mtc-keys/blob/master/src/com/mvgv70/mtc_keys/Microntek.java ; an older service project lists `com.microntek.irkeyUp`, `com.microntek.acc`. https://github.com/petrows/RK3066-Headunit-service/blob/master/app/src/main/java/com/petrows/mtcservice/Settings.java
2. Key codes are not stable across units. One source lists volume up/down as 19/27, next/previous as several alternatives (46, 59, 24, 64 / 45, 58, 22, 63), phone as 69 (RK3066 project above). Forum users report 273/281 for volume on an MTCE unit (`unverified`, search snippet).
3. Conflict: a custom-ROM thread reports that `com.microntek.irkeyDown` is no longer used on newer PX5 Android 8 firmware and names a replacement, action `com.microntek.report.event` with extras `type` = "key" and `value` = code. `unverified` (search snippet, page not opened). https://xdaforums.com/t/rom-px5-px6-px30-q-10-hal9k-mod-v5-for-mtcx-hctx-head-units-with-android-10-9-8-6.4314163/ . Another project still lists `irkeyDown`/`irkeyUp` as a current path (F8). Both must be handled until a device test decides.
4. `android.microntek.CarManager`. A framework class that obtains a binder named `carservice` from `ServiceManager` by reflection. It exposes `getParameters(String)`, `setParameters(String)`, typed `get*State`/`put*State(key)` calls, and `attach(Handler, String type)`, which registers a callback and forwards status messages whose type matches the filter string. Source: a decompiled copy shipped inside an open-source app. https://github.com/f1xpl/MtcdTools/blob/master/app/src/main/java/android/microntek/CarManager.java . The parameter and state key names are not in that file. Another project reports `CarManager.attach("KeyDown")` as a key source (F8).
5. Audio parameters used by a third-party service: `av_volume=`, `av_mute=`, `cfg_maxvolume=` through `AudioManager.getParameters/setParameters` (RK3066 project above). Volume on these units is an MCU value, not only Android stream volume.
6. Key learning dependency: the author of a third-party key tool states that a key must first be bound in the factory "KeyStudy" app before a third-party app can see it. `unverified` (search snippet). https://forum.xda-developers.com/t/mtcd-release-spotifykeys-control-spotify-using-hard-keys-and-steering-wheel-keys.3428930/post-68007394
7. CAN data for apps: one project describes a 20-byte `com.microntek.sync` frame from the vendor Vehicle app and `com.microntek.controlinfo.*` system settings, and marks the layout unconfirmed (F8). No other source found for door, handbrake, reverse, or illumination on MTC at app level.
8. Detection hints reported: `/system/priv-app/MTCManager` or `HCTManagerService`, the `CarManager` class, Rockchip board names (F8).
9. Behaviour: at ignition off the firmware force-stops apps that are not on its whitelist (F8).

### F4. FYT / SYU (Joying, Atoto, Mekede, Junsun, Teyes and others; Sofia, PX5, SC9853i, UIS7862, UIS7870, UIS8581)

All `web`, `reverse-engineered`. No vendor SDK found. This is the best-documented family by the community.

1. Binder service. Apps bind `Intent("com.syu.ms.toolkit")` to component `com.syu.ms` / `app.ToolkitService`. Interface descriptors, from a clean-room library source:
   - `com.syu.ipc.IRemoteToolkit`: `getRemoteModule(int)` (transaction 1).
   - `com.syu.ipc.IRemoteModule`: `cmd(int, int[], float[], String[])` (1), `get(...)` (2), `register(IModuleCallback, int code, int)` (3), `unregister(IModuleCallback, int code)` (4).
   - `com.syu.ipc.IModuleCallback`: `update(int updateCode, int[], float[], String[])` (1).
   Source: https://github.com/AxesOfEvil/FYTCanbusMonitor (files `IRemoteToolkit.kt`, `IRemoteModule.kt`, `IModuleCallback.kt`, `MsToolkitConnection.kt`). The repository shows no licence.
2. Module IDs from the same source: 0 main, 1 radio, 2 Bluetooth, 3 DVD, 4 sound, 5 iPod, 6 TV, 7 canbus, 8 TPMS, 9 DVR, 10 steer, 11 customer, 12 OBD, 13 test, 14 CAN-up, 15 amp, 16 emitter, 17 G-sensor.
3. Canbus module constants 1000 to 1036 in the same source include `U_CANBUS_ID` 1000, `U_EXIST_DOOR` 1004, `U_CANBUS_VER` 1005, `U_CUR_SPEED` 1031, `U_ENGINE_SPEED` 1032.
4. Subscription is per update code: an app registers for each code it wants and receives `update` only on change. One launcher registers codes 0 to 300 on modules 0 and 7. https://github.com/kylianprebost075-maker/lanceur-308
5. **Update codes below 1000 on module 7 differ per car and decoder profile.** The sources conflict, and the conflict is the finding:

   | Signal | Peugeot 308, Raise box | Ford Focus, Hiworld box | VW Sharan | Skoda |
   |---|---|---|---|---|
   | Doors | 7: codes 0 to 5 (hood, FL, FR, RL, RR, trunk) | 7: codes 1 to 5; also bit field 7:1049; also 0:151 | not stated | not stated |
   | Reverse | 0:12 | 0:12 only; nothing in module 7 | not stated | 7:121 |
   | Code 7:103 | range (km) | not stated | handbrake | not stated |
   | Code 7:121 | not stated | not stated | outside temperature ×10 | reverse |
   | Speed | not stated | not stated | 7:109 (×100) | not stated |
   | Outside temperature | 0:40 | not stated | 7:121 | not stated |

   Sources: https://github.com/kylianprebost075-maker/lanceur-308 ; https://github.com/deviloufr-ai/Dashwheel/issues/181 ; https://raw.githubusercontent.com/deviloufr-ai/Dashwheel/main/docs/unit-platforms.md . The generic speed and RPM codes 7:1031 and 7:1032 are marked unconfirmed by the one project that uses them.
6. Some signals never reach Android on a given car. Examples: headlight state did not reach the canbox on the Peugeot profile (that launcher estimates lights from sunset time); the Ford profile sent no steering angle or headlight state; reverse triggered no system property (`persist.fyt.reversetemp` stayed false). Sources as in item 5.
7. Module 0 (main) reported codes: 12 reverse, 18 to 21 rear parking sensors, 151 doors, 114 battery voltage (decode unconfirmed), 133 steering wheel keys. Sources as in item 5.
8. Steering wheel keys. Reported path: module 0, update code 133, delivered only after the firmware is told to hand keys over by setting system property `sys.carlink.type` to 2 from a shell. The firmware's own apps rewrite this property (0 when the current player changes, 1 for CarPlay, 2 for Android Auto); the value is lost on reboot; during a CarPlay session keys reached both apps. The project polls every 5 s and re-takes the keys. Android Auto uses the same value 2 and is not handled. https://github.com/deviloufr-ai/Dashwheel/issues/152
9. A separate, older tool remaps FYT hardware keys (BAND, Media, EQ and others) without root, by registering as the chooser target for those keys; it does not document its mechanism. https://www.github.com/hvdwolf/FytHWOneKey
10. Ignition: broadcasts `com.fyt.boot.ACCON` and `com.fyt.boot.ACCOFF`. https://github.com/Vasilich/FYT_CustomService . An older tool reports that an "ACC_ON" hook stopped working for non-system apps on Android 8 and later (FytHWOneKey above). Whether that refers to the same broadcast is unknown.
11. Binding failure modes reported: bind at boot races the start of `com.syu.ms`; `bindService` returns true but never connects, or returns a null binder, with no log; a died binding does not reconnect unless released. https://github.com/deviloufr-ai/Dashwheel/issues/152 ; `unverified` (snippet) https://github.com/nile1801/FYTCanbusMonitor/pull/3
12. Writing to the car: `cmd()` is a write path. A climate app for a Teyes CC3 sends climate commands through it. https://github.com/rsteckler/Climate100 . Every other project found deliberately stays read-only and says so (lanceur-308; https://github.com/nile1801/DUDUFunctionScanner).
13. Phone state: module 2, ringing state 4, answer command 9, hang-up command 10; other states unconfirmed (unit-platforms.md above).
14. Detection hints reported: `ro.fyt.*` properties, `ro.build.fytmanufacturer`, `ro.build.fytid`, presence of `com.syu.ms`. Units report a newer Android version than the API level they run (Android "16" on an Android 10 base in one issue).
15. Finding the per-car mapping: the documented method is to unpack firmware and decompile the vendor `com.syu.canbus` APK (ih8mud thread in F1). No published per-car code table was found.

### F5. TopWay TS (TS10 UIS7862, TS18, TS7/TS8 Allwinner)

`web`, `reverse-engineered`, and almost entirely `unverified` by the source's own status. Single source: https://raw.githubusercontent.com/deviloufr-ai/Dashwheel/main/docs/unit-platforms.md

- Stated plainly by that source: no known public interface.
- `android.tw.john.TWUtil` with `open(short[])`, `start()`, `addHandler(tag, Handler)`; reverse on channels `0x20B` and `0x9F1C`; canbox frames on `0x501`. Unconfirmed.
- Service `com.tw.carinfoservice`, bind action `com.tw.carinfoservice.CarService.Bind`, exported with a normal-level permission; callback codes for speed (15), RPM (16), radar (59), steering track (60), and others. Unconfirmed; codes need per-car identification.
- Ignition: `com.unisound.intent.action.ACC_ON` seen on one TS10 build; `ACC_OFF` unconfirmed.
- The firmware owns `/dev/ttyS2`; the project does not read it.
- Owner reports: steering wheel keys cannot be re-learned when a canbox is present; some users rewire the KEY1 line to make learning work. `unverified` (search snippets of https://xdaforums.com/t/new-topway-ts10-uis7862-6gb-ram-128gb-head-unit-q-as.4227947/ , pages not opened).

### F6. HCN (Junsun and others with the "CarInfo" CAN app), QF, Nowadays, Reglink, Allwinner

Single source for all: unit-platforms.md (link in F5). `web`, `reverse-engineered`.

- HCN: detection `com.hcn.autocan`, `persist.sys.hcnport`. Ignition broadcast `android.mcu.device.action.ACC` (boolean `AccStatus`). Reverse broadcast `android.mcu.device.action.REVSTATUS` (boolean `REVSTATUS`) and outside temperature `hcn.air.outdoor_temp`: the source marks these two confirmed on one Junsun unit. Doors through properties `persist.vendor.cem.cardoor1` to `5`: unconfirmed, read as unset on that unit. Speed and gear in `Settings.System` keys `car_speed_value`, `key_can_gear` on some firmware only. The CarInfo app owns the serial port.
- QF (Hizpo / ROCO K706, UIS7862 / UIS8581a): detection `sys.qf.is.acc.on`, `com.qf.framework`, binders `mcu_service` and `util_service`. No intent or method names given.
- Nowadays (K4811): keys by broadcast `com.nwd.action.ACTION_KEY_VALUE`, byte extra `extra_key_value`.
- Reglink (MediaTek AC8227L / AC8257): no vehicle data path described; the documented work is survival against MediaTek DuraSpeed and firmware autorun whitelists, which need root to edit.
- Allwinner T3/T8 with their own firmware: "plain Android and the vendor broadcasts"; nothing specific.
- Other key and ignition broadcasts the project listens for on every unit: `com.winca.service.Setting.KEY_ACTION`, `android.intent.action.C3_HARDKEY`, `com.glsx.boot.ACCON`, `xy.android.acc.on`, `com.cayboy.action.ACC_ON`/`ACC_OFF`, `autochips.intent.action.QB_POWERON`, MediaTek quick-boot actions. Test status not given.

### F7. The SoC does not identify the firmware family

UIS7862 ships under at least three unrelated firmware families: FYT/SYU (F4), TopWay TS10 (F5), and QF (F6). UIS8581 appears under FYT, HCN, QF, and Nowadays. Rockchip PX units are MTC or HCT. Detection must use firmware markers (packages, system properties, binders), not the chipset. `web`. Sources: unit-platforms.md; https://github.com/hvdwolf/FET ; FytHWOneKey.

### F8. Existing multi-family implementation (reference, not a code source)

Dashwheel is a car launcher that detects the firmware family and reads ignition, wheel keys, canbox data, and Bluetooth phone state per family. Its platform notes are the broadest single description found, and most of the non-FYT content is self-declared unconfirmed and "awaiting testers". It uses a "Signal Finder" in which the user operates a control several times and the app ranks the codes that changed, because per-car codes are not known in advance. It needs Android 9 or later; root is optional and Shizuku is used for shell actions. https://github.com/deviloufr-ai/Dashwheel

Licence: the README states the code is not open source after a named commit (earlier versions GPL v3), and forbids copying into other projects. Identifiers recorded here are facts about vendor firmware, not that project's code; no code may be taken from it.

### F9. Steering wheel key learning

- Two physical paths exist: resistive (analogue) keys on KEY1/KEY2 wires read by the MCU, learned in a firmware "steering wheel learning" screen where the user picks a function and presses the wheel button; and CAN keys decoded by the canbox and sent as serial key codes. `web`. https://www.hackster.io/SetNFix/car-steering-wheel-control-unit-with-arduino-c73e78 (`unverified`, snippet); Hiworld key byte in F2.
- The stock remap screen on MTC maps only preset functions, not arbitrary apps, and may show only some buttons. `unverified` (snippet). https://forum.xda-developers.com/t/help-assign-button-to-app-on-mtce-px5.4568623/post-88327863
- With a canbox present, TopWay owners report learning is unavailable (F5).
- Internals of key learning (where the table is stored, whether it lives in the MCU or Android) : **no source found.**

### F10. Summary: documented vs reverse-engineered vs unknown

| Area | Vendor-documented | Reverse-engineered (community) | Unknown / no source |
|---|---|---|---|
| Decoder serial protocols | none | Raise VW, Raise PSA, PSA VAN, Hiworld Jeep (partial) | Simple, "OEM", every other car profile |
| MTC keys | none | `irkeyDown`/`irkeyUp`, `CarManager` binder `carservice` | behaviour on current firmware; key code tables per unit |
| MTC vehicle data | none | hints only (`com.microntek.sync`, unconfirmed) | doors, handbrake, reverse, illumination at app level |
| FYT service | none | binder interfaces, module IDs, bind intent | whether it is permission-protected; stability across firmware versions |
| FYT vehicle data | none | several per-car code sets that conflict | a general per-car table; handbrake and illumination in general |
| FYT keys | none | module 0 code 133 with `sys.carlink.type` | a path that needs no shell; behaviour under Android Auto |
| TopWay | none | `TWUtil`, `carinfoservice` (unconfirmed) | nearly everything |
| HCN, QF, Nowadays | none | a few broadcasts and properties | most signals |
| Standard Android delivery | AOSP VHAL (not shown to apply) | none | whether any family delivers wheel keys as `KeyEvent` or media-button events to a third-party launcher |
| Content providers | none | none | no source found for any family |

## Feature ideas that matter to users

Each idea is tied to evidence above. Priority is for the analyst.

1. **Automatic firmware-family detection with a visible status card.** Users cannot tell an FYT UIS7862 from a TopWay UIS7862 (F7). A card that states the detected family, whether the vehicle data link is connected, and whether wheel keys are being received removes guesswork. One existing launcher exposes exactly this (F8).
2. **Steering wheel key mapping to any launcher action or app, with short and long press.** The stock screens map only preset functions (F9), and several third-party tools exist only to fill this gap (MtcdTools, mtc-keys, FytHWOneKey). This is the most consistently requested capability in the sources.
3. **Guided signal learning.** Because per-car codes conflict (F4 item 5) and no table exists, a "press the control now" wizard that learns doors, reverse, handbrake, and lights for the user's car is the only approach that the evidence shows to work across cars (F8).
4. **Door-open, reverse, and parking sensor display** on units where the data arrives (F4, F6). Value: one glance instead of opening the vendor car-info app.
5. **Ignition-aware behaviour**: restore state on ACC on, save on ACC off, using the family's ignition broadcast (F3, F4, F5, F6). Value: the launcher is ready when the screen lights, despite firmware that kills or reboots at switch-off.
6. **Day/night theme from illumination where available, with a time-based fallback.** Illumination did not reach Android on at least two documented cars (F4 item 6), so the fallback is required, not optional.
7. **Vehicle data as a widget data source** (speed, RPM, outside temperature, voltage, range) where the family exposes it, feeding the same widgets as OBD. Value: no extra dongle on cars whose canbox already carries the data.
8. **Read-only by default.** Reference projects refuse to send commands to the car (F4 item 12). Users gain safety and trust; any climate or control feature would be a separate, explicitly granted capability.
9. **Honest "not available on this unit" states.** Many signals are absent per car or per family (F4 item 6, F5). A widget that says why it is empty avoids support noise.

## Pain points (from sources)

- Steering wheel keys stop reaching third-party apps, or reach two apps at once, when the firmware's CarPlay/Android Auto component reclaims them (F4 item 8).
- A third-party app sees only keys already learned in the factory key-study screen (F3 item 6); with a canbox, learning may be unavailable (F5).
- Key codes differ per unit and per firmware; a mapping made on one unit does not transfer (F3 item 2).
- A broadcast that worked on older firmware disappears on newer firmware (F3 item 3).
- Wrong decoder brand or car profile in factory settings silently breaks keys, sensors, or sound (F1 item 2).
- Firmware force-stops non-whitelisted apps at ignition off (MTC), MediaTek DuraSpeed kills background apps, and one HCN unit fully reboots at each switch-off (F3, F6).
- Service binding fails silently at boot (F4 item 11).
- Units misreport their Android version (F4 item 14).
- Lights, steering angle, or reverse are simply missing on some car and decoder combinations (F4 item 6).

## Risks

1. **No stable contract.** Every interface here is reverse-engineered and can change with a firmware update. An adapter can break without any launcher change.
2. **Write path to the vehicle.** FYT `cmd()` can send commands through the canbox (F4 item 12). An adapter that exposes it, or a plugin that reaches it, can actuate car functions. The security reviewer should see any use of it.
3. **Unprotected vendor services.** Sources show third-party apps binding the FYT service and a TopWay service with a normal-level permission. Whether any permission gate exists on FYT is unknown. Any app on the unit can likely read the same vehicle data.
4. **Shell or root dependency for keys on FYT.** Setting `sys.carlink.type` needs a shell (root or Shizuku in the one known implementation) and conflicts with CarPlay and Android Auto (F4 item 8).
5. **Process death at ignition off** undermines any background service design (F3, F6).
6. **Licences.** FYTCanbusMonitor shows no licence; lanceur-308 is all rights reserved; Dashwheel forbids reuse after a named commit; VwRaiseCanbox is GPL-3.0. Record identifiers only; copy no code. Interface names and codes belong to vendor firmware, and their legal status for reuse is not assessed here.
7. **Evidence quality.** Most non-FYT facts come from one project's notes and are marked unconfirmed by that project. Small-model summarisation may have altered identifiers.
8. **Cost on weak hardware.** Known implementations register hundreds of update codes and poll properties every few seconds (F4 items 4 and 8). No measurement of the cost was found.

## Gaps

- No vendor documentation or SDK found for MTCx, HCT, FYT/SYU, TopWay, HCN, QF, Nowadays, or Reglink.
- "Simple" decoder protocol and any "OEM" protocol document: no source found.
- Content-provider access to vehicle data: no source found for any family.
- Whether wheel keys arrive as standard `KeyEvent` or media-button events at a third-party launcher on each family: no source found; needs a device test.
- Handbrake and illumination at app level: one per-car handbrake code (FYT, VW Sharan) and one Hiworld serial bit only; nothing general.
- MTC CAN data for apps: only an unconfirmed hint. The planned search did not run (search budget exhausted).
- FYT key delivery without a shell: planned search did not run.
- Key-learning internals: no source found.
- MCU-to-SoC protocol on any family, and the MCU part used: no source found.
- Three XDA threads returned 403 and were not read: the Hal9k ROM thread (source of `com.microntek.report.event`), "CANBOX, CAN decoder reverse engineering", and "reading vehicle sensor data in Android app (CANBUS input)".
- One search result, a pull request titled "Beta: FYT and Microntek head units" in a repository named android-start-stop, was not opened.
- `docs/specs/competitor-research.md` was not updated in this pass.
- The user's own head unit model, firmware family, decoder brand, and car are not recorded, so none of the above could be narrowed to the target device.

## What an adapter layer must abstract (observed variance, not a design)

1. **Family detection**: by packages, system properties, and binders, never by SoC (F7).
2. **Transport**: broadcasts (MTC keys, HCN, Nowadays, ignition on all), bound binder service with per-code callbacks (FYT, TopWay), framework manager class reached by reflection (MTC `CarManager`, TopWay `TWUtil`), system properties and `Settings.System` keys read by polling (HCN, FYT), and possibly plain Android key events (unknown).
3. **Code space**: key codes and signal codes are per family, per unit, and per car profile. The same number means different things on different cars (F4 item 5).
4. **Signal presence**: each signal can be present, absent, or present but never changing, per car. Absence is a normal state.
5. **Units and scaling**: speed ×100, temperature ×10 with offsets, voltage with unit-specific formulas (F2, F4).
6. **Lifecycle**: service not ready at boot, silent bind failure, binding death, process kill at ignition off, key ownership taken back by firmware components.
7. **Privilege level**: no privilege, shell (Shizuku), or root, per capability.
8. **Direction**: read versus write to the vehicle.
9. **Ignition and wake events**: different action names per family, plus quick-boot variants that replace a normal boot.

## Verified behaviours and open questions

Verified by a device test in this pass: none.

Best-supported by independent sources (still `web`, reverse-engineered):
- A canbox translates car bus traffic to a UART protocol chosen by brand and car profile; the vendor firmware owns the serial port.
- FYT exposes `com.syu.ms` / `app.ToolkitService` with the `com.syu.ipc` binder interfaces and numbered modules; several unrelated projects bind it.
- FYT per-car signal codes are not portable between cars.
- MTC units broadcast `com.microntek.irkeyDown` with `keyCode` on at least older firmware, and expose `android.microntek.CarManager` over binder `carservice`.
- FYT ignition is announced by `com.fyt.boot.ACCON` / `com.fyt.boot.ACCOFF`.

Open questions:
1. Which firmware family, decoder brand, and car does the user's unit have?
2. Do wheel keys reach a default launcher as Android key events on that unit without any vendor call?
3. Is `com.microntek.irkeyDown` or `com.microntek.report.event` live on current MTC firmware?
4. Is the FYT toolkit service reachable from an unprivileged app on Android 10 to 13 bases, and is there any way to receive wheel keys without a shell?
5. Are TopWay `TWUtil` and `carinfoservice` usable by an unprivileged app?
6. Is any write capability in scope at all?

Next owner: analyst — turn the feature ideas and the adapter variance list into requirements for HW-01 and HW-03; a device test by the user is needed before any family-specific acceptance criteria.
