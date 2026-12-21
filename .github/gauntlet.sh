#!/usr/bin/env bash
set -uo pipefail

OUT=gauntlet
APK=gauntlet-apk/aurora.apk
PKG=com.ace.aurora

mkdir -p "$OUT"
adb wait-for-device
adb shell input keyevent 82 || true
adb shell settings put global hide_error_dialogs 1 || true
adb install -r "$APK" > "$OUT/install.txt" 2>&1 || { cat "$OUT/install.txt"; exit 1; }
adb logcat -c || true

SIZE=$(adb shell wm size | tr -d '\r' | grep -o '[0-9]*x[0-9]*' | tail -1)
W=${SIZE%x*}
H=${SIZE#*x}
echo "screen ${W}x${H}" > "$OUT/screen.txt"

launch() {
  adb shell am force-stop "$PKG" || true
  sleep 1
  adb shell am start -W -n "$PKG/.MainActivity" "$@" > "$OUT/last_start.txt" 2>&1 || true
}

shot() {
  sleep "$2"
  adb exec-out screencap -p > "$OUT/$1.png" || true
  echo "shot $1"
}

dump_ui() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
  adb pull /sdcard/ui.xml "$OUT/$1.xml" >/dev/null 2>&1 || true
}

tap_text() {
  local want="$1"
  local mode="${2:-exact}"
  dump_ui last
  local coords
  coords=$(python3 - "$OUT/last.xml" "$want" "$mode" "$H" "$W" <<'PY'
import sys, re, xml.etree.ElementTree as ET
path, want, mode, H, W = sys.argv[1], sys.argv[2], sys.argv[3], int(sys.argv[4]), int(sys.argv[5])
try:
    root = ET.parse(path).getroot()
except Exception:
    print(''); sys.exit(0)
best_exact = None; best_any = None
for n in root.iter('node'):
    txt = (n.get('text') or '').strip()
    desc = (n.get('content-desc') or '').strip()
    m = re.match(r'\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]', n.get('bounds', ''))
    if not m: continue
    x1, y1, x2, y2 = (int(m.group(i)) for i in (1, 2, 3, 4))
    cx, cy = (x1 + x2) // 2, (y1 + y2) // 2
    if not (x2 > x1 and y2 > y1 and 0 <= cx < W and 0 <= cy < H): continue
    area = (x2 - x1) * (y2 - y1)
    for cand in (txt, desc):
        if not cand: continue
        if cand == want:
            if best_exact is None or area > best_exact[0]: best_exact = (area, cx, cy)
        if mode != 'exact' and want.lower() in cand.lower():
            if best_any is None or area > best_any[0]: best_any = (area, cx, cy)
best = best_exact if best_exact is not None else (best_any if mode != 'exact' else None)
if best is not None:
    print(f"{best[1]} {best[2]}")
PY
)
  coords=$(echo "$coords" | tr -d '\r' | tail -1)
  if [ -n "$coords" ]; then
    adb shell input tap $coords
    sleep 1
    echo "tapped [$want] at $coords" | tee -a "$OUT/taps.txt"
    return 0
  else
    echo "NOT FOUND: [$want]" | tee -a "$OUT/taps.txt"
    return 1
  fi
}

tap_xy() {
  adb shell input tap "$1" "$2" || true
  sleep 1
  echo "tapped xy $1 $2" | tee -a "$OUT/taps.txt"
}

# Bottom nav has 6 equal cells: 0 Back, 1 Forward, 2 Home, 3 Tabs, 4 Downloads, 5 More
tap_nav() {
  local idx="$1"
  local x y
  x=$(python3 -c "print(int($W * (0.10 + $idx * 0.164)))")
  y=$(python3 -c "print(int($H - 205))")
  adb shell input tap "$x" "$y" || true
  sleep 1
  echo "tapped nav $idx at $x $y" | tee -a "$OUT/taps.txt"
}

launch
sleep 7
shot 01-home 1
dump_ui 01-home
python3 - "$OUT/01-home.xml" "$OUT/checks.txt" <<'PY'
import sys, xml.etree.ElementTree as ET
try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    root = None
texts = []
if root is not None:
    for n in root.iter('node'):
        t = (n.get('text') or '').strip()
        d = (n.get('content-desc') or '').strip()
        if t: texts.append(t)
        if d: texts.append(d)
blob = " | ".join(texts)
open(sys.argv[2], 'a').write("home AURORA: " + ("YES" if "AURORA" in blob else "NO") + "\n")
open(sys.argv[2], 'a').write("home address placeholder: " + ("YES" if "Search or type a URL" in blob else "NO") + "\n")
open(sys.argv[2], 'a').write("home More: " + ("YES" if "More" in blob else "NO") + "\n")
PY

# 1) Address bar -> example.com
tap_text "Search or type a URL" contains || tap_xy $((W * 35 / 100)) 150
sleep 2
adb shell input text "example.com" || true
sleep 1
adb shell input keyevent 66 || true
sleep 12
shot 02-example 1
dump_ui 02-example
grep -q "Example Domain" "$OUT/02-example.xml" && echo "example.com loaded: YES" >> "$OUT/checks.txt" || echo "example.com loaded: NO" >> "$OUT/checks.txt"

# 2) More sheet
tap_nav 5
sleep 2
shot 03-more 1
dump_ui 03-more
grep -q "Detect videos" "$OUT/03-more.xml" && echo "more sheet: YES" >> "$OUT/checks.txt" || echo "more sheet: NO" >> "$OUT/checks.txt"
grep -q "Block ads" "$OUT/03-more.xml" && echo "ad block toggle: YES" >> "$OUT/checks.txt" || echo "ad block toggle: NO" >> "$OUT/checks.txt"

# 3) Detect videos on example.com
tap_text "Detect videos" contains || true
sleep 7
shot 04-detect-example 1
dump_ui 04-detect-example
grep -q "Detect videos" "$OUT/04-detect-example.xml" && echo "detect sheet opened: YES" >> "$OUT/checks.txt" || echo "detect sheet opened: NO" >> "$OUT/checks.txt"
tap_text "Close" exact || tap_xy $((W * 50 / 100)) 100
sleep 1

# 4) Video page
tap_text "example.com" contains || tap_xy $((W * 35 / 100)) 150
sleep 2
adb shell input text "www.w3schools.com/html/html5_video.asp" || true
sleep 1
adb shell input keyevent 66 || true
sleep 14
shot 05-video-page 1
dump_ui 05-video-page
grep -q "HTML5 Video" "$OUT/05-video-page.xml" && echo "video page loaded: YES" >> "$OUT/checks.txt" || echo "video page loaded: NO" >> "$OUT/checks.txt"

# 5) Detect videos on the video page
tap_nav 5
sleep 2
tap_text "Detect videos" contains || true
sleep 8
shot 06-detect-videos 1
dump_ui 06-detect-videos
grep -q "Download with Sonar" "$OUT/06-detect-videos.xml" && echo "detect found videos: YES" >> "$OUT/checks.txt" || echo "detect found videos: NO" >> "$OUT/checks.txt"
grep -q "VIDEO" "$OUT/06-detect-videos.xml" && echo "detect row shown: YES" >> "$OUT/checks.txt" || echo "detect row shown: NO" >> "$OUT/checks.txt"
tap_text "Close" exact || adb shell input keyevent 4 || true
sleep 1

# 6) Tabs sheet + new tab
tap_nav 3
sleep 2
shot 07-tabs 1
dump_ui 07-tabs
grep -q "New tab" "$OUT/07-tabs.xml" && echo "tabs sheet: YES" >> "$OUT/checks.txt" || echo "tabs sheet: NO" >> "$OUT/checks.txt"
tap_text "New tab" contains || true
sleep 3
shot 08-newtab 1

# 7) Home button
tap_nav 2
sleep 2
shot 09-home-again 1

# Logs
adb logcat -d | grep -i "AuroraGecko" > "$OUT/aurora.txt" || true
adb logcat -d | grep -i "FATAL EXCEPTION" > "$OUT/crash.txt" || true
adb logcat -d > "$OUT/logcat.txt" || true
PID=$(adb shell pidof "$PKG" | tr -d '\r' || true)
echo "pid: $PID" >> "$OUT/checks.txt"
echo "--- checks ---"
cat "$OUT/checks.txt" || true
echo "--- aurora log ---"
cat "$OUT/aurora.txt" || true
exit 0
