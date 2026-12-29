#!/bin/sh
# angle/wants.sh LIB.so...: does this app get ANGLE (OpenGL ES drawn through Metal)? When one of its libraries (64-bit, or
# the 32-bit ones in LX_GL_SCAN) uses OpenGL ES or EGL. LX_ANGLE=1 turns it on for any app, LX_ANGLE=0 off.
[ "${LX_ANGLE:-}" = 0 ] && exit 1
[ "${LX_ANGLE:-}" = 1 ] && exit 0
set -- "$@" ${LX_GL_SCAN:-}
[ $# -gt 0 ] || exit 1
grep -lqa -e 'libGLESv2.so' -e 'libGLESv3.so' -e 'libEGL.so' -e 'libGLESv1_CM.so' "$@" 2>/dev/null
