#!/bin/bash
# ci/natives/lx/angle/fetch.sh DIR: ANGLE (Google's OpenGL ES on Metal, BSD-3-Clause, with zlib and xxHash inside) for the
# iPhone and the Simulator (arm64), from Godot's prebuilt static build (github.com/godotengine/godot-angle-static, MIT),
# linked into one library per target: DIR/arm64/libLabGL.dylib and DIR/arm64-simulator/libLabGL.dylib.
# The app carries it in Frameworks/. The translated native code (lx_egl.c) and the Java side (lab.droid.ios.IosAngle)
# both open it, so they share one ANGLE: its EGL (EGL_* names), its GL (gl* and GL_* names) and nothing else is exported.
# stubs.cpp fills the few functions Godot's build leaves out. Needs clang (iOS targets: Xcode, or ci/nomac), curl, unzip.
set -euo pipefail
D="$1"; HERE="$(cd "$(dirname "$0")" && pwd)"; TAG="${LX_ANGLE_TAG:-chromium%2F8118.1}"
mkdir -p "$D"; CC="$(xcrun -f clang)"
# The lab's own build when this runs where the repo's artifacts can be read (workflow angle-ios: Godot's sources plus
# sim.patch, with ANGLE's Metal shaders compiled ahead and the Simulator's fixes), otherwise Godot's. $2 = artifact name.
lab_build() {
  [ -n "${GH_TOKEN:-}${GITHUB_TOKEN:-}" ] && command -v gh > /dev/null || return 1
  local R="${GITHUB_REPOSITORY:-duckyisc00l/apk-to-ipa-lab}" id
  id=$(GH_TOKEN="${GH_TOKEN:-${GITHUB_TOKEN:-}}" gh api "repos/$R/actions/artifacts?name=$2&per_page=20" -q '[.artifacts[] | select(.expired == false)][0].id' 2>/dev/null) || return 1
  [ -n "$id" ] && [ "$id" != null ] || return 1
  GH_TOKEN="${GH_TOKEN:-${GITHUB_TOKEN:-}}" gh api "repos/$R/actions/artifacts/$id/zip" > "$1/lab.zip" 2>/dev/null && unzip -q -o "$1/lab.zip" -d "$1" \
    && ls "$1"/libANGLE.*.a "$1"/libGLES.*.a > /dev/null 2>&1 && { echo "lab build: $(cat "$1/tag" 2>/dev/null)" > "$1/tag"; return 0; }
  return 1
}
for a in arm64:arm64-ios:arm64-apple-ios14.0 arm64-simulator:arm64-ios-sim:arm64-apple-ios14.0-simulator; do
  arch=${a%%:*}; rest=${a#*:}; z=${rest%%:*}; tr=${rest#*:}
  W="$D/$arch.tmp"; rm -rf "$W"; mkdir -p "$W"; ok=""
  art=angle-ios-device; [ "$arch" = arm64-simulator ] && art=angle-ios-sim
  if lab_build "$W" "$art"; then
    if grep -q "lab build" "$D/$arch/tag" 2>/dev/null && [ -f "$D/$arch/libLabGL.dylib" ]; then rm -rf "$W"; continue; fi
    ok=1
  elif [ -f "$D/$arch/libLabGL.dylib" ]; then rm -rf "$W"; continue; fi
  [ -n "$ok" ] || for t in "$TAG" latest; do
    u="https://github.com/godotengine/godot-angle-static/releases/download/$t/godot-angle-static-$z-release.zip"
    [ "$t" = latest ] && u="https://github.com/godotengine/godot-angle-static/releases/latest/download/godot-angle-static-$z-release.zip"
    curl -sSfL --retry 3 -o "$W/a.zip" "$u" && unzip -q -o "$W/a.zip" -d "$W" && { ok=1; echo "$t" | sed 's/%2F/\//' > "$W/tag"; break; }
  done
  [ -n "$ok" ] || { echo "angle: could not fetch $z"; rm -rf "$W"; exit 1; }
  SDK=iphoneos; [ "$arch" = arm64-simulator ] && SDK=iphonesimulator; S="$(xcrun --sdk $SDK --show-sdk-path)"
  "$CC" --target="$tr" -isysroot "$S" -x c++ -std=c++17 -O2 -w -c "$HERE/stubs.cpp" -o "$W/stubs.o"
  # -force_load: every entry point (GL_*, EGL_*, gl*) comes in, and from them the rest of ANGLE
  if ! "$CC" --target="$tr" -isysroot "$S" -dynamiclib -install_name @rpath/libLabGL.dylib -o "$W/libLabGL.dylib" \
      -Wl,-force_load,"$(ls "$W"/libGLES.*.a)" "$(ls "$W"/libANGLE.*.a)" "$W/stubs.o" -lc++ -lz \
      -framework Metal -framework IOSurface -framework QuartzCore -framework CoreGraphics -framework CoreFoundation -framework Foundation -framework UIKit \
      -Wl,-exported_symbol,'_gl*' -Wl,-exported_symbol,'_GL_*' -Wl,-exported_symbol,'_EGL_*' -Wl,-dead_strip > "$W/link.log" 2>&1; then
    head -40 "$W/link.log"; echo "angle: linking libLabGL.dylib for $arch failed"; exit 1
  fi
  mkdir -p "$D/$arch"; mv "$W/libLabGL.dylib" "$W/tag" "$D/$arch/"; rm -rf "$W"
done
cp "$HERE/LICENSE-ANGLE.txt" "$D/LICENSE-ANGLE.txt"
echo "angle: $(cat "$D/arm64/tag") for the iPhone ($(du -k "$D/arm64/libLabGL.dylib" | cut -f1) KB), $(cat "$D/arm64-simulator/tag") for the Simulator"
