# Research: other car launchers and OEM car UIs

Research pass dated 2026-11-30. Owner: researcher. Web research only; no app was installed and no device was tested, so nothing in this file carries the `hands-on` label.

## Question

Which concrete UX patterns, layouts, and features from other Android car launchers (Car Launcher Pro, FCC Car Launcher, Car Dashdroid, open-source launchers on GitHub), from phone-projection and platform UIs (Android Auto "Coolwalk", Android Automotive OS, Apple CarPlay), and from modern OEM UIs (Tesla, Polestar/Volvo, Rivian, Mercedes MBUX, BMW iDrive) are worth adopting in a launcher for aftermarket Android head units, and which should be avoided? Layout ideas of interest: split screen, persistent media bar, recents, shortcuts.

## Method

- Web searches with generic queries, then direct fetches of the best pages. Primary sources were preferred: vendor owner's manuals, platform developer documentation, AOSP source, project READMEs, vendor press pages.
- The session's shared web-search budget ran out part-way through. After that point only direct fetches of known URLs were possible. Topics affected are listed under Gaps.
- Several primary pages refused automated fetches (HTTP 403 or empty body): tesla.com owner's manual pages, volvocars.com, mercedes-benz regional Zero Layer pages, XDA forum threads, the Google Play listing bodies, Apple's CarPlay Human Interface Guidelines page. Where a mirror or an official page from the same vendor was readable, that was used and is named.
- Page content was read through a summarizing fetch tool. Numbers and wording below are as returned by that tool; anything load-bearing should be re-checked against the source URL before it becomes a requirement.
- Evidence labels: `official` (vendor or platform documentation, vendor press material, the project's own repository or site), `web` (blog, press review, third-party listing mirror, forum claim), `unverified` (single low-quality source, or a claim that could not be cross-checked). GitHub README content is labelled `official` for "what the project claims" only; none of those claims were tested.

## Findings

### 1. Commercial Android car launchers

#### Car Launcher Pro (package `com.autolauncher.motorcar`)

- The Google Play listing body could not be read (the fetch returned only the page title). No official feature list was obtained. `unverified` — https://play.google.com/store/apps/details?id=com.autolauncher.motorcar
- A third-party listing mirror reports developer "Apps LabDev", Android 5.0+, a 4.4/5 rating from about 41,500 reviews, a one-time price of 6.99 (currency not stated), and a description centred on three things: set as default home, quick access to chosen apps, and a built-in trip computer. `web` — https://grand-screen.com/apps/car-launcher-pro/
- Price is inconsistent across sources: 6.99 (mirror above), 2.99 (a review cited in search results), and 15.99 in this project's earlier research notes. Treat price as `unverified`.
- User complaints quoted on the same mirror (three reviews dated 2025-10-09): crashes after buying Pro, a minimap with too few options and a jumpy refresh rate, no night display option for the map. The mirror's own summary adds clunky menus and ads unless paid. `web`, small sample — https://grand-screen.com/apps/car-launcher-pro/
- An SEO-style comparison describes it as the most customizable option with a steep learning curve, slow with many widgets, and easy to turn into a cluttered screen. `unverified` (the same article invents an expansion for "FCC", so its reliability is low) — https://eathealthy365.com/a-car-launcher-app-feature-comparison/
- The XDA thread for the app returned HTTP 403. No forum content was read. https://xdaforums.com/t/car-launcher-pro.3295086/

#### FCC Car Launcher (package `ru.speedfire.flycontrolcenter`, developer SpeedFire)

- The Google Play URL for the package returned HTTP 404 on 2026-11-30. Whether the app is delisted or the fetch was blocked is not established. `unverified` — https://play.google.com/store/apps/details?id=ru.speedfire.flycontrolcenter
- An APK mirror carries the vendor description. Latest version listed there: 3.900, dated 2023-06-06, 61.9 MB, Android 5.0+. `web` (mirror of vendor text) — https://apkpure.net/fcc-car-launcher/ru.speedfire.flycontrolcenter
- Vendor-claimed features from that description, in my words:
  - Built around widgets, with app shortcuts and multiple home screens.
  - Skins (and user-made skins) combined with wallpaper; icon pack support.
  - Interactive minimap with traffic data.
  - Player widget that works with the popular music players; FM radio station names shown as text.
  - OBD2 widget.
  - Auto-brightness from sunrise and sunset times.
  - Steering-wheel button interception: voice button launches voice search; a double press can start an app or cycle through three apps; an accessibility service lets wheel buttons act as Back and Home on supporting units.
  - Speed-dependent volume (one threshold free, three custom thresholds paid) and audible alerts at two speed limits.
  - Resume the last player after the unit wakes from sleep (FM radio and several named music apps).
  - Speedometer in the notification bar; daily distance and average speed.
  - Customizable screensaver screen.
  - Lower media volume during voice input.
- Targeted hardware families named in the description (as summarized by search): Rockchip, MTK 8227, FlyAudio, AllWinner. `web` — same URL.
- A user in the XDA thread reports a TPMS widget that works through a separate plugin app from the store. `web` (search snippet; thread itself returned 403) — https://xdaforums.com/t/fcc-car-launcher-official-thread.3639659/
- A user reports the stock launcher still appearing at startup after FCC was set as default. `web` (search snippet) — same thread.
- The claim that FCC is "the fastest and most resource-efficient launcher" comes from one SEO article and is `unverified`. Note that the listed APK size is about 62 MB, which does not by itself support a "lightweight" claim. https://eathealthy365.com/a-car-launcher-app-feature-comparison/

#### Car Dashdroid (package `com.nezdroid.cardashdroid`, developer "nez droid")

- A third-party store tracker states the app was removed from Google Play on 2026-01-20; last update 2024-07-27, version 3.9.0, listed since 2014-11-05, 3.22 average from about 9,750 ratings. `web` — https://chrome-stats.com/d/com.nezdroid.cardashdroid
- Conflict: this project's earlier notes give the removal date as 2026-01-11. Only the 2026-01-20 date was seen in this pass.
- Features per the tracker's copy of the description: messaging integration (WhatsApp, Telegram, Messenger) with voice replies, a dialer and shortcuts to contacts, playlists, and destinations, music controls for common players, speedometer, compass, weather, voice commands, day and night themes, Bluetooth control. `web` — same URL.
- Older reviews (2015–2016) praised a clean interface, customizable shortcut slots, a one-tap dark toggle on the main screen, and auto-start when the car's Bluetooth connects. `web` (search summaries of MakeUseOf, Gadget Hacks, TechRadar; pages not fetched).
- Complaints on the tracker: navigation integration problems, ads shown despite earlier premium purchases, a move from lifetime purchase to subscription, purchases not restoring on a new device, a notification action whose label did not match what it did. `web` — same URL.
- Dashdroid was a phone "car mode" app, not a head-unit launcher. Its relevance here is mostly its failure modes.

### 2. Open-source car launchers on GitHub

Source for the list: the GitHub topic page for `car-launcher`, which showed 20 of 34 repositories on 2026-11-30. `official` (GitHub) — https://github.com/topics/car-launcher. Star counts are as of that date. Last-commit dates were not visible on repository pages.

#### StradaOS (`lordnordic-debug/StradaOS`) — candidate source, identity not confirmed

This project's plan lists StradaOS as "no source found". Two sources using that name were located in this pass, and they contradict each other about which is official. Which of them the plan means is not established. No store listing and no independent user forum were found. The feature bullets below describe the GitHub project only, as claimed by its maintainers.

- Repository: GPL-3.0, 566 stars, 83 forks, 540 commits, 30 open issues. `official` (the repository's own claims) — https://github.com/lordnordic-debug/StradaOS
- Project site: https://lordnordic-debug.github.io/StradaOS `official` (same project)
- The repository maintainers state that the domain stradaos.com is not affiliated with their project and that a paid "StradaOS Pro" sold there is not theirs. `official` (project's own statement).
- The site at stradaos.com describes itself as the official release of a launcher with the same name and the same headline features (OpenStreetMap maps, voice navigation, Android Auto and CarPlay launch, Bluetooth audio controls, ELM327 OBD gauges, Android 4.1+, no root). It names no company, says the product is engineered in Colombia, links to no repository or store listing, offers a direct APK download, and sells a one-time "Pro" tier (listed at USD 15, discounted to USD 9.99) that adds two themes and CarPlay video streaming. Its FAQ says all functional features are free, which conflicts with a paid streaming feature on the same page. `unverified` — https://stradaos.com
- Neither claim of being official can be settled from these pages. The repository has a public commit history and issue tracker; the domain does not show its operator.
- Open issues on the repository (first page, 25 of 30, dated 2026-11-19 to 2026-11-30) give some real-user signal. `web` (user reports) — https://github.com/lordnordic-debug/StradaOS/issues
  - Bugs reported: media player controls doing nothing while radio or music plays; media widget without cover art; an OBD connection loop with one ELM327 clone version after an update; automatic return to the launcher on Bluetooth connect not working; a camera problem; update notes shown in the wrong language.
  - Requests: handle phone calls inside the launcher; speed-limit and traffic-sign display; icon pack support; street name next to the navigation arrow; position arrow lower on the map rather than centred; 3D maps; OBD over USB; factory Bluetooth metadata and controls on one named vendor platform; more languages.
- Claims: free, no ads, no accounts, no analytics; about 1.5 MB APK; pure Java with no heavy libraries; minimum Android 4.1 (API 16); tested on Android 4.2 (Autochips AC8227, 1024×600), Android 10, and Android 17; aimed partly at units that advertise a newer Android than they run. No root or flashing; uninstalling restores the factory home.
- Home screen: live OpenStreetMap map with position and heading (offline country maps downloadable; optional voice turn-by-turn, off by default); Android Auto and CarPlay launch buttons (via a third-party head-unit app or the unit's own receiver app); music card with title, artist, elapsed time, and large controls; GPS speedometer; clock, date, greeting; weather; a photo of the user's own vehicle; an oil-change reminder; a bottom row of factory shortcuts (radio, Bluetooth, camera, navigator, files, settings, apps).
- Layout options: player on the left or right; vehicle card shown or hidden; button bar in normal, compact, or side mode, the side mode giving a vertical player for very wide screens such as 1280×480; light, dark, or automatic (schedule, sunrise/sunset, or system). Every bar button can be reassigned to any app or function, and unused apps can be hidden.
- Themes change layout, not only colour: for example a three-column theme whose tall player collapses to enlarge the map, a theme where player and weather float over the map, and a full-screen map-only mode. Three themes are free; four are unlocked by donation (the repository page and the project site state the amounts slightly differently: USD 5, or USD 8 for two).
- Performance escape hatch: if the unit is slow, the user is told to disable the live map under a "Performance" setting; the speedometer keeps working.
- OBD-II (optional, off by default): ELM327 over classic Bluetooth, Wi-Fi, or USB serial chips; BLE-only adapters are stated not to work. Live coolant temperature, battery voltage, RPM, speed, load, consumption. The panel overlays any theme and opens by itself on serious alerts; voice alerts for overheating, charging problems, high RPM; fault codes explained offline in 13 languages; graphs; a simulated car for testing without an adapter; a built-in guide for choosing and connecting an adapter.
- Stated limitations: Bluetooth audio supplies title, artist, and time but not album art; leaving the unit's Bluetooth music app with Back stops the music, so the project tells users to use Home; on some brands the Bluetooth music app must be opened automatically on connect for audio to route; "no GPS signal" often means a disconnected antenna.
- No plugin system and no CAN bus support are mentioned.

#### LiteDash (`IrvingGuerra/litedash`)

- GPL-3.0 (name and logo excluded), 181 stars, 706 commits, 39 open issues, minimum Android 6.0, distributed on Google Play and GitHub Releases. `official` — https://github.com/IrvingGuerra/litedash
- Claims: 2.2 MB; intended to run well with 1 GB RAM; every feature optional and off by default, with the statement that disabled features use no memory, battery, or permissions. The repository contains scripts that measure startup, memory, and frame rate on a connected device. No measured numbers are published on the page.
- Home: movable and resizable widgets on up to 5 pages; configurable app bar; layout templates for 7, 10, and 11 inch screens; steering-wheel controls; day/night switching by time, light sensor, or headlights; split screen; map as home background.
- Vehicle and hardware: OBD2 over Bluetooth, BLE, Wi-Fi, or USB with health check, trouble codes, readiness monitors, graphs, 0–100 timing, and trip logging; TPMS via USB receiver kits, Bluetooth sensors, or factory pressure over OBD on some cars; FM radio control from a widget on three named vendor platforms (TopWay, NWD, Hengchen), built on two named open-source radio projects.
- Gauges take their data from OBD or GPS and come in several visual styles.
- One-tap launch of the common Android Auto / CarPlay receiver apps.
- The Play build is compiled without the internet permission; the GitHub build uses the network only to check for updates.

#### OpenLauncher (`dw2lam/openlauncher`)

- MIT, 244 stars, 58 commits. `official` — https://github.com/dw2lam/openlauncher
- Principles stated: no paywalls, offline-first (the author assumes wireless CarPlay or Android Auto often handles navigation and media), and a restrained "belongs in the car" look rather than a game-like one.
- Layout: a drag-and-drop grid where widgets move, resize, and stack; a shortcut sidebar that can sit on the left, right, or bottom and is reordered by dragging.
- The music widget switches to a plain shortcut when CarPlay or Android Auto is in use.
- AM/FM radio: direct tuner control on one vendor platform (szchoiceway); on other units it mirrors and controls the vendor radio app through its media session.
- Other widgets: GPS speedometer, altimeter, trip meter, compass, weather that hides itself when offline, and a "head unit vitals" widget (CPU load, memory pressure, temperature).
- Day/night: forced dark, forced light, follow system, or an offline sunrise/sunset calculation.
- A GPS offset setting for receivers with a wrong baseline; UI scale, text scale, and font weight settings.
- First-run onboarding explains each permission before requesting it.
- Floating app windows ("picture-in-picture") exist only in a separate build signed with the AOSP platform key, marked beta. This confirms that freeform windows are not available to an ordinary launcher.
- Its app library lists all installed apps including system ones, so that hidden CarPlay / Android Auto receiver apps can be found.

#### Dashline (`metehankaygsz/dashline`)

- GPL-3.0-only, 48 stars, 51 commits; minimum Android 4.4 when sideloaded, 5.0 via Play; no Google Play Services needed; designed for 1024×600 and 800×480. `official` — https://github.com/metehankaygsz/dashline
- Layout: top bar with home, five favourites, and a Wi-Fi indicator shown only when connected; left panel with clock, date, and weather; right column of two configurable cards (media, phone, app shortcuts, or hosted Android widgets, up to three side by side); bottom bar of six reorderable tabs (Audio, Radio, Phone, Nav, Apps, Settings).
- Media card controls drop out in a defined order as the card shrinks.
- Customize screen is a live editor that renders the real dashboard with drag-to-resize and show/hide.
- App drawer: live search, a "frequently used" strip built from the launcher's own launch history, long-press to hide apps, refresh on install and uninstall.
- Hosted Android widgets are bound through the system bind prompt and are told their real size.
- Guided first-run setup: language, default apps, permissions, default-launcher prompt.
- Stated limits: the media panel needs notification access granted manually in system settings; weather hides without location permission; supporting Android 4.4 pins old library versions.

#### Smaller projects with useful specifics

- **Dash Car Launcher** (`debashisn94/dash-car-launcher`, MIT, 4 stars). Claims about 77 MB resident memory and zero third-party dependencies on a Rockchip RK3326 unit with 1.9 GB RAM and Android 11. Drive mode: above 30 km/h the screen reduces to four large targets with speed dominant, and returns below 18 km/h (hysteresis to avoid flicker). Missing dock apps dim instead of crashing. Trip ends after 3 hours parked. Night dimming by clock and idle dimming after no touch. Long-press the clock to turn the screen off, tap to wake. Text sized so system font scale cannot break the layout. Speed shows a dash after 5 seconds without a GPS fix; below 3 km/h is treated as zero. Advises keeping the previous launcher installed until the new one proves stable. `official` (project claims) — https://github.com/debashisn94/dash-car-launcher
- **Kesh car launcher** (`Kesh-2k/kesh-car-launcher`, MIT, 23 stars). Claims a release APK under 400 KB with no Play Services, AndroidX, or Compose, targeting 1280×720 RK3326/T3 units with 1–2 GB RAM. Heading-up map with speed and re-center; now-playing card with resume on startup; six sidebar shortcuts preset for head-unit apps; quick tiles for Wi-Fi, connected Bluetooth device, and weather; automatic return to the front after power-on on two named vendor platforms. Notes that some units hide the home-app setting in vendor menus and some need ADB for permissions, and that many units report a newer Android version in settings than they run. `official` (project claims) — https://github.com/Kesh-2k/kesh-car-launcher
- **CleanDash** (`donnyyu/CleanDash`, MIT, 7 stars). Tiles open the unit's existing apps: lookup tries known vendor packages first (Topway, FYT, Microntek), then name matches, then the standard Android handler; holding a tile reassigns it; tiles for missing apps are dimmed. Night theme switches on the headlight (illumination) wire on Topway units and on Android night mode elsewhere. No internet permission. The home entry ships disabled until the user chooses "Set as Home", and the stock launcher is never disabled. 800×480 is not supported because the layouts do not fit. `official` (project claims) — https://github.com/donnyyu/CleanDash
- **DuoPanel** (`abdullah-erturk/DuoPanel-for-Android-Head-Unity-`, MIT, 3 stars). A split-screen helper, not a launcher. It starts Android's split screen for a saved pair of apps (30/50/70 percent), remembers the divider per pair, swaps sides, and restores the last pair at boot. It does this with an accessibility service plus an overlay, recommends Android 12L or later, and reports that behaviour varies by manufacturer, that setting the ratio can take seconds on slow hardware, that some apps leave split screen, and that head units may switch the accessibility service off after reboot. Its music panel runs in a separate process. `official` (project claims) — https://github.com/abdullah-erturk/DuoPanel-for-Android-Head-Unity-
- **Mini Car Launcher** (`jamal2362/Mini-Car-Launcher`, MIT, 9 stars). README gives no feature list; target is an AI-box device. No usable findings. `official` — https://github.com/jamal2362/Mini-Car-Launcher
- Other repositories on the topic page were not opened. One-line descriptions only, `unverified`: a launcher of about 1.25 MiB for Android 6.0.1 units, a "driving-cluster" launcher with prayer times, a BYD DiLink tool with a launcher, and several personal launchers.

### 3. Android Auto ("Coolwalk")

- Google's design documentation describes two states for the content area. In the dashboard, several apps share the screen: a map or main app, cards for ongoing tasks, and the navigation bar. A card exposes only the most-used functions of its app; tapping a card, toast, or notification expands that app to the whole content area, and a dashboard icon returns. `official` — https://developers.google.com/cars/design/android-auto/product-experience/system-ui/content-area
- The navigation bar sits below or beside the content and holds, in order: app launcher, assistant button, app dock of recent apps, notification badge, status (clock, signal, battery). The page includes an image captioned as the navigation bar for right-hand-drive vehicles; it does not explain how the layout differs. `official` — same URL.
- Cards resize for events: when a message arrives during navigation with music playing, the music area shrinks to make room for a message preview. `official` — same URL.
- Sizing rules: minimum touch target 76 × 76 dp, targets must not overlap; icon sizes 44, 36, and 24 dp for primary, secondary, tertiary. `official` — https://developers.google.com/cars/design/android-auto/design-system/sizing
- Launch review (2023-01-10): the dashboard opens with a map, a list of frequent destinations, and a media card. Once a destination is set, or after a few minutes of driving, the destination list disappears and the media card grows. Swiping the media card shows playlists and albums. Media controls take colour from album art. `web` — https://9to5google.com/2023/01/10/review-android-auto-dashboard/
- Criticisms in that review: only one map app supported the dashboard at launch; weather and temperature were removed from standard-width screens; the row of recent apps felt like wasted space; an always-visible media-control option in the bar was moved behind a setting and worked less consistently; the notification icon was less clear than the previous bell. `web` — same URL.
- Follow-up (2024-02-11): on most screens only one full app is visible at a time; the media tile shows the current track and a few controls, so choosing other music means opening the full app and losing the map. On large wide screens two apps can sit side by side and swap places. `web` — https://9to5google.com/2024/02/11/android-auto-dashboard-view-multiple-apps/
- Customization described by a how-to (2023-03-31): hide optional apps from the launcher while Maps, Phone, and Settings stay fixed; an optional bottom bar with always-visible media controls; wallpaper that appears behind the launcher and menus but not behind the dashboard. `web` — https://www.popsci.com/diy/android-auto-coolwalk/
- A taskbar with three locked icons and a fourth that becomes the most recently used app is reported by one press source. `web` (search snippet, page not fetched) — https://autoevolution.com/news/how-to-enable-taskbar-widgets-on-android-auto-coolwalk-214154.html

### 4. Android Automotive OS (AAOS) launcher

- The partner design framework for small landscape screens defines a top status bar (connectivity, profile, quick controls), a control bar with audio controls and a "mini player" media card, and a bottom system rail (app launcher, assistant, notifications, climate). System UI stays visible around the content at all times. Stated guidance: put frequent functions within the driver's reach, keep media and navigation controls always accessible to reduce menu diving, use dark theme in low light and light theme in direct sun, and do not show the same app in two layers at once. `official` — https://docs.partner.android.com/drivingux/automotive-os/design-frameworks/dashboard
- The AAOS media card shows metadata and album art, play/pause/skip, and custom actions supplied by the media app, plus optional queue and history panels. When metadata is missing, the corresponding views are hidden. The number of queue items can be limited while driving. `official` — https://source.android.com/docs/automotive/hmi/media/media-card
- Feasibility finding. The AOSP CarLauncher manifest requests `ACTIVITY_EMBEDDING`, `MANAGE_ACTIVITY_TASKS` (commented in the manifest as a system permission for registering a task organizer), `REORDER_TASKS`, `REMOVE_TASKS`, `START_TASKS_FROM_RECENTS`, `MEDIA_CONTENT_CONTROL`, `INTERNAL_SYSTEM_WINDOW`, and `INJECT_EVENTS`, and declares its own recents activity and a quick-step service. `official` — https://android.googlesource.com/platform/packages/apps/Car/Launcher/+/refs/heads/main/app/AndroidManifest.xml
  - Inference, not a documented statement: the live map card and the built-in recents screen of the AAOS launcher depend on permissions that are normally granted only to system or platform-signed apps. A launcher installed as an ordinary APK on an aftermarket unit should not be assumed able to embed another app's live UI in a home card or to offer a true recents screen. The OpenLauncher project's need for a platform-signed build for floating windows points the same way.
- A press report describes the AAOS home as a large map card beside a smaller media card, and a planned "App Cards" feature that would let apps supply their own home cards. `web` (search snippet; page returned 403) — https://www.androidauthority.com/android-automotive-app-cards-3567983

### 5. Platform limits that decide which patterns an ordinary launcher can copy

- Recents. `ActivityManager.getRecentTasks` and `getRunningTasks` are documented as no longer available to third-party applications; they return only the caller's own tasks and possibly non-sensitive ones such as home. `official` — https://developer.android.com/reference/android/app/ActivityManager
  - Consequence: a "recent apps" strip in an ordinary launcher has to be built from the launcher's own launch history (as Dashline does) or from usage-access data, not from the system task list. Whether usage-access is grantable on typical head units was not researched.
- Media. Listing active media sessions requires either the `MEDIA_CONTENT_CONTROL` permission or an enabled notification listener whose component name is passed to the call; sessions are returned in priority order. `official` — https://developer.android.com/reference/android/media/session/MediaSessionManager
  - Consequence: a persistent media bar is feasible without system privileges, but only after the user grants notification access, which is a manual step in system settings. Three of the open-source projects above state this as a setup friction point.
- Widgets. Hosting Android app widgets requires the device to declare the app-widgets feature, and a non-system host must launch the system bind prompt when direct binding is refused. `official` — https://developer.android.com/reference/android/appwidget/AppWidgetManager
  - Whether typical aftermarket units declare that feature was not researched.
- Split screen. No official statement was found on whether an ordinary launcher can start split screen for two chosen apps. The one project that does it uses an accessibility service and reports manufacturer-dependent results. `official` for that project's description only.

### 6. Apple CarPlay

- Apple's product page: the Dashboard is CarPlay's overview screen; third-party navigation apps can appear in it; users can set a wallpaper for it and rearrange the app order from the phone; voice is started by holding the steering-wheel voice button; CarPlay also works with the car's touch and physical controls. `official` — https://www.apple.com/ios/carplay/
- iOS 26 announcement (June 2025): a compact view for incoming calls that shows the caller without covering information such as upcoming directions; Tapbacks and pinned conversations in Messages; widgets and Live Activities in CarPlay. `official` — https://www.apple.com/newsroom/2025/06/apple-elevates-the-iphone-experience-with-ios-26/
- CarPlay Ultra extends CarPlay to all driver screens including the instrument cluster and adds radio and climate control. `official` — https://www.apple.com/ios/carplay/
- No source was read for the exact Dashboard tile arrangement, the dock of recent apps, or Apple's numeric layout rules. The Human Interface Guidelines page and the iPhone User Guide page returned no body text.

### 7. OEM UIs

#### Tesla

- The owner's manual pages on tesla.com returned HTTP 403 and were not read. All Tesla findings are labelled `web`: the first three bullets come from a third-party mirror of a Model Y manual, and the last three only from manual text quoted in search results, which could not be checked against the page.
- The bottom bar has a user-chosen "My Apps" area. Touch and hold any item to enter customization mode, drag items from the app tray into the bar, and remove an item by holding it and tapping its "X". When the area is full, adding one more removes the rightmost. `web` (manual mirror) — https://www.manualslib.com/manual/2602707/Tesla-Y-2019.html?page=8
- Controls (for example wipers and defrosters) appear in the tray only while customization mode is active, so the same bar can hold apps and vehicle controls. `web` (same mirror).
- Seat heaters chosen from the tray appear next to the temperature display rather than in the apps area. `web` (same mirror).
- A recent-apps slot shows the most recently used apps; the number shown shrinks as the user pins more, down to one. `web` (search snippet of manual text; page not read).
- The media player can be dragged down to a mini-player that shows the current track with play/pause and skip. `web` (search snippet; page not read).
- Navigation prompt volume is separate from media and call volume. `web` (search snippet; page not read).

#### Polestar and Volvo (Android Automotive based)

- Polestar 2 (2024 manual): the home view consists of four tiles showing recently used apps such as navigation, media, and phone. Tapping a tile expands that app and temporarily hides the others; swiping down inside a tile shows more apps of that kind. Selecting an app in the app view places it in its matching home tile. A status bar is at the top and a climate bar is at the bottom; swiping up on the climate bar opens the full climate view. While moving, some apps are deactivated and some messages are shortened. `official` — https://www.polestar.com/us/manual/polestar-2/2024/article/57895cfcfa3e7b68c0a8015125547be3
- A search summary of a Polestar manual page states that the fourth tile shows the most recently used app or function not covered by the other three; the page it came from is for a different model. `unverified` for Polestar 2.
- Polestar 4 (2026 manual; the Volvo EX90 page with the same article identifier returned 403 and was not read): the home view shows a navigation map and widgets side by side with a draggable vertical divider that sets how much space each takes. Press and hold a widget to enter edit mode, then change the number, order, and choice of widgets. The status bar and bottom bar are always visible in every view. `official` — https://www.polestar.com/us/manual/polestar-4/2026/47d2c97fd33effd3c0a8cc3718c999b7-655ba57eb6bd2eedc0a8b0971b5b532a-8664b2fa77a7e089c0a8296870d1a409

#### Rivian (R1T owner's guide, 2024-03-04 edition, pages 171–172)

- The app launcher is a tray at the bottom centre of the center display. Swiping its handle up shows an expanded app menu; tapping above the menu collapses it. `official` — https://assets.rivian.com/2md5qhoeajym/530xs9hu11xOKefT2JrvA5/01e74f218be21276c9852537e873a013/r1t-og-en-us-20240304.pdf
- Favourites in the tray are reordered by press-and-hold and drag; an app dragged from the expanded menu onto a slot replaces that favourite; dragging a favourite up into the menu reduces the number of favourite slots.
- The vehicle must be in Park to change the app order.
- The right-most tray slot is the most recently used app that is not already a favourite.
- Newly added apps are marked with a dot.
- A quick-controls panel for vehicle functions opens from a status-bar button or by swiping in from the left edge, and by default appears automatically when the vehicle is shifted into Park; this can be turned off.
- Auto-brightness keeps a user offset: with Auto on, the slider sets an offset relative to ambient light rather than a fixed level.
- Later Rivian software redesigns were not researched.

#### Mercedes MBUX "Zero Layer"

- The navigation app with its full function set stays at the centre of the display at all times. Suggestion modules (internally called "magic modules") appear on top of it when the system judges them relevant from context and user behaviour; more than 20 functions are offered this way, so that the driver does not have to scroll through submenus or give voice commands. `official` — https://group.mercedes-benz.com/innovation/digitalisation/connectivity/mbux-interior-assist.html
- The owner's manual states that suggestions depend on context and user behaviour and are configured in system settings. `web` (search snippet of manual text; the page itself returned no manual content) — https://mbusa.com/en/owners/manuals/eqs-suv-2022-11-x296-mbux/overview-and-operation/overview-of-the-mbux-multimedia-system
- Forum users report that holding the Home button switches back to a classic layout. `web` (search snippet) — https://mbworld.org/forums/c-class-w206/869693-upgrade-zero-layer.html

#### BMW iDrive 8.5 / Operating System 9 ("QuickSelect")

- BMW's press site redirected to a newsroom landing page, so the release text was not read directly. A press article dated 2023-03-09 reports from it: all relevant functions and information are placed on a single level; live widgets are stacked vertically on the driver's side, chosen with a swipe and configured individually; a dedicated icon returns to the home screen. `web` — https://paultan.org/2023/03/09/bmw-idrive-9-and-idrive-8-5-revealed/
- Search snippets of BMW's own release say the home screen gives quick access on a single level and that Operating System 9 is built on an Android Open Source Project stack. `web` (search snippet; release page not read) — https://www.press.bmwgroup.com/global/article/detail/T0410078EN/big-stage-for-interaction-and-information
- The bottom shortcut bar and the map-as-background behaviour that are commonly attributed to this UI were not confirmed by any source read in this pass.

### 8. Layout patterns across sources

| Pattern | Where it was found | Evidence | Usable by an ordinary launcher? |
|---|---|---|---|
| Home made of a few large cards (map or main card, media, one contextual card); tap a card to open the full app | Android Auto dashboard; Polestar 2 four tiles; AAOS home; StradaOS; Dashline | official | Yes for the launcher's own cards (clock, media, speed, shortcuts, own map). A card that shows another app's live UI is not confirmed possible. |
| Always-visible bar with launcher button, assistant, a few pinned apps, one or more recent apps, status | Android Auto navigation bar; Rivian app tray; AAOS system rail (Tesla bottom bar: web only) | official | Yes while the launcher is in front. Staying visible over other apps would need an overlay, which was not researched. |
| Pinned favourites plus an automatic "most recent, not already pinned" slot | Rivian (Tesla and Android Auto: web only) | official | Yes, from the launcher's own launch history. |
| Edit in place: press and hold to enter an edit mode, drag to reorder, resize, or remove | Rivian; Polestar 4; LiteDash; OpenLauncher; Dashline live editor (Tesla: web only) | official | Yes. |
| Persistent mini media player | AAOS control bar (Tesla mini-player and Android Auto optional bar controls: web only) | official | Yes, with notification access granted. |
| Map and widgets side by side with a user-draggable divider | Polestar 4 | official | Only with a map the launcher renders itself. |
| Map always present, suggestions layered on top | MBUX Zero Layer | official | Depends on an in-launcher map and on a prediction model; neither is cheap. |
| Player or widget column placed on a chosen side | StradaOS player left/right; OpenLauncher sidebar left/right/bottom (BMW driver-side widget column: web only) | official | Yes; needs a driver-side setting. |
| Bar position adapts to screen shape (bottom, side, compact) | Android Auto; StradaOS; OpenLauncher sidebar | official | Yes. |
| Two apps side by side | DuoPanel; LiteDash (claim only) (Android Auto on wide screens: web only) | official | Uncertain. Only documented route is an accessibility service with manufacturer-dependent results. |
| Reduced "driving" layout above a speed threshold | Dash Car Launcher; Polestar 2 (apps deactivated while moving); Rivian (edit only in Park) | official | Yes with a GPS speed source; needs hysteresis. |
| Recents screen (task switcher) | AAOS CarLauncher | official | No source shows this is possible without system permissions. |

## Feature ideas that matter to users

Each idea names where it was seen. No priority is assigned here.

1. **Card-based home with a fixed, small number of large cards.** Seen in Android Auto, Polestar 2, AAOS, StradaOS, Dashline. Why it matters: the driver sees navigation, media, and one more thing at a glance and reaches the full app in one tap; the launcher never needs more than two levels.
2. **Persistent bar: launcher, voice, pinned apps, one automatic recent slot, status.** Seen in Android Auto, Tesla, Rivian, AAOS. Why it matters: the last app used that is not pinned is the one most often wanted next; an automatic slot removes a trip to the app drawer.
3. **Edit in place with press-and-hold, blocked while moving.** Seen in Tesla, Rivian (Park only), Polestar 4, LiteDash, Dashline. Why it matters: users arrange the screen where they see it rather than in a settings tree, and the Park rule keeps editing out of driving.
4. **Media card that degrades gracefully.** Seen in AAOS (views hidden when metadata is missing), Dashline (controls drop out in a set order as the card shrinks), Dash Car Launcher (works with sources that publish no metadata, such as FM radio), StradaOS (Bluetooth gives no album art). Why it matters: on head units the most common sources are Bluetooth and the vendor radio, which publish the least metadata; a card that looks broken for them fails the main use case.
5. **Bar and player placement options: bottom, side, compact; driver side left or right.** Seen in StradaOS, OpenLauncher, Android Auto, BMW. Why it matters: aftermarket screens range from 800×480 to 1920×720 and 1280×480, and both left- and right-hand-drive cars exist; one fixed layout wastes space or puts controls out of reach.
6. **Layout templates per screen size.** Seen in LiteDash (7, 10, 11 inch templates); CleanDash lists verified resolutions and excludes 800×480. Why it matters: a sensible default on first run avoids manual layout work on a small touch screen.
7. **Vendor-aware default shortcuts with safe fallback.** Seen in CleanDash (vendor packages first, then name match, then the standard handler), StradaOS (factory radio, camera, Bluetooth, files kept reachable), Dash Car Launcher (missing apps dim instead of crashing). Why it matters: the factory radio, Bluetooth, and camera apps are how the unit's hardware is reached; a launcher that hides them makes the unit worse.
8. **One-tap entries for the unit's Android Auto and CarPlay receiver apps, and a media card that steps aside while projection is active.** Launch entries seen in StradaOS, LiteDash, and OpenLauncher (app library that lists hidden receiver apps); the media card switching to a plain shortcut during projection is seen in OpenLauncher only. Why it matters: many owners use the launcher only between projection sessions; finding the hidden receiver app is a known annoyance, and a second set of media controls during projection is confusing.
9. **Driving layout above a speed threshold, with hysteresis.** Seen in Dash Car Launcher (30 km/h in, 18 km/h out). Why it matters: fewer, larger targets while moving; the two thresholds prevent the layout from flipping at a steady speed near the limit.
10. **Day/night with several triggers and an offline fallback.** Seen in OpenLauncher (offline sunrise/sunset), LiteDash (time, light sensor, headlights), CleanDash (illumination wire), FCC (sunrise/sunset auto-brightness), Rivian (auto-brightness with a user offset). Why it matters: a bright screen at night is the most common comfort complaint in a car, and many units have no light sensor and no network.
11. **Screen off and idle dimming from the home screen.** Seen in Dash Car Launcher (long-press the clock, tap to wake; idle dim). Why it matters: night driving without turning the unit off.
12. **Resume the last audio source after the unit wakes.** Seen in FCC (paid feature), Kesh launcher (resume on startup). Why it matters: head units sleep and wake with the ignition, and silence after every start is a daily irritation.
13. **Speed-dependent volume and separate navigation-prompt volume.** Seen in FCC (thresholds), Tesla (separate navigation volume), FCC (lower media during voice input). Why it matters: road noise rises with speed; drivers otherwise adjust volume by hand repeatedly.
14. **Steering-wheel voice button handling and Back/Home mapping.** Seen in FCC (voice button, double-press action, accessibility-based Back and Home). Why it matters: wheel buttons are the safest input in the car. Feasibility on specific units is not established.
15. **Optional vehicle features that cost nothing when off.** Seen in LiteDash (features off by default, with the claim that disabled features use no memory or permissions), StradaOS (OBD and navigation off by default). Why it matters: matches the weak-hardware goal and keeps the permission list short for users who want only a launcher.
16. **OBD panel behaviours: alert-driven overlay, plain-language fault codes offline, simulated vehicle, adapter guide.** Seen in StradaOS; LiteDash adds readiness monitors and trip logging. Why it matters: the alert overlay delivers value without the user watching gauges; the simulated vehicle lets users (and tests) exercise the feature without hardware; the guide addresses the most common failure, an incompatible adapter.
17. **Gauges that accept either GPS or OBD as the data source.** Seen in LiteDash. Why it matters: the same speedometer widget works on day one with GPS and improves when a vehicle data source is added, which fits a plugin-based data-provider design.
18. **Frequently used apps strip and hide-app in the drawer.** Seen in Dashline; hide apps also in StradaOS and Android Auto. Why it matters: head units ship with many vendor apps the user never opens.
19. **First-run wizard that explains each permission before asking, and never disables the stock launcher.** Seen in OpenLauncher, Dashline, StradaOS, CleanDash, Dash Car Launcher. Why it matters: notification access, location, and default-home are all manual grants on these devices; a failed setup leaves a blank media card and no speed. Keeping the stock launcher is the user's way back.
20. **A user-visible performance switch for the heaviest element.** Seen in StradaOS (disable live map under Performance; the speedometer continues). Why it matters: direct precedent for a performance level setting, and it identifies the live map as the first thing to gate.
21. **Head-unit vitals widget (CPU load, memory pressure, temperature).** Seen in OpenLauncher. Why it matters: gives the user and a "Recommend" function real signals on unknown hardware.
22. **GPS robustness details.** Seen in Dash Car Launcher (dash after 5 seconds without a fix; under 3 km/h shown as zero), OpenLauncher (offset calibration), StradaOS (antenna hint and a map diagnostics screen). Why it matters: cheap GPS receivers drift and lose fix; a speedometer that shows 2 km/h while parked looks broken.
23. **Compact incoming-call presentation that does not cover the main card.** Seen in CarPlay (iOS 26). Why it matters: a full-screen call sheet hides the next turn at the moment the driver may need it.
24. **Split view with a draggable divider between the main card and the widget column.** Seen in Polestar 4. Why it matters: one gesture trades map space for widget space instead of a layout chooser. Applicable only to content the launcher draws itself.

### Patterns to avoid

Drawn only from findings above.

1. **Unlimited free-form customization as the default experience.** Car Launcher Pro is described as slow with many widgets, hard to learn, and easy to turn into a distracting screen (`web` / `unverified`). A small number of well-made layouts with in-place editing is the pattern the OEM sources use instead.
2. **Hiding the unit's factory apps.** Radio, Bluetooth, camera, and the projection receiver apps are how the hardware is reached; StradaOS, CleanDash, and OpenLauncher all take care to keep them reachable (`official`).
3. **Disabling or replacing the stock launcher without a way back.** CleanDash and Dash Car Launcher both keep the stock launcher available; default-home loss is a reported problem (`official` / `web`).
4. **A media card that only works with full metadata.** Bluetooth and FM sources publish little or none (`official`, StradaOS and Dash Car Launcher); StradaOS has open user reports about missing cover art and unresponsive controls (`web`).
5. **Duplicate media controls while a projection session is running.** OpenLauncher replaces its player with a shortcut in that state (`official`).
6. **Heavy visuals with no off switch.** Live map, translucent cards, and 3D vehicle views; StradaOS already documents turning the live map off on slow units (`official`).
7. **Promising recents, live app cards, or floating windows that need system permissions.** See section 5 and the AAOS manifest (`official`).
8. **Split screen driven by an accessibility service as a core feature.** Manufacturer-dependent, slow on weak hardware, and can be switched off by the unit after reboot (`official`, DuoPanel's own description).
9. **Layout that changes at a single speed threshold.** Dash Car Launcher uses two thresholds to stop flicker (`official`).
10. **Editing the layout while the vehicle is moving.** Rivian restricts reordering to Park (`official`).
11. **Full-screen interruptions that cover navigation.** CarPlay moved incoming calls to a compact view for this reason (`official`).
12. **Demoting always-visible media controls or removing glanceable weather to make room for a recent-apps row.** Both drew criticism in Android Auto reviews (`web`).
13. **Changing what a paid tier includes after purchase, ads after payment, or purchases that do not restore.** Car Dashdroid user complaints (`web`).
14. **A notification or button label that does not match its action.** Car Dashdroid user complaint (`web`).
15. **A bundled minimap that is weaker than the user's navigation app.** Car Launcher Pro's minimap draws complaints for few options and a jumpy refresh (`web`); StradaOS users ask for speed limits, street names, 3D, and a lower arrow position (`web`), showing how quickly a built-in map attracts navigation-app expectations.

## Pain points

- **Clutter and learning curve in highly customizable launchers.** Reported for Car Launcher Pro (clunky menus; slow with many widgets; easy to build a distracting screen). `web` / `unverified`.
- **Crashes and a weak built-in minimap.** Car Launcher Pro reviews dated 2025-10-09. `web`.
- **Monetization that breaks trust.** Car Dashdroid: ads after a premium purchase, lifetime purchase converted to subscription, purchases not restored on a new device. `web`. StradaOS reports an unaffiliated site selling a "Pro" version under its name. `official` (project statement).
- **Default-home does not stick.** FCC user report of the stock launcher appearing at startup; CleanDash warns the home choice can be lost if the unit is restarted too soon; Kesh notes units that hide the home-app setting. `web` / `official`.
- **Manual permission grants.** Notification access for media must be enabled by hand in system settings; some units need ADB for it; DuoPanel reports head units switching its accessibility service off after reboot. `official` (project statements).
- **Bluetooth and vendor-app audio quirks.** No album art over Bluetooth; leaving the vendor Bluetooth app with Back stops playback; on some brands the Bluetooth music app must be opened for audio to route. `official` (StradaOS).
- **Projection dashboards hide too much.** Android Auto: only one full app at a time on most screens; choosing other music hides the map; weather removed on standard screens; a recent-apps row some users find wasteful; preferred always-visible media controls demoted to a setting. `web`.
- **Android version and hardware misreporting.** Units that advertise a newer Android than they run (StradaOS, Kesh). `official` (project statements).
- **Small or unusual screens.** CleanDash does not fit 800×480; StradaOS needed a dedicated side mode for 1280×480. `official`.
- **Split screen is fragile.** Manufacturer-dependent behaviour, slow ratio changes on weak hardware, apps that drop out of split. `official` (DuoPanel).
- **Stale or abandoned competitors.** FCC's last listed version is from June 2023; Car Dashdroid has had no update since July 2024 and is reported removed from the store. `web`.

## Risks

- **Copying system-launcher patterns that need system permissions.** The AAOS launcher's live map card and recents rely on permissions an ordinary APK should not be assumed to receive. A specification that promises "another app's live map in a home card" or a task switcher may be unbuildable on stock aftermarket firmware.
- **Recents can only be approximated.** The platform no longer gives third-party apps the task list. A recents feature has to be defined as "recently launched from this launcher" (or usage-access based), and users may notice the difference.
- **Media bar depends on a user-granted permission.** Without notification access there is no session list. The first-run flow and the empty state of the media card carry real weight.
- **GPU cost of OEM visuals.** Live map backgrounds, translucent "glass" cards, album-art colour extraction, and 3D vehicle views appear in several of the sources. StradaOS already tells users on slow units to turn the live map off. On the weakest units these belong behind the performance level, or should be left out.
- **Prediction-based home (Zero Layer style).** It needs usage data and a relevance model, and a wrong suggestion costs attention. No source was found for how well it works for users.
- **Split screen through an accessibility service.** Fragile across manufacturers, can be disabled by the unit after reboot, and an accessibility service is a significant trust request.
- **Vendor coupling.** Radio control, headlight detection, and auto-return-to-front are implemented per vendor in the open-source projects (three or four named platforms each). Coverage will be partial for a long time, and each adapter needs a real unit to verify.
- **Licences.** StradaOS, LiteDash, and Dashline are GPL-3.0. Reading them for behaviour is fine; reusing their code would bind this project to the same licence. OpenLauncher, Kesh, CleanDash, Dash Car Launcher, and DuoPanel are MIT. LiteDash excludes its name and logo from the licence.
- **Evidence quality for the commercial launchers.** Car Launcher Pro and FCC findings rest on listing mirrors and one unreliable comparison article. Requirements should not cite them as verified competitor behaviour.
- **Touch-target gap.** Google's Android Auto guidance sets a 76 dp minimum target, larger than the 48 dp currently proposed in this project's non-functional requirements. This is a fact for the analyst and architect to weigh, not a recommendation.
- **Name confusion.** Two parties use the StradaOS name and each calls itself official. Until the user confirms which one is meant, StradaOS findings should be cited with the exact URL they came from, and no APK from either source should be treated as trusted.

## Gaps

- **StradaOS identity:** two sources claim the name (a GitHub project and stradaos.com), each calling itself official. No store listing and no independent user forum were found. Which one the project plan refers to is not established. No hands-on test.
- **Car Launcher Pro official feature list, current price, and changelog:** no source read. The Play listing body and the XDA thread were not readable.
- **FCC Car Launcher current store status, changelog after June 2023, and forum feedback:** no source read. The Play URL returned 404; the XDA thread returned 403; no Russian-language forum source was found before the search budget ran out.
- **Car Dashdroid removal date:** two dates exist (2026-01-20 from the tracker read in this pass, 2026-01-11 in earlier notes). Reason for removal: no source found.
- **CarPlay Dashboard layout details, dock and recents behaviour, and Apple's numeric layout rules:** no source read.
- **Volvo EX90:** page blocked; not read.
- **Tesla:** official manual pages blocked; findings rest on search-quoted manual text and a mirror of an older manual, all labelled `web`. Current software layout, card behaviour, and user complaints about its redesigns: no source read.
- **BMW:** press release not read directly; bottom shortcut bar and map background not confirmed.
- **Mercedes:** how many suggestion modules show at once, and how users dismiss or disable individual suggestions: no source found.
- **Rivian:** only the March 2024 owner's guide was read; later interface changes not researched.
- **AAOS:** the launcher customization documentation on source.android.com was not found (the guessed URL returned 404). Whether CarLauncher is platform-signed was inferred from its permission list, not read from its build file. The "App Cards" report was not readable.
- **Platform feasibility not yet answered from official documentation:** whether an ordinary launcher can start split screen for two apps; whether any public API lets a launcher embed another app's activity in its own layout; whether usage-access is available on typical head units; whether typical head units declare the app-widgets feature; whether an overlay bar that persists over other apps is acceptable on these units.
- **Open-source projects:** last-commit dates were not visible; 14 of 34 repositories on the topic page were not listed; none of the performance claims (APK size, memory, 1 GB RAM suitability) were measured.
- **No hands-on verification of anything in this file.**

## Verified behaviors (official sources read in this pass)

- Android Auto's dashboard combines a main app, task cards, and a navigation bar; cards expose only key functions and expand to the full app on tap; the bar holds launcher, assistant, recent-apps dock, notifications, and status; minimum touch target is 76 × 76 dp.
- AAOS small-landscape framework keeps a status bar, a control bar with a mini media player, and a system rail visible at all times.
- The AOSP CarLauncher requests task-management and activity-embedding permissions and ships its own recents activity.
- Third-party apps cannot read the system recent-task list; active media sessions are readable with an enabled notification listener.
- Polestar 2 home is four tiles of recent apps by category, with climate fixed at the bottom; Polestar 4 home is a map plus widgets with a draggable divider and press-and-hold edit mode.
- Rivian's app tray has user-ordered favourites, a right-most "most recent non-favourite" slot, a Park-only rule for reordering, and a quick-controls panel that appears on shifting to Park.
- Mercedes Zero Layer keeps navigation centred and layers context-driven suggestions on top.
- CarPlay in iOS 26 adds a compact incoming-call view, widgets, and Live Activities.
- A GPL-3.0 project named StradaOS exists on GitHub and its maintainers claim the features listed in section 2. A separate site, stradaos.com, also claims to be the official StradaOS. Which is the product the plan refers to is not verified, and none of the features were tested.

## Open questions

0. Which StradaOS does the project plan mean: the GitHub project (`lordnordic-debug/StradaOS`) or the product at stradaos.com? Only the user can settle this.
1. Can an ordinary (non-system) launcher on the target units start split screen, or embed another app's UI in a home card? If not, is a launcher-drawn map in scope?
2. Is "recently launched from this launcher" an acceptable definition of recents?
3. Should the persistent bar exist only on the home screen, or also over other apps (overlay)?
4. Which touch-target minimum applies: the current 48 dp or the 76 dp in Google's car guidance?
5. Is an in-launcher map wanted at all, given its cost on weak hardware and the fact that Car Launcher Pro's minimap draws complaints?
6. Which vendor platforms get default-shortcut profiles and radio or headlight adapters first?
7. Can a tester install StradaOS, LiteDash, OpenLauncher, Car Launcher Pro, and FCC on a real unit to turn the claims above into `hands-on` findings?

Next owner: analyst — turn the feature ideas and risks into catalog rows and decide which need the architect's feasibility check first (items 1–3 above).
