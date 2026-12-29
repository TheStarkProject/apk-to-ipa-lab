#!/bin/bash
# ci/natives/lx/angle/fetch.sh DIR: ANGLE for iPhone and the Simulator (arm64), from Godot's prebuilt static build
# (github.com/godotengine/godot-angle-static, MIT; ANGLE itself is BSD-3-Clause and carries zlib and xxHash).
# Writes DIR/arm64/libLabANGLE.a and DIR/arm64-simulator/libLabANGLE.a: libANGLE + libGLES without libGLESv2_autogen.o
# (that file names every function gl*, the same names as Apple's OpenGLES: lx_egl.c reaches ANGLE's by asking it, so
# nothing in the app can bind to ANGLE by accident) + stubs.cpp. Needs clang (iOS targets), curl, unzip, ar/libtool.
set -euo pipefail
D="$1"; HERE="$(cd "$(dirname "$0")" && pwd)"; TAG="${LX_ANGLE_TAG:-chromium%2F8118.1}"
mkdir -p "$D"
AR=$(command -v llvm-ar || ls /usr/lib/llvm-*/bin/llvm-ar 2>/dev/null | sort -V | tail -1 || true); [ -n "$AR" ] || AR=ar   # reads Apple's archive format everywhere
for a in arm64:arm64-ios:arm64-apple-ios14.0 arm64-simulator:arm64-ios-sim:arm64-apple-ios14.0-simulator; do
  arch=${a%%:*}; rest=${a#*:}; z=${rest%%:*}; tr=${rest#*:}
  [ -f "$D/$arch/libLabANGLE.a" ] && continue
  W="$D/$arch.tmp"; rm -rf "$W"; mkdir -p "$W/x"
  ok=""; for t in "$TAG" latest; do
    u="https://github.com/godotengine/godot-angle-static/releases/download/$t/godot-angle-static-$z-release.zip"
    [ "$t" = latest ] && u="https://github.com/godotengine/godot-angle-static/releases/latest/download/godot-angle-static-$z-release.zip"
    curl -sSfL --retry 3 -o "$W/a.zip" "$u" && unzip -q -o "$W/a.zip" -d "$W" && { ok=1; echo "$t" > "$W/tag"; break; }
  done
  [ -n "$ok" ] || { echo "angle: could not fetch $z"; rm -rf "$W"; exit 1; }
  SDK=iphoneos; [ "$arch" = arm64-simulator ] && SDK=iphonesimulator
  clang++ -target "$tr" -isysroot "$(xcrun --sdk $SDK --show-sdk-path)" -O2 -w -c "$HERE/stubs.cpp" -o "$W/x/lab_angle_stubs.o"
  (cd "$W/x" && "$AR" x "$(ls "$W"/libGLES.*.a)" && rm -f libGLESv2_autogen.o)
  libtool -static -o "$W/libLabANGLE.a" "$(ls "$W"/libANGLE.*.a)" "$W"/x/*.o 2>/dev/null
  mkdir -p "$D/$arch"; mv "$W/libLabANGLE.a" "$D/$arch/"; cp "$W/tag" "$D/$arch/tag"; rm -rf "$W"
done
cp "$HERE/LICENSE-ANGLE.txt" "$D/LICENSE-ANGLE.txt"
echo "angle: $(cat "$D/arm64/tag" | sed 's/%2F/\//') ready in $D"
