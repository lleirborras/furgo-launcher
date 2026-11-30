# Research: performance engineering for weak Android hardware

Research pass dated 2026-11-30. Owner: researcher. Feeds: analyst (and architect for budgets).

Evidence labels used throughout:

- `official` — vendor or platform documentation (developer.android.com, source.android.com, perfetto.dev, AOSP).
- `web` — blog, marketplace listing, forum post, or other secondary write-up.
- `hands-on` — a device test recorded by the user or tester. **No finding in this document is hands-on.** Nothing here has been measured on a head unit.
- `unverified` — an inference, a conflict between sources, or a claim I could not confirm.

## 1. Question

What makes an Android launcher smooth on weak CPUs with 1–2 GB of RAM, which of those techniques are backed by evidence, how should performance be measured, what numeric budgets are realistic, and how can the launcher detect device capability at runtime in order to recommend a Low / Medium / High performance level?

## 2. Method

- About 25 web searches and about a dozen page fetches, all with generic queries (no project or user details).
- Primary sources read in full: Android developer documentation on app startup, slow rendering, Android vitals thresholds, Baseline Profiles (overview and debugging), Compose performance and hero benchmarks, Macrobenchmark (overview and metrics), the `ActivityManager` reference, and the AOSP thermal mitigation page.
- Secondary sources used only through search summaries (not opened in full): Perfetto FrameTimeline docs, JankStats and FrameMetrics reference, the Thermal API guide, the overdraw and bitmap memory guides, the R8 blog post, the App Startup library docs, the Android 17 memory-limit pages, lmkd and low-RAM pages, Launcher3 icon cache write-ups, and head-unit forum threads. Claims taken from summaries are marked where the distinction matters.
- Not done: no device was tested, no APK was built, no source code on cs.android.com was read directly.

## 3. Findings

### 3.1 Views versus Jetpack Compose

1. `official` Google's hero benchmarks compare a Views app and a Compose app (the open-source Pokedex app) on a **Pixel 6 running Android 17, with locked CPU and GPU clocks, release build with R8, fully pre-compiled**. Results for Compose 1.13:
   - Time to initial display: Compose 147.65 ms, Views 152.87 ms (Compose 3.4% faster).
   - Time to full display: Compose 202.79 ms, Views 180.32 ms (**Compose 12.5% slower**).
   - Scroll jank: 0 percentage points of excess jank over Views since Compose 1.9.0. Compose 1.3 to 1.8 showed +0.21 to +0.42 percentage points on a Pixel 3a.
   Source: https://developer.android.com/develop/ui/compose/performance/herobenchmark
2. `official` The same page states the Compose team is "actively working to improve the startup latency".
3. `official` Compose is shipped as a library, not as part of the platform, so its code is interpreted or JIT-compiled on first use unless a Baseline Profile is installed and compiled. Compose ships a default profile for its own library code only; app code needs its own profile. Sources: https://developer.android.com/develop/ui/compose/performance , https://developer.android.com/develop/ui/compose/performance/baseline-profiles
4. `official` In a Compose app the cost of `Activity.onCreate` "often comes from the initial composition"; a deep hierarchy or heavy work in composables increases it. Source: https://developer.android.com/topic/performance/vitals/launch-time
5. **Limits of this evidence.** The hero benchmarks are not evidence for head-unit hardware. They use a flagship-class phone, full ahead-of-time compilation, and locked clocks. They say nothing about the slow quad-core chips sold in budget head units, about interpreted or JIT first runs, or about 1–2 GB devices. I found **no published Views-versus-Compose comparison on low-end hardware** from Google or from a third party. This pass gives no verdict on Views versus Compose; it can only be settled by running the same Macrobenchmark on the weakest target unit.
6. `web` One developer write-up describes a Compose app that was slow on first launch and fast on the second, with no hotspot in the profiler, and attributes it to interpreted code and late JIT warm-up. It reports no device or numbers. Source: https://dev.to/vio_di_code/jetpack-compose-performance-macrobenchmark-baseline-profile-373b
7. `web` (Android Developers Medium) A custom Baseline Profile improved outlier frames by about 21% on one Compose/View interop screen, on a high-end test setup. Source: https://medium.com/androiddevelopers/faster-jetpack-compose-view-interop-with-app-startup-and-baseline-profile-8a615e061d14

### 3.2 Frame pipeline: UI thread, RenderThread, and what makes frames slow

All items in this subsection are `official`, from https://developer.android.com/topic/performance/vitals/render unless another URL is given.

1. A frame must be produced in under 16 ms for 60 fps. Missing the window drops the whole frame; it is not shown 1 ms late.
2. Rendering has two phases: **Record View#draw** on the UI thread, then **DrawFrame** on the native `RenderThread`. Some canvas operations are cheap to record but expensive on the `RenderThread`.
3. Expensive `RenderThread` work called out by name:
   - Animating large `Path` objects: paths are drawn on the CPU and uploaded to the GPU, so editing a large path every frame defeats caching. `drawRect`, `drawCircle`, `drawRoundRect`, `drawLines` are cheaper.
   - `Canvas.clipPath()` "triggers expensive clipping behavior, and must generally be avoided"; draw a shape with a `BitmapShader` instead.
   - Bitmap uploads: a bitmap is uploaded to the GPU the first time it is shown, which "can take several milliseconds". A bitmap much larger than its on-screen area wastes upload time and memory. `Bitmap.prepareToDraw()` (Android 7.0+) triggers the upload early while the `RenderThread` is idle.
4. Painting into a bitmap on the UI thread uses CPU rendering and should be moved to a background thread or replaced by draw-time shaders.
5. Animate draw properties (`translationX/Y/Z`, `rotation`, `alpha`) rather than layout properties (padding, margins); animating layout "is likely to cause dropped frames".
6. Nested `RelativeLayout` or weighted `LinearLayout` can cause multiple measure passes and `O(n^2)` behaviour with nesting depth.
7. Binder calls are "one of the most common reasons for the UI thread to stop running". Even `Display.getRefreshRate()` can trigger a binder transaction. `adb shell am trace-ipc start` / `stop --dump-file` captures binder call stacks.
8. Allocation in a per-frame path adds garbage-collection work; the page shows a 94 ms GC on `HeapTaskDaemon`.
9. Startup and screen transitions are a recognised exception: "it's normal for the initial frame to take longer than 16ms to draw". This is why frozen frames (over 700 ms) are tracked separately. "No frames in your app should ever take longer than 700ms."
10. A debuggable build is not representative: ART disables important optimisations in debug builds.

Compose-specific equivalents (`official`, https://developer.android.com/develop/ui/compose/performance): stable `key` and `contentType` on lazy layouts, deferring state reads into lambdas, lambda-based modifiers such as `Modifier.offset { }` for fast-changing state, `remember` for expensive calculations, and no backwards writes.

### 3.3 Overdraw

1. `official` The "Debug GPU overdraw" developer option colours the screen: true colour means no overdraw, blue 1x, green 2x, pink 3x, red 4x or more. Source: https://developer.android.com/studio/profile/dev-options-overdraw
2. `official` (from a search summary of https://developer.android.com/topic/performance/rendering/overdraw ) The recommended fixes are removing unneeded backgrounds and flattening the view hierarchy.
3. No source found that gives a numeric overdraw budget. Any overdraw target in a spec is a proposal, not a sourced number.
4. No source found that measures the cost of blur, translucency, or shadows on head-unit GPUs. These are the obvious candidates for a performance level to switch off, but their cost on target hardware is `unverified` until measured.

### 3.4 Bitmaps and icon caching

1. `official` Per-pixel memory: `ARGB_8888` is 4 bytes per pixel; `RGB_565` is 2 bytes per pixel with no alpha. `Bitmap.Config.HARDWARE` (API 26) keeps the bitmap only in graphics memory, is always immutable, and is "optimal for cases, when the only operation with the bitmap is to draw it on a screen"; reading pixels back is very expensive. Sources: https://developer.android.com/topic/performance/memory/guide/bitmaps , https://developer.android.com/reference/android/graphics/Bitmap.Config
2. Arithmetic from the 4 bytes per pixel figure (derived, not a sourced claim):
   - One 192 x 192 icon in `ARGB_8888` is about 0.14 MB; 100 such icons are about 14 MB; at 96 x 96 the same 100 icons are about 3.5 MB.
   - One full-screen `ARGB_8888` image is about 3.5 MB at 1280 x 720, 2.3 MB at 1024 x 600, and 7.9 MB at 1920 x 1080.
   The practical point is that icon resolution and wallpaper handling dominate a launcher's bitmap memory, and both are controllable.
3. `official` Loading and decoding bitmaps and rasterising `VectorDrawable` objects are listed among the common causes of slow activity start. Source: https://developer.android.com/topic/performance/vitals/launch-time
4. `web` AOSP Launcher3's icon cache, as described in secondary write-ups and fork commit diffs: icons are loaded on a dedicated background (model) executor, cached in an SQLite database so they survive restarts, and a low-resolution placeholder is used until the full icon is needed; database read errors are treated as cache misses rather than crashes. I did not read the AOSP source directly. Sources: https://aospbooks.github.io/aosp-internal-book/48-launcher3/ , https://gerrit.omnirom.org/plugins/gitiles/android_packages_apps_Launcher3/+/4ec390e490dfb1503909853eb55df85f79e9813a%5E%21
5. `official` `ActivityManager.getLauncherLargeIconSize()` and `getLauncherLargeIconDensity()` exist to give a launcher the preferred icon size and density. Source: https://developer.android.com/reference/android/app/ActivityManager

### 3.5 RecyclerView tuning

All `official`, from https://developer.android.com/topic/performance/vitals/render

1. Do not call `notifyDataSetChanged()`, `setAdapter()`, or `swapAdapter()` for small updates; use `DiffUtil` or `SortedList`.
2. `onBindViewHolder` "must be straightforward and take much less than one millisecond for everything but the most complex items".
3. Share one `RecycledViewPool` between nested horizontal lists, and call `setInitialPrefetchItemCount()` with the number of visible items.
4. Keep the number of view types low; change icon, colour, or text at bind time rather than adding a type, which also reduces memory.
5. Prefetch does inflation ahead of time while the UI thread is idle (API 21+).
6. A trace marker costs roughly 10 microseconds; do not add markers to methods called dozens of times per frame.

### 3.6 Startup: App Startup library, Baseline Profiles, R8

1. `official` Two metrics: time to initial display (TTID, first frame, reported automatically as the `Displayed` logcat line) and time to full display (TTFD, reported only when the app calls `reportFullyDrawn()` or the Compose `ReportDrawn*` APIs). Source: https://developer.android.com/topic/performance/vitals/launch-time
2. `official` Android vitals treats startup as **excessive** at 5 s or more (cold), 2 s or more (warm), and 1.5 s or more (hot), measured as TTID. These are ceilings that trigger a warning, not targets. Source: https://developer.android.com/google/play/vitals/launch-time
3. `official` Recommended remedies: lazy initialisation, no heavy work in `Application.onCreate`, flatten the UI, defer non-critical UI, and "load and display your UI with placeholder data first". Disk I/O during initialisation is named as a blocker. Same source as item 1.
4. `official` The App Startup library replaces one `ContentProvider` per library with a single `InitializationProvider`, and supports lazy (manual) initialisation through `AppInitializer.initializeComponent()`. A 2020 Android Developers blog post puts the saving at roughly 2 ms per removed provider. Sources: https://developer.android.com/topic/libraries/app-startup , https://android-developers.googleblog.com/2020/07/decrease-startup-time-with-jetpack-app.html
5. `official` Baseline Profiles "improve code execution speed by about 30% from the first launch" by avoiding interpretation and JIT for the listed code paths. Android Gradle Plugin 8.2 added R8 rule rewriting (about 30% more method coverage, about 15% more performance) and Startup Profiles for DEX layout (a further roughly 15% startup improvement). The compiled profile must be under 1.5 MB. Source: https://developer.android.com/topic/performance/baselineprofiles/overview
6. `official` **Sideloading changes how the profile gets applied.** The documentation says:
   - "Non-Google-Play-Store app distribution channels might not support using Baseline Profiles at installation. Users of apps installed through these channels don't see the benefits until background dexopt runs — which is likely overnight." (overview page, Known issues)
   - "When the app is installed using other tools, the Jetpack ProfileInstaller library is responsible for enqueueing the profiles for compilation during the next background DEX optimization process." (debug page)
   - Forced compilation: `adb shell cmd package compile -r bg-dexopt PACKAGE_NAME`. State check: `adb shell dumpsys package dexopt | grep -A 2 PACKAGE_NAME`, where `speed-profile` means a compiled profile is in use and `verify` means it is not.
   - `ProfileVerifier` reports the state from inside the app (for example `RESULT_CODE_COMPILED_WITH_PROFILE` or `RESULT_CODE_PROFILE_ENQUEUED_FOR_COMPILATION`); it supports Android 9 (API 28) and higher only.
   - On Android 7 to 8.1, profiles are installed by `androidx.profileinstaller` on first run.
   Source: https://developer.android.com/topic/performance/baselineprofiles/debug-baseline-profiles
7. `unverified` The same debug page is internally inconsistent about install-time compilation: one paragraph says Play Store installs are compiled "during background device updates rather than at install time", while the result-code text says compilation "is performed during installation" for Play Store or package-manager installs on Android 9+. Which applies to an APK installed through the system package installer on a head unit must be checked with `dumpsys package dexopt` on a real unit.
8. `unverified` (my inference, not a sourced claim) A head unit loses power or suspends when the ignition is off, so the idle background dexopt pass that the documentation expects "overnight" may run rarely or never. If so, a sideloaded launcher could stay in interpreted/JIT mode for a long time. No source found on when background dexopt runs on head units.
9. `official` (Android Developers blog, November 2025) R8 has defaulted to full mode since AGP 8.0. `proguard-android.txt` contains `-dontoptimize` and is dropped in AGP 9.0; use `proguard-android-optimize.txt`. Disney+ reported 30% faster startup and 25% fewer user-perceived ANRs after enabling R8 full mode. Source: https://android-developers.googleblog.com/2025/11/use-r8-to-shrink-optimize-and-fast.html
10. `unverified` The same post is reported to cite Reddit figures (40% faster cold start, 25% better frame rendering, 14% smaller app). I saw these only in a search summary of a translated page; confirm on the English page before citing.

### 3.7 Memory: device signals, budgets, and process priority

1. `official` `ActivityManager.isLowRamDevice()` (API 19): "Exactly whether a device is low-RAM is ultimately up to the device configuration, but currently it generally means something with 1GB or less of RAM. This is mostly intended to be used by apps to determine whether they should turn off certain features that require more RAM." Source: https://developer.android.com/reference/android/app/ActivityManager
2. `official` `ActivityManager.getMemoryClass()` returns the approximate per-app heap limit in megabytes ("how hard a memory limit you should impose on your application"); `getLargeMemoryClass()` may be the same value on constrained devices. `getMemoryInfo()` returns the system memory state. Same source.
3. `official` `onTrimMemory()` signals good moments to release memory; `TRIM_MEMORY_UI_HIDDEN` arrives when all of the app's UI is hidden, and a decoded-bitmap cache is the documented example of what to trim. Hot-start speed suffers if objects were purged and must be rebuilt. Sources: https://developer.android.com/games/optimize/memory-allocation (bitmap-cache example, seen only in a search summary of a translated copy), https://developer.android.com/guide/topics/androidgo/optimize-memory (`TRIM_MEMORY_UI_HIDDEN` meaning, search summary), https://developer.android.com/topic/performance/vitals/launch-time (hot start)
4. `official` Google's Android (Go edition) guidance gives **no numeric memory or startup target**. It asks teams to set their own KPIs and thresholds, benchmark, and block releases that miss them. It recommends `adb shell dumpsys meminfo` for a per-category breakdown and `adb shell dumpsys activity lmk` to inspect low-memory-killer activity. Sources: https://developer.android.com/guide/topics/androidgo/optimize , https://android-developers.googleblog.com/2022/10/optimize-for-android-go-edition-lessons.html
5. `web` In AOSP's process list the home app has its own priority bucket (`HOME_APP_ADJ = 600`), which is killed after cached processes (900+) and the previous app (700). The launcher is therefore protected relative to background apps but is still killable while another app is in the foreground. This comes from secondary blog posts, not from the current AOSP source. Sources: https://xckevin.github.io/en/blog/android-process-oom-adj-lmk/ , https://medium.com/@promode7/b3a710eefb28
6. `official` lmkd is the low-memory killer; OEMs can tune its thresholds. Source: https://source.android.com/docs/core/perf/lmkd
7. `official` Android 17 introduces per-app memory limits based on device RAM; an app over its limit has pages forced into zRAM, is slowed, and may be terminated. Rollout started on Pixel devices. The thresholds per RAM class were not retrieved. This matters only for head units that reach Android 17. Sources: https://developer.android.com/about/versions/17/behavior-changes-all , https://developer.android.com/blog/posts/preparing-your-app-for-broader-memory-limits
8. No source found for a published resident-memory figure for any launcher on a 1–2 GB device. The existing 150 MB target (NFR-PERF-005) has no external source to confirm or contradict it.

### 3.8 Thermal throttling in a hot car

1. `official` Android 10 introduced the thermal framework and the `PowerManager` thermal status listener. Status codes run from `THERMAL_STATUS_NONE` (0) to `THERMAL_STATUS_SHUTDOWN` (6). `MODERATE` means throttling that affects foreground activities and "apps should reduce power right away"; `SEVERE` means heavy throttling "possibly causing display stutter or audio jitter". Source: https://source.android.com/docs/core/power/thermal-mitigation
2. `official` `PowerManager.getThermalHeadroom()` arrived in Android 11 (API 30). A headroom above 1.0 suggests `SEVERE` or worse. A steady `THERMAL_STATUS_NONE` "doesn't necessarily mean the device isn't being thermally throttled. It could mean that getCurrentThermalStatus() is not supported on the device." The guide recommends checking that the first headroom reading is not 0 or NaN before trusting the API. Source: https://developer.android.com/games/optimize/adpf/thermal
3. `unverified` The exact API level of the Java method `getCurrentThermalStatus()` was not confirmed on the `PowerManager` reference page; the AOSP page says Android 10, the games guide dates "the Thermal API" to Android 11.
4. Consequences for head units: units that are really on Android 8.1 or 9 (see 3.9) have no thermal API at all. Whether head-unit vendors implement the Thermal HAL on Android 10+ units: **no source found**.
5. `web` Forum reports of head-unit overheating exist but are anecdotal: one owner reports a unit that overheated on a long trip and went into a boot loop, and the thread is about retrofitting a fan. I found no thread documenting CPU throttling curves, temperatures, or frame-rate loss on a named head-unit platform. Source: https://wranglertjforum.com/threads/how-to-fix-an-overheating-android-head-unit.32646/
6. No source found for a sysfs thermal-zone fallback that works across head-unit vendors.

### 3.9 Target hardware reality (aftermarket head units)

Everything here is `web` or `unverified`. None of it is hands-on.

1. `web` Sellers misreport the Android version. A Team-BHP owner found a unit sold as Android 9.1 reporting 8.1 in system tools. A Global Sources listing for an 8227L board states "Android 10.0 (10.0 is fake, the real one is 8.1), 4 Core, 1G+16G". Sources: https://www.team-bhp.com/forum/car-entertainment/276530-identifying-fake-android-head-unit.html , https://exhibitions.globalsources.com/products/HK/7-mp5_1191127585/
2. `web` Sellers misreport RAM. Forum posts describe units with 1 GB of RAM patched to show 2 GB in Android Settings, and a unit advertised as 8 GB / Android 14 that contained 4 GB and an older Android. A RAM-testing app, not the Settings screen, exposed one of them. Sources: same Team-BHP thread; https://cleanfleetreport.com/?p=62289
3. `unverified` Whether `ActivityManager.MemoryInfo.totalMem` or `/proc/meminfo` is also spoofed on such units is unknown. No source found.
4. `web` The 8227L family is described by a retailer blog as very slow by current standards, sold since 2014, and unable to run Android 12; a community spreadsheet lists it in 1–2 GB models. Sources: https://android-headunits.com/8227l-processor/ , https://docs.google.com/spreadsheets/d/1aU9D3FN478taZz-6gHiHTAZhHl1ivuM1eRihWaHti08/edit
5. `web` Other platforms named in sources: PX5 (identified as Rockchip RK3368), PX6 (described as essentially RK3399), PX30 (quad-core Rockchip for lower-end units), Allwinner T3/T5, UIS8581A (seen in a 2 GB unit). Sources: https://github.com/andreknieriem/open-headunit/wiki/Supported-Hardware (PX5), https://www.cnx-software.com/2020/09/10/allwinner-t5-processor-to-power-android-10-and-linux-multi-camera-infotainment-systems/ (PX6 and Allwinner T5), https://www.cnx-software.com/2018/10/15/rockchip-px30-processor-car-infotainment-system/ (PX30), https://www.team-bhp.com/forum/car-entertainment/276530-identifying-fake-android-head-unit.html (T3L versus T5), https://docs.google.com/spreadsheets/d/1aU9D3FN478taZz-6gHiHTAZhHl1ivuM1eRihWaHti08/edit (UIS8581A, RAM sizes)
6. `unverified` **Sources conflict on UIS7862.** One marketplace article describes it as dual-core Cortex-A55 with a DSP (https://www.aliexpress.com/s/wiki-ssr/article/7862-processor); a forum user and a retailer blog call it octa-core (https://rennlist.com/forums/997-forum/1154248-cheap-android-head-unit-review-79.html , https://android-headunits.com/what-is-the-best-android-headunit-brand/). I have not resolved this. No benchmark database or XDA comparison thread was found, so no core counts, Cortex generations, or benchmark scores in this document should be treated as established.
7. `web` Ignition behaviour varies by unit. Users report: a suspend-like sleep where all apps are killed on wake; a short-off case where everything returns as it was versus a longer-off case where a 2–3 second "fast boot" resets the interface; and units that record running apps, close them, and relaunch them on power-on. Sources: https://groups.google.com/g/tasker/c/LPbYaSGKkwY , https://groups.google.com/g/tasker/c/aIrKwC_ltA4 , https://forum.powerampapp.com/topic/17505-issues-with-android-head-unit/ , https://www.atotodirect.com/blogs/guides/atoto-car-stereo-bgsleep-with-instant-wake-backup-priority
   The consequence is that a launcher cold start is likely to be the most common start on many units (every ignition), not a rare event as on a phone. This is an inference from those reports and is `unverified` for any specific unit.

### 3.10 Detecting capability at runtime

Signals with a sourced definition:

| Signal | What it tells you | API level | Evidence |
|---|---|---|---|
| `ActivityManager.isLowRamDevice()` | Device configured as low-RAM, "generally" 1 GB or less | 19 | `official` |
| `ActivityManager.getMemoryClass()` | Per-app heap limit in MB | 5 | `official` |
| `ActivityManager.getMemoryInfo()` | "General information about the memory state of the system" | not re-read | `official` for existence; the fields (total, available, low-memory flag) and their API levels were not re-read |
| `Build.VERSION.MEDIA_PERFORMANCE_CLASS` / Jetpack `core-performance` `DevicePerformance.mediaPerformanceClass` | CTS-verified performance class; class 12 requires 6 GB+ RAM | 30+ via Jetpack | `official` (2022 blog) |
| `Window.OnFrameMetricsAvailableListener` / `FrameMetrics` | Per-frame durations in nanoseconds; `TOTAL_DURATION`, and `DEADLINE` for the allotted budget | 24 (`GPU_DURATION` is 31; the API level of `DEADLINE` was not confirmed) | `official` |
| JankStats (`androidx.metrics:metrics-performance`) | Per-frame `frameDurationUiNanos` and an `isJank` flag, with UI state attached | Base function from API 16 per the reference; a `FrameDataApi24` class suggests richer data on 24+ (not confirmed) | `official` |
| `PowerManager` thermal status and headroom | Throttling state | 29/30 (see 3.8) | `official` |

Sources: https://developer.android.com/reference/android/app/ActivityManager , https://android-developers.googleblog.com/2022/03/using-performance-class-to-optimize.html , https://developer.android.com/reference/android/view/FrameMetrics , https://developer.android.com/studio/profile/jankstats

Observations:

1. Media performance class is of little use here: the Jetpack library reads it on Android 11+ only, and the one class whose requirements were retrieved (class 12) needs 6 GB+ of RAM and camera hardware a head unit does not have. Whether any head unit reports a class is `unverified`.
2. Because advertised RAM and Android version are known to be falsified on some units (3.9), a recommendation based on reported specs alone can be wrong. A short measured frame-time check using `FrameMetrics` or JankStats does not depend on what the firmware claims.
3. CPU cores. No official Android documentation was found for classifying a device by CPU. What exists is `web`-level:
   - `web` `Runtime.availableProcessors()` is reported to return the number of cores that could be made available on current Android, where older releases returned the cores online at that moment. Source: https://kiwix.lema.org/stackoverflow.com_en_all_2023-11/questions/30119604/how-to-get-the-number-of-cores-of-an-android-device
   - `web` (source code of shipping software) Firefox's Android layer and the libgav1 library in AOSP both read `/sys/devices/system/cpu/cpuN/cpufreq/cpuinfo_max_freq` to separate slow cores from fast ones; Firefox groups cores into little, medium, and big. libgav1 notes that cores go online and offline dynamically. Sources: https://sources.debian.org/src/firefox/146.0.1-1/hal/android/AndroidHeterogeneousCpuInfo.cpp , https://android.googlesource.com/platform/external/libgav1/+/ee9512ed8cf7a247d47074525c892a1517738b4c/src/utils/cpu_test.cc
   - `web` Frequency-threshold classification has failed in practice: a Unity bug reports a 4+3+1 chip classified as 1 big + 7 little because of a hard-coded threshold. Source: https://issuetracker.unity3d.com/issues/android-systeminfo-arm-big-dot-little-configuration-reports-1-big-plus-7-little-instead-of-4-plus-3-plus-1-for-cpus-with-4-plus-3-plus-1-configuration
   - `unverified` Whether these sysfs files are readable and truthful on head-unit firmware is unknown. Core count and maximum frequency also say nothing about core generation, so they are a weak predictor of UI smoothness on their own.
4. No source found describing how any shipping launcher implements an automatic performance recommendation.

### 3.11 Measurement tooling

| Tool | What it measures | Constraints | Evidence |
|---|---|---|---|
| Macrobenchmark `StartupTimingMetric` | `timeToInitialDisplayMs`, `timeToFullDisplayMs`; min, median, max. "Always focus on median values." | App must be `profileable` and non-debuggable; needs ProfileInstaller 1.3+. Emulators are discouraged. It "returns errors when attempting to measure ... on a low-battery device". | `official` |
| Macrobenchmark `FrameTimingMetric` | `frameDurationCpuMs` and `frameOverrunMs` at P50, P90, P95, P99 | **`frameOverrunMs` is Android 12 (API 31)+ only.** Older units get `frameDurationCpuMs` only. | `official` |
| Macrobenchmark `CompilationMode` | `None`, `Partial`, `Full`, `Ignore`; simulates no profile, baseline profile, or full AOT | Resetting compilation state requires reinstall before Android 14 | `official` |
| `TraceSectionMetric` | Count and duration of named trace sections | Experimental | `official` |
| `PowerMetric` | Power per subsystem | Pixel 6 and later only; not usable on head units | `official` |
| `adb shell am start -S -W <component>` and the `Displayed` logcat line | TTID without any test harness | Works on any unit with adb | `official` |
| `adb shell dumpsys gfxinfo <package>` | Total frames, janky-frame count and percentage, 90th/95th/99th percentile frame times, missed-vsync and slow-UI-thread counters; `framestats` gives the last 120 frames as CSV in nanoseconds | Details taken from archived copies of the documentation; column definitions not re-read | `official` (archived) |
| Perfetto FrameTimeline | Expected versus actual frame timelines, jank attributed to app or SurfaceFlinger; SQL tables `expected_frame_timeline_slice` and `actual_frame_timeline_slice` | **Android 12+ only** | `official` |
| Perfetto / system tracing | Thread states, binder calls, GC, RecyclerView and Compose trace sections (`Compose:recompose`, `Compose:layout`, `Compose:draw`) | — | `official` |
| `adb shell am trace-ipc start/stop` | Binder call stacks on the UI thread | — | `official` |
| `adb shell dumpsys meminfo <package>`, `adb shell dumpsys activity lmk` | Memory by category; low-memory-killer history | — | `official` |
| `adb shell dumpsys package dexopt`, `ProfileVerifier` | Whether the Baseline Profile is actually compiled | `ProfileVerifier` is API 28+ | `official` |
| Developer options: Profile GPU Rendering bars, Debug GPU overdraw | On-device visual check against the 16 ms line; overdraw colours | Requires developer options on the unit | `official` |
| JankStats / `FrameMetrics` in the app | Field frame data without a host computer | API 24+ for full data | `official` |

Sources: https://developer.android.com/topic/performance/benchmarking/macrobenchmark-overview , https://developer.android.com/topic/performance/benchmarking/macrobenchmark-metrics , https://perfetto.dev/docs/data-sources/frametimeline , https://developer.android.com/topic/performance/vitals/render , https://developer.android.com/topic/performance/vitals/launch-time , https://developer.android.com/google/play/vitals/render , https://developer.android.com/topic/performance/baselineprofiles/debug-baseline-profiles

Head-unit caveats (`unverified`): Macrobenchmark's minimum supported API level was not retrieved, and its behaviour on a device with no battery (a head unit) is unknown. Both need a check on a real unit before the NFR table relies on "macrobenchmark startup test" as the measurement method.

### 3.12 Numeric budgets with sources

| Quantity | Number | Status | Source |
|---|---|---|---|
| Frame deadline at 60 Hz | under 16 ms | sourced | https://developer.android.com/topic/performance/vitals/render |
| Slow frame | over 16 ms | sourced | https://developer.android.com/google/play/vitals/render |
| Frozen frame | over 700 ms; "no frames ... should ever take longer than 700ms" | sourced | same |
| ANR | no response to input within 5 s | sourced | https://developer.android.com/topic/performance/vitals/render |
| Cold start "excessive" ceiling (TTID) | 5 s or more | sourced; a ceiling, not a target | https://developer.android.com/google/play/vitals/launch-time |
| Warm start "excessive" ceiling | 2 s or more | sourced; ceiling | same |
| Hot start "excessive" ceiling | 1.5 s or more | sourced; ceiling | same |
| `onBindViewHolder` | "much less than one millisecond" | sourced | https://developer.android.com/topic/performance/vitals/render |
| Layout phase | segments "longer than a few milliseconds" indicate a problem | sourced | same |
| Bitmap GPU upload | "several milliseconds" per first display | sourced | same |
| Baseline Profile gain | about 30% faster code execution from first launch | sourced; not measured on low-end | https://developer.android.com/topic/performance/baselineprofiles/overview |
| Startup Profile gain | about 15% additional startup improvement | sourced | same |
| Compiled profile size | under 1.5 MB | sourced | same |
| Low-RAM device | "generally" 1 GB or less | sourced | https://developer.android.com/reference/android/app/ActivityManager |
| `ARGB_8888` / `RGB_565` | 4 / 2 bytes per pixel | sourced | https://developer.android.com/topic/performance/memory/guide/bitmaps |
| Reference startup on a flagship | TTID about 146–153 ms, TTFD about 180–203 ms (Pixel 6, fully compiled) | sourced; not representative of target hardware | https://developer.android.com/develop/ui/compose/performance/herobenchmark |
| Slow-frame percentage that Android vitals flags | not retrieved | gap | — |
| Resident memory target for a launcher | none found | gap; the existing 150 MB is a proposal | — |
| Touch-to-feedback latency | about 100 ms is the commonly cited upper bound for a response to feel instantaneous; touch studies report users perceiving much lower latencies (tapping 20–100 ms); a 2013 automotive haptics whitepaper says delays over 100 ms reduce task performance | `web` (research papers and a vendor whitepaper, read through a search summary); no Android or automotive HMI standard found | https://webdocs.cs.ualberta.ca/%7Ewfb/publications/C-2014-GI-Latency.pdf , https://www.immersion.com/wp-content/uploads/2021/03/UX-Impacts-of-Haptic-Latency-in-Automotive_Weddle_2013.pdf |
| Overdraw limit | none found | gap | — |

How the existing proposed budgets in `docs/specs/non-functional.md` compare with the evidence (flags for the architect and analyst; I have not edited that file):

1. **NFR-PERF-004 "no frame > 16 ms on home and drawer"** conflicts with the official statement that the first frame at startup and on screen transitions normally exceeds 16 ms. A percentile-based wording (for example P95 or P99 frame time, plus a hard "no frozen frame over 700 ms" rule) matches how the official tools report. The exact percentile values are a decision for the architect after measurement; no official percentile target was found.
2. **NFR-PERF-004 measurement.** `frameOverrunMs` and Perfetto FrameTimeline need Android 12+. On units that are really Android 8.1–10, the available measures are `frameDurationCpuMs`, `dumpsys gfxinfo`, and `FrameMetrics`.
3. **NFR-PERF-001 "cold start ≤ 2.0 s"** is 2.5 times stricter than the vitals "excessive" ceiling (5 s). No source shows what a launcher achieves on 1 GB head-unit hardware, so 2.0 s is neither confirmed nor contradicted. It should name the metric (TTID or TTFD) and the compilation state (profile compiled or not), because the two can differ substantially.
4. **NFR-PERF-001 measurement** assumes Macrobenchmark runs on the weakest unit; that is unconfirmed (see 3.11 caveats). `am start -S -W` is a fallback that needs only adb.
5. **NFR-PERF-003 "touch to visual feedback ≤ 100 ms"** sits at the commonly cited ceiling, not below it; the touch literature suggests 100 ms is a loose upper bound for direct touch (`web`).
6. **NFR-PERF-009** (no disk or network I/O on the main thread, no widget data before first frame) is directly supported by the official startup guidance.

## 4. Feature ideas that matter to users

These are derived from the findings. Priority is not set here.

1. **Recommend button that measures instead of trusting specs.**
   What: combine cheap signals (`isLowRamDevice`, memory class, reported total memory, Android version) with a short on-device frame-time check over a scripted scroll or page swipe, using `FrameMetrics` or JankStats, then suggest Low, Medium, or High and show the reason.
   Why it matters: forum reports show RAM and Android version falsified in Settings on cheap units, so a spec-only recommendation can put a 1 GB unit on High. A measured check works regardless of what the firmware claims. Evidence: 3.9 items 1–2 (`web`), 3.10 (`official` APIs).
2. **Performance level as one switch over the costs that the documentation identifies.**
   What: the candidate knobs with documented frame or memory cost are icon bitmap resolution, wallpaper handling, clipped or path-based shapes, animated layout changes versus draw-property animation, and the number of live widgets. Blur, translucency, and shadows are plausible knobs but their cost on target hardware is unmeasured.
   Why it matters: the user gets one understandable choice, and Low can be defined by removing things with a known cost rather than by guesswork. Evidence: 3.2, 3.4 (`official`); cost of blur and shadows `unverified`.
3. **Home visible immediately, content fills in.**
   What: draw the first frame from locally cached layout and cached icons, with placeholders for widgets and plugin tiles; bind widget and vehicle data after the first frame.
   Why it matters: on units that cold-start the launcher at every ignition (3.9 item 7, `web`), startup time is felt on every drive. The official guidance is to show placeholder data first and defer the rest (3.6 item 3, `official`).
4. **Persistent icon cache, decoded off the main thread at display size.**
   What: store rendered icons on disk keyed by package and version, decode on a background thread, size to the grid cell, and pre-upload before first display.
   Why it matters: bitmap decode and vector rasterisation are named causes of slow start; oversize bitmaps cost upload time and memory; 100 icons differ by about 10 MB between 96 px and 192 px. Evidence: 3.4 (`official` for costs, `web` for the Launcher3 pattern).
5. **Heat-aware behaviour where the platform supports it.**
   What: on Android 10+ units that report a thermal status, drop to cheaper rendering at `MODERATE` or above and restore afterwards, with a small unobtrusive indication of why effects were reduced.
   Why it matters: the platform says `SEVERE` throttling can cause display stutter; a launcher that sheds load early stays usable in a hot cabin. Evidence: 3.8 items 1–2 (`official`). Whether head units report thermal status at all is an open question (3.8 item 4).
6. **Memory-pressure response and a small footprint.**
   What: release bitmap caches on `onTrimMemory`, keep resident memory low while another app is in front, and keep enough state to redraw home quickly.
   Why it matters: the home process is killable while navigation or music is in the foreground; if it is killed, pressing Home becomes a cold start. Evidence: 3.7 items 3 and 5 (`official` and `web`).
7. **Compilation-state check with install guidance.**
   What: use `ProfileVerifier` (Android 9+) to detect whether the Baseline Profile has been compiled, show the state in a diagnostics screen, and document the one-line adb command that forces compilation after a sideload install.
   Why it matters: a sideloaded app may run without its profile until a background optimisation pass that a head unit may rarely perform, which would leave the launcher slower than it needs to be for an unknown length of time. Evidence: 3.6 items 6–8 (`official` for the mechanism, `unverified` for head-unit dexopt timing).
8. **Built-in diagnostics screen.**
   What: show measured frame statistics (janky-frame percentage and percentiles), detected memory signals, Android API level as reported by the OS, thermal status if available, and profile compilation state; allow export as text.
   Why it matters: users of these units already struggle to learn what hardware they really have (3.9), and a shareable report makes support and the head-unit test checklist practical without a computer. Evidence: 3.10, 3.11 (`official` APIs).
9. **Suggest a lower level on sustained jank, never switch silently.**
   What: if field frame data stays poor over a period, offer to change the level; the user decides.
   Why it matters: conditions change (heat, a heavy navigation app in the background), and the NFR document leaves automatic downgrade open. Evidence: JankStats provides the signal (`official`); no source found on how users react to automatic downgrades, so the "suggest only" shape is a proposal.
10. **Cost limits for widgets and plugins tied to the level.**
    What: cap update frequency and the number of live widgets per level, and pause updates for off-screen widgets.
    Why it matters: binder calls and per-frame allocation are documented causes of UI-thread stalls, and widgets and plugins are the main source of both in a launcher. Evidence: 3.2 items 7–8 (`official`) for the mechanism; the specific caps are a proposal with no source.

## 5. Pain points

1. `web` Buyers cannot trust the advertised or displayed RAM and Android version of cheap head units (3.9).
2. `web` Units overheat in enclosed dashboards; one reported outcome is a boot loop, and owners resort to adding fans (3.8 item 5).
3. `web` Ignition-off behaviour kills or resets apps, so users experience a fresh start on most drives, and apps that depend on background services stop working after wake (3.9 item 7).
4. `official` First runs after install or update are slower until code is compiled; on non-Play installs the benefit of a Baseline Profile is delayed (3.6 item 6).
5. `official` Debug builds are not representative, so a developer judging smoothness from a debug build on a head unit will misjudge it in both directions (3.2 item 10).
6. No source found in this pass with user complaints about lag in a specific named car launcher; that belongs to the competitor research passes.

## 6. Risks

1. **Toolkit choice made without low-end data.** The only official Views-versus-Compose numbers are from a Pixel 6 with full ahead-of-time compilation. Committing to either toolkit before running the same benchmark on the weakest real unit risks missing the cold-start budget.
2. **Baseline Profile never compiled on sideloaded head units** (`unverified`). If background dexopt does not run, the roughly 30% gain does not materialise, and measurements taken with `CompilationMode.Partial` in the lab will overstate field performance.
3. **Spoofed specs defeat spec-based recommendation.** Whether `MemoryInfo.totalMem` is also falsified is unknown.
4. **Thermal API absent or silent.** Units on Android 8.1/9 have none; on newer units a steady `NONE` may mean "unsupported". A heat-aware feature may do nothing on most of the installed base.
5. **Measurement gap on old Android.** `frameOverrunMs` and FrameTimeline need Android 12+; budgets written in those terms cannot be verified on older units.
6. **Macrobenchmark may not run on a head unit** (no battery, possibly restricted adb or old API level; `unverified`). The NFR table currently depends on it.
7. **The "no frame over 16 ms" requirement is unachievable as written** according to the official description of startup and transition frames, and would fail every test.
8. **Launcher killed in the background on 1–2 GB units.** The home process has elevated but not absolute priority (`web`); a heavy navigation app can push it out, turning Home presses into cold starts.
9. **Hardware claims in this document are weak.** All head-unit SoC and RAM statements come from sellers and forums, and at least one (UIS7862 core count) is contradictory.

## 7. Gaps

1. No Views-versus-Compose benchmark on low-end or head-unit hardware found.
2. No published launcher memory footprint or startup time on 1–2 GB devices found.
3. No source on when, or whether, background dexopt runs on head units; the idle and charging conditions for the job were not retrieved.
4. No source on whether head-unit vendors implement the Thermal HAL, and no cross-vendor sysfs fallback found.
5. The exact API level of `PowerManager.getCurrentThermalStatus()` was not confirmed on its reference page.
6. No official method for classifying a device by CPU; the sysfs frequency approach used by other software is unconfirmed on head-unit firmware.
7. Whether reported total memory can be trusted on units with falsified Settings values is unknown.
8. Macrobenchmark minimum API level and behaviour on battery-less devices not retrieved.
9. The Android vitals slow-frame percentage threshold was not retrieved.
10. No official Android or automotive HMI target for touch-to-feedback latency found (only research papers and a vendor whitepaper); no numeric target for overdraw or resident memory found.
11. No measurement of blur, translucency, or shadow cost on head-unit GPUs found.
12. Head-unit SoC specifications are unreliable and partly contradictory; no benchmark database was consulted.
13. `dumpsys gfxinfo` details come from archived documentation; the current page was not located.
14. Launcher3 icon cache details are from secondary sources; the AOSP source was not read.
15. The Reddit R8 figures and the Android 17 per-RAM-class limits were not confirmed on their primary pages.
16. Display refresh rates of head units were not researched; the 16 ms deadline assumes 60 Hz.

## 8. Verified behaviors and open questions

Verified from official documentation (not from a device):

1. A frame over 16 ms at 60 Hz is dropped; frames over 700 ms are "frozen"; startup and transition frames are expected to exceed 16 ms.
2. Android vitals flags cold, warm, and hot starts at 5 s, 2 s, and 1.5 s TTID.
3. Rendering is split between the UI thread and the `RenderThread`; `clipPath`, animated large paths, and first-time bitmap uploads are expensive on the latter.
4. Binder calls and per-frame allocation on the UI thread are documented causes of jank.
5. Baseline Profiles give about 30% faster code execution where compiled. For installs made with "other tools", `ProfileInstaller` enqueues the profile for the next background dexopt, and `adb shell cmd package compile -r bg-dexopt` forces it. Whether an install through the system package installer on Android 9+ compiles at install time is stated inconsistently on the same page (3.6 item 7) and is an open question.
6. `isLowRamDevice()` generally means 1 GB or less; `getMemoryClass()` gives the per-app heap limit.
7. Thermal status listening starts with Android 10 and headroom with Android 11; a constant `NONE` can mean unsupported.
8. `frameOverrunMs` and Perfetto FrameTimeline require Android 12; `FrameMetrics` works from API 24.
9. On a Pixel 6 with full compilation, Compose matches Views for scroll jank and TTID and is 12.5% slower for TTFD.

Open questions (most need a device test recorded by the user or tester):

1. On the weakest target unit, what are TTID, TTFD, and P95/P99 frame times for a minimal home screen built with Views and with Compose, with and without a compiled Baseline Profile?
2. After a normal sideload install on a head unit, does `dumpsys package dexopt` ever show `speed-profile`, and after how long?
3. Does Macrobenchmark run on the target units at all?
4. Do target units report a non-`NONE` thermal status when hot?
5. Does `MemoryInfo.totalMem` match real RAM on a unit known to misreport RAM in Settings?
6. What is the real Android API level, RAM, and display refresh rate of the units the user owns?
7. How often is the launcher cold-started in real use (every ignition, or only after long parking)?
8. Is the launcher process killed while a navigation app is in the foreground on a 1–2 GB unit?
9. What do blur, translucency, and shadows cost in frame time on the target GPUs?

Next owner: analyst — turn the feature ideas in section 4 into catalog rows and requirement wording; the budget flags in section 3.12 and the open measurement questions need the architect and a tester-recorded device run before any number is accepted.
