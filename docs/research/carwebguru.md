# CarWebGuru Car Launcher: research pass

Date: 2026-11-30. Owner: researcher. Subject: CarWebGuru Car Launcher, package `com.softartstudio.carwebguru`, developer SoftArtStudio, site carwebguru.ru.

## Question

What does CarWebGuru (CWG) actually offer: complete feature list, widget/skin/theme system and file formats, scripting or plugin ability, OBD2 and sensor widgets, free versus Pro, update history, and what real users praise and complain about? What makes it powerful and what is clumsy?

## Method

- Opened the vendor site and its help, FAQ, Pro, purchase, download, and changelog pages.
- Opened the RuStore listing and its review page (30 of 45 reviews were shown).
- Opened the vendor's public GitHub organization and read the Plugins SDK source through summarising fetches of the raw files.
- Opened three review articles from two blogs (two articles from one German blog, one from a Spanish blog) and one Russian roundup.
- Opened one APK mirror listing for version dates.
- Ran general web searches for forum opinions.

Evidence labels used below:

- `official`: vendor site, vendor store listing text, or vendor source code.
- `web`: a blog, store review, or mirror page that was opened and read.
- `unverified`: a search-engine summary of a page that could not be opened, or a claim with no confirmable source.
- `hands-on`: none. No device test exists for this app in this project.

Limits of this pass:

- Google Play returned no usable content (title only). Play rating, install count, and Play reviews are not sourced here.
- The 4PDA thread, the XDA thread, AppBrain, and two car-forum threads returned HTTP 403 or a paywall redirect. Anything from them is a search snippet only.
- The session's web search budget ran out before a planned search for Play Store review text. No workaround was used.
- All vendor pages are in Russian. Content was read through machine translation and is paraphrased here.
- The FAQ page is stale (it describes version 3.2.5). Where it conflicts with newer pages, the newer page is preferred and the conflict is recorded.

## Findings

### 1. Identity, distribution, and current version

| Finding | Label | Source |
|---|---|---|
| Developer is SoftArtStudio. Support runs through email and Telegram groups. | official | https://www.rustore.ru/catalog/app/com.softartstudio.carwebguru |
| Distributed through Google Play, RuStore, a direct zip of the APK from the vendor site, and the 4PDA forum. | official | https://carwebguru.ru/download/ |
| Two APK variants exist. The "F" build adds `MANAGE_EXTERNAL_STORAGE`, which Android 11 to 14 needs for the file manager, theme import/export, car image replacement, and icon generation. On Android 10 or lower any build works. | official | https://carwebguru.ru/download/ |
| A separate build targets factory head units in Chery-group cars (the page lists Exceed, Omoda, Jaecoo, Jetour, Chery). It adds metadata for moving the app between screens and registering as a home app. | official | https://carwebguru.ru/download/ |
| RuStore: version 3.7.0 R5 dated 2026-11-06, 29.3 MB, minimum Android 5, 50,000+ downloads, rating 4.5 from 140 ratings, 45 written reviews. | web | https://www.rustore.ru/catalog/app/com.softartstudio.carwebguru |
| A mirror lists 3.7.1 R1 dated 2026-11-27 at 43.5 MB, 3.7.0 R5 on 2026-11-07, 3.7.0 R4 on 2026-11-04. | web | https://apkpure.com/carwebguru-car-launcher/com.softartstudio.carwebguru |
| The vendor download page says 3.7.0 is live on both stores and 3.7.1 is waiting for store moderation. | official | https://carwebguru.ru/download/ |
| Minimum Android is stated as 5 on RuStore and as 4.4 (6 recommended) on the purchase page. The two pages disagree. | official | https://carwebguru.ru/payment-delivery/ |
| The app runs either as the home app (starts at boot and on the Home button) or as a normal app started on demand. No root needed. | official | https://www.rustore.ru/catalog/app/com.softartstudio.carwebguru |
| Google Play rating, install count, and review text. | No source found | Page did not load |

### 2. Feature list

Core launcher and layout:

- Multiple home screens ("windows"), each with its own theme. Thumbnails of all windows sit in the Tools screen; long-press a thumbnail to delete, "+" to add. More than 6 windows is a setting. `official` https://carwebguru.ru/help/faq/ and https://carwebguru.ru/download/history/
- Tools screen opened by swiping up from the bottom or by the logo button. It holds utilities, settings, help, window management, and theme install. `official` https://carwebguru.ru/help/faq/
- Long-press on any button opens a menu to change its action, label, or icon, or to delete it. `official` https://carwebguru.ru/help/faq/
- A blog reviewer counted more than 100 assignable button functions. `web` https://www.googlewatchblog.de/2024/02/android-auto-alternativer-launcher-webguru/
- Horizontal and vertical ("Tesla-style") screens. Version 3 supports vertical fully; version 2 supported only a few themes. `official` https://carwebguru.ru/help/faq/
- Split-screen support, dependent on the head-unit manufacturer. `official` https://carwebguru.ru/help/faq/
- Status bar hide and full-screen mode without reboot (since 3.5.2). Some vertical units refuse to hide the bar. `official` https://carwebguru.ru/download/history/
- App list with autostart management (Tools > Apps, long-press). An "Explore" option exposes hidden modules of bundled head-unit apps so shortcuts can be made to them; hidden apps on Ownice C500 and Junsun units are shown in their own group. `official` https://carwebguru.ru/help/faq/ and https://carwebguru.ru/download/history/
- CWGo floating button (since 3.4.7). In 3.7.0 it shows play status and can close the window or open CWG. `official` https://carwebguru.ru/download/history/ and https://carwebguru.ru/download/
- PIN screen lock (since 3.4.8). `official` https://carwebguru.ru/download/history/
- In-app language switch (3.7.0). `official` https://carwebguru.ru/download/
- Setup wizard after install, and built-in interactive lessons for the Tools window and several themes (3.4.x). `official` https://carwebguru.ru/download/history/
- Tools window shows warning icons when permissions are missing (3.6.5 R4). `official` https://carwebguru.ru/download/history/
- "Remove background restrictions" button to stop key processes from being put to sleep (3.7.0). `official` https://carwebguru.ru/download/
- "Restart CWG" widget. `official` https://carwebguru.ru/download/

Media:

- Built-in music player (mp3, ogg, flac, m4a), with track history and random mode. `official` https://www.rustore.ru/catalog/app/com.softartstudio.carwebguru
- Control of external players: long-press Play/Pause to choose the player. Only players that implement standard Android media controls appear. Since 3.6.3 external players also provide playback time, seeking, artist, album, track, and cover. `official` https://carwebguru.ru/help/faq/ and https://carwebguru.ru/download/history/
- Poweramp and Spotify need notification access plus a setting inside each player. `official` https://carwebguru.ru/help/faq/
- Music visualizer. It needs the record-audio permission. On some units the audio is not available to it (radio through the MCU), and it then shows random values. `official` https://carwebguru.ru/help/faq/
- Volume that follows driving speed. `web` https://www.googlewatchblog.de/2024/02/android-auto-alternativer-launcher-webguru/
- Steering-wheel button diagnostics and a compatibility check for volume control (Tools > Compatibility check). `official` https://carwebguru.ru/help/faq/

Location and trips:

- GPS speedometer; the location API can be switched between Location and Fused when speed fails. `official` https://carwebguru.ru/help/faq/
- Automatic trip counter with no manual start. A stop of 10 minutes splits trips; the split time became a setting in 3.4.x. Shows start time, distance, duration, arrival time, and stationary time. `official` https://carwebguru.ru/help/automatic-trip-counter/
- Trip calendar, trip map with stops and speed, bad-point filtering, database optimization menu. `official` https://carwebguru.ru/download/
- Export of tracks to KML and GPX (since 3.6.3). `official` https://carwebguru.ru/download/history/
- Online GPS monitoring with real-time tracking (3.6.4). `official` https://carwebguru.ru/download/history/
- Manual counter, parking timer, movement timer. `official` https://carwebguru.ru/help/automatic-trip-counter/
- Navigation hint widget. It reads turn guidance from the navigator's notification. Google Maps, Yandex Maps, and Yandex Navigator work automatically; other navigators are picked in Tools > Notification service. A configurator lets the user choose which icon and text to take when the default parsing is wrong (3.5.5). Needs notification access and Android 6+. `official` https://carwebguru.ru/help/faq/ and https://carwebguru.ru/download/history/
- Map widget; Pro adds traffic and more detail. `official` https://carwebguru.ru/pro-version/

Other tools:

- Built-in text-to-speech using the system synthesizer. `official` https://carwebguru.ru/
- Built-in file manager (free since 3.5.2), with detection of USB drives and a widget linking to connected disks. `official` https://carwebguru.ru/download/history/
- Clock, date, calendar, weather, internet-availability, Wi-Fi/3G/Bluetooth, brightness widgets. `official` https://carwebguru.ru/download/history/
- Universal backup of all data, themes, and cars to one `.cwg` file (3.7.0). `official` https://carwebguru.ru/download/
- Optional in-app account that stores purchases and licenses and syncs them to the head unit without Google Play Services (3.5.8). `official` https://carwebguru.ru/download/history/

### 3. Widget system

- A theme defines fixed areas (slots). In "object setup" mode each free slot is shown as a green area. A tap on a slot opens the widget manager; a long-press deletes the widget. `official` https://carwebguru.ru/help/widgets-editor/
- A slot can hold an app shortcut, an information block, a graphic visualization, a player command, location data, date/time, or an Android system widget (AppWidget). `official` https://carwebguru.ru/help/widgets-editor/
- System widgets are supported but the vendor does not guarantee correct display. The vendor states the feature exists mainly for integration with other software and vehicle diagnostics. `official` https://carwebguru.ru/help/widgets-editor/
- "Multiwidgets" are compact widgets that cycle through modes on a single tap, for example speedometer, analog clock, car logo, album art. Variants: Multi Widget, Supercar, Album Art, Statistics. `official` https://carwebguru.ru/help/multiwidget-review-1/
- The main multiwidget of a theme is defined by that theme and cannot be moved to another theme. `official` https://carwebguru.ru/help/faq/
- Multiwidget 2.0 (3.6.4) adds an automatic mode that switches content by priority, plus animation. 3.7.0 adds Logo, Car, and 3/4 modes. `official` https://carwebguru.ru/download/history/ and https://carwebguru.ru/download/
- Gauges (since 3.5.5): large and small, with styles, colour zones for parameter ranges, explicit min/max/step, value rounding, and an option to hide the digital value. `official` https://carwebguru.ru/download/history/
- Parameter graph widget with timeline and range, Smart Widget, Art Music Image, Album player, Car + Navi, Animation widget. `official` https://carwebguru.ru/download/history/
- Car picture widgets (top, centre, rear) with user-replaceable images. `official` https://carwebguru.ru/download/history/
- TPMS widget: via Deelife and compatible sensors (3.5.9 R15); USB TPMS support under Tools > TPMS (3.7.1). `official` https://carwebguru.ru/download/history/ and https://carwebguru.ru/download/
- Radar (road camera) widget; needs EconTool 3.44 beta and ContraCam. `official` https://carwebguru.ru/download/history/
- Script-Widget (3.7.1): the changelog says only that a new script widget with visual settings was added. Language, capabilities, sandboxing, and documentation: no source found. A vendor site search for the term returned only that changelog line. `official` https://carwebguru.ru/download/

### 4. Theme and skin system, and file formats

- More than 40 themes per the RuStore text; the site shop lists 45 themes and 52 3D car models. Some themes are free, some paid. `official` https://www.rustore.ru/catalog/app/com.softartstudio.carwebguru and https://carwebguru.ru/
- Each paid theme has a demo mode for trial before purchase. `official` https://www.rustore.ru/catalog/app/com.softartstudio.carwebguru
- Theme prices seen on the shop: roughly 160 to 350 RUB each. 3D car models: 199 RUB each. `official` https://carwebguru.ru/
- Theme constructor: builds simple themes by placing areas, widgets, and images. Premium themes can be edited at the user's own risk. Themes can be exported and imported. `official` https://carwebguru.ru/help/faq/
- A new theme editor with multi-select, binding, copy, and paste arrived in 3.7.0 and is described as a Pro feature; the old editor can be restored in settings. 3.7.1 adds joystick control for elements. `official` https://carwebguru.ru/download/
- 3D themes and a "virtual garage" since 3.6.0 (choose a 3D car, colour, headlight colour, fog, glow, shadows, reflection). The Road 3D theme unlocks only after the device passes a compatibility test in the garage. 3.7.0 adds 3D and material quality settings. 3.7.1 adds a reworked compatibility test and a quick 3D scene switch that keeps widget settings. `official` https://carwebguru.ru/download/history/ and https://carwebguru.ru/download/
- Performance settings (timeout, screen refresh) appeared in 3.5.9, and "Interface / Dynamic elements" settings in 3.5.6. `official` https://carwebguru.ru/download/history/

File formats and folders actually documented:

| Item | Format | Label and source |
|---|---|---|
| Universal backup and exchange file | `.cwg` (all data, themes, cars; also import/export of cars and theme windows). Internal structure: no source found. | official, https://carwebguru.ru/download/ |
| Older window/theme export | `.desktop`, importable through the system "Open with" menu. Internal structure: no source found. | official, https://carwebguru.ru/download/ |
| Car images | PNG. Rear view 350x350 named `back_move.png` and `back_stop.png`. Front view 300x150 or 500x250 named `car_move.png` and `car_stop.png`. Folder `/CarWebGuru/cfg`. Restart needed. | official, https://carwebguru.ru/help/faq/ |
| Custom icons | PNG at 48, 96, or 120 px in `/CarWebGuru/icons/[folder]`. Each folder becomes a tab. One folder level only. | official, https://carwebguru.ru/help/faq/ |
| Logos | PNG 48 to 512 px in `/CarWebGuru/logo/`. | official, https://carwebguru.ru/help/faq/ |
| Backgrounds | JPG or PNG at the head unit's resolution; otherwise resized. Dynamic and music-based themes do not accept custom backgrounds. | official, https://carwebguru.ru/help/faq/ |
| Animations | PNG sprite files in `CarWebGuru/cfg/anim/loop` and `CarWebGuru/cfg/anim/shutter`. Settings are encoded in the file name between `c-` and `-c`: `loop`, `fsN` (frame size), `msN` (max cycles per minute), `psN` and `peN` (active zone in percent). Example: `Road-c-ms20-loop-ps10-pe70-c.png`. | official, https://carwebguru.ru/help/animation-setup/ |
| Animation authoring tool | A Windows program, CWG Animation Helper 1.0, builds the files from frames or a GIF. | official, https://carwebguru.ru/download/ |
| Trip export | KML and GPX. | official, https://carwebguru.ru/download/history/ |
| Trip storage | Internal database in version 3; yearly `.db` files in version 2. | official, https://carwebguru.ru/help/faq/ |

### 5. API, plugin SDK, and scripting

Broadcast API for automation:

- Media commands: broadcast action `in.carwebguru.media` with extra `cmd` set to a numeric code (1 play/pause, 2 play, 3 stop, 4 pause, 5 next, 6 previous, 7 random, 9 show current player, 14 volume up, 15 volume down, 16 mute, 17 unmute). `official` https://carwebguru.ru/help/carwebguru-api/
- Speech: broadcast action `in.carwebguru.tts` with extra `ds` holding the phrase. `{a|b|c}` picks one alternative at random. `official` https://carwebguru.ru/help/carwebguru-api/
- The page says the documentation is unfinished. Its link to a GitHub demo project (`CarWebGuru/cwg-api-demo`) returns 404. `official` https://carwebguru.ru/help/carwebguru-api/

Plugins SDK:

- Public repository `CarWebGuru/plugins-sdk`, Java, Apache-2.0, 21 commits, 2 stars, last updated 2024-09-26. The README is a short introduction only: plugins add widgets to CWG and supply their data (examples given: tire pressure, weather, coolant temperature). `official` https://github.com/CarWebGuru/plugins-sdk
- Third-party plugin support was introduced in 3.5.5 together with two plugin apps: OBD Console and EconTool. `official` https://carwebguru.ru/download/history/
- Mechanism, read from the SDK source through summarising fetches (not line-by-line verified): the plugin and the launcher exchange broadcast intents with action `CWG_PLUGINS_CLIENT`; commands go to package `com.softartstudio.carwebguru`. There is no bound service, AIDL, or content provider. `official` https://raw.githubusercontent.com/CarWebGuru/plugins-sdk/main/CWGPlugins/src/main/java/com/carwebguru/plugins/CWGPlugin.java
- The plugin receives commands through one callback: `onCommand(command, values, callback, extra, myself)`. `official` https://raw.githubusercontent.com/CarWebGuru/plugins-sdk/main/CWGPlugins/src/main/java/com/carwebguru/plugins/ICWGPlugin.java
- Data model, from the demo app: a plugin registers a group, then registers each widget with an id, value type (string, integer, float, boolean), min and max, units, a library icon code, a "bad range" rule (bad at start, bad at end, good in the middle), and a view type (auto, icon and text, icon only, text only). It then pushes values one at a time or as a batch. The demo batch runs every 200 ms. `official` https://raw.githubusercontent.com/CarWebGuru/plugins-sdk/main/app/src/main/java/com/carwebguru/demo/MainActivity.java
- The plugin supplies data and metadata only. The launcher draws the widget in its own styles. No evidence was found that a plugin can ship its own layout or drawing code. `official` (same sources; absence of evidence, not proof)
- Security observation from the source: on Android 13+ the receiver is registered with `RECEIVER_EXPORTED`; broadcasts are sent with no permission argument; the only sender check sets a flag from a package name that the sender writes itself and does not reject anything. No signature or permission check was found. `official` https://raw.githubusercontent.com/CarWebGuru/plugins-sdk/main/CWGPlugins/src/main/java/com/carwebguru/plugins/CWGPlugin.java
- Liveness handshake: the plugin sends a version request and, if no answer arrives within 500 ms, starts the target app. `official` (same source)
- Numeric command ids and key strings of the SDK constants file were not retrieved. No source recorded here.

Scripting: only the Script-Widget changelog line in section 3. No further source found.

### 6. OBD2 and vehicle sensors

- OBD is not implemented inside the launcher. Companion apps talk to the adapter and push widgets into CWG through the plugin SDK. `official` https://carwebguru.ru/help/obd2-elm327-widgets/ and https://carwebguru.ru/download/history/
- OBD Console (vendor's own companion app, since 3.5.5): Bluetooth and Wi-Fi ELM327 adapters, automatic protocol detection, auto-connect, optional launch of CWG after connection. The user ticks supported PIDs and presses "install widgets into CWG"; CWG must already be running. Standard PIDs only; manufacturer-specific PIDs are not supported. It also shows DTC codes and accepts AT commands. `official` https://carwebguru.ru/help/obd2-elm327-widgets/
- The help page warns that setup needs knowledge of OBD2, AT commands, and adapter configuration, and that users without it may need help. `official` https://carwebguru.ru/help/obd2-elm327-widgets/
- EconTool (third-party app, integration since 3.5.9): OBD2 over Bluetooth, Wi-Fi, and USB; manufacturer protocols for Nissan petrol engines and some Toyota units; custom parameters importable from other apps; TPMS and radar detector data. When EconTool is installed CWG adds a theme "ETool Dash 1" with more than 60 widgets on 5 screens. `official` https://carwebguru.ru/help/carwebguru-econtool/ and https://carwebguru.ru/download/history/
- Setting "use OBD speed instead of GPS speed" (3.6.2). `official` https://carwebguru.ru/download/history/
- Dedicated test themes "Gauges" and "Gauges 2" for OBD widgets. `official` https://carwebguru.ru/help/obd2-elm327-widgets/
- CAN bus access: no source found. Nothing on the vendor pages mentions reading CAN directly.
- Conflict: the FAQ still says OBD2 and ELM327 data are not supported. The FAQ predates 3.5.5; the help page and changelog are newer. `official` https://carwebguru.ru/help/faq/

### 7. Free versus Pro

- The base app is free with no time limit. `official` https://carwebguru.ru/
- Pro price on the vendor shop: 799 RUB on sale, 999 RUB regular. `official` https://carwebguru.ru/product/pro/
- Pro contents per the Pro page: more detailed map widget with traffic, extra styles for gauges and other widgets, import/export of window and theme settings, copy/paste of windows, icon generator, extra trip calendar export options, full file manager functions and statistics, a library of about 400 car images, seven premium themes, and a weather widget. `official` https://carwebguru.ru/pro-version/
- The new theme editor (3.7.0) is listed under Pro. `official` https://carwebguru.ru/download/
- Pro does not unlock all themes. The vendor lists "expected all themes" as a non-refundable misunderstanding. `official` https://carwebguru.ru/pro-version/
- The weather widget depends on a third-party online service that often fails because of blocks or sanctions; the vendor suggests using a store weather app as a system widget instead. `official` https://carwebguru.ru/product/pro/
- Licensing: website purchases deliver a license code by email, activated online inside the app. Each code can be activated 6 times; reinstall, firmware update, or unit replacement may need re-activation. Licenses found on public sites are blocked. Google Play purchases use no code. `official` https://carwebguru.ru/payment-delivery/
- Accounts (3.5.8): 3 devices per account on free, 8 on Pro. `official` https://carwebguru.ru/download/history/
- No refunds and no cancellation. Pro has no demo; the vendor tells buyers to confirm first that the features work on their unit, and states Pro will not fix a feature the unit blocks. `official` https://carwebguru.ru/payment-delivery/
- The activation help page says nearly all support requests come from mistyped license codes, and gives advice on fonts and invisible characters from mail apps. `official` https://carwebguru.ru/help/license-activation/

Conflicts recorded, not resolved:

- Number of premium themes in Pro: 5 (FAQ), 6 (purchase page), 7 (Pro page and shop).
- Purchase channel: FAQ says Google Play only; newer pages describe website license codes and accounts.
- Whether the theme constructor, icon generator, and file manager are free or Pro. The FAQ describes the constructor without a Pro condition; the changelog made the file manager free in 3.5.2 while the Pro page lists "all functions" of it; the icon generator is listed as Pro on the Pro page and as a general feature on RuStore.
- Ads: one blog says ad-free (https://www.googlewatchblog.de/2024/02/android-auto-alternativer-launcher-webguru/), one says the paid version removes ads (https://www.xatakandroid.com/aplicaciones-android/estoy-impresionada-este-launcher-alternativo-a-android-auto-abre-cualquier-aplicacion-puedo-personalizar-al-detalle), and the FAQ says paid themes can be unlocked by watching ads. All `web` or stale `official`.

### 8. Update history

Sourced from the vendor changelog, which starts at 3.4.2. Earlier history and the first release date: no source found. `official` https://carwebguru.ru/download/history/ and https://carwebguru.ru/download/

| Version | Main changes |
|---|---|
| 3.4.2 to 3.4.4 | RuStore listing, setup wizard, more than 6 windows, trip split time, better vertical support |
| 3.4.5 | Built-in interactive lessons, hidden-app display for some units |
| 3.4.6 | Car image library (Pro) |
| 3.4.7 | CWGo floating button, Android 13 basics |
| 3.4.8 | PIN lock |
| 3.5.0 | GPS start time cut from 30 s to 10 s |
| 3.5.1 to 3.5.2 | File manager, full-screen without reboot, Android 11 to 14 permission handling |
| 3.5.5 | Gauges, OBD ELM327 widgets, Plugin SDK, navigation hint configurator, Android 14 |
| 3.5.8 | Optional accounts with license sync |
| 3.5.9 | EconTool integration, TPMS, radar widget, performance settings |
| 3.6.0 | 3D cars, virtual garage, Road 3D behind a compatibility test |
| 3.6.1 | Colour zones, digital widget, SDK 35 |
| 3.6.2 to 3.6.3 | Graph and Smart widgets, OBD speed option, KML/GPX export, external player seek and time |
| 3.6.4 | Stability release: reworked music and location service startup, Multiwidget 2.0, online GPS monitoring |
| 3.6.5 (R2 2026-07-10, R4 2026-07-16) | Animation via file name, permission warning icons |
| 3.7.0 (store builds early November 2026) | `.cwg` universal backup, new Pro theme editor, 3D quality settings, foreground services rewrite, language switch |
| 3.7.1 (2026-11-27 on a mirror) | Script-Widget, USB TPMS, editor joystick, faster 3D loading |

The project is actively maintained: several releases per year, with dated builds in July and November 2026.

### 9. Head-unit compatibility notes from the vendor

- The vendor asks users not to lower ratings over compatibility problems and attributes many of them to manufacturers restricting system functions or replacing standard libraries. `official` https://www.rustore.ru/catalog/app/com.softartstudio.carwebguru
- On 8227L units the user must revoke record-audio and disable the built-in player to avoid media service and audio focus problems. `official` https://www.rustore.ru/catalog/app/com.softartstudio.carwebguru
- No sound from radio or background players is fixed by revoking record-audio. `official` https://carwebguru.ru/help/faq/
- Volume may be controlled by the MCU and not by standard Android, so launcher volume control can fail. `official` https://carwebguru.ru/help/faq/
- Steering-wheel buttons: CWG uses them only for its built-in player. If the unit does not map MCU buttons to Android media keys they will not work in other apps. `official` https://carwebguru.ru/help/faq/
- Brightness control may not work on some units. `official` https://carwebguru.ru/help/faq/
- Navigation hints fail where the manufacturer removed the notification classes. The vendor does not count this as a bug. `official` https://carwebguru.ru/payment-delivery/
- Settings exist to hide a side panel and a menu on some Chinese factory units (Harman GWMV2, Haval Jolion). `official` https://carwebguru.ru/download/history/
- Speed froze after sleep on some units (fixed in 3.4.9); GPS made more stable after wake in 3.7.1. `official` https://carwebguru.ru/download/history/ and https://carwebguru.ru/download/

### 10. User and reviewer voice

Praise:

- "Most flexible car launcher" the reviewer had tried; several dozen themes; multiple home screens for different drivers or trip types; no pressure to install extra apps. `web` https://www.googlewatchblog.de/2024/02/android-auto-alternativer-launcher-webguru/
- Described as intuitive, functional, and smooth; any app can be assigned to any button with a long press; each permission is explained when requested. `web` https://www.xatakandroid.com/aplicaciones-android/estoy-impresionada-este-launcher-alternativo-a-android-auto-abre-cualquier-aplicacion-puedo-personalizar-al-detalle
- RuStore reviewers: accessible interface and easy to customise (2024-09); best-looking themes the reviewer found (2025-01); support is reachable (2024-10); "complex but interesting" (2026-04). `web` https://www.rustore.ru/catalog/app/com.softartstudio.carwebguru/reviews
- Listed among seven recommended head-unit launchers, noted for combining navigation, radio, player, and calendar, custom icons, and steering-wheel diagnostics. `web` https://respawn.media/tech/g22jo-7-luchshikh-launcherov-dlia-avtomagnitoly-na-android

Complaints (RuStore review page, 30 of 45 reviews shown, no developer replies visible). `web` https://www.rustore.ru/catalog/app/com.softartstudio.carwebguru/reviews

- Settings are complicated; a user could not work out how to set or change the navigator or make it show the route, and asked whether instructions exist (2026-06).
- Speed needles and some other elements do not work, with no explanation why (2026-06).
- Five separate reviews between 2024-12 and 2025-07 ask how to buy Pro or themes, or where the weather widget is.
- One buyer reports paying and still having the trial version (2026-04).
- A Pro buyer expected his own car model with rear view and did not find it (2026-05).
- Track skip and stop do not work for Bluetooth music from the phone on one named unit (2026-05).
- Regressions after updates: a streaming music app vanished from the main screen (2026-04); cover art from external players vanished (2026-03), fixed by toggling notification access and re-selecting the player (workaround posted by another user, 2025-08); the launcher stopped starting media players on its own after 3.6.2 (2026-04).
- Skip to next track does not work with one streaming player (2025-03).
- Periodic freezes; map panels cannot be switched from one map provider to another (2024-11).
- Speed readout jumps too fast and is not smooth (2025-02).
- No picture-in-picture or embedded map from the user's preferred map app; battery voltage should not require OBD (2025-02).
- The full date widget shows a wrong date when the system date resets after engine start, while separate day and month widgets are correct (2025-10).
- One user asks how to configure the ELM adapter (2026-09).
- Defenders of the app tell complainers to buy stronger head units and not to overload weak hardware (2024-10, 2025-02). This confirms that lag on cheap units is a known topic among users.

Blog criticism:

- Design feels dated against current minimalist trends; no multi-window mode; no voice control. `web` https://www.xatakandroid.com/aplicaciones-android/estoy-impresionada-este-launcher-alternativo-a-android-auto-abre-cualquier-aplicacion-puedo-personalizar-al-detalle
- Building a custom layout from scratch takes effort; a preset theme is usually the better choice. Broad permissions. `web` https://www.googlewatchblog.de/2024/02/android-auto-alternativer-launcher-webguru/

Forum claims that could not be opened (search snippets only):

- Frequent crashes on an older head unit; the system repeatedly asks whether CWG should be the default launcher at reboot; statistics stay in kilometres when miles are selected; hard to recover when the app crashes while set as default launcher; "dated look"; some users report factory apps and the dialer fail to open, others that they work. `unverified` (search summary; https://xdaforums.com/t/app-carwebguru-universal-car-launcher-with-widgets-skins-and-music.3633757/ returned 403; some snippets may come from a different launcher's thread)
- A user moved from another launcher to CWG and then to a third launcher; reason not given. `unverified` (https://mbworld.org/forums/c-class-w205/845747-android-screen-car-launcher-apps.html returned 403)

### 11. What makes it powerful, what is clumsy

Powerful (each point rests on the findings above):

- One screen per purpose, each with its own theme, switched by swipe.
- Every button and slot is reassignable in place by long-press.
- Multiwidgets give several views in one slot with a single tap, and can switch automatically by priority.
- Vehicle data arrives through companion apps and a small data-only plugin contract, so the launcher does not carry adapter code.
- Gauges accept any parameter with ranges and colour zones.
- A hardware compatibility test gates the heavy 3D theme, and a compatibility check tests volume and steering-wheel keys on the unit.
- Trips are recorded with no user action and can be exported.
- External automation can drive media and speech with two broadcast actions.
- One-file backup of everything.

Clumsy:

- Discoverability depends on hidden gestures (swipe up for Tools, long-press for everything). Users in reviews cannot find purchase, weather, or navigator settings.
- Purchase and licensing: emailed codes typed on a head unit, six activations, three coexisting channels (Play, website codes, accounts), no refunds, and Pro that does not include all themes. This is one of the two most repeated topics in the reviews read; the other is media control.
- OBD setup needs a second app, a running launcher, and OBD knowledge the vendor itself says many users lack.
- Slot-based themes: widgets live in theme-defined areas, the main multiwidget is tied to its theme, and free layout needs the constructor or the Pro editor.
- File-drop customisation with fixed names and sizes, settings encoded in file names, and a Windows-only helper tool.
- Documentation is stale and contradictory (the FAQ still denies OBD support).
- Requesting record-audio for the visualizer breaks audio on some units.
- Media integration regresses between updates.
- The plugin channel is plain broadcasts, and the plugin-side receiver in the public SDK does not verify the sender.

## Feature ideas that matter to users

No priority is implied. Each idea names why it matters and the evidence behind it.

1. **Per-screen home pages by purpose (drive, media, vehicle data).** Why: the most praised trait in independent reviews is switching between purpose-built screens. Evidence: `web` googlewatchblog 2024; `official` FAQ.
2. **Edit in place by long-press, with a visible entry point.** Why: users like reassigning any button directly, but the hidden gestures cause the most confusion. A visible "edit" affordance keeps the power and removes the guessing. Evidence: `web` Xataka praise; `web` RuStore complaints.
3. **Multi-state widget: one slot, several views, tap to cycle, optional automatic switch by priority.** Why: it packs speed, clock, media, and navigation into one glanceable slot on small screens. Evidence: `official` multiwidget help and 3.6.4 changelog.
4. **Generic gauge bound to any numeric parameter, with min, max, units, and colour zones.** Why: one component serves GPS speed, OBD, TPMS, and future CAN values. Evidence: `official` changelog 3.5.5 to 3.7.0.
5. **Vehicle data through a data-provider plugin that declares parameters (type, range, units, warning range) and pushes values; the launcher draws them.** Why: it keeps adapter code and crashes out of the launcher and lets one widget set serve many sources. Evidence: `official` SDK source and demo.
6. **Speed source selection (GPS or OBD) and smoothing of the speed readout.** Why: users complain about a jumpy readout; the vendor added an OBD speed option and needle smoothing. Evidence: `web` RuStore 2025-02; `official` changelog 3.4.9, 3.6.2, 3.6.3.
7. **Navigation hint widget fed from the navigator's notification, with a user-correctable mapping.** Why: it shows the next turn on home without embedding a map. Evidence: `official` FAQ and 3.5.5 changelog.
8. **External player control through standard media sessions, with a visible player picker and a self-repair check for notification access.** Why: media control failures and lost cover art are the most common functional complaints. Evidence: `web` RuStore reviews; `official` 3.6.4 changelog ("checking and restoring of notification access").
9. **Compatibility self-test for the unit (volume path, steering-wheel keys, brightness, notification access) with plain-language results.** Why: these functions vary by manufacturer and users otherwise blame the launcher. Evidence: `official` FAQ.
10. **Performance test that gates heavy visuals, plus a quality setting.** Why: this is the direct precedent for a Recommend button; CWG blocks its 3D theme until the device passes. Evidence: `official` changelog 3.6.0, 3.7.0, 3.7.1.
11. **Automatic trip log with no start button, a trip calendar, and KML/GPX export.** Why: zero-effort and praised; it needs only GPS. Evidence: `official` trip counter help and changelog.
12. **One-file backup and restore of layout, themes, and settings.** Why: head units get reflashed and replaced; the vendor needed re-activation rules and later a universal backup file. Evidence: `official` 3.7.0 changelog; purchase page.
13. **Permission status shown where it matters, with each permission explained and every feature usable without the ones it does not need.** Why: reviewers praise the explanations; missing permissions cause silent failures. Evidence: `web` Xataka and googlewatchblog; `official` 3.6.5 changelog.
14. **Autostart list for companion apps.** Why: OBD and similar apps must be running before widgets have data. Evidence: `official` FAQ and OBD help.
15. **Hidden-module explorer for bundled head-unit apps.** Why: many units pack radio, Bluetooth, and settings into one app and users cannot reach them from a third-party launcher. Evidence: `official` FAQ and 3.4.5 changelog.
16. **Intent API for media commands and speech.** Why: it lets automation apps and steering-wheel remappers drive the launcher. Evidence: `official` API page.
17. **Keep-alive control for background services, exposed as one button.** Why: head-unit firmware kills background processes after sleep. Evidence: `official` 3.7.0 changelog.
18. **TPMS widget.** Why: a concrete, safety-relevant sensor users already buy. Evidence: `official` changelog 3.5.9 R15 and 3.7.1.

## Pain points

- Users cannot find how to buy, activate, or configure core features. `web` RuStore reviews.
- License codes typed on a head unit fail often; the vendor says this is nearly all of its support load. `official` license activation help.
- Buyers expect Pro to include all themes or their own car model and feel misled. `official` Pro page; `web` RuStore reviews.
- Media control breaks with some players, over Bluetooth, and after updates. `web` RuStore reviews.
- Lag and freezes on cheap units; the community response is "buy a better unit". `web` RuStore reviews.
- OBD setup is a multi-app, expert-level task. `official` OBD help; `web` RuStore review.
- Navigation widget works only with navigators whose notifications are parsed; users cannot swap map providers in map panels. `official` FAQ; `web` RuStore review.
- The visualizer's record-audio permission mutes radio or background players on some units. `official` FAQ and RuStore listing.
- Volume, steering-wheel keys, brightness, split screen, and status bar hide depend on the manufacturer. `official` FAQ.
- No voice control and no multi-window view. `web` Xataka.
- Look is considered dated by one reviewer. `web` Xataka.
- Documentation contradicts the product. `official` FAQ versus changelog.

## Risks

- **Unauthenticated plugin broadcasts.** The SDK's plugin-side receiver is exported on Android 13+ and has no sender verification, so any installed app can send commands to a plugin. Sends from the plugin are targeted at the launcher package. Whether the launcher itself validates who sends it values is unknown, because the launcher is closed source. Copying the visible pattern without a sender check would allow injected vehicle values. The source was read through summarising fetches; treat as `official`, not line-verified.
- **Broadcast-only data transport.** The demo pushes values every 200 ms by broadcast. Throughput, ordering, and behaviour under Android background limits are not documented. No measurement found.
- **Launcher depends on a running companion app.** The OBD flow requires CWG to be running when widgets are installed and the companion to be autostarted. Start order and kill-after-sleep are failure points the vendor has patched repeatedly.
- **Head-unit firmware variance.** Volume, steering-wheel keys, brightness, notifications, and audio focus behave differently per manufacturer. A feature that works on one unit is not evidence for another.
- **Storage permission on Android 11+.** File-drop customisation forced a separate build with `MANAGE_EXTERNAL_STORAGE`. The vendor later reworked folders so basics work without file permissions.
- **Heavy visuals on weak hardware.** 3D themes needed a compatibility gate, quality settings, and several optimisation releases.
- **Notification-scraping for navigation and media.** It depends on notification access and on each app's notification layout; updates break it.
- **Licensing friction.** Emailed codes, activation limits, and no refunds generate support load and bad reviews.
- **Evidence risk.** No hands-on test exists. Claims about smoothness or lag come from reviews, not measurements.

## Gaps

- Google Play rating, install count, in-app price range, and review text: no source obtained (page did not load).
- 4PDA thread and XDA thread content: not opened (403). Snippets are unverified.
- Script-Widget: language, capabilities, sandbox, and docs: no source found.
- `.cwg` and `.desktop` internal structure: no source found.
- Theme definition format for vendor themes: no source found.
- Plugin SDK constants (command ids, key strings) and data class fields: not retrieved.
- Launcher-side sender validation for plugin broadcasts: not sourced (launcher is closed source).
- How the 3.7.1 USB TPMS path works (built in or through a companion): not described.
- Whether plugins can provide their own views: no evidence either way beyond the demo.
- Which features are free versus Pro for the theme constructor, icon generator, and file manager: sources conflict.
- Whether the app shows ads: sources conflict.
- License lifetime (perpetual or not): not stated on any page read.
- Measured performance (memory, start time, frame rate) on any head unit: no source found.
- Direct CAN bus support: no source found.
- Steering-wheel key remapping beyond media keys: no source found.
- Release history before 3.4.2 and first release date: no source found.
- Reason users leave for other launchers: no opened source.
- Hands-on verification of any behaviour: none.

## Verified behaviors (official or opened web sources, none hands-on)

- Multiple home screens, each with its own theme; Tools screen by swipe up; long-press to configure buttons.
- Slot-based widgets including Android system widgets; multiwidgets cycle on tap.
- OBD2 data comes from companion apps through a broadcast-based plugin SDK; standard PIDs only in the vendor's own companion. TPMS arrived through EconTool in 3.5.9; the 3.7.1 USB TPMS path is not described.
- Broadcast API for media commands (`in.carwebguru.media`, extra `cmd`) and speech (`in.carwebguru.tts`, extra `ds`).
- 3D theme gated by a device compatibility test; 3D quality settings exist.
- Automatic GPS trip log with KML/GPX export.
- Universal `.cwg` backup since 3.7.0.
- Pro costs 799 to 999 RUB on the vendor shop and does not include all themes; website licenses allow 6 activations; no refunds.
- Active development with dated releases in July and November 2026.

## Open questions

1. What does the Script-Widget run, and with what access?
2. What is inside a `.cwg` file and a theme definition?
3. What are Google Play's rating and the top low-star complaints?
4. How does CWG perform on a 1 to 2 GB RAM unit? This needs a device test recorded by the user or tester.
5. Can a plugin supply its own view, or data only?
6. Does the app show ads in the free version today?
7. What do 4PDA and XDA users report in the threads that could not be opened?

Next owner: analyst — turn the feature ideas, pain points, and risks into catalog rows; route the plugin transport and security observations to the architect for ADR-0001.
