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
for a in arm64:arm64-ios:arm64-apple-ios14.0 arm64-simulator:arm64-ios-sim:arm64-apple-ios14.0-simulator; do
  arch=${a%%:*}; rest=${a#*:}; z=${rest%%:*}; tr=${rest#*:}
  [ -f "$D/$arch/libLabGL.dylib" ] && continue
  W="$D/$arch.tmp"; rm -rf "$W"; mkdir -p "$W"
  ok=""; for t in "$TAG" latest; do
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
echo "angle: $(cat "$D/arm64/tag") ready in $D ($(du -k "$D/arm64/libLabGL.dylib" | cut -f1) KB for the iPhone)"
