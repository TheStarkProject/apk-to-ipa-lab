#!/bin/bash
# Converted apps on other screens, iOS versions and languages, one after another on one Mac (workflow device-check).
# Usage: ci/sim/devices.sh <folder with NAME/NAME.app> <out> "<checks>" [seconds to watch each, default 15]
# Checks (each app in each, the apps in turn; checks on the same simulator follow each other so it boots once):
#   phone   the newest iPhone, newest iOS; its screen as the screen reader sees it (axaudit.py)
#   reader  the same with a screen reader said to be on (DROID_SCREEN_READER=1): apps that build their accessibility
#           tree only for one (Flutter) build it, as with VoiceOver on
#   rotate  the newest iPhone, turned sideways (left) and back upright
#   ar, he, ja, de ... (any two-letter language code): the app started in that language, as a phone set to it would
#   se      the small iPhone (iPhone SE, 375x667 points; made if the Mac has none)
#   ipad    an iPad, newest iOS
#   oldest  the oldest iOS the Mac has (an older one can be added first: xcodebuild -downloadPlatform)
# Writes <out>/<check>/<app>/ (run.sh's sim.md, screenshots, ui trees) and <out>/summary.md (one line per app and check).
set -u
command -v timeout > /dev/null || timeout() { local s="$1"; shift; perl -e 'alarm shift; exec @ARGV or exit 127' "$s" "$@"; }   # macOS has no GNU timeout
HERE="$(cd "$(dirname "$0")" && pwd)"
APPS="$1"; OUT="$2"; CHECKS="$3"; WAIT="${4:-15}"
mkdir -p "$OUT"; OUT=$(cd "$OUT" && pwd); APPS=$(cd "$APPS" && pwd)
SUM="$OUT/summary.md"
{ echo "# Device check"; echo; echo "Mac: $(sw_vers -productVersion), $(xcodebuild -version | head -1), $(uname -m)"
  echo; echo "iOS versions here: $(xcrun simctl list runtimes | grep -o 'iOS [0-9.]*' | sort -uV | tr '\n' ' ')"; echo; } > "$SUM"
locale_of() { case "$1" in ar) echo ar_SA;; he) echo he_IL;; ja) echo ja_JP;; zh) echo zh_CN;; ko) echo ko_KR;; fa) echo fa_IR;; ur) echo ur_PK;;
  pt) echo pt_BR;; *) echo "${1}_$(echo "$1" | tr a-z A-Z)";; esac; }
# the small iPhone: iPhone SE if the newest iOS has one, else made from its device type (or the smallest left: a mini)
small() {
  xcrun simctl list devices available | grep -q "iPhone SE" && { echo "iPhone SE"; return; }
  local rt dt
  rt=$(xcrun simctl list runtimes -j | python3 -c "import json,sys,re;r=[x for x in json.load(sys.stdin)['runtimes'] if x['platform']=='iOS' and x.get('isAvailable')];r.sort(key=lambda x:[int(v) for v in re.findall(r'\d+',x['version'])]);print(r[-1]['identifier'])")
  for want in iPhone-SE-3rd-generation iPhone-SE-2nd-generation iPhone-13-mini iPhone-12-mini; do
    dt="com.apple.CoreSimulator.SimDeviceType.$want"
    xcrun simctl create "iPhone SE lab ($want)" "$dt" "$rt" > /dev/null 2>&1 && { echo "iPhone SE lab"; return; }
  done
  echo "iPhone SE"   # none could be made: run.sh then finds none and says so
}
prev=""
for check in $CHECKS; do
  dev=""; rtm=""; args=""; rot=""; reader=""
  case "$check" in
    phone|rotate) ;;
    reader) reader=1; args="-LabScreenReader YES";;
    se) dev=$(small);;
    ipad) dev="iPad";;
    oldest) rtm=oldest;;
    [a-z][a-z]|[a-z][a-z][a-z]) args="-AppleLanguages ($check) -AppleLocale $(locale_of "$check")";;
    *) echo "unknown check $check" >> "$SUM"; continue;;
  esac
  [ "$check" = rotate ] && rot=1
  key="$dev/$rtm"; if [ "$key" != "$prev" ]; then xcrun simctl shutdown all > /dev/null 2>&1; prev=$key; fi   # one simulator on at a time
  echo "## $check${dev:+ ($dev)}${rtm:+ (oldest iOS)}${args:+ ($args)}" >> "$SUM"; echo >> "$SUM"
  S="$OUT/steps-$check.txt"
  if [ -n "$rot" ]; then printf '%s\n' "wait 3" "shot up" "ui up" "rotate left" "wait 3" "shot left" "ui left" "rotate portrait" "wait 3" "shot back" "ui back" > "$S"
  else printf '%s\n' "wait 3" "shot main" "ui main" > "$S"; fi
  for d in "$APPS"/*/; do
    n=$(basename "$d"); app=$(ls -d "$d"*.app 2>/dev/null | head -1); [ -n "$app" ] || continue
    o="$OUT/$check/$n"; mkdir -p "$o"
    SIMCTL_CHILD_DROID_SCREEN_READER="$reader" SIM_DEVICE="$dev" SIM_RUNTIME="$rtm" SIM_APP_ARGS="$args" SIM_ROTATE="$rot" timeout 900 "$HERE/run.sh" "$app" "$o" "$WAIT" "$S" > "$o/run.txt" 2>&1
    line=$(head -1 "$o/sim.md" 2>/dev/null | sed 's/^SUMMARY: //'); sim=$(grep -m1 '^simulator:' "$o/sim.md" 2>/dev/null | sed 's/^simulator: //; s/ [0-9A-F-]*$//')
    echo "- **$n** ($sim): ${line:-no result (timed out?)}" >> "$SUM"
    for u in "$o"/ui-*.json; do [ -f "$u" ] || continue
      a=$(python3 -I "$HERE/axaudit.py" "$u" --json "${u%.json}.ax.json" | head -1)
      echo "  - $(basename "$u" .json | sed 's/^ui-//'): $a" >> "$SUM"; done
    grep -h "^rotate \|lab-rotate: refused\|droid: content frame" "$o/sim.md" "$o/sim-console.log" 2>/dev/null | sort -u | head -6 | sed 's/^/  - /' >> "$SUM"
    grep -m3 -iE "exception|fatal" "$o/sim-console.log" 2>/dev/null | cut -c1-200 | sed 's/^/  - log: /' >> "$SUM"
    # small enough to publish on a branch: the step screenshots shrunk, the timed ones and the recordings left out
    rm -f "$o"/sim-steps.mp4 "$o"/sim-steps.mov "$o"/sim-steps.gif "$o"/*.ips.full "$o"/sim-[0-9]*s.png "$o"/sim-sheet.png 2>/dev/null
    for p in "$o"/*.png; do [ -f "$p" ] && sips -Z 900 "$p" > /dev/null 2>&1; done
    [ -f "$o/sim-console.log" ] && { tail -c 300000 "$o/sim-console.log" > "$o/console-tail.log"; rm -f "$o/sim-console.log"; }
    rm -f "$o/sim-applog.log" "$o/sim-system.log"
    xcrun simctl uninstall booted "$(/usr/libexec/PlistBuddy -c 'Print :CFBundleIdentifier' "$app/Info.plist")" > /dev/null 2>&1   # a fresh start in the next check
  done
  echo >> "$SUM"
  # what is done so far, on the results branch (DC_PUSH: a remote that takes it, DC_BRANCH: the branch)
  if [ -n "${DC_PUSH:-}" ] && [ -n "${DC_BRANCH:-}" ]; then
    ( cd "$OUT" && { [ -d .git ] || { git init -q && git checkout -q -b "$DC_BRANCH"; }; } && git add -A \
      && git -c user.name=lab -c user.email=lab@users.noreply.github.com commit -qm "after $check" && git push -qf "$DC_PUSH" HEAD:"refs/heads/$DC_BRANCH" ) > /dev/null 2>&1 || true
  fi
done
cat "$SUM"
