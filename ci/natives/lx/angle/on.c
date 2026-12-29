// ANGLE (Google's OpenGL ES on Metal, BSD licence) is linked in: lx_egl.c asks it for every EGL and GL function by name.
void *EGL_GetProcAddress(const char *name);
void *lx_angle_proc(const char *name) { return name ? EGL_GetProcAddress(name) : 0; }
