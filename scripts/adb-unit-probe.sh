#!/usr/bin/env bash
# Read-only probe of one connected Android head unit. Facts for HD-07 and hosting spike #296.
# Usage: scripts/adb-unit-probe.sh [--dry-run] [OUT_DIR]     (default OUT_DIR: ./adb-probe-out)
# Only reads: getprop (named keys), wm size/density, /proc/meminfo, /proc/cpuinfo,
# dumpsys display/window, pm list packages (counts + named apps), dumpsys package (resize mode flag), settings get global.
# It never installs, pushes, reboots, changes settings, takes screenshots or reads user data.
set -u

DRY=0
OUT_DIR=""
for arg in "$@"; do
  case "$arg" in
    --dry-run) DRY=1 ;;
    -h|--help) sed -n '2,6p' "$0"; exit 0 ;;
    -*) echo "unknown option: $arg" >&2; exit 2 ;;
    *) if [ -n "$OUT_DIR" ]; then echo "only one OUT_DIR allowed" >&2; exit 2; fi; OUT_DIR="$arg" ;;
  esac
done
[ -n "$OUT_DIR" ] || OUT_DIR="./adb-probe-out"

# Every device command goes through this one function (the only adb call besides the start check).
adbsh() {
  if [ "$DRY" -eq 1 ]; then
    printf 'DRY: adb shell' >&2
    printf ' %s' "$@" >&2
    printf '\n' >&2
    return 0
  fi
  adb shell "$@" 2>&1 | tr -d '\r'
}

section() {
  # $1 title, $2 host-side filter description (shown in dry run only)
  if [ "$DRY" -eq 1 ]; then
    printf '# %s  [host filter: %s]\n' "$1" "$2" >&2
  else
    printf '\n== %s\n' "$1"
  fi
}

MAP_PKGS="com.google.android.apps.maps com.waze com.here.app.maps net.osmand net.osmand.plus app.organicmaps com.sygic.aura ru.yandex.yandexnavi com.autonavi.minimap com.baidu.BaiduMap"
MEDIA_PKGS="com.google.android.youtube org.videolan.vlc com.spotify.music org.schabi.newpipe"
APP_PKGS="$MAP_PKGS $MEDIA_PKGS"

probe() {
  section "getprop (named keys only)" "none"
  for key in ro.product.manufacturer ro.product.brand ro.product.model ro.product.device ro.product.name \
             ro.hardware ro.board.platform ro.product.board ro.product.cpu.abi ro.product.cpu.abilist \
             ro.build.version.release ro.build.version.sdk ro.build.version.security_patch \
             ro.build.type ro.build.tags ro.build.fingerprint ro.config.low_ram \
             dalvik.vm.heapsize dalvik.vm.heapgrowthlimit ro.sf.lcd_density; do
    if [ "$DRY" -eq 0 ]; then printf '%s=' "$key"; fi
    adbsh getprop "$key"
  done

  section "wm size / wm density" "none"
  adbsh wm size
  adbsh wm density

  section "/proc/meminfo (first 5 lines)" "head -n 5"
  adbsh cat /proc/meminfo | head -n 5

  section "/proc/cpuinfo (summary)" "core count, then Hardware/model/CPU part lines, sort -u"
  if [ "$DRY" -eq 1 ]; then
    adbsh cat /proc/cpuinfo
  else
    cpu=$(adbsh cat /proc/cpuinfo)
    printf 'cores=%s\n' "$(printf '%s\n' "$cpu" | grep -c '^processor')"
    printf '%s\n' "$cpu" | grep -E '^(Hardware|model name|CPU implementer|CPU part|CPU architecture)' | sort -u
  fi

  # DisplayInfo lines also carry uniqueId, so only the numbers are extracted, host-side.
  section "dumpsys display (summary values)" "sed: display ids, real WxH, density, fps (sort -u)"
  if [ "$DRY" -eq 1 ]; then
    adbsh dumpsys display
  else
    disp=$(adbsh dumpsys display)
    printf '%s\n' "$disp" | grep -o -E 'mDisplayId=[0-9]+' | sort -u
    printf '%s\n' "$disp" | sed -n -E 's/.*real ([0-9]+ x [0-9]+).*/real \1/p' | sort -u
    printf '%s\n' "$disp" | sed -n -E 's/.*[ ,]density ([0-9]+).*/density \1/p' | sort -u
    printf '%s\n' "$disp" | sed -n -E 's/.*[ ,]fps ([0-9.]+).*/fps \1/p' | sort -u
  fi

  section "dumpsys window displays (summary lines)" "grep -E '^ *Display: mDisplayId=[0-9]+|^ *init=[0-9]+x[0-9]+' | head -n 20"
  adbsh dumpsys window displays | grep -E '^ *Display: mDisplayId=[0-9]+|^ *init=[0-9]+x[0-9]+' | head -n 20

  section "settings get global (window-related flags)" "none"
  for key in development_settings_enabled enable_freeform_support force_resizable_activities \
             enable_non_resizable_multi_window overlay_display_devices; do
    if [ "$DRY" -eq 0 ]; then printf '%s=' "$key"; fi
    adbsh settings get global "$key"
  done

  section "pm list packages (counts only)" "grep -c '^package:'"
  if [ "$DRY" -eq 1 ]; then
    adbsh pm list packages
    adbsh pm list packages -3
    adbsh pm list packages -s
  else
    printf 'packages_all=%s\n' "$(adbsh pm list packages | grep -c '^package:')"
    printf 'packages_third_party=%s\n' "$(adbsh pm list packages -3 | grep -c '^package:')"
    printf 'packages_system=%s\n' "$(adbsh pm list packages -s | grep -c '^package:')"
  fi

  section "named apps installed? (exact package names)" "grep -qx package:<name>"
  installed=""
  if [ "$DRY" -eq 1 ]; then
    adbsh pm list packages
    for p in $APP_PKGS; do printf 'DRY: check package:%s\n' "$p" >&2; installed="$installed $p"; done
  else
    all=$(adbsh pm list packages)
    for p in $APP_PKGS; do
      if printf '%s\n' "$all" | grep -qx "package:$p"; then
        printf '%s=installed\n' "$p"
        installed="$installed $p"
      else
        printf '%s=absent\n' "$p"
      fi
    done
  fi

  # Android 10 prints only the app-level resize mode here; PiP and allowEmbedded are not observable via dumpsys package.
  section "dumpsys package resize mode per installed named app" "grep -o 'PRIVATE_FLAG_ACTIVITIES_RESIZE_MODE_[A-Z_]*' | sort -u"
  for p in $installed; do
    if [ "$DRY" -eq 0 ]; then printf -- '-- %s\n' "$p"; fi
    adbsh dumpsys package "$p" | grep -o 'PRIVATE_FLAG_ACTIVITIES_RESIZE_MODE_[A-Z_]*' | sort -u
  done
}

if [ "$DRY" -eq 1 ]; then
  echo "Dry run: commands are only printed, adb is not called." >&2
  probe
  echo "Result would go to: $OUT_DIR/adb-probe-<UTC time>.txt (lines matching serial|imei|meid|mac|ssid|bssid|account|email|uniqueid removed)" >&2
  exit 0
fi

if ! command -v adb >/dev/null 2>&1; then
  echo "adb not found. Install Android platform-tools (macOS: brew install --cask android-platform-tools)." >&2
  exit 1
fi
state=$(adb get-state 2>&1)
if [ "$state" != "device" ]; then
  echo "No usable adb device (adb get-state said: $state)." >&2
  echo "Check: USB debugging is on, the cable carries data, you tapped Allow on the unit's USB debugging prompt, and only one device is connected." >&2
  exit 1
fi

mkdir -p "$OUT_DIR" || { echo "cannot create $OUT_DIR" >&2; exit 1; }
stamp=$(date -u +%Y%m%dT%H%M%SZ)
TMPD="${TMPDIR:-/tmp}"
RAW=$(mktemp "$TMPD/adb-probe-raw.XXXXXX") || { echo "cannot create temp file" >&2; exit 1; }
T1=$(mktemp "$TMPD/adb-probe-t1.XXXXXX") || { rm -f "$RAW"; echo "cannot create temp file" >&2; exit 1; }
T2=$(mktemp "$TMPD/adb-probe-t2.XXXXXX") || { rm -f "$RAW" "$T1"; echo "cannot create temp file" >&2; exit 1; }
trap 'rm -f "$RAW" "$T1" "$T2"' EXIT
trap 'rm -f "$RAW" "$T1" "$T2"; exit 130' INT TERM
OUT="$OUT_DIR/adb-probe-$stamp.txt"
# Serial values only ever sit in memory; adb error text can contain one, so it is removed as a fixed string too.
SER1=$(adb get-serialno 2>/dev/null)
SER2="${ANDROID_SERIAL:-}"
{
  echo "adb-unit-probe $stamp (read-only)"
  probe
} > "$RAW" 2>&1
grep -v -i -E 'serial|imei|meid|mac|ssid|bssid|account|email|uniqueid' "$RAW" > "$T1"
for s in "$SER1" "$SER2"; do
  case "$s" in ""|unknown) continue ;; esac
  grep -v -F -- "$s" "$T1" > "$T2"
  cat "$T2" > "$T1"
done
cat "$T1" > "$OUT"
echo "Done. Paste the contents of this file into the chat:"
echo "$OUT"
