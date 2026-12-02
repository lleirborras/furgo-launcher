# Runbook: probe the head unit over adb, then run the hosting-spike checks

Two jobs, both on the owner's head unit.

- Part 1 (about 5 minutes, fully read-only): collects the facts that decision HD-07 still owes (SoC, RAM, screen size, density, Android version; `docs/specs/decisions-needed.md`) and which map, video and music apps are installed.
- Part 2 (about 30 minutes, by hand): the checks that spike #296 (T-300) needs, to learn which ways of showing a live app in the home slot work on this unit. Context: `docs/specs/design-language-screens.md` (REQ-UX-149 to REQ-UX-153), `docs/specs/adr/0013-performance-level-inputs.md` (item 7 lists provisional registry candidates that this unit's numbers will calibrate), and the issue text of #296.

None of it needs root. Nothing in Part 1 installs, removes, pushes, reboots or changes anything. Part 2 steps are each marked, and each has an undo.

Who does what: the assistant cannot touch the unit. You run the commands and paste the results into the chat.

## Part 1: run the read-only probe

### Before you start

1. On the unit: Settings, About, tap "Build number" 7 times to turn on Developer options. The menu name differs by firmware. If the unit hides it, look for a "Developer options" entry in the factory or vendor settings.
2. Developer options: turn on "USB debugging".
3. Connect your Mac to the unit with a USB data cable (a charge-only cable will not work). Use the unit's USB port that is wired for data. Some units use a second port or a hidden switch for "device mode"; check the unit's manual.
4. When the unit shows "Allow USB debugging?", tap Allow (tick "Always allow" if you like).
5. Install adb on the Mac if `adb version` prints "command not found": `brew install --cask android-platform-tools`.
6. Only one Android device or emulator may be connected. `adb get-state` must print `device`.

### Run

From the repository root:

```bash
bash scripts/adb-unit-probe.sh --dry-run
```

This only prints the commands the script would send. Read them if you like. Then:

```bash
bash scripts/adb-unit-probe.sh
```

The script prints a path such as `./adb-probe-out/adb-probe-20261203T101500Z.txt`. Open that file, copy everything, and paste it into the chat.

If you want another folder, pass it as the argument: `bash scripts/adb-unit-probe.sh ~/Desktop/unit-probe`.

### What the script reads

Named system properties (model, SoC platform, Android version, low-RAM flag), `wm size`, `wm density`, the first lines of `/proc/meminfo`, a summary of `/proc/cpuinfo`, summary lines of `dumpsys display` and `dumpsys window displays`, package counts, whether a short list of map, YouTube, VLC, Spotify and NewPipe packages are installed (by exact package name), three flags from `dumpsys package` for those apps (`resizeableActivity`, `supportsPictureInPicture`, `allowEmbedded`; a missing line means the app does not declare it), and five window-related global settings (`development_settings_enabled`, `enable_freeform_support`, `force_resizable_activities`, `enable_non_resizable_multi_window`, `overlay_display_devices`).

### What it does not read

No contacts, messages, accounts, account names, location, Wi-Fi name, serial number, IMEI or MAC address. After collecting, the script deletes every output line that contains `serial`, `imei`, `meid`, `mac`, `ssid`, `bssid`, `account`, `email` or `uniqueid` (any case). This can drop a harmless line that merely contains those letters; that is intended.

Note that the plain command `adb devices` prints the device serial number. Do not paste its output. The script uses `adb get-state`, which does not.

### If it fails

| Message | Meaning |
|---|---|
| `adb not found` | Install adb (step 5). |
| `No usable adb device (adb get-state said: error: no devices/emulators found)` | Cable, USB debugging, or the unit's data port. |
| `... unauthorized` | Tap Allow on the unit's prompt; if no prompt appears, unplug and replug. |
| `... more than one device` | Disconnect the others, or set `ANDROID_SERIAL` yourself in your own terminal. |

## Part 2: manual hosting-spike checks for #296

Goal: find out which of four ways of showing a live app in the large home slot work on this unit. Record, for each way and for each app type (the installed map app, a video app, a music app), one of: works, partly works, fails. Add the exact command output or what you saw on screen.

Tools you need: the same adb connection as Part 1.

Notation used below:

- Marking: **[read-only]** changes nothing. **[window state only]** opens, moves or closes app windows; nothing is installed or saved. **[display setting]** changes one system setting; the undo is given and must be run.
- `PKG` is an app package from the Part 1 output, for example `org.videolan.vlc`. `PKG_MAP` is the map app's package, `COMP_MAP` its `COMP`, and `COMP_OTHER` the `COMP` of the second app.
- `COMP` is the app's start screen, written `package/activity`. Find it with:
  `adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER PKG`
  The last line printed is `COMP`. If that command fails, start the app with `adb shell monkey -p PKG -c android.intent.category.LAUNCHER 1` instead (**[window state only]**) and leave out the `-n COMP` part below.
- Undo for any app window you opened: `adb shell input keyevent KEYCODE_HOME`, then `adb shell am force-stop PKG`. If the unit looks stuck, use the unit's own Home or Back key. If the unit stops responding to touch, power-cycle it with its normal power button; nothing here is persistent.
- Do the checks with the car parked and the engine off or the unit on a bench.

Before any step: record what the unit offers, **[read-only]**:

```bash
adb shell pm list features | grep -E 'freeform|picture_in_picture|secondary_displays|multi_window'
adb shell dumpsys activity activities | grep -E 'mSupportsMultiWindow|mSupportsSplitScreenMultiWindow|mSupportsFreeformWindowManagement|mSupportsPictureInPicture'
adb shell dumpsys display | grep -E 'mDisplayId|FLAG_'
```

Report the lines. Missing lines are an answer too ("not shown").

### Way 1: embed the app in the launcher (virtual display, ActivityView style, `setLaunchDisplayId`)

Embedding itself (`ActivityView` or `TaskEmbedder`) needs a test app, which is the work of #296 and is not an adb step. What you can check by hand is whether the unit can run an activity on a second display at all, because every embedding method needs that.

1. **[read-only]** Look at the feature and display lines from "Before any step". Report whether `android.software.activities_on_secondary_displays` is listed and how many `mDisplayId=` entries `dumpsys display` shows.
2. **[display setting]** Read the current value first and write it down: `adb shell settings get global overlay_display_devices` (`null` means unset). Then create a simulated second display:
   `adb shell settings put global overlay_display_devices 1280x720/160`
3. **[read-only]** Check that a second display appeared: `adb shell dumpsys display | grep mDisplayId`. Report whether `mDisplayId=1` (or higher) shows up and whether a small window appears on the unit's screen.
4. **[window state only]** Start an app on that display: `adb shell am start --display 1 -n COMP` (use the id from step 3). Report: did it open on the second display, did it show nothing, or did it print an error. Copy the error line.
5. **[read-only]** If it opened, check frame timing for the map app: `adb shell dumpsys gfxinfo PKG | grep -E 'Total frames|Janky|90th|95th|99th'`. Report the lines.
6. Undo. **[window state only]** `adb shell am force-stop PKG`. **[display setting]** If step 2 printed `null`, run `adb shell settings delete global overlay_display_devices`; otherwise put the written-down value back with `adb shell settings put global overlay_display_devices "<old value>"`. Check with `adb shell settings get global overlay_display_devices`. If the unit misbehaves after this, a normal restart from the unit's own menu also clears the simulated display.

If step 2 is refused ("security exception" or no second display appears), report that line. It is the answer for this unit.

### Way 2: split screen or freeform multi-window (`am start --windowingMode`)

Windowing mode numbers on Android 10: 1 fullscreen, 3 split-screen primary, 4 split-screen secondary, 5 freeform. Do not change any setting for this way. If freeform is not offered on this unit, record that.

1. **[read-only]** From Part 1, note `enable_freeform_support` and `force_resizable_activities`. Report them.
2. **[window state only]** Put the map app in the primary half: `adb shell am start --windowingMode 3 -n COMP_MAP`.
3. **[window state only]** Put a video or music app next to it: `adb shell am start -f 0x1000 -n COMP_OTHER`. (`0x1000` is `FLAG_ACTIVITY_LAUNCH_ADJACENT`, the flag #296 names.)
4. **[read-only]** Report what you see (two panes, one pane, error) and: `adb shell dumpsys activity activities | grep -E 'windowingMode|mResumedActivity' | head -n 20`.
5. On screen, with your finger, check three things for each pane: touch works, sound plays and follows the pane you tapped last, and rotation (if the unit rotates) does not break it. Report each as yes or no.
6. **[read-only]** While the map is live: `adb shell dumpsys gfxinfo PKG_MAP | grep -E 'Total frames|Janky|90th|95th|99th'`.
7. Repeat steps 2 and 3 with a video app (`org.videolan.vlc` or `com.google.android.youtube`) and a music app (`com.spotify.music`) in the second pane.
8. **[window state only]** Only if freeform is offered (step 1 shows `1`, or the feature list shows `freeform`): `adb shell am start --windowingMode 5 -n COMP`. Report whether the window is resizable and not full screen.
9. Undo: `adb shell input keyevent KEYCODE_HOME`, then `adb shell am force-stop PKG` for each app opened.

### Way 3: a floating overlay window (`SYSTEM_ALERT_WINDOW`)

Drawing the overlay itself needs the test app of #296. By hand you can check only whether the permission exists and is usable on this unit.

1. **[window state only]** Open the system screen that grants "display over other apps": `adb shell am start -a android.settings.action.MANAGE_OVERLAY_PERMISSION`. Report whether a screen opens, and whether it lists apps. If it prints "unable to resolve Intent" or nothing opens, report that: the firmware may have removed the screen. Close with `adb shell input keyevent KEYCODE_BACK` and `KEYCODE_HOME`. Do not change any toggle on that screen.
2. **[read-only]** For each installed app from Part 1: `adb shell appops get PKG SYSTEM_ALERT_WINDOW`. Report the lines (for example `allow` or `default`).
3. **[read-only]** While any app is on screen: `adb shell dumpsys window windows | grep -E 'Window #|mViewVisibility' | head -n 20`. Report whether the unit's own status bar, nav bar, or a vendor floating button shows up as a separate window. A vendor floating button already on screen is useful: tell us what it is called and whether it stays above full-screen apps.

### Way 4: launch the app full screen, then bring home back

1. **[window state only]** Start the map app: `adb shell am start -n COMP_MAP`. Wait 10 seconds so it is clearly live.
2. **[read-only]** `adb shell pidof PKG_MAP` (prints a number if the app is alive). Report it.
3. **[window state only]** Return to the launcher: `adb shell input keyevent KEYCODE_HOME`. Wait 5 seconds.
4. **[read-only]** `adb shell pidof PKG_MAP` again. Report whether the app is still alive, and whether turn-by-turn sound or audio from the music app carried on while the home screen was showing.
5. **[window state only]** Start it again with step 1. Report how long until it is usable (count seconds, or film the screen with your phone), and whether it kept its state or restarted.
6. Repeat with a video app and a music app. Report whether video keeps playing behind the home screen (it often pauses) and whether audio focus is released.
7. **[window state only]** Picture-in-picture, for the video app only: with the video app playing, press Home. Report whether a small floating video appears. `adb shell dumpsys activity activities | grep -i pip | head -n 10` (**[read-only]**) gives the unit's view.
8. Undo: `adb shell am force-stop PKG` for each app.

### What to paste back

For each of the four ways: works, partly works, or fails, the app type it was tried with, the command outputs requested above, and one line of what you saw on screen. Also note any step that you skipped and why. The assistant fills `docs/specs/test-plans/home-slot-hosting.md` from this; the recommendation there (embed, split, or full screen with overlay) follows the results. Whether the unit's firmware is system-signed is recorded only as information; no privileged build is made (HD-12 stays open).
