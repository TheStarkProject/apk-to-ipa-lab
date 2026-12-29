// ANGLE isn't linked in (the app's libraries don't use OpenGL ES, or LX_ANGLE=0): lx_egl.c stays on Apple's OpenGL ES.
void *lx_angle_proc(const char *name) { (void)name; return 0; }
