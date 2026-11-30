# Research: OBD2 integration for the launcher

Date: 2026-11-30. Owner: researcher. Status: research input for the analyst and architect. This file contains findings and feature ideas, not decisions or priorities.

Evidence labels used in this file:

- `official`: vendor or platform documentation, a datasheet, or the project's own repository page.
- `web`: a blog, encyclopedia article, store listing summary, or forum claim by users.
- `hands-on`: a recorded device test by the user or tester. There are none in this pass.
- `unverified`: stated from general knowledge or inference, with no source retrieved in this pass. Treat as a hypothesis.

## 1. Question

What does a car-radio launcher need to know to integrate OBD2 data well: which adapters and transports exist and how they fail, how the ELM327 command layer behaves, what refresh rates are realistic, which signals are worth showing on a dash, how the leading apps present the data, which open-source libraries can be used and under which licenses, how the data should reach widgets through a data-provider plugin, and what can go wrong (adapter sleep, battery drain, ECU wake, writing to the vehicle)?

## 2. Method

- Web research with generic queries only (no project or user details).
- Primary sources read directly: the Elm Electronics ELM327 datasheet (revision ELM327DSH, firmware v1.4b, 76 pages; pages 1-2, 9-10, 27, 29-30, 32-33, 40, 61-63, 72-73 were read page by page), Android developer documentation, OBDLink developer notes, the Car Scanner vendor site, the Torque plugin wiki, and GitHub repository pages for the libraries.
- Secondary sources: Wikipedia (ELM327, OBD-II PIDs), the FORScan forum thread on clone defects, user forums (RaceChrono, vehicle owner forums, Torque forum), a security research blog, and the NVD entry for an ELM327 clone CVE.
- Limits of this pass: the session search budget ran out before four planned checks were done (see Gaps). The Google Play listings for Torque Pro and Car Scanner and the Torque vendor home page could not be read (truncated content and an HTTP 500). No device was tested. No figure in this file is a measurement made by this project.

## 3. Findings

### 3.1 The ELM327 and its clones

1. The ELM327 is an interpreter chip: the app sends ASCII text over a serial link, and the chip talks to the vehicle. Configuration commands start with `AT`; anything else is treated as hex bytes of an OBD request. The chip answers with text and a `>` prompt when it is ready for the next command. [official: ELM327DSH pp. 7-9, 29, https://www.scantool.net/scantool/downloads/103/elm327dsh.pdf]
2. Elm Electronics announced in June 2020 that it would close, effective June 2022. The original vendor no longer exists, so every "ELM327" on sale today is a clone or a compatible re-implementation. [web: https://en.wikipedia.org/wiki/ELM327]
3. Clones started from firmware v1.4, which was shipped without copy protection and was copied. Clones often carry v1.4-era bugs and may report any version string, including versions that never existed. Elm Electronics never released a v1.5. [web: https://en.wikipedia.org/wiki/ELM327]
4. The FORScan developers documented three clone defect classes with terminal tests [web, developer-authored forum post: https://forum.forscan.org/viewtopic.php?p=5601]:
   - A clone reporting v2.1 (the same hardware was later sold as v1.5) answers `?` to `ATPP2ASV38` and `ATR1`, and reads only 2 bytes of a request, so 3-byte requests (for example mode 22 plus a 2-byte identifier) arrive truncated.
   - A clone reporting v1.5 answers `?` to `ATPPS`, `ATR1`, `ATST32`, `ATS0`, `ATAT1`, `ATCF700` and `ATCMF00`, while `ATE0`, `ATL0` and `ATH0` return `OK`.
   - Some Bluetooth clones freeze when a request returns a large response.
5. The Car Scanner vendor states that the version number, chip type, and board count say nothing about quality, because counterfeiters copy all of them. It lists bad-adapter symptoms: partial command support, hard-coded ECU address, request and response length limits, dropped or distorted data, partial protocol support, and flooding the vehicle network with junk data, which can cause rough engine running. It advises against adapters with "mini" in the name, adapters under 10 USD, and adapters whose Bluetooth MAC starts with `11:22:33` or `00:00:00`. [official vendor guidance: https://www.carscanner.info/choosing-obdii-adapter/]
6. The same vendor's App Store listing warns against adapters "marked as v.2.1" and says low-quality adapters can fail to connect, drop connections, add lag, or cause unstable engine operation. [official: https://apps.apple.com/us/app/car-scanner-elm-obd2/id1259933623]
7. The Linux kernel ELM327 driver documentation notes that "v1.5" clones silently drop some frame types and that further limits depend on the clone's firmware. [official: https://docs.kernel.org/6.12/networking/device_drivers/can/can327.html, read only as a search summary]
8. Adapters named as good by the Car Scanner vendor: OBDLink MX+, OBDLink CX, vLinker MC/MC+/FS/MS, Vgate iCar Pro 2S and iCar Pro BLE. The links on that page are affiliate links, so treat the list as informed but not neutral. [official vendor guidance: https://www.carscanner.info/choosing-obdii-adapter/]
9. Consequence for the launcher: the adapter's version string cannot be trusted. Capability has to be probed command by command at connect time, and the code path must work with the smallest command subset (`ATZ`, `ATE0`, `ATL0`, `ATH0`, `ATSP0`). [inference from findings 3-7]

### 3.2 Transports

| Transport | What the sources say | Label |
|---|---|---|
| Bluetooth Classic (serial port profile) | The Car Scanner vendor recommends it on Android: faster than BLE, more reliable than Wi-Fi, used by about 95% of its Android users. Drawback: some devices handle several simultaneous Bluetooth connections poorly, for example an adapter plus a phone link. https://www.carscanner.info/choosing-obdii-adapter/ | official vendor guidance |
| Bluetooth LE | No standard profile exists for ELM327 over BLE. OBDLink CX uses service `FFF0` with notify characteristic `FFF1` and write characteristic `FFF2`. A Vgate iCar Pro was reported with service `18F0` and characteristics `2AF0`/`2AF1`. Community code tries `FFF0`, `FFE0`, and `18F0`. The app must discover services and pick the notify and write characteristics by property. | official for OBDLink CX: https://support.obdlink.com/support/solutions/articles/43000746707-obdlink-cx-adapter-notes ; web for the others |
| BLE write sizing | Android default MTU is 23, which gives 20 usable bytes per write. Request a larger MTU, chunk writes, and wait for each write response. OBDLink CX allows bonding only in the first 5 minutes after power-on. | official: same OBDLink page |
| Wi-Fi | The adapter is an access point without internet, usually at `192.168.0.10` port `35000`; some adapters differ. While connected, the device has no working Wi-Fi internet. On a head unit that relies on a Wi-Fi hotspot for maps and music, this is a serious conflict. | official vendor guide: https://www.carscanner.info/wifi/ ; the conflict is an inference |
| USB | Car Scanner does not support USB adapters at all. For a head unit, one adapter seller suggests USB (OBDLink SX) because head-unit Bluetooth modules differ from phones. `usb-serial-for-android` covers FTDI, CH340/CH341, CP210x, PL2303, and CDC/ACM chips without root. | official: https://www.carscanner.info/choosing-obdii-adapter/ , https://github.com/mik3y/usb-serial-for-android ; web for the seller suggestion |

Head-unit specific Bluetooth problems reported by users [web]:

- Head units often ship a vendor Bluetooth stack with a fixed pairing PIN. Users had to change the head unit's PIN to `0000` or `1234` to pair an adapter, and one unit showed no PIN prompt at all. https://www.dasaita.com/community/forum/topic/66458/cannot-connect-to-obdlink-mx-bluetooth-device , https://forum.xda-developers.com/t/android-headunit-bluetooth-issue.3900311/post-85694177
- Typical adapter PINs are `1234`, `0000`, `7890`, or `1111`; adapters appear as "OBDII", "obd2", or a brand name. [official vendor guide: https://www.carscanner.info/en/android-bluetooth/]
- One vendor forum states that a specific head-unit model does not support the OBDLink MX+ at all. https://www.dasaita.com/community/forum/topic/66458/cannot-connect-to-obdlink-mx-bluetooth-device
- Some Joying units and some adapters do not work together. https://torque-bhp.com/community/main-forum/tp-on-joying-head-unit/

Android platform rules [official]:

- From Android 12, `BLUETOOTH_CONNECT` (talk to paired devices) and `BLUETOOTH_SCAN` (discover devices) are runtime permissions. `BLUETOOTH_SCAN` can carry the `neverForLocation` flag. Legacy `BLUETOOTH` and `BLUETOOTH_ADMIN` are capped at API 30; on Android 11 and lower a scan needs location permission. https://developer.android.com/develop/connectivity/bluetooth/bt-permissions
- From Android 14, a long-running connection service must declare foreground service type `connectedDevice` with the `FOREGROUND_SERVICE_CONNECTED_DEVICE` permission, and needs a granted Bluetooth runtime permission, a declared network-state permission, or a USB permission grant. https://developer.android.com/develop/background-work/services/fgs/service-types

### 3.3 Protocols

The ELM327 supports these vehicle protocols, selected by number [web: https://en.wikipedia.org/wiki/ELM327 ; protocol command set official: ELM327DSH p. 10]:

| No. | Protocol | Notes |
|---|---|---|
| 1 | SAE J1850 PWM, 41.6 kbit/s | Older Ford |
| 2 | SAE J1850 VPW, 10.4 kbit/s | Older GM |
| 3 | ISO 9141-2, 5-baud init, 10.4 kbit/s | Slow init, 2 to 3 seconds |
| 4 | ISO 14230-4 KWP, 5-baud init | Slow init |
| 5 | ISO 14230-4 KWP, fast init | |
| 6 | ISO 15765-4 CAN, 11-bit, 500 kbit/s | Most modern passenger cars |
| 7 | ISO 15765-4 CAN, 29-bit, 500 kbit/s | |
| 8 | ISO 15765-4 CAN, 11-bit, 250 kbit/s | |
| 9 | ISO 15765-4 CAN, 29-bit, 250 kbit/s | |
| A | SAE J1939, 250 kbit/s | Trucks and buses |

Relevant behavior [official: ELM327DSH pp. 29-30, 33]:

- `AT SP 0` starts an automatic protocol search on the first request; the adapter prints `SEARCHING...`. Most vehicles answer only with the ignition on.
- ISO 9141 and KWP need a bus initialization before the first request, and the link closes if there is no traffic for about 5 seconds. The adapter sends its own keep-alive message every 3 seconds (adjustable with `AT SW`).
- On CAN (11-bit), requests go to functional address `7DF`; ECUs answer from `7E8` to `7EF`, and each ECU can be addressed directly at `7E0` to `7E7`. [web: https://en.wikipedia.org/wiki/OBD-II_PIDs]
- Clones may support only some of these protocols (see 3.1 item 5). Which protocols a given clone drops is not documented anywhere found.

### 3.4 AT commands that matter

From the command summary of the v1.4b datasheet [official: ELM327DSH pp. 9-10, 27, 40, 62-63]:

| Command | Purpose | Note for the launcher |
|---|---|---|
| `AT Z` / `AT WS` / `AT D` | Full reset / warm start / defaults | The datasheet calls `AT WS` the quick software reset |
| `AT I`, `AT @1` | Version and device description | Display only; do not trust (see 3.1) |
| `AT E0`, `AT L0`, `AT S0`, `AT H0/H1` | Echo off, linefeeds off, spaces off, headers off/on | `AT S0` is missing on some clones; the parser must accept both spaced and unspaced hex |
| `AT SP h`, `AT SP 0`, `AT TP h`, `AT DP`, `AT DPN` | Set, auto-detect, try, and report the protocol | Store the detected protocol per vehicle to skip the search next time |
| `AT ST hh` | Response timeout, in units of 4 ms; default 200 ms | Missing on some clones |
| `AT AT0/1/2` | Adaptive timing off / on (default) / aggressive | Missing on some clones |
| `AT SH` | Set the request header (target ECU) | Needed for manufacturer-specific requests |
| `AT CRA`, `AT CF`, `AT CM` | CAN receive filter and mask | Reduce traffic and buffer overflow |
| `AT MA`, `AT MR`, `AT MT` | Passive bus monitoring | The adapter stays silent while monitoring; on most CAN buses the volume is too high for the 256-byte buffer |
| `AT RV` | Supply voltage measured at the adapter | Works with no ECU response; accuracy about 2% per the datasheet, one decimal place |
| `AT LP` | Enter low-power mode | Added in v1.4; clone support is unknown |
| `AT SW`, `AT WM` | Keep-alive interval and content for ISO/KWP | |
| `AT PP ...` | Programmable parameters stored in the adapter | Persistent writes to the adapter; missing on some clones |

Error and status strings the parser must handle [official: ELM327DSH pp. 72-73]: `?` (unknown command), `NO DATA` (no answer within the timeout, or the PID is not supported), `BUFFER FULL`, `BUS BUSY`, `BUS ERROR`, `CAN ERROR`, `DATA ERROR`, `<DATA ERROR`, `<RX ERROR`, `FB ERROR`, `ERRxx` (`ERR94` is a fatal CAN error that resets the adapter settings), `LV RESET` (supply brown-out, followed by a full reset), `ACT ALERT` and `LP ALERT` (about to enter low power), `STOPPED` (a character arrived while the adapter was busy), and `UNABLE TO CONNECT` (not seen on the pages read in this pass; unverified).

Two consequences from the datasheet:

- Sending a new command before the `>` prompt arrives interrupts the running one and produces `STOPPED`. The transport must be strictly one request at a time. [official: ELM327DSH pp. 40, 73]
- After `ERR94` or `LV RESET` the adapter is back at defaults (echo on, headers off). The connection layer must detect this and re-run the init sequence. [official: ELM327DSH p. 73]

### 3.5 Standard PIDs and manufacturer-specific data

Services defined by SAE J1979 [official: ELM327DSH p. 29]: 01 current data, 02 freeze frame, 03 stored trouble codes, 04 clear codes, 05 and 06 test results, 07 pending codes, 08 control, 09 vehicle information, 0A permanent codes.

Support discovery: service 01 PID `00` returns a 32-bit mask of supported PIDs `01` to `20`; PIDs `20`, `40`, `60`, `80`, `A0`, and `C0` continue the chain. PID `00` must be supported by every vehicle. Vehicles are not required to support any other given PID. [official: ELM327DSH p. 29; web: https://en.wikipedia.org/wiki/OBD-II_PIDs]

Standard PIDs relevant to a dash [web: https://en.wikipedia.org/wiki/OBD-II_PIDs; A and B are data bytes]:

| PID | Signal | Formula | Unit |
|---|---|---|---|
| 04 | Calculated engine load | 100/255 × A | % |
| 05 | Coolant temperature | A − 40 | °C |
| 06-09 | Short and long term fuel trim, banks 1 and 2 | 100/128 × A − 100 | % |
| 0B | Intake manifold absolute pressure | A | kPa |
| 0C | Engine speed | (256A + B)/4 | rpm |
| 0D | Vehicle speed | A | km/h |
| 0F | Intake air temperature | A − 40 | °C |
| 10 | Mass air flow | (256A + B)/100 | g/s |
| 11 | Throttle position | 100/255 × A | % |
| 2F | Fuel tank level | 100/255 × A | % |
| 33 | Barometric pressure | A | kPa |
| 42 | Control module voltage | (256A + B)/1000 | V |
| 46 | Ambient air temperature | A − 40 | °C |
| 5C | Engine oil temperature | A − 40 | °C |
| 5E | Engine fuel rate | (256A + B)/20 | L/h |
| 70 | Boost pressure control | multi-byte, see source | kPa |
| 78, 79 | Exhaust gas temperature, banks 1 and 2 | (256A + B)/10 − 40 per sensor | °C |
| 7C | Diesel particulate filter temperature | (256A + B)/10 − 40 | °C |
| A4 | Transmission actual gear | see source | ratio |
| A6 | Odometer | 32-bit value / 10 | km |

The same source lists DPF differential pressure (7A, 7B) and turbocharger PIDs (6F, 74-76) with byte counts only, without formulas.

Manufacturer-specific data [web]:

- DPF soot mass, regeneration status, distance since regeneration, oil ash, and gearbox temperatures are read with service 22 plus a 2-byte identifier, sent to a specific ECU header (engine on `7E0`, gearbox on `7E1`). https://www.t6forum.com/threads/vw-t6-custom-pid-codes-for-dpf.33964/
- The identifiers differ between engine variants of the same model. In that thread, the identifier that worked on a 2016 engine returned nothing on a 2018 engine, and users found a different identifier for it. The unit of one value was never confirmed. Same URL.
- A vehicle diagnostic vendor publishes rough soot bands for one manufacturer group (below 10 g good, 10-15 g acceptable, 15-20 g high, above 20 g regeneration or cleaning needed). These bands are vendor guidance for that group only. https://support.obdeleven.com/en/articles/14046574-how-to-perform-dpf-regeneration [official for that vendor]
- Torque exposes these as user-defined "extended PIDs" with an equation field; Car Scanner ships per-brand "connection profiles" that enable such sensors without user input, and also allows custom PIDs. [official: https://wiki.torque-bhp.com/view/PluginDocumentation , https://apps.apple.com/us/app/car-scanner-elm-obd2/id1259933623]
- Clone impact: the 2-byte request truncation in 3.1 item 4 breaks every service 22 request, so manufacturer data is exactly what the worst clones cannot read.

### 3.6 Polling rate, bus load, and multiple PIDs per request

1. The adapter waits up to the `AT ST` timeout (default 200 ms) for the first reply and then the same timeout again for further replies. With a 50 ms ECU response this gives about 4 requests per second. Adaptive timing (on by default) shortens the wait; the datasheet's worked example reaches about 6 requests per second. [official: ELM327DSH p. 61]
2. Appending one hex digit with the expected number of responses (for example `01 05 1`) makes the adapter return as soon as that many replies arrived. The datasheet's example goes from 6 to 10-12 requests per second. If the digit is too small, some protocols resend and cause bus congestion, so the count must be learned per PID first. [official: ELM327DSH pp. 30, 61]
3. Older J1850 vehicles (pre-2002 revision of J1979) may not tolerate requests more often than every 100 ms. [official: ELM327DSH p. 30]
4. Car Scanner's vendor states that reads are sequential, uses 100 ms per parameter as its example (4 parameters, about 400 ms per cycle), and says that mixing parameters from several ECUs is slower because the adapter is reconfigured before each request. It offers an "optimize requests" option for CAN vehicles that is claimed to speed up multi-parameter reads "up to 6 times". [official vendor guidance: https://www.carscanner.info/2018/08/]
5. The same page gives `AT ST` examples: one car was fastest at `ATST 16` with occasional lost packets and stable at `ATST 32`; a cheap adapter was not stable even at `ATST 64`; some older vehicles need `96`. Changes apply only after reconnecting. [official vendor guidance: same URL]
6. Requesting several PIDs in one message: forum users disagree. One states CAN allows up to 6 PIDs per request, another that the standard does not allow it, and a Stack Overflow answer says it does not work on clones. The v1.4b datasheet read in this pass has no section on it; a later datasheet revision lists a section titled "Multiple PID Requests" in its contents, which was not read. Car Scanner's "up to 6 times" claim is consistent with a 6-PID request, but the vendor does not say how it works. [web: https://torque-bhp.com/community/main-forum/can-multi-pid-request/ ; mechanism unverified]
7. Reported real-world rates [web, forum claims, different cars and apps]: about 20 PIDs per second on cheap ELM327 adapters and 47 on an OBDLink over Bluetooth; 30-40 Hz total on one CAN car with a clone; about 50 Hz total on an OBDLink MX+ across 4 PIDs; 5-6 Hz maximum on a non-CAN car regardless of adapter. https://scithings.id.au/OBD_rate.pdf , https://racechrono.com/forum/discussion/comment/12179/ , https://racechrono.com/forum/discussion/2531/possible-mistake-in-the-support-guide-for-obd-ii-adapters-obdlink-mx-and-obdlink-cx
8. Some apps interpolate values to look smoother than the real refresh rate. [web: RaceChrono forum, same URL as above]
9. Bus load: no source quantified the load that polling adds to a vehicle CAN bus. The documented harm comes from defective adapters that flood the bus (3.1 item 5) and from wrong response counts causing resends (item 2).

Planning figures that follow from this [inference, to be replaced by measurements]: with a clone on a CAN car, assume 10 to 20 single-PID requests per second in total, shared by all visible widgets; with a non-CAN car, assume 5. A home screen with 6 live values on a clone therefore refreshes each value 2 to 3 times per second at best if all are polled equally.

### 3.7 Connection recovery, sleep, and wake

1. Genuine ELM327 v1.4 and later has a low-power mode with three entry paths: the `AT LP` command, no serial input for 5 or 20 minutes (if enabled in programmable parameter `0E`), or an ignition-sense pin going low. It wakes on serial input or ignition, then performs a warm start, so all settings return to defaults. [official: ELM327DSH pp. 62-63]
2. STN-based adapters (OBDLink) have configurable sleep triggers (serial inactivity, external input, supply voltage level, command) and wake triggers. By default all sleep triggers are off in the bare chip; finished adapters ship their own configuration. [official: https://www.scantool.net/scantool/downloads/79/stn11xx-powersave.pdf, read as a search summary]
3. An OBDLink MX+ is reported to sleep after 10 minutes without Bluetooth or CAN activity and draw 1-2 mA asleep, but only if the app disconnects. Owners report that a connected app kept the adapter and the car awake, and they had to disconnect the app for a clean shutdown. [web: https://www.macheforum.com/site/goto/post?id=852570]
4. Sleep current of Bluetooth adapters is reported from 1 mA to more than 20 mA. A competitor's adapter is claimed by OBDLink to draw 19.3 mA asleep. Clone sleep behavior is not documented. [web: https://www.priuschat.com/goto/post?id=2053740 ; vendor marketing: https://www.obdlink.com/mxp/vs-bluedriver]
5. Some vehicles cut power to the OBD port shortly after ignition off; others keep it live. [web: https://forums.anandtech.com/threads/bluetooth-odbii-dongle-question.2362794/]
6. The supply voltage reading (`AT RV`) needs no ECU and no ignition, so it works as an engine-off battery reading and as an "engine running" hint. The STN power-save documentation shows an example voltage sleep threshold of 13.0 V held for 600 s, which uses the same idea. [official: ELM327DSH p. 27; STN summary as item 2]
7. Head units have their own sleep and fast-boot behavior that kills Bluetooth links; no source in this pass documents how adapter links behave across a head-unit sleep cycle. [unverified]

### 3.8 Which signals are useful on a dash

No source ranks signals by usefulness; the table below combines availability evidence from 3.5 with what users in the cited forums actually set up. The usefulness column is the researcher's reading, not a sourced fact.

| Signal | Source | Availability | Why users want it |
|---|---|---|---|
| Battery or system voltage | `AT RV` (adapter) or PID 42 | Always available through `AT RV` | Charging check, weak-battery warning, works with engine off |
| Coolant temperature | PID 05 | Near universal on OBD2 vehicles | Many modern clusters have no real gauge; overheat warning |
| Engine speed, vehicle speed | PID 0C, 0D | Near universal | Speed is a cross-check against GPS; rpm for vehicles without a tachometer |
| Intake air and ambient temperature | PID 0F, 46 | Common; 46 less so | Outside temperature on units with no sensor |
| Engine load, throttle | PID 04, 11 | Common | Driving-efficiency feedback |
| Boost | PID 0B minus PID 33 (or a fixed baseline) | 0B common on turbo engines | Turbo health; formula and baseline handling need a spec |
| Fuel level | PID 2F | Vehicle dependent; often missing | Range estimate |
| Engine oil temperature | PID 5C | Often missing; frequently manufacturer-specific | Warm-up before load, towing |
| Fuel consumption | PID 5E, or computed from MAF and speed | 5E often missing; MAF method is for petrol | Trip computer |
| Fuel trims | PID 06-09 | Common on petrol | Diagnostic value, not a glance value; belongs on a detail page |
| DPF soot, regeneration status, distance since regeneration | Service 22, per engine | Manufacturer and engine specific | Avoid switching off mid-regeneration; the top diesel request in the forums cited |
| DPF temperature, exhaust gas temperature | PID 7C, 78 | Vehicle dependent | Indirect regeneration indicator |
| Gearbox temperature | Service 22, gearbox ECU | Manufacturer specific | Towing, automatic gearboxes |
| Trouble code count and check-engine state | Service 01 PID 01, service 03 | Universal | "Is it safe to keep driving" |

Fuel consumption caveats [web]: the mass-air-flow method assumes a stoichiometric mixture and does not work for diesel engines, which run lean; diesel needs lambda or injector data that many vehicles do not expose through standard PIDs. https://www.geotab.com/blog/dude-wheres-fuel/ , https://wiki.52north.org/bin/view/Projects/DieselConsumptionCalculation . No source gave the share of vehicles that support PID 5E.

### 3.9 How Torque and Car Scanner present data

Car Scanner ELM OBD2 [official: https://apps.apple.com/us/app/car-scanner-elm-obd2/id1259933623 , https://www.carscanner.info/]:

- User-built dashboards with gauges and charts, and a dashboard builder that works in demo mode with no car connected.
- Per-brand connection profiles that unlock extra sensors, plus custom extended PIDs.
- An "all sensors" screen, trouble codes with descriptions, freeze frame, service 06 results, and emissions readiness.
- Trip computer and fuel statistics, acceleration timing, and a mirrored head-up mode.
- Coding and service functions for some vehicle platforms, which write to the vehicle.
- Free with a one-time purchase or subscription.
- User complaints in one forum: an update broke custom sensors, built-in sensors had no value formatting, and export formats were limited. [web: https://www.t6forum.com/threads/vw-t6-custom-pid-codes-for-dpf.33964/]

Torque Pro [official: https://wiki.torque-bhp.com/view/PluginDocumentation ; web for the rest]:

- Themed dashboards made of dials; a wiki page documents dial types. Real-time gauges, trouble codes, logging, GPS-based timing, and horsepower estimates are reported by reviews. [web: https://pocketables.com/2015/11/torque-pro-obd-2-reader-review.html]
- Alarms on a minimum or maximum value of a PID or an equation, broadcast to other apps as an intent with the alarm name, type, current value, trigger value, and unit. [official]
- Plugin interface: plugins bind to an AIDL service (`ITorqueService`); Torque broadcasts connect, disconnect, launch, and quit events. PIDs are identified by numeric IDs, with Torque-internal ranges for computed values such as boost, voltage, and consumption. [official]
- A third-party project shows Torque values on a car display through that plugin interface, which shows the interface is usable as a data source for other UIs. [web: https://github.imc.re/agronick/aa-torque]
- The vendor's feature list (Play listing and home page) could not be read in this pass.

AndrOBD (open source) [official: https://github.com/fr3ts0n/AndrOBD , https://github.com/fr3ts0n/AndrOBD-Plugin]: Bluetooth, BLE, USB, and Wi-Fi; fault codes, live data, freeze frames, dashboard, head-up display, charts, CSV export, day and night view, custom PIDs and conversions; a plugin framework with sample plugins for MQTT publishing, CSV logging, GPS, and accelerometer data. The plugin design page could not be read.

Patterns common to all three: (a) the user picks signals from a list filtered by what the vehicle supports; (b) custom or manufacturer PIDs are an expert feature with an equation editor; (c) dashboards are user-arranged; (d) alarms on thresholds exist in Torque; (e) all are separate apps, none is a launcher home screen.

### 3.10 Open-source libraries and licenses

| Library | Language | License | State | Fit |
|---|---|---|---|---|
| `eltonvs/kotlin-obd-api` https://github.com/eltonvs/kotlin-obd-api | Kotlin | Apache-2.0 | Active: commits in July and November 2026, latest version 1.4.1, 240 stars, 8 open issues | Suspend-function API over any `InputStream`/`OutputStream` pair, one command at a time behind a mutex, custom commands by subclassing. Command list is limited (no oil temperature or voltage seen in the summary read). |
| `pires/obd-java-api` https://github.com/pires/obd-java-api | Java | Apache-2.0 | Archived in November 2017; the author states no further involvement; 628 stars | Blocking command classes. Unmaintained; usable only as a reference or fork. |
| `barnhill/AndroidOBD` https://github.com/barnhill/AndroidOBD | Kotlin/Java | MIT | 391 commits, version 1.9.0 in the readme, 84 stars; last commit date not confirmed | Init sequence helper and PID table with formulas; blocking stream API. |
| `fr3ts0n/AndrOBD` https://github.com/fr3ts0n/AndrOBD | Java | GPL-3.0 | 2.2k stars | Full app with the widest transport and protocol handling. GPL-3.0 means its code cannot be copied into a non-GPL launcher; usable as a behavior reference only. |
| `python-OBD` https://python-obd.readthedocs.io/en/latest/Async%20Connections/ | Python | Not confirmed in this pass | | Not usable on Android directly; its watch/unwatch model with a background loop and latest-value cache is a good design reference. |
| `mik3y/usb-serial-for-android` https://github.com/mik3y/usb-serial-for-android | Java | MIT | Version 3.12.0 | USB serial drivers without root, for USB adapters. |

All labels in this table are `official` (repository pages) except where a cell says otherwise. License files were read from repository pages, not from the license files themselves.

None of the Apache or MIT libraries provides: clone capability probing, a subscription scheduler with priorities, the response-count optimization, BLE transport, or reconnect logic. These would be the launcher plugin's own code whichever library is chosen. [inference from the API summaries above]

### 3.11 Safety and security

1. Service 04 (clear codes) erases stored codes, freeze frame data, oxygen sensor test data, and service 06 and 07 results; the vehicle may run poorly for a short time afterwards. The standard requires a scan tool to confirm with the user before sending it, and the adapter does not enforce that; the app must. Some vehicles accept it only with the engine off. [official: ELM327DSH p. 32]
2. Many ELM327 Bluetooth adapters have no PIN or a fixed PIN such as `1234` or `0000`, so anyone in radio range can pair and send commands. CVE-2019-12797 records this for a clone. [web: https://www.pentestpartners.com/security-blog/obdeleven-vulnerability ; official: https://nvd.nist.gov/vuln/detail/CVE-2019-12797]
3. Researchers stopped the engine of a moving car through a Bluetooth OBD dongle from a major supplier in 2017, by defeating its pairing and message filter. [web: https://hackaday.com/2017/04/14/obd-ii-dongle-attack-stopping-a-moving-car-via-bluetooth/]
4. The Car Scanner vendor warns that bad adapters are unreliable for coding and service functions, where corrupted data can cause serious harm. [official vendor guidance: https://www.carscanner.info/choosing-obdii-adapter/]
5. Reading services 01, 02, 03, 07, 09, and 0A does not change vehicle state. Service 04, service 08, manufacturer write and routine services, and adapter `AT PP` writes do. [official for the service list: ELM327DSH p. 29; the read/write classification of manufacturer services is unverified in this pass]

## 4. Feature ideas that matter to users

Each idea names the user benefit and the evidence it rests on. Effort is a rough size for the analyst (S, M, L), not a commitment.

1. **Read-only OBD data provider plugin (separate APK or process)**. Owns the adapter connection and publishes named signals; widgets never talk to the adapter. Why: the adapter accepts one request at a time (3.4), so one owner must schedule all requests; crash isolation keeps home alive (NFR-EXT-003, NFR-PERF-007). Effort: L.
2. **Subscription-driven polling with a shared budget**. Widgets subscribe to signals with a desired rate class (fast, normal, slow); the provider polls only signals that are currently visible and splits the measured request budget between them. Slow signals (coolant, fuel level, voltage, DPF) are polled every few seconds, fast ones (rpm, boost) every cycle. Why: 10-20 requests per second on a clone and 5 on old protocols (3.6) cannot feed every gauge at full rate. Effort: M.
3. **Supported-signal discovery, cached per vehicle**. Read the PID support masks once, store them with the detected protocol and VIN, and show only signals the car supports in the widget picker. Why: unsupported PIDs return `NO DATA` after a full timeout and waste the budget; Car Scanner and Torque both filter this way (3.5, 3.9). Effort: M.
4. **Adapter capability probe and plain-language adapter health**. At first connect, test the commands in 3.1 item 4 and classify the adapter: full, limited (no timing control, slower refresh), or cannot read manufacturer data (truncates long requests). Show one sentence to the user, not a hex log. Why: clones are the majority and the version string is meaningless; users otherwise blame the launcher. Effort: M.
5. **Guided adapter setup that fits head units**. A setup flow that lists paired devices, recognizes typical adapter names, suggests the common PINs, supports Bluetooth Classic first, then USB, BLE, and Wi-Fi, and warns that a Wi-Fi adapter takes over the unit's Wi-Fi. Why: pairing is the most reported failure on head units (3.2). Effort: M.
6. **Automatic connect and silent reconnect**. Connect when the unit wakes, retry with backoff, re-run the init sequence after `LV RESET`, `ERR94`, or a warm start, and reuse the stored protocol instead of searching. Widgets show the last value dimmed with its age, then a placeholder, never an error dialog. Why: adapters reset and sleep (3.4, 3.7); a launcher must not interrupt driving. Effort: M.
7. **Stale-data honesty**. Every value carries a timestamp and a quality state (live, stale, unsupported, adapter offline). No interpolation that invents values. Why: users trust a gauge only if it shows when it is not live; some apps interpolate (3.6 item 8). Effort: S.
8. **Battery voltage widget that works with the engine off**. Uses the adapter's own voltage reading, with a charging and low-battery indication. Why: available on every adapter with no ECU traffic (3.4, 3.7); useful in vehicles that sit unused or run accessories. Effort: S.
9. **Core gauge set from standard PIDs**: coolant temperature, voltage, boost (manifold minus barometric pressure), intake and ambient temperature, engine load, fuel level where supported, oil temperature where supported. Why: these are the standard signals with the best availability (3.8). Effort: M.
10. **Threshold alerts**. User-set minimum and maximum per signal (for example coolant above a limit, voltage below a limit) with a glanceable visual alert and an optional sound. Why: Torque's alarm feature (3.9); it turns passive gauges into a safety function. Effort: M.
11. **Diesel particulate filter widget through vehicle profiles**. Soot load, regeneration active, distance since last regeneration, shown as one clear state ("regenerating, keep driving"). Requires per-engine profile files with service 22 identifiers and formulas, user-importable and community-maintainable. Why: the most requested diesel signal in the forums read, and not available from standard PIDs (3.5). Effort: L, mostly in profile data and validation.
12. **Custom PID definitions as data files, not UI**. A documented profile format (header, request, formula, unit, range, expected response count) that power users edit or import, including a path to import existing community PID lists. Why: Torque and Car Scanner both rely on this; identifiers differ per engine, so a fixed built-in list cannot cover vehicles (3.5). Effort: M.
13. **Trip computer**. Distance, time, average speed, and fuel used where the vehicle provides fuel rate or a valid air-flow method; clearly marked "estimate" or hidden when the vehicle cannot support it (diesel without fuel rate). Why: Car Scanner's trip statistics (3.9) and the diesel accuracy problem (3.8). Effort: M.
14. **Check-engine indicator with code list**. A small status that shows the number of stored codes and opens a list with descriptions. Read only. Why: "is it safe to keep driving" is the stated top use in Car Scanner's own description (3.9). Effort: M.
15. **Clean shutdown**. Stop polling and close the link when the head unit goes to sleep or the engine stops (voltage drop or rpm zero for a set time), and send the adapter to low power if it supports it. Why: a connected app keeps the adapter and the car awake and can drain the battery (3.7). Effort: S to M.
16. **Demo data source**. A simulated provider with the same contract, so widgets can be arranged and tested without a car. Why: Car Scanner's demo-mode dashboard builder (3.9); also needed for CI and for the plugin SDK sample (NFR-EXT-007). Effort: S.
17. **Performance-level awareness**. The provider reports its measured request rate; the Low level caps the number of live gauges and their refresh rate. Why: links OBD cost to the Low/Medium/High setting without per-feature toggles. Effort: S.

### 4.1 Shape of the data-provider plugin (input for the architect)

These points follow from the findings; they are a proposal, not a decision.

- **One connection owner.** The ELM327 is a single half-duplex command channel (3.4). The provider is the only component that opens the adapter. Other apps that want the same adapter (Torque, Car Scanner) will conflict; the provider needs a "release adapter" action.
- **Signals, not PIDs, in the contract.** Widgets ask for a signal ID such as `engine.coolant_temp` with unit and range metadata. The same signal can later come from a CAN bus plugin or a vendor head-unit service without changing any widget. Torque's plugin API exposes numeric PID IDs instead (3.9), which ties plugins to OBD.
- **Push with a latest-value cache.** The provider keeps the last value per signal and pushes changes in coarse batches (for example at most 5 to 10 batches per second), not one IPC call per value. This matches ADR-0001's note to keep plugin calls coarse, and the python-OBD watch model (3.10). A widget that binds late reads the cache immediately, so home never waits (NFR-PERF-007, NFR-PERF-009).
- **Capability query.** `listSignals()` returns supported signals with unit, range, expected refresh class, and source. Unsupported signals are absent rather than failing later.
- **Connection state as a signal.** States: disconnected, connecting, searching protocol, connected, ignition off, adapter limited, error with reason. Widgets render states uniformly.
- **Read-only by default, enforced in the provider.** The transport layer accepts only an allow-list of service bytes (01, 02, 03, 07, 09, 0A, and 22 for profile-declared identifiers) and a fixed set of `AT` commands. Clearing codes (service 04) would be a separate, explicitly confirmed action with its own permission, if it is offered at all (3.11 item 1). No raw pass-through API for third-party plugins.
- **Permission gate.** Vehicle data is granted per plugin (NFR-EXT-004). Location-like sensitivity applies: VIN, speed, and trip data identify the vehicle and its use.
- **Android service form.** A foreground service of type `connectedDevice` with the Bluetooth runtime permissions (3.2). If the provider is a separate APK, it holds these permissions, not the launcher.
- **Profiles as data.** Vehicle profiles (manufacturer identifiers, headers, formulas, response counts) are files the provider loads, versioned separately from code.

## 5. Pain points (what users of existing solutions struggle with)

1. Buying a working adapter is a lottery; most cheap adapters are defective in ways that only show up later (frozen links, missing data, no manufacturer data). [official vendor guidance and web, 3.1]
2. Pairing on head units fails because of fixed PINs and vendor Bluetooth stacks. [web, 3.2]
3. Refresh is slow and uneven when many gauges are shown, and tuning it means editing timeout values by trial and error with a reconnect after each change. [official vendor guidance, 3.6]
4. The signals diesel owners want most (soot load, regeneration) require hunting forum posts for identifiers that may not match their engine. [web, 3.5]
5. Custom PID setups break on app updates and are tedious to enter through a UI. [web, 3.9]
6. Leaving the adapter plugged in can drain the battery, and a connected app can keep the car awake. [web, 3.7]
7. Wi-Fi adapters take away the device's internet connection. [official vendor guide and web, 3.2]
8. Fuel consumption figures are wrong or missing on diesel engines. [web, 3.8]
9. OBD apps are separate full-screen apps; getting two or three values onto the home screen requires another app or a plugin chain. [inference from 3.9; no launcher-integrated OBD source was reviewed in this pass]

## 6. Risks

1. **Adapter variance.** The supported behavior differs per clone and cannot be known without probing. A design that needs `AT ST`, `AT AT`, `AT S0`, or long requests will fail on a share of user hardware.
2. **Vehicle harm from defective adapters.** The Car Scanner vendor reports junk traffic from bad adapters causing rough engine running. The launcher cannot prevent this, but it will be blamed. A visible adapter-quality verdict and a fast "disconnect OBD" control reduce the exposure.
3. **Battery drain.** Polling with the engine off, or never releasing the link, can keep vehicle modules and the adapter awake. Shutdown rules need a test on real vehicles.
4. **Wrong response-count optimization.** Using the expected-responses digit with a wrong count causes resends and congestion on some protocols. It must be learned per vehicle and disabled on any anomaly.
5. **Write access.** Any path that can send service 04, service 08, manufacturer routines, or adapter parameter writes is a safety and liability risk. An open raw-command API to third-party plugins would expose it.
6. **Radio security.** Fixed-PIN adapters accept connections from anyone nearby. The launcher does not create this risk but should not hide it; the setup flow can state it.
7. **Manufacturer profile correctness.** Identifiers and formulas from forums are unverified and engine-specific. A wrong formula shows a wrong soot value and may lead to a wrong decision by the driver. Profiles need a provenance and "verified on" field.
8. **Licensing.** AndrOBD and its plugin samples are GPL-3.0; copying code from them into a non-GPL product is not permitted. `pires/obd-java-api` is Apache-2.0 but abandoned.
9. **Head-unit Bluetooth contention.** The same radio carries hands-free calls and music. One vendor notes multi-connection problems on some devices; audio stutter caused by OBD polling would damage the core product experience. Not measured.
10. **Performance budget.** A continuous foreground service with a 10-20 Hz I/O loop and IPC to widgets must fit NFR-PERF-005 and NFR-PERF-006 on 1 GB units. Idle CPU "about 0%" cannot hold while polling; the budget needs an explicit OBD-active figure.
11. **Privacy.** VIN, speed, and trip logs are personal data once stored or shared with plugins.
12. **Conflict with other OBD apps.** Only one app can hold the adapter. Users who also run Torque or Car Scanner will see one of them fail to connect.

## 7. Gaps

No source found, or not verified, in this pass:

1. The rules for requesting several PIDs in one CAN message (count limit, response format, adapter and ECU support). The later ELM327 datasheet section on it was not read; forum claims conflict.
2. Any quantified figure for the bus load that OBD polling adds, or evidence that a correct adapter at normal polling rates disturbs a vehicle.
3. Sleep behavior and sleep current of clone adapters, and whether clones implement `AT LP`.
4. Which vehicles keep the OBD port powered with the ignition off, and how long polling keeps their modules awake.
5. How adapter links behave across head-unit sleep, fast boot, and wake on the target unit families. Needs a hands-on test.
6. Bluetooth Classic serial behavior on the target head units (socket creation failures, fallbacks, coexistence with hands-free audio). A planned search was not run because the search budget ran out.
7. A sourced statement on the effect of service 04 on emissions readiness monitors and inspections beyond the datasheet's list. Planned search not run.
8. User reports of warning lights or limp mode caused by polling. Planned search not run.
9. The vendor feature lists for Torque Pro and Car Scanner on Google Play (pages returned no content) and the Torque home page (HTTP 500). The `ITorqueService` method list was not read.
10. The AndrOBD plugin framework design (discovery, data format, permissions). The wiki page returned no content.
11. Share of vehicles supporting PID 5C (oil temperature), 5E (fuel rate), 2F (fuel level), A6 (odometer), and 7C (DPF temperature). No dataset found.
12. A trustworthy, licensed database of manufacturer-specific identifiers. Only forum threads were found.
13. Formulas for boost control (PID 70), DPF differential pressure (7A, 7B), and turbocharger PIDs. The encyclopedia table gives byte counts only.
14. The exact fuel consumption formula from mass air flow and its error on petrol engines. Stated in sources only as "assumes stoichiometric mixture".
15. Whether any existing car launcher already integrates OBD on the home screen, and how. Not researched in this pass.
16. The license of python-OBD and the last commit date of `barnhill/AndroidOBD`.
17. Whether head-unit vendor firmware exposes vehicle data that overlaps OBD (for example through a CAN decoder box). This belongs to the CAN bus research topic.
18. StradaOS: not researched in this pass; no claim is made about it.

## 8. Verified behaviors and open questions

Verified from primary sources in this pass:

- The ELM327 is a one-request-at-a-time text interface; input during a request aborts it (`STOPPED`).
- Default response timeout is 200 ms; adaptive timing is on by default; the expected-response-count digit removes the trailing wait.
- Service 04 erases codes, freeze frames, and test results, and the confirmation duty lies with the app.
- Genuine v1.4+ chips have a low-power mode and wake with a warm start that resets settings.
- `AT RV` reads supply voltage without any ECU.
- ISO 9141 and KWP links need initialization and keep-alive traffic.
- No genuine ELM327 has been produced since 2022; Elm never released v1.5.
- Android 12+ needs `BLUETOOTH_CONNECT` and `BLUETOOTH_SCAN` at runtime; Android 14+ needs foreground service type `connectedDevice`.
- OBDLink CX BLE uses service `FFF0` with `FFF1` notify and `FFF2` write; Android default MTU gives 20-byte writes.
- `kotlin-obd-api` is Apache-2.0 and maintained in 2026; `obd-java-api` is Apache-2.0 and archived since 2017; AndrOBD is GPL-3.0; `usb-serial-for-android` is MIT.

Open questions for the analyst and architect:

1. Is OBD in the first release as a built-in provider, or only the provider contract plus the demo source?
2. Which adapter and transport does the user own, and which head unit? A hands-on pairing and refresh-rate test would replace most planning figures in 3.6.
3. Which vehicle and engine are the first target? This decides whether a DPF profile is needed and whether its identifiers can be verified.
4. Is clearing trouble codes in scope at all, or is the provider strictly read-only?
5. Should the launcher coexist with Torque or Car Scanner by reading from Torque's plugin interface as an alternative source?
6. What is the OBD-active CPU and memory budget on the weakest unit?

Next owner: analyst — turn section 4 into catalog rows and decide scope; architect to review section 4.1 against ADR-0001.
