#!/usr/bin/env bash
set -uo pipefail

OUT=gauntlet
APK=gauntlet-apk/aurora.apk
PKG=com.ace.aurora

# Every adb call gets a time limit so one stuck command can never hang the run.
adb() { timeout "${ADB_TIMEOUT:-45}" adb "$@"; }

mkdir -p "$OUT"
ADB_TIMEOUT=90 adb wait-for-device
adb shell input keyevent 82 || true
adb shell settings put global hide_error_dialogs 1 || true
ADB_TIMEOUT=300 adb install -r "$APK" > "$OUT/install.txt" 2>&1 || { cat "$OUT/install.txt"; exit 1; }
# 2.8: allow package-install prompts before the app starts; setting this while the app runs makes Android kill it.
adb shell appops set com.ace.aurora REQUEST_INSTALL_PACKAGES allow > "$OUT/installperm.txt" 2>&1 || true
adb logcat -c || true

# Use 3-button nav for the whole run so edge swipes reach the page.
# Switching it mid-run restarts the activity and drops page history.
adb shell cmd overlay enable com.android.internal.systemui.navbar.threebutton || true
adb shell cmd overlay disable com.android.internal.systemui.navbar.gestural || true
sleep 6

SIZE=$(adb shell wm size | tr -d '\r' | grep -o '[0-9]*x[0-9]*' | tail -1)
W=${SIZE%x*}
H=${SIZE#*x}
echo "screen ${W}x${H}" > "$OUT/screen.txt"
: > "$OUT/checks.txt"
: > "$OUT/taps.txt"

launch() {
  adb shell am force-stop "$PKG" || true
  sleep 1
  adb shell am start -W -n "$PKG/.MainActivity" "$@" > "$OUT/last_start.txt" 2>&1 || true
}

shot() {
  sleep "$2"
  adb exec-out screencap -p > "$OUT/$1.png" 2>/dev/null || true
  if [ ! -s "$OUT/$1.png" ]; then
    sleep 2
    adb exec-out screencap -p > "$OUT/$1.png" 2>/dev/null || true
  fi
  echo "shot $1"
}

dump_ui() {
  rm -f "$OUT/$1.xml"
  adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1 || true
  for _i in 1 2 3; do
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
    adb pull /sdcard/ui.xml "$OUT/$1.xml" >/dev/null 2>&1 || true
    if [ -s "$OUT/$1.xml" ]; then return 0; fi
    sleep 2
  done
}

kb_shown() {
  if adb shell dumpsys input_method 2>/dev/null | tr -d '\r' | grep -q 'mInputShown=true'; then echo yes; else echo no; fi
}

kb_off() {
  if [ "$(kb_shown)" = "yes" ]; then
    adb shell input keyevent 4 || true
    sleep 1
    echo "keyboard closed with BACK" >> "$OUT/taps.txt"
  fi
}

# Tap the control whose text or content description matches. A Compose label often
# reports zero bounds and sits inside its clickable parent, so walk up to the first
# ancestor that has real bounds on screen.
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
parent = {c: p for p in root.iter() for c in p}

def own_bounds(n):
    m = re.match(r'\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]', n.get('bounds') or '')
    if not m:
        return None
    x1, y1, x2, y2 = (int(m.group(i)) for i in (1, 2, 3, 4))
    if x2 > x1 and y2 > y1:
        return (x1, y1, x2, y2)
    return None

def bounds(n):
    cur = n
    for _ in range(6):
        if cur is None:
            return None
        b = own_bounds(cur)
        if b is not None:
            return b
        cur = parent.get(cur)
    return None

best_exact = None
best_any = None
for n in root.iter('node'):
    txt = (n.get('text') or '').strip()
    desc = (n.get('content-desc') or '').strip()
    b = bounds(n)
    if b is None:
        continue
    x1, y1, x2, y2 = b
    cx, cy = (x1 + x2) // 2, (y1 + y2) // 2
    if not (0 <= cx < W and 0 <= cy < H):
        continue
    area = (x2 - x1) * (y2 - y1)
    for cand in (txt, desc):
        if not cand:
            continue
        if cand == want:
            if best_exact is None or area > best_exact[0]:
                best_exact = (area, cx, cy)
        if mode != 'exact' and want.lower() in cand.lower():
            if best_any is None or area > best_any[0]:
                best_any = (area, cx, cy)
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


# 2.9 helpers: find a node with real on-screen bounds, scrolling the sheet until it is visible
coord_on_screen() { # xml want
  python3 - "$1" "$2" "$W" "$H" <<'PYW'
import sys, re, xml.etree.ElementTree as ET
path, want, W, H = sys.argv[1], sys.argv[2], int(sys.argv[3]), int(sys.argv[4])
try: root = ET.parse(path).getroot()
except Exception:
    print(''); sys.exit(0)
parent = {c: p for p in root.iter() for c in p}
def own(n):
    m = re.match(r'\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]', n.get('bounds') or '')
    if not m: return None
    x1,y1,x2,y2 = (int(m.group(i)) for i in (1,2,3,4))
    return (x1,y1,x2,y2) if x2 > x1 and y2 > y1 else None
best = None
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    d = (n.get('content-desc') or '').strip()
    if want not in t and want not in d: continue
    b = own(n); cur = n; steps = 0
    while b is None and cur is not None and steps < 6:
        cur = parent.get(cur); b = own(cur) if cur is not None else None; steps += 1
    if b is None: continue
    x1,y1,x2,y2 = b
    cx, cy = (x1+x2)//2, (y1+y2)//2
    if 0 <= cx < W and 0 <= cy < H:
        best = (cx, cy); break
if best: print(best[0], best[1])
PYW
}
scroll_show() { # want file [tries]
  local want="$1" file="$2" tries="${3:-8}" i c
  for i in $(seq 1 $tries); do
    dump_ui "$file"
    c=$(coord_on_screen "$OUT/$file.xml" "$want")
    if [ -n "$c" ]; then return 0; fi
    adb shell input swipe $((W / 2)) $((H * 78 / 100)) $((W / 2)) $((H * 46 / 100)) 300 || true
    sleep 1
  done
  dump_ui "$file"
  return 0
}
scroll_back() { # want file [tries]
  local want="$1" file="$2" tries="${3:-10}" i c
  for i in $(seq 1 $tries); do
    dump_ui "$file"
    c=$(coord_on_screen "$OUT/$file.xml" "$want")
    if [ -n "$c" ]; then return 0; fi
    adb shell input swipe $((W / 2)) $((H * 46 / 100)) $((W / 2)) $((H * 80 / 100)) 300 || true
    sleep 1
  done
  dump_ui "$file"
  return 0
}
scroll_tap() { # want [settle]
  local want="$1" settle="${2:-2}" c
  scroll_show "$want" "scroll-last" 9
  c=$(coord_on_screen "$OUT/scroll-last.xml" "$want")
  if [ -n "$c" ]; then
    adb shell input tap $c || true
    sleep "$settle"
    echo "scroll-tapped [$want] at $c" | tee -a "$OUT/taps.txt"
    return 0
  else
    echo "SCROLL NOT FOUND: [$want]" | tee -a "$OUT/taps.txt"
    return 1
  fi
}

# Long-press a link on the page: find a small node whose text matches a known link label.
long_press_link() {
  local file="$1"
  local coords
  coords=$(python3 - "$file" "$W" "$H" <<'PY'
import sys, re, xml.etree.ElementTree as ET
path, W, H = sys.argv[1], int(sys.argv[2]), int(sys.argv[3])
try:
    root = ET.parse(path).getroot()
except Exception:
    print(''); sys.exit(0)
holder_top = None
web_top = None
for n in root.iter('node'):
    c = n.get('class') or ''
    m = re.match(r'\[(-?\d+),(-?\d+)\]', n.get('bounds') or '')
    if not m:
        continue
    if 'ViewFactoryHolder' in c and holder_top is None:
        holder_top = int(m.group(2))
    if 'WebView' in c and web_top is None:
        web_top = int(m.group(2))
# Gecko's accessibility tree sometimes reports coordinates relative to the
# web view (top 0) instead of the screen (top = holder top); add the offset then.
offset = 0
if holder_top is not None and web_top is not None and web_top == 0 and holder_top > 0:
    offset = holder_top
cands = []
for n in root.iter('node'):
    txt = (n.get('text') or '').strip()
    if not txt:
        continue
    if not any(k in txt for k in ('Next', 'Previous')):
        continue
    m = re.match(r'\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]', n.get('bounds') or '')
    if not m:
        continue
    x1, y1, x2, y2 = (int(m.group(i)) for i in (1, 2, 3, 4))
    if x2 <= x1 or y2 <= y1:
        continue
    area = (x2 - x1) * (y2 - y1)
    if area > W * H * 0.25:
        continue
    cx, cy = (x1 + x2) // 2, (y1 + y2) // 2 + offset
    if 0 <= cx < W and 300 < cy < H - 300:
        cands.append((area, cx, cy))
cands.sort()
if cands:
    print(f"{cands[0][1]} {cands[0][2]}")
PY
)
  coords=$(echo "$coords" | tr -d '\r' | tail -1)
  if [ -n "$coords" ]; then
    local cx cy
    cx=$(echo "$coords" | awk '{print $1}')
    cy=$(echo "$coords" | awk '{print $2}')
    adb shell input swipe "$cx" "$cy" "$cx" "$cy" 900 || true
    sleep 2
    echo "long-pressed link at $cx $cy" | tee -a "$OUT/taps.txt"
    return 0
  else
    echo "NOT FOUND: [link node]" | tee -a "$OUT/taps.txt"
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
  kb_off
  local x y
  x=$(python3 -c "print(int($W * (0.10 + $idx * 0.164)))")
  y=$(python3 -c "print(int($H - 205))")
  adb shell input tap "$x" "$y" || true
  sleep 1
  echo "tapped nav $idx at $x $y" | tee -a "$OUT/taps.txt"
}

# check NAME WANT FILE : looks for WANT in the dumped xml (text or content-desc)
check() {
  local name="$1" want="$2" file="$3"
  if grep -q -- "$want" "$file"; then
    echo "$name: YES" >> "$OUT/checks.txt"
  else
    echo "$name: NO" >> "$OUT/checks.txt"
  fi
}

launch
sleep 9
shot 01-home 1
dump_ui 01-home
check "home AURORA" "AURORA" "$OUT/01-home.xml"
check "home address placeholder" "Search or type a URL" "$OUT/01-home.xml"
check "home Ask Pally" "Ask Pally" "$OUT/01-home.xml"
check "home More" "More" "$OUT/01-home.xml"
check "home version 2.9" "AURORA 2.9" "$OUT/01-home.xml"
check "home private button" "Private" "$OUT/01-home.xml"

# 1) Address bar -> example.com
tap_text "Address bar" contains || tap_xy $((W * 35 / 100)) 150
sleep 2
adb shell input text "example.com" || true
sleep 1
adb shell input keyevent 66 || true
sleep 12
kb_off
shot 02-example 1
dump_ui 02-example
adb shell dumpsys input_method 2>/dev/null | tr -d '\r' | grep -o 'mInputShown=[a-z]*' | head -1 | sed 's/^/input method /' >> "$OUT/checks.txt"
check "keyboard hidden after load" "mInputShown=false" "$OUT/checks.txt"
check "example.com loaded" "Example Domain" "$OUT/02-example.xml"

# 2) More sheet
tap_nav 5
sleep 2
shot 03-more 1
dump_ui 03-more
check "more detect tile" "Detect videos" "$OUT/03-more.xml"
check "more copy link tile" "Copy link" "$OUT/03-more.xml"
check "more read later tile" "Read later" "$OUT/03-more.xml"
check "more reading list tile" "Reading list" "$OUT/03-more.xml"
# 2.9: zoom, ad block, new tiles and per-site rows all sit below the fold: scroll to each before checking
scroll_show "Zoom in" "03-more-zoom" 5
check "more zoom label" "Page zoom" "$OUT/03-more-zoom.xml"
check "more zoom in button" "Zoom in" "$OUT/03-more-zoom.xml"
check "more zoom out button" "Zoom out" "$OUT/03-more-zoom.xml"
scroll_tap "Zoom in" 2
dump_ui 03-more-zoom2
check "zoom applied 125" "125%" "$OUT/03-more-zoom2.xml"
scroll_tap "Zoom out" 2
scroll_show "Block ads + trackers" "03-more-ads" 5
check "more sheet" "Block ads + trackers" "$OUT/03-more-ads.xml"
check "ad block toggle" "Block ads + trackers" "$OUT/03-more-ads.xml"
scroll_show "Ads on example.com" "03-more-ads2" 4
check "more site ads row" "Ads on example.com" "$OUT/03-more-ads2.xml"
scroll_show "Full screenshot" "03-more-newtiles" 4
check "more full screenshot tile" "Full screenshot" "$OUT/03-more-newtiles.xml"
check "more add to home tile" "Add to Home" "$OUT/03-more-newtiles.xml"
check "more saved pages tile" "Saved pages" "$OUT/03-more-newtiles.xml"
scroll_show "Import from Chrome" "03-more-bottom" 8
check "more default browser row" "Default browser" "$OUT/03-more-bottom.xml"
check "more default browser status" "Aurora isn't your default browser" "$OUT/03-more-bottom.xml"
check "more import chrome row" "Import from Chrome" "$OUT/03-more-bottom.xml"
adb shell input keyevent 4 || true
sleep 2
tap_nav 5
sleep 2
scroll_tap "Settings" 2
shot 03b-settings 1
dump_ui 03b-settings
check "settings sheet search engine" "SEARCH ENGINE" "$OUT/03b-settings.xml"
check "settings export backup" "Export backup" "$OUT/03b-settings.xml"
check "settings restore backup" "Restore backup" "$OUT/03b-settings.xml"
scroll_show "HOMEPAGE" "03b-settings-home" 5
check "settings homepage section" "HOMEPAGE" "$OUT/03b-settings-home.xml"
check "settings homepage field" "Homepage URL" "$OUT/03b-settings-home.xml"
# 2.9: export buttons sit below the fold in Settings: scroll to each, check, tap; then back to the top
scroll_show "Export bookmarks.html" "03b-settings-export" 8
check "settings export bookmarks button" "Export bookmarks.html" "$OUT/03b-settings-export.xml"
scroll_tap "Export bookmarks.html" 2
adb shell ls /sdcard/Download/Aurora 2>/dev/null | tr -d '\r' > "$OUT/export_ls.txt" || true
if grep -qi "bookmarks.html" "$OUT/export_ls.txt"; then echo "bookmarks export file: YES" >> "$OUT/checks.txt"; else echo "bookmarks export file: NO" >> "$OUT/checks.txt"; fi
scroll_show "Export history.html" "03b-settings-export2" 6
check "settings export history button" "Export history.html" "$OUT/03b-settings-export2.xml"
scroll_tap "Export history.html" 2
adb shell ls /sdcard/Download/Aurora 2>/dev/null | tr -d '\r' > "$OUT/export_ls2.txt" || true
if grep -qi "history.html" "$OUT/export_ls2.txt"; then echo "history export file: YES" >> "$OUT/checks.txt"; else echo "history export file: NO" >> "$OUT/checks.txt"; fi
scroll_show "Export reading.html" "03b-settings-export3" 4
check "settings export reading button" "Export reading.html" "$OUT/03b-settings-export3.xml"
scroll_tap "Export reading.html" 2
adb shell ls /sdcard/Download/Aurora 2>/dev/null | tr -d '\r' > "$OUT/export_ls3.txt" || true
if grep -qi "reading.html" "$OUT/export_ls3.txt"; then echo "reading export file: YES" >> "$OUT/checks.txt"; else echo "reading export file: NO" >> "$OUT/checks.txt"; fi
for _i in 1 2 3 4 5 6 7 8; do adb shell input swipe $((W / 2)) $((H * 35 / 100)) $((W / 2)) $((H * 85 / 100)) 250 || true; done
sleep 2
dump_ui 03b-settings-top
check "settings ecosia chip" "Ecosia" "$OUT/03b-settings.xml"
check "settings default browser section" "DEFAULT BROWSER" "$OUT/03b-settings.xml"
check "settings default browser status off" "Aurora isn't your default browser" "$OUT/03b-settings.xml"
check "settings default browser button" "Make Aurora default browser" "$OUT/03b-settings.xml"
check "settings private lock row" "Lock private tabs" "$OUT/03b-settings.xml"
check "settings test notification row" "Test notification" "$OUT/03b-settings.xml"
check "settings https only row" "HTTPS-only" "$OUT/03b-settings.xml"
scroll_tap "HTTPS-only" 2
dump_ui 03b2-https-only
check "https only toggles on" "http:// links are upgraded to https" "$OUT/03b2-https-only.xml"
scroll_tap "HTTPS-only" 2
dump_ui 03b3-https-off
check "https only toggles off" "http:// links stay as typed" "$OUT/03b3-https-off.xml"
scroll_show "Send Do Not Track" "03b3-dnt-row" 5
check "settings dnt row" "Send Do Not Track" "$OUT/03b3-dnt-row.xml"
scroll_tap "Send Do Not Track" 2
dump_ui 03b4-dnt-on
check "dnt toggles on" "DNT and GPC headers" "$OUT/03b4-dnt-on.xml"
scroll_show "Clear on exit" "03b4-clear-row" 5
check "settings clear on exit row" "Clear on exit" "$OUT/03b4-clear-row.xml"
scroll_tap "Clear on exit" 2
dump_ui 03b5-clear-on-exit
check "clear on exit toggles on" "wiped next time Aurora opens" "$OUT/03b5-clear-on-exit.xml"
scroll_tap "Test notification" 2
adb shell dumpsys notification --noredact 2>/dev/null | tr -d '\r' > "$OUT/notif.txt" || true
if grep -q "aurora_downloads" "$OUT/notif.txt" || grep -q "Download complete" "$OUT/notif.txt"; then echo "download notification posted: YES" >> "$OUT/checks.txt"; else echo "download notification posted: NO" >> "$OUT/checks.txt"; fi
scroll_tap "Make Aurora default browser" 3
shot 03d-default-dialog 1
dump_ui 03d-default-dialog
adb shell dumpsys activity activities 2>/dev/null | tr -d '\r' | grep -E 'topResumedActivity|mResumedActivity' | head -1 > "$OUT/03d-top.txt" || true
if grep -q "com.ace.aurora" "$OUT/03d-top.txt"; then echo "default role dialog opened: NO" >> "$OUT/checks.txt"; else echo "default role dialog opened: YES" >> "$OUT/checks.txt"; fi
adb shell input keyevent 4 || true
sleep 2
scroll_show "Aurora isn't your default browser" "03e-settings-back" 4
check "settings back after role dialog" "Aurora isn't your default browser" "$OUT/03e-settings-back.xml"
# 2.9: import, data, custom search engine and about sections at the bottom of Settings
scroll_show "Import from Chrome" "03f-import" 12
check "settings import chrome" "Import from Chrome" "$OUT/03f-import.xml"
check "settings import bookmarks file" "Bookmarks.html" "$OUT/03f-import.xml"
check "settings import history file" "History.json" "$OUT/03f-import.xml"
check "settings import history html note" "An Aurora history.html export" "$OUT/03f-import.xml"
scroll_show "Clear cache" "03f-data" 6
check "settings clear cookies button" "Clear cookies and site data" "$OUT/03f-data.xml"
check "settings clear cache button" "Clear cache" "$OUT/03f-data.xml"
scroll_tap "Clear cache" 2
scroll_tap "Clear cookies and site data" 2
scroll_show "CUSTOM SEARCH ENGINE" "03f-settings-custom" 8
check "settings custom search section" "CUSTOM SEARCH ENGINE" "$OUT/03f-settings-custom.xml"
check "settings engine name field" "Engine name" "$OUT/03f-settings-custom.xml"
check "settings engine url field" "Engine URL" "$OUT/03f-settings-custom.xml"
check "settings add search engine button" "Add search engine" "$OUT/03f-settings-custom.xml"
scroll_tap "Engine name" 1
adb shell input text "Test" || true
sleep 1
adb shell input keyevent 4 || true
sleep 2
scroll_tap "Engine URL" 1
adb shell input text "example.com/search?q=test" || true
sleep 1
adb shell input keyevent 4 || true
sleep 2
scroll_tap "Add search engine" 2
shot 03f-custom-added 1
dump_ui 03f-custom-added
scroll_show "Remove custom engine" "03f-custom-added2" 5
check "custom search engine added" "Test" "$OUT/03f-custom-added2.xml"
check "custom engine remove button" "Remove custom engine" "$OUT/03f-custom-added2.xml"
scroll_show "Aurora 2.9" "03f-about" 8
check "settings about version" "Aurora 2.9" "$OUT/03f-about.xml"
scroll_back "Import from Chrome" "03c-before-import" 14
tap_text "Import from Chrome" exact || true
sleep 2
sleep 3
shot 03c-import-root 1
dump_ui 03c-import-root
adb shell input keyevent 4 || true
sleep 2

# 3) Detect videos on a page with no video (example.com)
tap_text "Detect videos" contains || true
sleep 8
shot 04-detect-example 1
dump_ui 04-detect-example
check "detect sheet opened" "Detect videos" "$OUT/04-detect-example.xml"
check "detect empty page says none" "No videos found" "$OUT/04-detect-example.xml"
tap_text "Close" exact || tap_xy $((W * 50 / 100)) 100
sleep 1

# 4) Video page, typed straight into the address bar (replaces the old URL)
tap_text "Address bar" contains || tap_xy $((W * 35 / 100)) 150
sleep 1
adb shell input text "amkderb.github.io/aurora-demo/test/video.html" || true
sleep 1
adb shell input keyevent 66 || true
sleep 16
kb_off
shot 05-video-page 1
dump_ui 05-video-page
check "video page loaded" "Aurora Video Test" "$OUT/05-video-page.xml"
check "url replaced old address" "test/video.html" "$OUT/05-video-page.xml"
check "reload button in address bar" "Reload page" "$OUT/05-video-page.xml"
check "bookmark star in address bar" "Bookmark this page" "$OUT/05-video-page.xml"
tap_text "Bookmark this page" exact || true
sleep 2
dump_ui 05b-bookmarked
check "bookmark star toggles to remove" "Remove bookmark" "$OUT/05b-bookmarked.xml"
tap_text "Reload page" exact || true
sleep 10
kb_off
dump_ui 05c-reloaded
check "reload keeps the page" "Aurora Video Test" "$OUT/05c-reloaded.xml"

# Pull to refresh: swipe down from near the top of the page
adb shell input swipe $((W / 2)) 520 $((W / 2)) 1500 800 || true
sleep 10
kb_off
dump_ui 05c2-pull-refresh
check "pull to refresh keeps the page" "Aurora Video Test" "$OUT/05c2-pull-refresh.xml"

# 4c) Read later + Reading list
tap_nav 5
sleep 2
tap_text "Read later" exact || true
sleep 2
tap_nav 5
sleep 2
tap_text "Reading list" exact || true
sleep 2
shot 05d-reading-list 1
dump_ui 05d-reading-list
check "reading list sheet" "Reading list" "$OUT/05d-reading-list.xml"
check "reading list saved page" "Aurora Video Test" "$OUT/05d-reading-list.xml"
check "reading list remove button" "Remove from reading list" "$OUT/05d-reading-list.xml"
check "reading list search field" "Search reading list" "$OUT/05d-reading-list.xml"
check "reading list clear all" "Clear reading list" "$OUT/05d-reading-list.xml"
check "reading list new tab button" "Open reading list item in new tab" "$OUT/05d-reading-list.xml"
check "reading list sort toggle" "Sort reading list" "$OUT/05d-reading-list.xml"
check "reading list sort label" "Newest" "$OUT/05d-reading-list.xml"
tap_text "Sort reading list" exact || true
sleep 2
dump_ui 05d1-reading-sorted
check "reading list sort toggles" "A-Z" "$OUT/05d1-reading-sorted.xml"
tap_text "Search reading list" contains || true
sleep 1
adb shell input text "zzzz" || true
sleep 1
dump_ui 05d2-reading-search
check "reading list search filters" "No matching reading list" "$OUT/05d2-reading-search.xml"
kb_off
tap_text "Close sheet" exact || adb shell input keyevent 4 || true
sleep 1

# 5) Detect videos on the video page
tap_nav 5
sleep 2
tap_text "Detect videos" contains || true
sleep 9
shot 06-detect-videos 1
dump_ui 06-detect-videos
check "detect found videos" "Download with Sonar" "$OUT/06-detect-videos.xml"
check "detect row shown" "VIDEO" "$OUT/06-detect-videos.xml"
check "detect open button" "Open" "$OUT/06-detect-videos.xml"
tap_text "Close" exact || adb shell input keyevent 4 || true
sleep 1

# 4b) Per-site switches: desktop layout, site dark, pull to refresh, permissions
tap_nav 5
sleep 2
scroll_show "Desktop on amkderb.github.io" "06a-more-desktop" 8
check "site desktop row" "Desktop on amkderb.github.io" "$OUT/06a-more-desktop.xml"
check "more copy link tile" "Copy link" "$OUT/06a-more-desktop.xml"
check "more read later tile" "Read later" "$OUT/06a-more-desktop.xml"
check "more read later saved tick" "Read later \u2713" "$OUT/06a-more-desktop.xml"
check "more reading list tile" "Reading list" "$OUT/06a-more-desktop.xml"
scroll_tap "Desktop on amkderb.github.io" 6
dump_ui 06a-more-desktop-on
check "site desktop on" "Desktop layout here" "$OUT/06a-more-desktop-on.xml"
scroll_tap "Desktop on amkderb.github.io" 8
dump_ui 06a-more-desktop-off
check "site desktop off again" "Mobile layout here" "$OUT/06a-more-desktop-off.xml"
scroll_show "Dark on amkderb.github.io" "06a-more-dark-row" 5
check "site dark row" "Dark on amkderb.github.io" "$OUT/06a-more-dark-row.xml"
check "site dark row off" "Normal colours here" "$OUT/06a-more-dark-row.xml"
scroll_tap "Dark on amkderb.github.io" 4
dump_ui 06a-more-dark-on
check "site dark on" "Dark pages on this site" "$OUT/06a-more-dark-on.xml"
scroll_tap "Dark on amkderb.github.io" 4
dump_ui 06a-more-dark-off
check "site dark off again" "Normal colours here" "$OUT/06a-more-dark-off.xml"
scroll_show "Pull to refresh on amkderb.github.io" "06a-more-pull" 5
check "site pull row" "Pull to refresh on amkderb.github.io" "$OUT/06a-more-pull.xml"
scroll_tap "Pull to refresh on amkderb.github.io" 2
dump_ui 06a-more-pull-off
check "site pull off here" "Pull to refresh off here" "$OUT/06a-more-pull-off.xml"
scroll_tap "Pull to refresh on amkderb.github.io" 2
dump_ui 06a-more-pull-on
check "site pull back on" "Pull down at the top to refresh" "$OUT/06a-more-pull-on.xml"
scroll_show "Permissions on amkderb.github.io" "06a-more-perm" 4
check "site permissions row" "Permissions on amkderb.github.io" "$OUT/06a-more-perm.xml"
scroll_tap "Permissions on amkderb.github.io" 2
dump_ui 06a-perm-sheet
check "permissions sheet" "Site permissions" "$OUT/06a-perm-sheet.xml"
check "permissions camera row" "Camera" "$OUT/06a-perm-sheet.xml"
check "permissions microphone row" "Microphone" "$OUT/06a-perm-sheet.xml"
check "permissions location row" "Location" "$OUT/06a-perm-sheet.xml"
check "permissions notifications row" "Notifications" "$OUT/06a-perm-sheet.xml"
scroll_tap "Camera" 2
dump_ui 06a-perm-camera-off
check "permission blocked text" "Blocked on amkderb.github.io" "$OUT/06a-perm-camera-off.xml"
scroll_tap "Camera" 2
tap_text "Close sheet" exact || adb shell input keyevent 4 || true
sleep 1
# scroll the More sheet down to Save offline and save the page offline
tap_nav 5
sleep 2
scroll_show "Save offline" "06a-more-bottom" 8
check "more save offline tile" "Save offline" "$OUT/06a-more-bottom.xml"
check "more duplicate tab tile" "Duplicate tab" "$OUT/06a-more-bottom.xml"
check "more close tab tile" "Close tab" "$OUT/06a-more-bottom.xml"
check "more pin to home tile" "Pin to home" "$OUT/06a-more-bottom.xml"
check "more hide element tile" "Hide element" "$OUT/06a-more-bottom.xml"
scroll_tap "Save offline" 5
tap_nav 4
sleep 2
shot 06a2-offline-saved 1
dump_ui 06a2-offline-saved
check "offline page saved" ".html" "$OUT/06a2-offline-saved.xml"
check "offline page entry" "Aurora Video Test" "$OUT/06a2-offline-saved.xml"
tap_text "Close sheet" exact || adb shell input keyevent 4 || true
sleep 2
dump_ui 06a3-after-offline
if grep -q "Clear finished list" "$OUT/06a3-after-offline.xml"; then
  adb shell input keyevent 4 || true
  sleep 2
fi
# 2.9: saved pages viewer lists and reopens the offline page
tap_nav 5
sleep 2
scroll_show "Saved pages" "06a4-more-saved" 5
scroll_tap "Saved pages" 2
dump_ui 06a4-offline-sheet
check "saved pages sheet" "Saved pages" "$OUT/06a4-offline-sheet.xml"
check "saved pages lists page" "Aurora Video Test" "$OUT/06a4-offline-sheet.xml"
check "saved pages remove button" "Remove offline page" "$OUT/06a4-offline-sheet.xml"
scroll_tap "Open" 6
dump_ui 06a5-offline-open
check "offline page reopened" "Aurora Video Test" "$OUT/06a5-offline-open.xml"
# back to the test video page for the link menu and the rest
tap_text "Address bar" contains || tap_xy $((W * 35 / 100)) 150
sleep 1
adb shell input text "amkderb.github.io/aurora-demo/test/video.html" || true
sleep 1
adb shell input keyevent 66 || true
sleep 14
kb_off
# 2.9: full page screenshot + add to Home
tap_nav 5
sleep 2
scroll_show "Full screenshot" "06a6-more-tools" 6
check "more full screenshot tile here" "Full screenshot" "$OUT/06a6-more-tools.xml"
check "more add to home tile here" "Add to Home" "$OUT/06a6-more-tools.xml"
scroll_tap "Full screenshot" 6
sleep 2
tap_nav 5
sleep 2
scroll_show "Add to Home" "06a7-more-home" 6
scroll_tap "Add to Home" 3
sleep 2
adb shell input keyevent 4 || true
sleep 2

# 5b) Long-press a link opens the link menu
dump_ui 06b-before-longpress
long_press_link "$OUT/06b-before-longpress.xml" || true
shot 06b-link-menu 1
dump_ui 06b-link-menu
check "link menu open in new tab" "Open in new tab" "$OUT/06b-link-menu.xml"
check "link menu open in private" "Open in private" "$OUT/06b-link-menu.xml"
check "link menu copy link" "Copy link" "$OUT/06b-link-menu.xml"
check "link menu share link" "Share link" "$OUT/06b-link-menu.xml"
check "link menu download link" "Download link" "$OUT/06b-link-menu.xml"
check "link menu ask pally" "Ask Pally about link" "$OUT/06b-link-menu.xml"
check "link menu read later" "Read later" "$OUT/06b-link-menu.xml"
check "link menu bookmark link" "Bookmark link" "$OUT/06b-link-menu.xml"
tap_text "Download link" exact || true
sleep 6
tap_nav 4
sleep 2
shot 06b2-download 1
dump_ui 06b2-download
check "link download listed" "Clear finished list" "$OUT/06b2-download.xml"
check "download share button" "Share file" "$OUT/06b2-download.xml"
check "download copy link button" "Copy link" "$OUT/06b2-download.xml"
check "download delete button" "Delete file" "$OUT/06b2-download.xml"
check "downloads search field" "Search downloads" "$OUT/06b2-download.xml"
tap_text "Search downloads" contains || true
sleep 1
adb shell input text "zzzz" || true
sleep 1
dump_ui 06b2b-download-search
check "downloads search filters" "No matching downloads" "$OUT/06b2b-download-search.xml"
kb_off
tap_text "Close sheet" exact || adb shell input keyevent 4 || true
sleep 2
# Make sure the downloads sheet closed; another BACK here would navigate the page away
dump_ui 06b3-after-download
if grep -q "Clear finished list" "$OUT/06b3-after-download.xml"; then
  adb shell input keyevent 4 || true
  sleep 2
fi

# 5c) System back navigates history instead of leaving the app, forward returns
adb shell input keyevent 4 || true
sleep 10
kb_off
shot 06c-back 1
dump_ui 06c-back
check "system back goes to previous page" "Example Domain" "$OUT/06c-back.xml"
check "system back keeps app open" "Ask Pally" "$OUT/06c-back.xml"
tap_nav 1
sleep 8
kb_off
dump_ui 06d-forward
check "forward returns to video page" "Aurora Video Test" "$OUT/06d-forward.xml"

# 5d) Swipe from the left edge goes back; the forward button returns
adb shell input swipe 20 1100 760 1100 300 || true
sleep 10
kb_off
shot 06e-swipe-back 1
dump_ui 06e-swipe-back
check "swipe back goes to previous page" "Example Domain" "$OUT/06e-swipe-back.xml"
tap_nav 1
sleep 8
kb_off
dump_ui 06e-forward-again
check "forward after swipe returns to video page" "Aurora Video Test" "$OUT/06e-forward-again.xml"

# 5e) Search in bookmarks and history sheets
tap_nav 5
sleep 2
tap_text "Bookmarks" exact || true
sleep 2
dump_ui 06f-bookmarks
check "bookmarks search field" "Search bookmarks" "$OUT/06f-bookmarks.xml"
check "bookmarks add button" "Add bookmark" "$OUT/06f-bookmarks.xml"
check "bookmarks edit button" "Edit bookmark" "$OUT/06f-bookmarks.xml"
check "bookmarks new tab button" "Open bookmark in new tab" "$OUT/06f-bookmarks.xml"
check "bookmarks sort toggle" "Newest" "$OUT/06f-bookmarks.xml"
tap_text "Newest" exact || true
sleep 2
dump_ui 06f-bookmarks-sorted
check "bookmarks sort toggles" "A-Z" "$OUT/06f-bookmarks-sorted.xml"
tap_text "Edit bookmark" exact || true
sleep 1
scroll_show "Save bookmark" "06f-bookmark-edit" 5
check "bookmark editor opens" "Save bookmark" "$OUT/06f-bookmark-edit.xml"
check "bookmark editor title field" "Bookmark name" "$OUT/06f-bookmark-edit.xml"
check "bookmark editor link field" "Bookmark link" "$OUT/06f-bookmark-edit.xml"
check "bookmark editor folder field" "Bookmark folder" "$OUT/06f-bookmark-edit.xml"
scroll_show "Cancel" "06f-bookmark-edit2" 4
check "bookmark editor cancel" "Cancel" "$OUT/06f-bookmark-edit2.xml"
scroll_tap "Cancel" 1
dump_ui 06f-bookmarks-again
check "bookmark editor closes" "Search bookmarks" "$OUT/06f-bookmarks-again.xml"
tap_text "Search bookmarks" contains || true
sleep 1
adb shell input text "zzzz" || true
sleep 1
dump_ui 06f-bookmarks-search
check "bookmarks search filters" "No matching bookmarks" "$OUT/06f-bookmarks-search.xml"
kb_off
tap_text "Close sheet" exact || adb shell input keyevent 4 || true
sleep 2
tap_nav 5
sleep 2
tap_text "History" exact || true
sleep 2
dump_ui 06g-history
check "history search field" "Search history" "$OUT/06g-history.xml"
check "history remove button" "Remove from history" "$OUT/06g-history.xml"
check "history new tab button" "Open history page in new tab" "$OUT/06g-history.xml"
check "history clear hour" "Clear last hour" "$OUT/06g-history.xml"
check "history clear today" "Clear today" "$OUT/06g-history.xml"
check "history clear all" "Clear all" "$OUT/06g-history.xml"
check "history today group" "TODAY" "$OUT/06g-history.xml"
tap_text "Search history" contains || true
sleep 1
adb shell input text "zzzz" || true
sleep 1
dump_ui 06g-history-search
check "history search filters" "No matching history" "$OUT/06g-history-search.xml"
kb_off
tap_text "Close sheet" exact || adb shell input keyevent 4 || true
sleep 2

# 6) Tabs sheet + new tab
tap_nav 3
sleep 2
shot 07-tabs 1
dump_ui 07-tabs
check "tabs sheet" "New tab" "$OUT/07-tabs.xml"
check "tabs duplicate button" "Duplicate current tab" "$OUT/07-tabs.xml"
check "tabs mute button" "Mute tab" "$OUT/07-tabs.xml"
tap_text "Mute tab" exact || true
sleep 2
dump_ui 07-tabs-muted
check "tabs unmute button" "Unmute tab" "$OUT/07-tabs-muted.xml"
tap_text "Unmute tab" exact || true
sleep 2
tap_text "New tab" contains || true
sleep 3
shot 08-newtab 1
dump_ui 08-newtab
check "new tab opens home" "AURORA" "$OUT/08-newtab.xml"
tap_text "Address bar" contains || tap_xy $((W * 35 / 100)) 150
sleep 2
adb shell input text "aurora" || true
sleep 2
dump_ui 08b-suggest
check "address search suggestion" "Search DuckDuckGo for" "$OUT/08b-suggest.xml"
check "address suggestion hint" "Or enter a link" "$OUT/08b-suggest.xml"
check "address clear button" "Clear address" "$OUT/08b-suggest.xml"
check "suggestion new tab button" "Open suggestion in new tab" "$OUT/08b-suggest.xml"
# 2.0: the suggestion check just typed into the focused address bar, so the soft keyboard is up.
# One BACK closes the keyboard (the emulator does not reliably report mInputShown), then the nav taps land.
adb shell input keyevent 4 || true
sleep 2

# 7) Back to the tabs list: two open, then switch to the video tab
tap_nav 3
sleep 2
dump_ui 09-tabs-two
if ! grep -q "Search tabs" "$OUT/09-tabs-two.xml"; then
  adb shell input keyevent 4 || true
  sleep 2
  tap_nav 3
  sleep 2
  dump_ui 09-tabs-two
fi
check "tab count 2" "2 open" "$OUT/09-tabs-two.xml"
check "tabs grid layout" "grid" "$OUT/09-tabs-two.xml"
check "tabs search field" "Search tabs" "$OUT/09-tabs-two.xml"
check "tabs close others button" "Close other tabs" "$OUT/09-tabs-two.xml"
check "tabs close duplicates button" "Close duplicate tabs" "$OUT/09-tabs-two.xml"
check "tabs bookmark all button" "Bookmark all tabs" "$OUT/09-tabs-two.xml"
check "tabs move left button" "Move tab left" "$OUT/09-tabs-two.xml"
check "tabs move right button" "Move tab right" "$OUT/09-tabs-two.xml"
tap_text "Search tabs" contains || true
sleep 1
adb shell input text "zzzz" || true
sleep 1
dump_ui 09-tabs-search
check "tabs search filters" "No matching tabs" "$OUT/09-tabs-search.xml"
kb_off
tap_text "Close sheet" exact || adb shell input keyevent 4 || true
sleep 1
tap_nav 3
sleep 2
tap_text "Aurora Video Test" contains || tap_text "test/video.html" contains || true
sleep 3
shot 10-back-on-tab 1
dump_ui 10-back-on-tab
check "switched back to tab 1" "test/video.html" "$OUT/10-back-on-tab.xml"

# 7b) Close all tabs from the tabs sheet
tap_nav 3
sleep 2
dump_ui 10b-tabs-closeall
check "tabs close all button" "Close all tabs" "$OUT/10b-tabs-closeall.xml"
tap_text "Close all tabs" exact || true
sleep 2
shot 10c-closed-all 1
dump_ui 10c-closed-all
check "close all leaves one home tab" "AURORA" "$OUT/10c-closed-all.xml"
# 2.9: restore last closed window from the Tabs sheet
tap_nav 3
sleep 2
dump_ui 10b2-tabs-restore
check "restore last window button" "Restore last window (1 tab)" "$OUT/10b2-tabs-restore.xml"
tap_text "Restore last window (1 tab)" exact || true
sleep 8
kb_off
dump_ui 10b3-restored-window
check "restored window page" "test/video.html" "$OUT/10b3-restored-window.xml"

# 8) Home button
tap_nav 2
sleep 2
shot 11-home-again 1
dump_ui 11-home-again
check "home button returns home" "AURORA" "$OUT/11-home-again.xml"
check "home edit shortcuts button" "Edit shortcuts" "$OUT/11-home-again.xml"
check "home bookmarks card" "BOOKMARKS" "$OUT/11-home-again.xml"
check "home see all bookmarks" "See all" "$OUT/11-home-again.xml"
# 2.0: scroll the home screen down to the READ LATER card and RECENT
adb shell input swipe $((W / 2)) $((H * 75 / 100)) $((W / 2)) $((H * 30 / 100)) 400 || true
sleep 2
shot 11c-home-lower 1
dump_ui 11c-home-lower
check "home reading card" "READ LATER" "$OUT/11c-home-lower.xml"
check "home reading see all" "See reading list" "$OUT/11c-home-lower.xml"
check "home clear recent button" "Clear recent" "$OUT/11c-home-lower.xml"
check "home see all recent" "See all recent" "$OUT/11c-home-lower.xml"
check "home recent new tab button" "Open in new tab" "$OUT/11c-home-lower.xml"
# 2.1: scroll down to the TOP SITES card at the bottom of home
adb shell input swipe $((W / 2)) $((H * 75 / 100)) $((W / 2)) $((H * 25 / 100)) 400 || true
sleep 2
shot 11d-home-bottom 1
dump_ui 11d-home-bottom
check "home top sites card" "TOP SITES" "$OUT/11d-home-bottom.xml"
check "home top sites host" "amkderb.github.io" "$OUT/11d-home-bottom.xml"
check "home top sites visit count" "visit" "$OUT/11d-home-bottom.xml"
check "home see all top sites" "See all top sites" "$OUT/11d-home-bottom.xml"
check "home top sites new tab button" "Open in new tab" "$OUT/11d-home-bottom.xml"
# back to the top for the shortcuts editor
adb shell input swipe $((W / 2)) $((H * 25 / 100)) $((W / 2)) $((H * 85 / 100)) 400 || true
sleep 1
adb shell input swipe $((W / 2)) $((H * 25 / 100)) $((W / 2)) $((H * 85 / 100)) 400 || true
sleep 2
tap_text "Edit shortcuts" exact || true
sleep 2
shot 11b-shortcuts 1
dump_ui 11b-shortcuts
check "shortcut editor opens" "Home shortcuts" "$OUT/11b-shortcuts.xml"
check "shortcut editor add button" "Add shortcut" "$OUT/11b-shortcuts.xml"
check "shortcut editor list item" "Scribd" "$OUT/11b-shortcuts.xml"
check "shortcut move left button" "Move shortcut left" "$OUT/11b-shortcuts.xml"
check "shortcut move right button" "Move shortcut right" "$OUT/11b-shortcuts.xml"
check "shortcut reset button" "Reset shortcuts" "$OUT/11b-shortcuts.xml"
adb shell input keyevent 4 || true
sleep 2

# 9) Opening a link from outside (ACTION_VIEW) lands on the page
launch -a android.intent.action.VIEW -d "https://example.com/" | true
sleep 12
kb_off
shot 12-view-intent 1
dump_ui 12-view-intent
check "view intent opens link" "Example Domain" "$OUT/12-view-intent.xml"
check "view intent url shown" "example.com" "$OUT/12-view-intent.xml"

# 10) Session restore: a plain relaunch brings the open tab back
launch
sleep 14
kb_off
shot 13-restored 1
dump_ui 13-restored
check "session restored page" "Example Domain" "$OUT/13-restored.xml"
check "session restored url" "example.com" "$OUT/13-restored.xml"

# 11) 2.9: Duplicate the current tab from the More sheet
tap_nav 5
sleep 2
scroll_show "Duplicate tab" "14-more-bottom" 9
check "more save offline tile at end" "Save offline" "$OUT/14-more-bottom.xml"
scroll_tap "Duplicate tab" 4
tap_nav 3
sleep 2
shot 14-duplicate-tab 1
dump_ui 14-duplicate-tab
check "duplicate tab opens second tab" "2 open" "$OUT/14-duplicate-tab.xml"

# 12) A YouTube watch URL is always found by Detect videos, even when the page itself cannot load
launch -a android.intent.action.VIEW -d "https://m.youtube.com/watch?v=5_4WS58JiGI" | true
sleep 14
kb_off
shot 15-youtube 1
dump_ui 15-youtube
check "youtube watch page opened" "youtube.com" "$OUT/15-youtube.xml"
tap_nav 5
sleep 2
tap_text "Detect videos" contains || true
sleep 8
shot 15b-youtube-detect 1
dump_ui 15b-youtube-detect
check "youtube detect sonar button" "Download with Sonar" "$OUT/15b-youtube-detect.xml"
check "youtube detect watch url" "www.youtube.com/watch?v=5_4WS58JiGI" "$OUT/15b-youtube-detect.xml"

# 13) 2.9: Hide element picker on example.com, then the More sheet lists it and can show it again
tap_text "Close" exact || adb shell input keyevent 4 || true
sleep 1
launch -a android.intent.action.VIEW -d "https://example.com/" || true
sleep 12
kb_off
tap_nav 5
sleep 2
scroll_tap "Hide element" 3
tap_text "Example Domain" exact || tap_xy $((W / 2)) $((H / 3)) || true
sleep 3
shot 16-hide-el-picked 1
tap_nav 5
sleep 2
scroll_show "Show hidden on example.com" "16-hide-el-row" 8
check "hidden element site row" "Show hidden on example.com" "$OUT/16-hide-el-row.xml"
scroll_tap "Show hidden on example.com" 2
dump_ui 16-hide-el-cleared
if grep -q "Show hidden on example.com" "$OUT/16-hide-el-cleared.xml"; then echo "hidden element cleared: NO" >> "$OUT/checks.txt"; else echo "hidden element cleared: YES" >> "$OUT/checks.txt"; fi

# 14) 2.8: Incognito look: private tab turns the top and bottom bars graphite with the spy icon + Incognito chip,
# the private new tab page is a Chrome-style incognito card, and the Tabs sheet groups private tabs in their own section
tap_text "Close sheet" exact || adb shell input keyevent 4 || true
sleep 1
tap_nav 2
sleep 2
tap_text "Private" exact || true
sleep 2
kb_off
shot 17-incognito-home 1
dump_ui 17-incognito-home
check "incognito address chip" "Incognito" "$OUT/17-incognito-home.xml"
check "incognito chip label" "Private browsing" "$OUT/17-incognito-home.xml"
check "incognito home title" "You've gone Incognito" "$OUT/17-incognito-home.xml"
check "incognito home history note" "History and cookies are not saved" "$OUT/17-incognito-home.xml"
check "incognito home downloads note" "Downloads and bookmarks are still saved" "$OUT/17-incognito-home.xml"
check "incognito home close button" "Close private tabs" "$OUT/17-incognito-home.xml"
check "incognito bottom tabs pill" "Incognito tabs" "$OUT/17-incognito-home.xml"
tap_nav 3
sleep 2
shot 17b-incognito-tabs 1
dump_ui 17b-incognito-tabs
check "private tabs section" "Private tabs" "$OUT/17b-incognito-tabs.xml"
check "private tabs close all button" "Close all private tabs" "$OUT/17b-incognito-tabs.xml"
check "private new tab button stays" "+ Private tab" "$OUT/17b-incognito-tabs.xml"
tap_text "Close all private tabs" exact || true
sleep 2
shot 17c-after-private 1
dump_ui 17c-after-private
check "private tabs close returns home" "AURORA" "$OUT/17c-after-private.xml"
if grep -q "You've gone Incognito" "$OUT/17c-after-private.xml"; then echo "private home gone after close: NO" >> "$OUT/checks.txt"; else echo "private home gone after close: YES" >> "$OUT/checks.txt"; fi
if grep -q "Incognito tabs" "$OUT/17c-after-private.xml"; then echo "incognito bar cleared after close: NO" >> "$OUT/checks.txt"; else echo "incognito bar cleared after close: YES" >> "$OUT/checks.txt"; fi

# 15) 2.8: downloads open: fetch sample.pdf, sample.zip and sample.apk from the test site, check each lands with a
# real content URI and the right size, then tap each row and check the open intent fires with the right mime
for f in sample.pdf sample.zip sample.apk; do
  tap_text "Address bar" contains || tap_xy $((W * 35 / 100)) 150 || true
  sleep 1
  adb shell input text "amkderb.github.io/aurora-demo/test/$f" || true
  sleep 1
  adb shell input keyevent 66 || true
  sleep 10
  kb_off
done
tap_nav 4
sleep 2
shot 18a-downloads 1
dump_ui 18a-downloads
check "downloads sheet lists pdf" "sample.pdf" "$OUT/18a-downloads.xml"
check "downloads sheet lists zip" "sample.zip" "$OUT/18a-downloads.xml"
check "downloads sheet lists apk" "sample.apk" "$OUT/18a-downloads.xml"
check "downloads sheet shows saved size" "1.4 KB" "$OUT/18a-downloads.xml"
tap_text "sample.pdf" exact || true
sleep 3
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1 || true
sleep 2
tap_text "sample.zip" exact || true
sleep 3
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1 || true
sleep 2
tap_text "sample.apk" exact || true
sleep 3
shot 18b-download-open 1
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1 || true
sleep 2
adb shell input keyevent 4 || true
sleep 1

# 16) 2.9: bookmark folders, find match count, custom homepage URL
launch -a android.intent.action.VIEW -d "https://example.com/" || true
sleep 12
kb_off
tap_nav 5
sleep 2
scroll_tap "Bookmarks" 2
sleep 1
scroll_tap "Add bookmark" 2
dump_ui 16-folder-editor
check "bookmark folder field" "Bookmark folder" "$OUT/16-folder-editor.xml"
scroll_tap "Bookmark name" 1
adb shell input text "FolderTest" || true
sleep 1
adb shell input keyevent 4 || true
sleep 1
scroll_tap "Bookmark link" 1
adb shell input text "example.com/study" || true
sleep 1
adb shell input keyevent 4 || true
sleep 1
scroll_tap "Bookmark folder" 1
adb shell input text "Study" || true
sleep 1
adb shell input keyevent 4 || true
sleep 1
scroll_tap "Save bookmark" 2
scroll_show "Folder: Study" "16-bookmark-folder" 6
check "bookmark folder saved" "Folder: Study" "$OUT/16-bookmark-folder.xml"
check "bookmark folder chip" "Study" "$OUT/16-bookmark-folder.xml"
tap_text "Close sheet" exact || adb shell input keyevent 4 || true
sleep 1
# find match count on example.com
tap_nav 5
sleep 2
scroll_tap "Find in page" 1
sleep 1
tap_text "Find in page" contains || true
sleep 1
adb shell input text "illustrative" || true
sleep 3
dump_ui 16-find-bar
check "find match count" "/1" "$OUT/16-find-bar.xml"
kb_off
adb shell input keyevent 4 || true
sleep 2
# custom homepage URL in Settings
tap_nav 5
sleep 2
scroll_tap "Settings" 2
scroll_show "Homepage URL" "16-homepage" 6
scroll_tap "Homepage URL" 1
adb shell input text "example.com" || true
sleep 1
adb shell input keyevent 4 || true
sleep 1
scroll_tap "Save homepage" 2
adb shell input keyevent 4 || true
sleep 2

# Logs
adb logcat -d | tr -d '\r' | grep -iE "swipe back|pull to refresh" > "$OUT/swipe.txt" || true
check "swipe back handled by app" "swipe back" "$OUT/swipe.txt"
check "pull to refresh handled by app" "pull to refresh" "$OUT/swipe.txt"
adb logcat -d | grep -i "AuroraGecko" > "$OUT/aurora.txt" || true
adb logcat -d | grep -i "FATAL EXCEPTION" > "$OUT/crash.txt" || true
adb logcat -d > "$OUT/logcat.txt" || true
PID=$(adb shell pidof "$PKG" | tr -d '\r' || true)
echo "pid: $PID" >> "$OUT/checks.txt"
check "gecko ready" "gecko: ready" "$OUT/aurora.txt"
check "content helper ready" "content helper ready" "$OUT/aurora.txt"
check "page bridge connected" "page bridge connected" "$OUT/aurora.txt"
check "ad shield ready" "ad shield ready" "$OUT/aurora.txt"
check "clear on exit done" "clear on exit: done" "$OUT/aurora.txt"
check "dnt on logged" "dnt on" "$OUT/aurora.txt"
check "zoom logged" "zoom 125" "$OUT/aurora.txt"
check "hide element picker started" "hide element: picker started" "$OUT/aurora.txt"
check "element hidden logged" "hidden element host=example.com" "$OUT/aurora.txt"
check "hidden cleared logged" "hidden cleared host=example.com" "$OUT/aurora.txt"
check "homepage url saved log" "homepage url=example.com" "$OUT/aurora.txt"
check "full page screenshot log" "full page screenshot name=aurora-full" "$OUT/aurora.txt"
check "add to home log" "add to home url=" "$OUT/aurora.txt"
check "site permission log" "permission set host=amkderb.github.io perm=camera" "$OUT/aurora.txt"
check "pull setting log" "pull to refresh site host=amkderb.github.io disabled=true" "$OUT/aurora.txt"
check "tab mute log" "tab mute on=true" "$OUT/aurora.txt"
check "restore last window log" "restore last window tabs=1" "$OUT/aurora.txt"
check "offline open log" "offline open name=" "$OUT/aurora.txt"
check "download saved pdf" "download saved name=sample.pdf mime=application/pdf size=1424" "$OUT/aurora.txt"
check "download saved zip" "download saved name=sample.zip mime=application/zip size=145" "$OUT/aurora.txt"
check "download saved apk" "download saved name=sample.apk mime=application/vnd.android.package-archive size=5310" "$OUT/aurora.txt"
if grep -q "download saved name=sample.pdf mime=application/pdf size=1424 uri=content://" "$OUT/aurora.txt"; then echo "download pdf content uri: YES" >> "$OUT/checks.txt"; else echo "download pdf content uri: NO" >> "$OUT/checks.txt"; fi
if grep -q "download saved name=sample.zip mime=application/zip size=145 uri=content://" "$OUT/aurora.txt"; then echo "download zip content uri: YES" >> "$OUT/checks.txt"; else echo "download zip content uri: NO" >> "$OUT/checks.txt"; fi
if grep -q "download saved name=sample.apk mime=application/vnd.android.package-archive size=5310 uri=content://" "$OUT/aurora.txt"; then echo "download apk content uri: YES" >> "$OUT/checks.txt"; else echo "download apk content uri: NO" >> "$OUT/checks.txt"; fi
check "download open pdf mime" "download open mime=application/pdf name=sample.pdf" "$OUT/aurora.txt"
check "download open zip mime" "download open mime=application/zip name=sample.zip" "$OUT/aurora.txt"
check "download open apk mime" "download open mime=application/vnd.android.package-archive name=sample.apk" "$OUT/aurora.txt"
if grep -qE "download open started name=sample.apk|download open install permission needed name=sample.apk" "$OUT/aurora.txt"; then echo "download apk install flow: YES" >> "$OUT/checks.txt"; else echo "download apk install flow: NO" >> "$OUT/checks.txt"; fi
if [ -s "$OUT/crash.txt" ]; then echo "crash: YES" >> "$OUT/checks.txt"; else echo "crash: NO" >> "$OUT/checks.txt"; fi
echo "--- checks ---"
cat "$OUT/checks.txt" || true
echo "--- aurora log ---"
cat "$OUT/aurora.txt" || true
exit 0
