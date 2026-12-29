// lx shim, graphics: EGL and the GL entry points (lx_gl.s finds each OpenGL ES function the first time it's called), and
// ANativeWindow over a CAEAGLLayer. Two ways to draw:
//  - Metal, through ANGLE (Google's OpenGL ES on Metal, linked in by robovm.sh when the app's libraries use OpenGL ES):
//    a real EGL, so the app's EGL calls go to ANGLE's with Android's few extras taken out, and the window's surface is
//    a CAMetalLayer laid on the window's layer. Chosen when the app's own native code opens EGL first.
//  - Apple's OpenGL ES (EAGL), deprecated, and in the Simulator drawn on the processor: when ANGLE isn't linked in,
//    is switched off (Info.plist LabGL=Apple, or LAB_GL=apple), or the app's Java side made the GL context (GLSurfaceView,
//    Godot), which draws with EAGL too. iOS has no default framebuffer there, so every window surface is a framebuffer
//    whose colour buffer is the layer, and binding framebuffer 0 binds the current surface's instead.
#include "lx_shim.h"
#include <CoreFoundation/CoreFoundation.h>
#include <CoreGraphics/CoreGraphics.h>
#include <dispatch/dispatch.h>
#include <dlfcn.h>
#include <objc/message.h>
#include <objc/runtime.h>
#include <pthread.h>
#include <stdlib.h>
#include <string.h>
#include <strings.h>
#include <time.h>
#include <TargetConditionals.h>

#define MSG(R, ...) ((R (*)(__VA_ARGS__))objc_msgSend)
#define SEL_(s) sel_registerName(s)
typedef void *id_;

// ---------- finding GL functions ----------
static void *gles;
static pthread_once_t gl_once = PTHREAD_ONCE_INIT;
static void open_gles(void) {
  gles = dlopen("/System/Library/Frameworks/OpenGLES.framework/OpenGLES", RTLD_LAZY);
  if (!gles) gles = RTLD_DEFAULT;
}
static void gl_missing(void) {}
// ---------- which way to draw: ANGLE on Metal, or Apple's OpenGL ES ----------
// ANGLE is Frameworks/libLabGL.dylib (../angle/fetch.sh), shared with the Java side (lab.droid.ios.IosAngle): one ANGLE,
// so a context either side makes is the other's too. NULL: the app has no such library.
static void *(*angle_gpa)(const char *);
static void angle_open(void) {
#if TARGET_OS_SIMULATOR
  // ANGLE leaves texture swizzles off in the Simulator, and Unity's text (R8 read through an alpha swizzle) then draws as
  // solid boxes; the Simulator does them fine (Capybara, Dec 29). The lab's own Simulator ANGLE turns them on too.
  setenv("ANGLE_FEATURE_OVERRIDES_ENABLED", "hasTextureSwizzle", 0);
#endif
  void *h = dlopen("@executable_path/Frameworks/libLabGL.dylib", RTLD_NOW | RTLD_LOCAL);
  if (h) angle_gpa = (void *(*)(const char *))dlsym(h, "EGL_GetProcAddress");
}
static void *lx_angle_proc(const char *name) {
  static pthread_once_t once = PTHREAD_ONCE_INIT; pthread_once(&once, angle_open);
  return angle_gpa && name ? angle_gpa(name) : NULL;
}
static int angle;                        // 0 not chosen yet, 1 ANGLE, -1 Apple's
static pthread_mutex_t angle_mu = PTHREAD_MUTEX_INITIALIZER;
static int angle_off_by_user(void) {
  const char *e = getenv("LAB_GL"); if (e && *e) return !strcasecmp(e, "apple") || !strcmp(e, "0");
  CFBundleRef b = CFBundleGetMainBundle(); if (!b) return 0;
  CFTypeRef v = CFBundleGetValueForInfoDictionaryKey(b, CFSTR("LabGL")); if (!v) return 0;
  if (CFGetTypeID(v) == CFBooleanGetTypeID()) return !CFBooleanGetValue((CFBooleanRef)v);
  if (CFGetTypeID(v) == CFStringGetTypeID()) return CFStringCompare((CFStringRef)v, CFSTR("Apple"), kCFCompareCaseInsensitive) == 0 || CFStringCompare((CFStringRef)v, CFSTR("NO"), kCFCompareCaseInsensitive) == 0;
  return 0;
}
// ANGLE whenever the app has it and it isn't switched off: the Java side (IosExtras) decides the same way, from the
// same library and the same switch. native: 0 when the Java side told us it draws with Apple's (an app built before
// the Java side knew ANGLE, or LabGL off there only)
static int angle_pick(int native) {
  if (angle) return angle > 0;
  pthread_mutex_lock(&angle_mu);
  if (!angle) {
    const char *why = NULL;
    if (!lx_angle_proc("eglGetPlatformDisplay")) why = "ANGLE isn't in this app";
    else if (angle_off_by_user()) why = "switched off (LabGL)";
    else if (native < 0) why = "the app's Java side draws with Apple's";
    angle = why ? -1 : 1;
    char m[160]; snprintf(m, sizeof m, why ? "EGL: Apple's OpenGL ES (%s)" : "EGL: OpenGL ES drawn through Metal (ANGLE)%s", why ? why : "");
    lx_log(4, "lx", m);
  }
  pthread_mutex_unlock(&angle_mu);
  return angle > 0;
}
#define A_ON() (angle > 0)
void *lxg_find(const char *name) {
  pthread_once(&gl_once, open_gles);
  if (angle_pick(0)) {
    void *p = lx_angle_proc(name);
    if (!p) { char b[160]; snprintf(b, sizeof b, "GL function %s isn't in ANGLE", name); lx_log(5, "lx", b); p = (void *)gl_missing; }
    return p;
  }
  void *p = dlsym(gles, name);
  if (!p) p = dlsym(RTLD_DEFAULT, name);
  if (!p) { char b[160]; snprintf(b, sizeof b, "GL function %s isn't on this device", name); lx_log(5, "lx", b); p = (void *)gl_missing; }
  return p;
}
#define GLF(ret, name, ...) static ret (*name##_p)(__VA_ARGS__); \
  static ret (*name##_get(void))(__VA_ARGS__) { if (!name##_p) name##_p = (ret (*)(__VA_ARGS__))lxg_find(#name); return name##_p; }
GLF(void, glBindFramebuffer, unsigned, unsigned)
GLF(const unsigned char *, glGetString, unsigned)
GLF(void, glBindRenderbuffer, unsigned, unsigned)
GLF(void, glGenFramebuffers, int, unsigned *)
GLF(void, glGenRenderbuffers, int, unsigned *)
GLF(void, glDeleteFramebuffers, int, const unsigned *)
GLF(void, glDeleteRenderbuffers, int, const unsigned *)
GLF(void, glFramebufferRenderbuffer, unsigned, unsigned, unsigned, unsigned)
GLF(void, glRenderbufferStorage, unsigned, unsigned, int, int)
GLF(void, glGetRenderbufferParameteriv, unsigned, unsigned, int *)
GLF(void, glGetIntegerv, unsigned, int *)
GLF(void, glViewport, int, int, int, int)
GLF(void, glFlush, void)
GLF(void, glReadPixels, int, int, int, int, unsigned, unsigned, void *)
GLF(unsigned, glCheckFramebufferStatus, unsigned)
enum { FB = 0x8D40, RB = 0x8D41, COLOR0 = 0x8CE0, DEPTH_ATT = 0x8D00, STENCIL_ATT = 0x8D20, RB_W = 0x8D42, RB_H = 0x8D43,
       D24S8 = 0x88F0, D16 = 0x81A5, D24 = 0x81A6, S8 = 0x8D48, RGBA8 = 0x8058, FB_BINDING = 0x8CA6 };

// ---------- ANativeWindow: a CAEAGLLayer (GPU drawing) that can also show CPU-drawn buffers ----------
struct lx_window { int magic, refs; id_ layer; int w, h, fmt; void *cpu; int cpu_w, cpu_h; struct lx_window *next; id_ metal; };
static struct lx_window *windows; static pthread_mutex_t win_mu = PTHREAD_MUTEX_INITIALIZER;
static void layer_size(id_ layer, int *w, int *h) {
  CGRect b = MSG(CGRect, id_, SEL)(layer, SEL_("bounds")); double s = MSG(double, id_, SEL)(layer, SEL_("contentsScale"));
  if (s <= 0) s = 1;
  *w = (int)(b.size.width * s + 0.5); *h = (int)(b.size.height * s + 0.5);
}
struct lx_window *lx_window_for_layer(void *layer) {   // also for the runtime (SurfaceView, NativeActivity)
  if (!layer) return NULL;
  pthread_mutex_lock(&win_mu);
  struct lx_window *w;
  for (w = windows; w; w = w->next) if (w->layer == layer) break;
  if (!w) { w = calloc(1, sizeof *w); w->magic = 0x5f776e64; w->layer = layer; w->fmt = 1; w->next = windows; windows = w; MSG(id_, id_, SEL)(layer, SEL_("retain")); }
  w->refs++;
  pthread_mutex_unlock(&win_mu);
  return w;
}
struct wenv { void **table; void *real; };
LXS(struct lx_window *, ANativeWindow_fromSurface, struct wenv *env, void *surface) {
  if (!surface) return NULL;
  void *real = env->real; void **t = *(void ***)real;
  void *cls = ((void *(*)(void *, void *))t[31])(real, surface);
  void *mid = ((void *(*)(void *, void *, const char *, const char *))t[33])(real, cls, "lab$nativeLayer", "()J");
  if (!mid) { ((void (*)(void *))t[17])(real); lx_log(5, "lx", "ANativeWindow_fromSurface: this Surface has no GPU layer yet"); return NULL; }
  int64_t layer = ((int64_t (*)(void *, void *, void *, const void *))t[54])(real, surface, mid, NULL);   // CallLongMethodA
  if (!layer) { lx_log(5, "lx", "ANativeWindow_fromSurface: the Surface's layer isn't made yet"); return NULL; }
  struct lx_window *w = lx_window_for_layer((void *)(intptr_t)layer);
  if (w->refs == 1) { int a, b; layer_size(w->layer, &a, &b); char m[96]; snprintf(m, sizeof m, "ANativeWindow from a Surface: %dx%d", a, b); lx_log(4, "lx", m); }
  return w;
}
LXS(void, ANativeWindow_acquire, struct lx_window *w) { if (w) { pthread_mutex_lock(&win_mu); w->refs++; pthread_mutex_unlock(&win_mu); } }
LXS(void, ANativeWindow_release, struct lx_window *w) { if (w) { pthread_mutex_lock(&win_mu); if (w->refs > 0) w->refs--; pthread_mutex_unlock(&win_mu); } }   // kept: the layer outlives it
// the window's own size, whatever size its buffers were given: that is what Android answers, and Unreal divides touches by
// it (it draws at 648x1280 in a 1170x2289 window; told 648x1280, every tap landed far from the finger, Dec 23)
LXS(int, ANativeWindow_getWidth, struct lx_window *w) { int a, b; layer_size(w->layer, &a, &b); return a; }
LXS(int, ANativeWindow_getHeight, struct lx_window *w) { int a, b; layer_size(w->layer, &a, &b); return b; }
static void buffer_size(struct lx_window *w, int *W, int *H) { layer_size(w->layer, W, H); if (w->w > 0) *W = w->w; if (w->h > 0) *H = w->h; }
LXS(int, ANativeWindow_getFormat, struct lx_window *w) { return w->fmt; }
LXS(int, ANativeWindow_setBuffersGeometry, struct lx_window *w, int width, int height, int fmt) { w->w = width; w->h = height; if (fmt) w->fmt = fmt; return 0; }
LXS(int, ANativeWindow_setBuffersTransform, struct lx_window *w, int t) { (void)w; (void)t; return 0; }
LXS(int, ANativeWindow_setFrameRate, struct lx_window *w, float r, int c) { (void)w; (void)r; (void)c; return 0; }
LXS(int, ANativeWindow_setFrameRateWithChangeStrategy, struct lx_window *w, float r, int c, int s) { (void)w; (void)r; (void)c; (void)s; return 0; }
LXS(int, ANativeWindow_setBuffersDataSpace, struct lx_window *w, int d) { (void)w; (void)d; return 0; }
struct lx_wbuf { int32_t width, height, stride, format; void *bits; uint32_t reserved[6]; };
LXS(int, ANativeWindow_lock, struct lx_window *w, struct lx_wbuf *out, void *dirty) {
  (void)dirty; int ww, hh; buffer_size(w, &ww, &hh);
  if (ww <= 0 || hh <= 0) return -22;
  if (!w->cpu || w->cpu_w != ww || w->cpu_h != hh) { free(w->cpu); w->cpu = calloc((size_t)ww * hh, 4); w->cpu_w = ww; w->cpu_h = hh; }
  out->width = ww; out->height = hh; out->stride = ww; out->format = w->fmt == 4 ? 4 : 1; out->bits = w->cpu;
  return 0;
}
struct post { id_ layer; CGImageRef img; };
static void post_main(void *p) {
  struct post *q = p;
  MSG(void, id_, SEL, void *)(q->layer, SEL_("setContents:"), (void *)q->img);
  CGImageRelease(q->img); free(q);
}
LXS(int, ANativeWindow_unlockAndPost, struct lx_window *w) {
  if (!w->cpu) return -22;
  size_t n = (size_t)w->cpu_w * w->cpu_h * 4;
  CFDataRef d = CFDataCreate(NULL, w->cpu, (CFIndex)n);
  CGDataProviderRef pr = CGDataProviderCreateWithCFData(d);
  CGColorSpaceRef cs = CGColorSpaceCreateDeviceRGB();
  CGImageRef img = CGImageCreate((size_t)w->cpu_w, (size_t)w->cpu_h, 8, 32, (size_t)w->cpu_w * 4, cs,
                                 kCGImageAlphaNoneSkipLast | kCGBitmapByteOrderDefault, pr, NULL, false, kCGRenderingIntentDefault);
  CGColorSpaceRelease(cs); CGDataProviderRelease(pr); CFRelease(d);
  struct post *q = malloc(sizeof *q); q->layer = w->layer; q->img = img;
  dispatch_async_f(dispatch_get_main_queue(), q, post_main);
  return 0;
}

// ---------- EGL ----------
#define EGL_SUCCESS 0x3000
#define EGL_BAD_SURFACE 0x300D
struct cfg { int id, depth, stencil, alpha, samples; };
static struct cfg cfgs[] = { {1, 24, 8, 8, 0}, {2, 16, 0, 8, 0}, {3, 0, 0, 8, 0}, {4, 24, 8, 0, 0} };
struct ctx { id_ eagl; int ver; };
struct surf { struct lx_window *win; int pw, ph; struct cfg *c; unsigned fbo, color, ds; int w, h; id_ eagl; int frames; };
static _Thread_local int egl_err = EGL_SUCCESS;
static _Thread_local struct ctx *cur_ctx;
static _Thread_local struct surf *cur_draw, *cur_read;
static _Thread_local unsigned default_fbo;
static char the_display;
#define OK(v) (egl_err = EGL_SUCCESS, (v))
#define ERR(e, v) (egl_err = (e), (v))

// ---------- EGL on ANGLE ----------
// ANGLE's handles go to the app as they are. What differs from Android: the display is ANGLE's Metal one; attribute lists
// lose Android's own entries (ANGLE refuses names it doesn't know: EGL_RECORDABLE_ANDROID in Unity's config list); a
// window is the CAMetalLayer this file lays on the window's layer; contexts asked for ES 3.1/3.2 get 3.0 (ANGLE's Metal
// back end stops there, as Apple's OpenGL ES does).
static void *ap(const char *n) { void *p = lx_angle_proc(n); if (!p) { char m[96]; snprintf(m, sizeof m, "EGL: ANGLE has no %s", n); lx_log(5, "lx", m); } return p; }
#define AE(ret, name, ...) static ret (*a_##name)(__VA_ARGS__); \
  static ret (*name##_A(void))(__VA_ARGS__) { if (!a_##name) a_##name = (ret (*)(__VA_ARGS__))ap(#name); return a_##name; }
AE(void *, eglGetPlatformDisplay, unsigned, void *, const intptr_t *)
AE(unsigned, eglInitialize, void *, int *, int *)
AE(unsigned, eglReleaseThread, void)
AE(int, eglGetError, void)
AE(const char *, eglQueryString, void *, int)
AE(unsigned, eglGetConfigs, void *, void **, int, int *)
AE(unsigned, eglChooseConfig, void *, const int *, void **, int, int *)
AE(unsigned, eglGetConfigAttrib, void *, void *, int, int *)
AE(unsigned, eglBindAPI, unsigned)
AE(unsigned, eglQueryAPI, void)
AE(void *, eglCreateContext, void *, void *, void *, const int *)
AE(unsigned, eglDestroyContext, void *, void *)
AE(unsigned, eglQueryContext, void *, void *, int, int *)
AE(void *, eglCreateWindowSurface, void *, void *, void *, const int *)
AE(void *, eglCreatePbufferSurface, void *, void *, const int *)
AE(unsigned, eglDestroySurface, void *, void *)
AE(unsigned, eglMakeCurrent, void *, void *, void *, void *)
AE(void *, eglGetCurrentContext, void)
AE(void *, eglGetCurrentDisplay, void)
AE(void *, eglGetCurrentSurface, int)
AE(unsigned, eglQuerySurface, void *, void *, int, int *)
AE(unsigned, eglSurfaceAttrib, void *, void *, int, int)
AE(unsigned, eglSwapInterval, void *, int)
AE(unsigned, eglSwapBuffers, void *, void *)
AE(unsigned, eglWaitClient, void)
AE(unsigned, eglWaitNative, int)
static void *a_display;
static int aerr(void) { int e = eglGetError_A() ? eglGetError_A()() : 0x300C; egl_err = e; return e; }   // kept for the app's eglGetError
static void angle_make(void) {
  const intptr_t at[] = { 0x3203 /* PLATFORM_ANGLE_TYPE */, 0x3489 /* METAL */, 0x3038 };
  void *d = eglGetPlatformDisplay_A() ? eglGetPlatformDisplay_A()(0x3202 /* PLATFORM_ANGLE */, NULL, at) : NULL;
  int ma = 0, mi = 0;
  if (d && !eglInitialize_A()(d, &ma, &mi)) { char m[96]; snprintf(m, sizeof m, "EGL: ANGLE's Metal display didn't start (0x%x)", aerr()); lx_log(5, "lx", m); d = NULL; }
  if (d) {
    const char *v = eglQueryString_A()(d, 0x3054);
    char m[200]; snprintf(m, sizeof m, "EGL: ANGLE %d.%d on Metal (%s)", ma, mi, v ? v : "?"); lx_log(4, "lx", m);
  }
  a_display = d;
}
static void *angle_display(void) {   // ANGLE's display on Metal, made once; NULL: ANGLE couldn't start (then Apple's is used)
  static pthread_once_t once = PTHREAD_ONCE_INIT;
  pthread_once(&once, angle_make);
  return a_display;
}
// keep only standard EGL attributes (key, value pairs up to EGL_NONE); fix: adjusts one kept pair
static const int *clean(const int *a, int *out, int cap, const int *keep, int nkeep, void (*fix)(int *pair)) {
  int n = 0;
  for (; a && *a != 0x3038 && n < cap - 3; a += 2) {
    int ok = 0; for (int i = 0; i < nkeep; i++) if (keep[i] == a[0]) { ok = 1; break; }
    if (!ok) { static int said; if (said++ < 12) { char m[80]; snprintf(m, sizeof m, "EGL: attribute 0x%x left out for ANGLE", a[0]); lx_log(4, "lx", m); } continue; }
    out[n] = a[0]; out[n + 1] = a[1]; if (fix) fix(out + n); n += 2;
  }
  out[n] = 0x3038; return out;
}
static const int config_keys[] = { 0x3020, 0x3021, 0x3022, 0x3023, 0x3024, 0x3025, 0x3026, 0x3027, 0x3028, 0x3029, 0x302D, 0x302F,
  0x3031, 0x3032, 0x3033, 0x3034, 0x3035, 0x3036, 0x3037, 0x3039, 0x303A, 0x303B, 0x303C, 0x303D, 0x303E, 0x303F, 0x3040, 0x3042 };
static void fix_config(int *p) { if (p[0] == 0x3033 && p[1] != -1) p[1] &= 0x5; }   // SURFACE_TYPE: window and pbuffer only (no PRESERVED etc.)
static const int context_keys[] = { 0x3098 /* MAJOR */, 0x30FB /* MINOR */, 0x30FC /* FLAGS */, 0x31B3 /* NO_ERROR */ };
static const int window_keys[] = { 0x3086 /* RENDER_BUFFER */, 0x309D /* GL_COLORSPACE */ };
static const int pbuffer_keys[] = { 0x3056, 0x3057, 0x3058, 0x3080, 0x3081, 0x3082, 0x309D };
#define N_(x) (int)(sizeof x / sizeof *x)

// windows ANGLE draws in: the CAMetalLayer on the window's layer (made on the main thread), kept with the window
struct asurf { void *s; struct lx_window *w; int frames; struct asurf *next; };
static struct asurf *asurfs; static pthread_mutex_t asurf_mu = PTHREAD_MUTEX_INITIALIZER;
static struct asurf *asurf_of(void *s) { pthread_mutex_lock(&asurf_mu); struct asurf *a = asurfs; while (a && a->s != s) a = a->next; pthread_mutex_unlock(&asurf_mu); return a; }
static void metal_fit(id_ host, id_ l) {   // the CAMetalLayer covers its window's layer, at its scale
  CGRect b = MSG(CGRect, id_, SEL)(host, SEL_("bounds")); double sc = MSG(double, id_, SEL)(host, SEL_("contentsScale")); if (sc <= 0) sc = 1;
  id_ cat = (id_)objc_getClass("CATransaction");
  MSG(void, id_, SEL)(cat, SEL_("begin")); MSG(void, id_, SEL, char)(cat, SEL_("setDisableActions:"), 1);
  MSG(void, id_, SEL, CGRect)(l, SEL_("setFrame:"), b); MSG(void, id_, SEL, double)(l, SEL_("setContentsScale:"), sc);
  MSG(void, id_, SEL)(cat, SEL_("commit"));
}
// made on the thread that asks (the main thread may be waiting for it), inside one explicit transaction that is then
// flushed: a layer touched on a thread with no run loop opens an implicit transaction that is never committed, and the
// CAMetalLayer never reached the screen (Capybara drew 52 fps on Metal behind a black window, Dec 29)
static void ca_flush(void) { MSG(void, id_, SEL)((id_)objc_getClass("CATransaction"), SEL_("flush")); }
static void metal_make(struct lx_window *w) {
  if (w->metal) return;
  id_ cls = (id_)objc_getClass("CAMetalLayer"); if (!cls) return;
  id_ cat = (id_)objc_getClass("CATransaction");
  MSG(void, id_, SEL)(cat, SEL_("begin")); MSG(void, id_, SEL, char)(cat, SEL_("setDisableActions:"), 1);
  id_ l = MSG(id_, id_, SEL)(MSG(id_, id_, SEL)(cls, SEL_("alloc")), SEL_("init"));
  MSG(void, id_, SEL, char)(l, SEL_("setOpaque:"), 1);
  metal_fit(w->layer, l);
  MSG(void, id_, SEL, id_)(w->layer, SEL_("addSublayer:"), l);
  MSG(void, id_, SEL)(cat, SEL_("commit"));
  if (!pthread_main_np()) ca_flush();
  w->metal = l;
}
static void metal_refit(void *p) { struct lx_window *w = p; if (w->metal) metal_fit(w->layer, w->metal); }
static void *a_window_surface(void *d, void *c, struct lx_window *w, const int *a) {
  if (!w || w->magic != 0x5f776e64) return ERR(0x300B, (void *)NULL);   // BAD_NATIVE_WINDOW
  pthread_mutex_lock(&asurf_mu); metal_make(w); pthread_mutex_unlock(&asurf_mu);
  if (!w->metal) { lx_log(5, "lx", "EGL: no CAMetalLayer for the window"); return ERR(0x300B, (void *)NULL); }
  int ca[24]; void *s = eglCreateWindowSurface_A()(d, c, w->metal, clean(a, ca, N_(ca), window_keys, N_(window_keys), NULL));
  if (!s) { char m[96]; snprintf(m, sizeof m, "EGL: ANGLE made no window surface (0x%x)", aerr()); lx_log(5, "lx", m); return NULL; }
  lxs_ANativeWindow_acquire(w);
  struct asurf *x = calloc(1, sizeof *x); x->s = s; x->w = w;
  pthread_mutex_lock(&asurf_mu); x->next = asurfs; asurfs = x; pthread_mutex_unlock(&asurf_mu);
  int sw = 0, sh = 0; CGRect b = MSG(CGRect, id_, SEL)(w->metal, SEL_("bounds"));
  double sc = MSG(double, id_, SEL)(w->metal, SEL_("contentsScale")); sw = (int)(b.size.width * sc + 0.5); sh = (int)(b.size.height * sc + 0.5);
  char m[96]; snprintf(m, sizeof m, "EGL: window surface on Metal, %dx%d", sw, sh); lx_log(4, "lx", m);
  return OK(s);
}
static unsigned a_destroy_surface(void *d, void *s) {
  pthread_mutex_lock(&asurf_mu);
  struct asurf **pp = &asurfs, *x = NULL; while (*pp && (*pp)->s != s) pp = &(*pp)->next;
  if (*pp) { x = *pp; *pp = x->next; }
  pthread_mutex_unlock(&asurf_mu);
  unsigned r = eglDestroySurface_A()(d, s);
  if (x) { lxs_ANativeWindow_release(x->w); free(x); }
  return r;
}
static void *a_context(void *d, void *c, void *share, const int *a) {
  int ca[24]; clean(a, ca, N_(ca), context_keys, N_(context_keys), NULL);
  int maj = 1, mi = -1, *pmaj = NULL, *pmi = NULL;
  for (int *q = ca; *q != 0x3038; q += 2) { if (q[0] == 0x3098) { maj = q[1]; pmaj = q + 1; } else if (q[0] == 0x30FB) { mi = q[1]; pmi = q + 1; } }
  void *x = eglCreateContext_A()(d, c, share, ca);
  while (!x && pmaj && maj >= 3) {   // 3.2 -> 3.1 -> 3.0 -> 2.0
    if (maj > 3) { maj = 3; mi = 0; } else if (mi > 0) mi--; else { maj = 2; mi = 0; }
    *pmaj = maj; if (pmi) *pmi = mi;
    x = eglCreateContext_A()(d, c, share, ca);
    if (x) { char m[80]; snprintf(m, sizeof m, "EGL: ANGLE gave an OpenGL ES %d.%d context", maj, mi < 0 ? 0 : mi); lx_log(4, "lx", m); }
  }
  if (!x) { char m[80]; snprintf(m, sizeof m, "EGL: ANGLE made no context (0x%x)", aerr()); lx_log(5, "lx", m); }
  return x;
}

LXS(void *, eglGetDisplay, void *native) {
  (void)native; pthread_once(&gl_once, open_gles);
  if (angle_pick(1)) { void *d = angle_display(); if (d) return OK(d); }
  if (angle > 0) { angle = -1; lx_log(5, "lx", "EGL: back to Apple's OpenGL ES (ANGLE couldn't start)"); }
  return &the_display;
}
LXS(void *, eglGetPlatformDisplay, unsigned p, void *n, const void *a) { (void)p; (void)n; (void)a; return lxs_eglGetDisplay(NULL); }
LXS(unsigned, eglInitialize, void *d, int *maj, int *min) { if (A_ON()) return eglInitialize_A()(d, maj, min); if (maj) *maj = 1; if (min) *min = 5; return OK(1); }
LXS(unsigned, eglTerminate, void *d) { (void)d; return OK(1); }   // ANGLE's display too stays up: the app opens it again after a pause
LXS(unsigned, eglReleaseThread, void) { if (A_ON()) return eglReleaseThread_A()(); return OK(1); }
LXS(int, eglGetError, void) { int e = egl_err; egl_err = EGL_SUCCESS; if (A_ON() && e == EGL_SUCCESS) return eglGetError_A()(); return e; }
LXS(const char *, eglQueryString, void *d, int name) {
  if (A_ON() && name != 0x3053 && name != 0x3054) { const char *r = eglQueryString_A()(d, name); if (r || name != 0x3055) return r; }
  (void)d;
  switch (name) {
    case 0x3053: return "Apple";   // VENDOR
    case 0x3054: return "1.5 lx";  // VERSION
    case 0x3055: return "EGL_KHR_create_context EGL_KHR_surfaceless_context EGL_KHR_no_config_context EGL_ANDROID_presentation_time";
    case 0x308D: return "OpenGL_ES";
  }
  return ERR(0x300C, (const char *)NULL);
}
// EGL_EXT_device_query / device_enumeration: one device, Apple's GL (engines that look for a GPU device first, then
// fall back to eglGetDisplay, link these; without them the library had unbound imports)
static char the_device;
LXS(unsigned, eglQueryDevicesEXT, int max, void **devs, int *num) {
  if (!num) return ERR(0x300C, 0u);
  if (!devs) { *num = 1; return OK(1u); }
  *num = max > 0 ? 1 : 0; if (max > 0) devs[0] = &the_device; return OK(1u);
}
LXS(const char *, eglQueryDeviceStringEXT, void *dev, int name) {
  if (dev != &the_device) return ERR(0x322B, (const char *)NULL);   // BAD_DEVICE_EXT
  if (name == 0x3055) return OK("");                                  // EXTENSIONS
  return ERR(0x300C, (const char *)NULL);
}
LXS(unsigned, eglQueryDeviceAttribEXT, void *dev, int a, intptr_t *v) {
  (void)a; (void)v;
  if (dev != &the_device) return ERR(0x322B, 0u);
  return ERR(0x3004, 0u);   // BAD_ATTRIBUTE
}
LXS(unsigned, eglQueryDisplayAttribEXT, void *d, int a, intptr_t *v) {
  (void)d;
  if (a == 0x322C && v) { *v = (intptr_t)&the_device; return OK(1u); }   // DEVICE_EXT
  return ERR(0x3004, 0u);
}
LXS(unsigned, eglQueryDisplayAttribKHR, void *d, int a, intptr_t *v) { return lxs_eglQueryDisplayAttribEXT(d, a, v); }
static int attr(const int *a, int key, int dflt) { for (; a && *a != 0x3038; a += 2) if (a[0] == key) return a[1]; return dflt; }
LXS(unsigned, eglGetConfigs, void *d, struct cfg **out, int n, int *num) {
  if (A_ON()) return eglGetConfigs_A()(d, (void **)out, n, num);
  (void)d; int k = (int)(sizeof cfgs / sizeof *cfgs);
  if (!out) { *num = k; return OK(1); }
  int m = n < k ? n : k; for (int i = 0; i < m; i++) out[i] = &cfgs[i]; *num = m; return OK(1);
}
LXS(unsigned, eglChooseConfig, void *d, const int *a, struct cfg **out, int n, int *num) {
  if (A_ON()) {
    int ca[80]; unsigned r = eglChooseConfig_A()(d, clean(a, ca, N_(ca), config_keys, N_(config_keys), fix_config), (void **)out, n, num);
    if (r && num && !*num) { char m[96]; snprintf(m, sizeof m, "EGL: ANGLE has no config for what the app asked (depth %d, stencil %d, samples %d)", attr(a, 0x3025, 0), attr(a, 0x3026, 0), attr(a, 0x3031, 0)); lx_log(5, "lx", m); }
    return r;
  }
  (void)d; int depth = attr(a, 0x3025, 0), stencil = attr(a, 0x3026, 0), alpha = attr(a, 0x3021, 0), samples = attr(a, 0x3031, 0);
  int m = 0;
  for (size_t i = 0; i < sizeof cfgs / sizeof *cfgs; i++) {
    struct cfg *c = &cfgs[i];
    if (c->depth < depth || c->stencil < stencil || c->alpha < alpha || (samples > 1 && c->samples < samples)) continue;
    if (out && m < n) out[m] = c;
    m++;
  }
  if (out && m > n) m = n;
  *num = m; return OK(1);
}
LXS(unsigned, eglGetConfigAttrib, void *d, struct cfg *c, int a, int *v) {
  if (A_ON()) {
    if (a == 0x302E) { int al = 0; eglGetConfigAttrib_A()(d, c, 0x3021, &al); *v = al ? 1 : 2; return OK(1u); }   // NATIVE_VISUAL_ID: RGBA_8888 / RGBX_8888
    return eglGetConfigAttrib_A()(d, c, a, v);
  }
  (void)d; if (!c) return ERR(0x3005, 0);
  switch (a) {
    case 0x3020: *v = 24 + c->alpha; break;              // BUFFER_SIZE
    case 0x3021: *v = c->alpha; break;                   // ALPHA
    case 0x3022: case 0x3023: case 0x3024: *v = 8; break; // BLUE GREEN RED
    case 0x3025: *v = c->depth; break;
    case 0x3026: *v = c->stencil; break;
    case 0x3028: *v = c->id; break;                      // CONFIG_ID
    case 0x3031: *v = c->samples; break;
    case 0x3032: *v = c->samples ? 1 : 0; break;         // SAMPLE_BUFFERS
    case 0x302E: *v = c->alpha ? 1 : 2; break;           // NATIVE_VISUAL_ID: RGBA_8888 / RGBX_8888
    case 0x3033: *v = 0x0405; break;                     // SURFACE_TYPE: window, pbuffer
    case 0x3040: case 0x3042: *v = 0x45; break;          // RENDERABLE_TYPE, CONFORMANT: ES1, ES2, ES3
    case 0x3027: *v = 0x3038; break;                     // CONFIG_CAVEAT: none
    case 0x302A: case 0x302B: case 0x302C: *v = 4096; break;
    default: *v = 0;
  }
  return OK(1);
}
LXS(unsigned, eglBindAPI, unsigned api) { if (A_ON()) return eglBindAPI_A()(api); return api == 0x30A0 ? OK(1) : ERR(0x300C, 0); }
LXS(unsigned, eglQueryAPI, void) { if (A_ON()) return eglQueryAPI_A()(); return 0x30A0; }
LXS(struct ctx *, eglCreateContext, void *d, struct cfg *c, struct ctx *share, const int *a) {
  if (A_ON()) return a_context(d, c, share, a);
  (void)d; (void)c;
  int ver = attr(a, 0x3098, 1);   // CONTEXT_CLIENT_VERSION (= MAJOR_VERSION)
  id_ cls = (id_)objc_getClass("EAGLContext");
  if (!cls) return ERR(0x3001, (struct ctx *)NULL);
  id_ group = share ? MSG(id_, id_, SEL)(share->eagl, SEL_("sharegroup")) : NULL;
  id_ e = NULL;
  for (int v = ver >= 3 ? 3 : ver < 2 ? 1 : 2; v >= 1 && !e; v = v == 3 ? 2 : 0) {
    id_ o = MSG(id_, id_, SEL)(cls, SEL_("alloc"));
    e = MSG(id_, id_, SEL, long, id_)(o, SEL_("initWithAPI:sharegroup:"), v, group);
    if (e) ver = v;
    if (v == 1) break;
  }
  if (!e) return ERR(0x3006, (struct ctx *)NULL);   // BAD_CONFIG
  struct ctx *x = calloc(1, sizeof *x); x->eagl = e; x->ver = ver; return OK(x);
}
LXS(unsigned, eglDestroyContext, void *d, struct ctx *x) {
  if (A_ON()) return eglDestroyContext_A()(d, x);
  (void)d; if (!x) return ERR(0x3006, 0);
  if (cur_ctx == x) { MSG(char, id_, SEL, id_)((id_)objc_getClass("EAGLContext"), SEL_("setCurrentContext:"), NULL); cur_ctx = NULL; }
  MSG(void, id_, SEL)(x->eagl, SEL_("release")); free(x); return OK(1);
}
LXS(unsigned, eglQueryContext, void *d, struct ctx *x, int a, int *v) {
  if (A_ON()) return eglQueryContext_A()(d, x, a, v);
  (void)d; if (!x) return ERR(0x3006, 0);
  *v = a == 0x3098 ? x->ver : a == 0x3028 ? 1 : a == 0x3097 ? 0x30A0 : a == 0x3086 ? 0x3084 : 0; return OK(1);
}
LXS(struct surf *, eglCreateWindowSurface, void *d, struct cfg *c, struct lx_window *w, const int *a) {
  if (A_ON()) return a_window_surface(d, c, w, a);
  (void)d; (void)a; if (!w || w->magic != 0x5f776e64) return ERR(0x300B, (struct surf *)NULL);   // BAD_NATIVE_WINDOW
  lxs_ANativeWindow_acquire(w);
  struct surf *s = calloc(1, sizeof *s); s->win = w; s->c = c ? c : &cfgs[0]; return OK(s);
}
LXS(struct surf *, eglCreatePlatformWindowSurface, void *d, struct cfg *c, void *w, const intptr_t *a) { (void)a; return lxs_eglCreateWindowSurface(d, c, w, NULL); }
LXS(struct surf *, eglCreatePbufferSurface, void *d, struct cfg *c, const int *a) {
  if (A_ON()) { int ca[24]; return eglCreatePbufferSurface_A()(d, c, clean(a, ca, N_(ca), pbuffer_keys, N_(pbuffer_keys), NULL)); }
  (void)d; struct surf *s = calloc(1, sizeof *s); s->c = c ? c : &cfgs[0];
  s->pw = attr(a, 0x3057, 1); s->ph = attr(a, 0x3056, 1); return OK(s);
}
static void drop_buffers(struct surf *s) {
  if (s->fbo) glDeleteFramebuffers_get()(1, &s->fbo);
  if (s->color) glDeleteRenderbuffers_get()(1, &s->color);
  if (s->ds) glDeleteRenderbuffers_get()(1, &s->ds);
  s->fbo = s->color = s->ds = 0;
}
// a window's layer feeds one renderbuffer at a time: before a surface's buffers are made again on another context, or
// the surface goes, its old ones are deleted on the context that owns them (Beltz, Unity 2022, Dec 22: a second
// context's renderbufferStorage:fromDrawable failed, and the screen stayed black)
static void release_buffers(struct surf *s) {
  if (!s->eagl || !s->fbo) return;
  if (cur_ctx && cur_ctx->eagl == s->eagl) { drop_buffers(s); return; }
  id_ cls = (id_)objc_getClass("EAGLContext");
  id_ prev = MSG(id_, id_, SEL)(cls, SEL_("currentContext"));
  if (MSG(char, id_, SEL, id_)(cls, SEL_("setCurrentContext:"), s->eagl)) drop_buffers(s);
  else s->fbo = s->color = s->ds = 0;
  MSG(char, id_, SEL, id_)(cls, SEL_("setCurrentContext:"), prev);
}
LXS(unsigned, eglDestroySurface, void *d, struct surf *s) {
  if (A_ON()) return a_destroy_surface(d, s);
  (void)d; if (!s) return ERR(EGL_BAD_SURFACE, 0);
  if (cur_draw == s) cur_draw = NULL;
  if (cur_read == s) cur_read = NULL;
  release_buffers(s);
  if (s->eagl) MSG(void, id_, SEL)(s->eagl, SEL_("release"));
  if (s->win) lxs_ANativeWindow_release(s->win);
  free(s); return OK(1);
}
static int storage(struct surf *s) {   // colour from the layer (or a plain renderbuffer), then depth/stencil to match
  glBindFramebuffer_get()(FB, s->fbo); glBindRenderbuffer_get()(RB, s->color);
  if (s->win) {
    // on the game's own thread this sets the layer's contents, which UIKit only allows on the main thread unless
    // implicit animations are off: so turn them off for this one change (no hop to the main thread, which may be waiting)
    id_ cat = (id_)objc_getClass("CATransaction");
    MSG(void, id_, SEL)(cat, SEL_("begin")); MSG(void, id_, SEL, char)(cat, SEL_("setDisableActions:"), 1);
    char ok = MSG(char, id_, SEL, unsigned long, id_)(cur_ctx->eagl, SEL_("renderbufferStorage:fromDrawable:"), RB, s->win->layer);
    MSG(void, id_, SEL)(cat, SEL_("commit"));
    if (!ok) { lx_log(5, "lx", "EGL: the window's layer gave no colour buffer (renderbufferStorage:fromDrawable failed)"); return 0; }
    glGetRenderbufferParameteriv_get()(RB, RB_W, &s->w); glGetRenderbufferParameteriv_get()(RB, RB_H, &s->h);
  } else { s->w = s->pw; s->h = s->ph; glRenderbufferStorage_get()(RB, RGBA8, s->w, s->h); }
  glFramebufferRenderbuffer_get()(FB, COLOR0, RB, s->color);
  if (s->ds) {
    glBindRenderbuffer_get()(RB, s->ds);
    if (s->c->stencil) {
      glRenderbufferStorage_get()(RB, D24S8, s->w, s->h);
      glFramebufferRenderbuffer_get()(FB, DEPTH_ATT, RB, s->ds); glFramebufferRenderbuffer_get()(FB, STENCIL_ATT, RB, s->ds);
    } else { glRenderbufferStorage_get()(RB, s->c->depth > 16 ? D24 : D16, s->w, s->h); glFramebufferRenderbuffer_get()(FB, DEPTH_ATT, RB, s->ds); }
  }
  glBindRenderbuffer_get()(RB, s->color);
  unsigned st = glCheckFramebufferStatus_get()(FB);
  char b[200]; snprintf(b, sizeof b, "EGL: %s surface %dx%d, framebuffer %s (0x%x)", s->win ? "window" : "offscreen", s->w, s->h,
                        st == 0x8CD5 ? "complete" : "INCOMPLETE", st);
  lx_log(st == 0x8CD5 ? 4 : 5, "lx", b);
  return 1;
}
static int attach(struct surf *s) {
  if (s->eagl != cur_ctx->eagl) {
    release_buffers(s);
    if (s->eagl) MSG(void, id_, SEL)(s->eagl, SEL_("release"));
    s->eagl = MSG(id_, id_, SEL)(cur_ctx->eagl, SEL_("retain")); s->fbo = 0;
  }
  int fresh = 0;
  if (!s->fbo) {
    glGenFramebuffers_get()(1, &s->fbo); glGenRenderbuffers_get()(1, &s->color);
    if (s->c->depth || s->c->stencil) glGenRenderbuffers_get()(1, &s->ds);
    if (!storage(s)) return 0;
    fresh = 1;
  }
  default_fbo = s->fbo;
  glBindFramebuffer_get()(FB, s->fbo);
  if (fresh) glViewport_get()(0, 0, s->w, s->h);   // EGL sets the viewport the first time a surface is made current
  return 1;
}
LXS(unsigned, eglMakeCurrent, void *d, struct surf *draw, struct surf *read, struct ctx *x) {
  if (A_ON()) {
    unsigned r = eglMakeCurrent_A()(d, draw, read, x);
    if (!r) { char m[80]; snprintf(m, sizeof m, "EGL: ANGLE's eglMakeCurrent failed (0x%x)", aerr()); lx_log(5, "lx", m); }
    return r;
  }
  (void)d;
  id_ cls = (id_)objc_getClass("EAGLContext");
  if (!x) { if (cls) MSG(char, id_, SEL, id_)(cls, SEL_("setCurrentContext:"), NULL); cur_ctx = NULL; cur_draw = cur_read = NULL; default_fbo = 0; return OK(1); }
  if (!MSG(char, id_, SEL, id_)(cls, SEL_("setCurrentContext:"), x->eagl)) return ERR(0x3002, 0);   // BAD_ACCESS
  cur_ctx = x; cur_draw = draw; cur_read = read; default_fbo = 0;
  if (draw && !attach(draw)) return ERR(EGL_BAD_SURFACE, 0);
  return OK(1);
}
LXS(void *, eglGetCurrentContext, void) { if (A_ON()) return eglGetCurrentContext_A()(); return cur_ctx; }
LXS(void *, eglGetCurrentDisplay, void) { if (A_ON()) return eglGetCurrentDisplay_A()(); return cur_ctx ? &the_display : NULL; }
LXS(void *, eglGetCurrentSurface, int which) { if (A_ON()) return eglGetCurrentSurface_A()(which); return which == 0x305A ? (void *)cur_read : (void *)cur_draw; }
LXS(unsigned, eglQuerySurface, void *d, struct surf *s, int a, int *v) {
  if (A_ON()) return eglQuerySurface_A()(d, s, a, v);
  (void)d; if (!s) return ERR(EGL_BAD_SURFACE, 0);
  int w = s->w, h = s->h;
  if (!w && s->win) { w = lxs_ANativeWindow_getWidth(s->win); h = lxs_ANativeWindow_getHeight(s->win); }
  if (!w && !s->win) { w = s->pw; h = s->ph; }
  switch (a) {
    case 0x3057: *v = w; break; case 0x3056: *v = h; break;
    case 0x3028: *v = s->c->id; break;
    case 0x3086: *v = 0x3084; break;   // RENDER_BUFFER: BACK
    case 0x3093: *v = 0x3095; break;   // SWAP_BEHAVIOR: DESTROYED
    default: *v = 0;
  }
  return OK(1);
}
LXS(unsigned, eglSurfaceAttrib, void *d, struct surf *s, int a, int v) {
  if (A_ON() && (a == 0x3093 || a == 0x3086)) { eglSurfaceAttrib_A()(d, s, a, v); return OK(1); }   // SWAP_BEHAVIOR, RENDER_BUFFER: tried, never fails the app
  (void)d; (void)s; (void)a; (void)v; return OK(1); }
LXS(unsigned, eglSwapInterval, void *d, int n) { if (A_ON()) return eglSwapInterval_A()(d, n); (void)d; (void)n; return OK(1); }   // presenting waits for the display anyway
static long shown;   // for the phone check (lab.droid.ios.Health): frames a second
int64_t Java_lab_natives_Lx_frames0(void *env, void *cls) { (void)env; (void)cls; return shown; }
// every 5 s: how many frames the app's native code showed, and the longest wait between two (both ways of drawing)
static void fps_tick(void) {
  static pthread_mutex_t mu = PTHREAD_MUTEX_INITIALIZER; static double start, last, worst; static long n; static int reports;
  struct timespec ts; clock_gettime(CLOCK_MONOTONIC, &ts); double t = ts.tv_sec + ts.tv_nsec / 1e9;
  pthread_mutex_lock(&mu);
  if (!start) start = last = t;
  if (t - last > worst) worst = t - last;
  last = t; n++;
  if (t - start >= 5) {
    if (reports++ < 60) { char m[160]; snprintf(m, sizeof m, "EGL: %ld frames in %.1f s (%.1f fps) %s, longest gap %.0f ms", n, t - start, n / (t - start), angle > 0 ? "through Metal" : "on Apple's OpenGL ES", worst * 1000); lx_log(4, "lx", m); }
    start = t; n = 0; worst = 0;
  }
  pthread_mutex_unlock(&mu);
}
static unsigned a_swap(void *d, void *s) {
  struct asurf *x = asurf_of(s);
  if (x) {
    shown++;
    if (++x->frames == 1 || x->frames == 30 || x->frames == 300 || x->frames % 3000 == 0) {   // what reaches the screen
      int was = 0, vp[4] = {0}; glGetIntegerv_get()(FB_BINDING, &was); glGetIntegerv_get()(0x0BA2, vp);   // VIEWPORT
      unsigned char px[4] = {0}; int w = 0, h = 0; eglQuerySurface_A()(d, s, 0x3057, &w); eglQuerySurface_A()(d, s, 0x3056, &h);
      glBindFramebuffer_get()(FB, 0); glReadPixels_get()(w / 2, h / 2, 1, 1, 0x1908, 0x1401, px); glBindFramebuffer_get()(FB, (unsigned)was);
      char b[160]; snprintf(b, sizeof b, "EGL: frame %d shown on Metal (%dx%d), middle pixel %d,%d,%d,%d", x->frames, w, h, px[0], px[1], px[2], px[3]);
      lx_log(4, "lx", b);
    }
  }
  unsigned r = eglSwapBuffers_A()(d, s);
  if (x) fps_tick();
  if (x && !pthread_main_np()) ca_flush();   // ANGLE sets the layer's drawable size on this thread: send it on (see metal_make)
  if (x && x->w->metal) {   // the view changed size or scale: the Metal layer follows (ANGLE makes new buffers to match)
    CGRect hb = MSG(CGRect, id_, SEL)(x->w->layer, SEL_("bounds")), mb = MSG(CGRect, id_, SEL)(x->w->metal, SEL_("bounds"));
    double hs = MSG(double, id_, SEL)(x->w->layer, SEL_("contentsScale")), ms = MSG(double, id_, SEL)(x->w->metal, SEL_("contentsScale"));
    if (hb.size.width != mb.size.width || hb.size.height != mb.size.height || (hs > 0 && hs != ms)) dispatch_async_f(dispatch_get_main_queue(), x->w, metal_refit);
  }
  return r;
}
LXS(unsigned, eglSwapBuffers, void *d, struct surf *s) {
  if (A_ON()) return a_swap(d, s);
  (void)d; if (!s || !cur_ctx) return ERR(EGL_BAD_SURFACE, 0);
  if (!s->win) { glFlush_get()(); return OK(1); }
  shown++; fps_tick();
  if (++s->frames == 1 || s->frames == 30 || s->frames == 300 || s->frames % 3000 == 0) {   // what reaches the screen
    int was = 0; glGetIntegerv_get()(FB_BINDING, &was);
    unsigned char px[4] = {0}; glBindFramebuffer_get()(FB, s->fbo); glReadPixels_get()(s->w / 2, s->h / 2, 1, 1, 0x1908, 0x1401, px);
    glBindFramebuffer_get()(FB, (unsigned)was);
    char b[160]; snprintf(b, sizeof b, "EGL: frame %d shown (%dx%d), middle pixel %d,%d,%d,%d", s->frames, s->w, s->h, px[0], px[1], px[2], px[3]);
    lx_log(4, "lx", b);
  }
  glBindRenderbuffer_get()(RB, s->color);
  MSG(char, id_, SEL, unsigned long)(cur_ctx->eagl, SEL_("presentRenderbuffer:"), RB);
  int lw, lh; layer_size(s->win->layer, &lw, &lh);   // the view changed size: new buffers, as Android's would be
  if ((lw != s->w || lh != s->h) && lw > 0 && lh > 0 && s->eagl == cur_ctx->eagl) { storage(s); if (default_fbo == s->fbo) glBindFramebuffer_get()(FB, s->fbo); }
  return OK(1);
}
LXS(unsigned, eglSwapBuffersWithDamageKHR, void *d, struct surf *s, const int *r, int n) { (void)r; (void)n; return lxs_eglSwapBuffers(d, s); }
LXS(unsigned, eglPresentationTimeANDROID, void *d, struct surf *s, int64_t t) { (void)d; (void)s; (void)t; return OK(1); }
LXS(unsigned, eglSetDamageRegionKHR, void *d, struct surf *s, const int *r, int n) { (void)d; (void)s; (void)r; (void)n; return OK(1); }
LXS(unsigned, eglWaitClient, void) { if (A_ON()) return eglWaitClient_A()(); glFlush_get()(); return OK(1); }
LXS(unsigned, eglWaitGL, void) { if (A_ON()) return eglWaitClient_A()(); glFlush_get()(); return OK(1); }
LXS(unsigned, eglWaitNative, int e) { if (A_ON()) return eglWaitNative_A()(e); (void)e; return OK(1); }
void *lx_shim_sym(const char *n);
LXS(void *, eglGetProcAddress, const char *n) {
  void *p = lx_shim_sym(n);   // our EGL and GL entry points first (the translated code calls these)
  return p ? p : lxg_find(n);
}

// lab.natives.Lx.defaultFbo: the runtime's own EGL (GLSurfaceView, Godot) made a surface current on this thread
void Java_lab_natives_Lx_fbo0(void *env, void *cls, int32_t fbo) {
  (void)env; (void)cls;
  if (fbo && !angle) angle_pick(-1);   // the Java side drew with Apple's first: the app's native code follows it
  if (fbo && angle > 0) { static int said; if (!said++) lx_log(5, "lx", "EGL: the app's Java side draws with Apple's OpenGL ES, its native code through Metal: the two don't share"); }
  if (fbo && !default_fbo) { static int said; if (!said++) lx_log(4, "lx", "EGL: drawing to a window the app's Java side set up"); }
  default_fbo = (unsigned)fbo;
}
// framebuffer 0 means the current surface's framebuffer; asking which is bound says 0 for it, as on Android
const char *lx_gpu_name(void);   // lx_gpu.c: some engines need a GPU name they know
LXS(const unsigned char *, glGetString, unsigned what) { const char *g = what == 0x1F01 ? lx_gpu_name() : NULL; return g ? (const unsigned char *)g : glGetString_get()(what); }
LXS(void, glBindFramebuffer, unsigned target, unsigned fb) { glBindFramebuffer_get()(target, fb ? fb : default_fbo); }
GLF(void, glBindFramebufferOES, unsigned, unsigned)
LXS(void, glBindFramebufferOES, unsigned target, unsigned fb) { glBindFramebufferOES_get()(target, fb ? fb : default_fbo); }
LXS(void, glGetIntegerv, unsigned what, int *v) {
  glGetIntegerv_get()(what, v);
  if ((what == FB_BINDING || what == 0x8CAA) && default_fbo && (unsigned)*v == default_fbo) *v = 0;   // (DRAW_/READ_)FRAMEBUFFER_BINDING
}
// Arguments past the eighth go on the stack: Android gives each its own 8 bytes, iOS packs 32-bit ones 4 bytes apart.
// So these take the late arguments as 64-bit (read where Android put them) and call iOS's function with the real types
// (Godot 4's 3D texture uploads read their pixels from address 0x1401, GL_UNSIGNED_BYTE, without this).
GLF(void, glTexSubImage3D, unsigned, int, int, int, int, int, int, int, unsigned, unsigned, const void *)
LXS(void, glTexSubImage3D, unsigned t, int l, int x, int y, int z, int w, int h, int d, uint64_t fmt, uint64_t type, const void *px) {
  glTexSubImage3D_get()(t, l, x, y, z, w, h, d, (unsigned)fmt, (unsigned)type, px); }
// Compressed textures in the Simulator on ANGLE: there it copies every upload through a staging buffer, and that copy
// takes a compressed format's rows for pixel rows, reading up to 4 times past the app's data (Capybara: a fault in
// UploadTextureContents, Dec 29). Out of a pixel unpack buffer ANGLE has the GPU copy the blocks, which is right, so in
// the Simulator the data goes into one first (OpenGL ES 3). An ES 2 context has no such buffers: the data is given room
// to be over-read (the picture may come out wrong there, in the Simulator only). Real iPhones copy straight, as asked.
#ifdef __APPLE__
#include <TargetConditionals.h>
#endif
GLF(void, glGenBuffers, int, unsigned *)
GLF(void, glDeleteBuffers, int, const unsigned *)
GLF(void, glBindBuffer, unsigned, unsigned)
GLF(void, glBufferData, unsigned, intptr_t, const void *, unsigned)
GLF(unsigned, glGetError, void)
struct cup { unsigned buf; void *copy; };
static const void *cup_start(const void *data, int size, struct cup *u) {
  u->buf = 0; u->copy = NULL;
#if defined(__APPLE__) && TARGET_OS_SIMULATOR
  if (!A_ON() || !data || size <= 0) return data;
  static _Thread_local void *ctx; static _Thread_local int es3;
  void *c = eglGetCurrentContext_A() ? eglGetCurrentContext_A()() : NULL;
  if (c != ctx) { ctx = c; int v = 0; eglQueryContext_A()(eglGetCurrentDisplay_A()(), c, 0x3098, &v); es3 = v >= 3; }
  int bound = 0;
  if (es3) glGetIntegerv_get()(0x88EF, &bound);   // PIXEL_UNPACK_BUFFER_BINDING: the app's own buffer is left as it is
  if (bound) return data;
  if (es3) {
    glGenBuffers_get()(1, &u->buf); glBindBuffer_get()(0x88EC, u->buf); glBufferData_get()(0x88EC, size, data, 0x88E0);   // STREAM_DRAW
    return NULL;   // offset 0 in the buffer
  }
  u->copy = calloc(1, (size_t)size * 4 + 65536); if (!u->copy) return data;
  memcpy(u->copy, data, (size_t)size); return u->copy;
#else
  (void)size; return data;
#endif
}
static void cup_end(struct cup *u) { if (u->buf) { glBindBuffer_get()(0x88EC, 0); glDeleteBuffers_get()(1, &u->buf); } free(u->copy); }
GLF(void, glCompressedTexImage2D, unsigned, int, unsigned, int, int, int, int, const void *)
LXS(void, glCompressedTexImage2D, unsigned t, int l, unsigned f, int w, int h, int b, int size, const void *px) {
  struct cup u; const void *p = cup_start(px, size, &u); glCompressedTexImage2D_get()(t, l, f, w, h, b, size, p); cup_end(&u); }
GLF(void, glCompressedTexSubImage2D, unsigned, int, int, int, int, int, unsigned, int, const void *)
LXS(void, glCompressedTexSubImage2D, unsigned t, int l, int x, int y, int w, int h, unsigned f, int size, const void *px) {
  struct cup u; const void *p = cup_start(px, size, &u); glCompressedTexSubImage2D_get()(t, l, x, y, w, h, f, size, p); cup_end(&u); }
GLF(void, glCompressedTexImage3D, unsigned, int, unsigned, int, int, int, int, int, const void *)
LXS(void, glCompressedTexImage3D, unsigned t, int l, unsigned f, int w, int h, int d, int b, int size, const void *px) {
  struct cup u; const void *p = cup_start(px, size, &u); glCompressedTexImage3D_get()(t, l, f, w, h, d, b, size, p); cup_end(&u); }
GLF(void, glCompressedTexSubImage3D, unsigned, int, int, int, int, int, int, int, unsigned, int, const void *)
LXS(void, glCompressedTexSubImage3D, unsigned t, int l, int x, int y, int z, int w, int h, int d, uint64_t fmt, uint64_t size, const void *px) {
  struct cup u; const void *q = cup_start(px, (int)size, &u);
  glCompressedTexSubImage3D_get()(t, l, x, y, z, w, h, d, (unsigned)fmt, (int)size, q); cup_end(&u); }
GLF(void, glBlitFramebuffer, int, int, int, int, int, int, int, int, unsigned, unsigned)
LXS(void, glBlitFramebuffer, int sx0, int sy0, int sx1, int sy1, int dx0, int dy0, int dx1, int dy1, uint64_t mask, uint64_t filter) {
  glBlitFramebuffer_get()(sx0, sy0, sx1, sy1, dx0, dy0, dx1, dy1, (unsigned)mask, (unsigned)filter); }
// EGL images and fences: images wrap Android hardware buffers, which iOS doesn't have, so creating one fails cleanly
// (callers then upload with glTexImage2D). Fences are answered as already signalled, since glFinish-style waits suffice.
LXS(void *, eglCreateImageKHR, void *d, void *c, unsigned target, void *buf, const int *a) { (void)d; (void)c; (void)target; (void)buf; (void)a; return ERR(0x300C, NULL); }   // BAD_PARAMETER
LXS(unsigned, eglDestroyImageKHR, void *d, void *img) { (void)d; (void)img; return OK(1); }
LXS(void, glEGLImageTargetTexture2DOES, unsigned target, void *img) { (void)target; (void)img; }
LXS(void, glEGLImageTargetRenderbufferStorageOES, unsigned target, void *img) { (void)target; (void)img; }
LXS(void *, eglGetNativeClientBufferANDROID, const void *b) { (void)b; return NULL; }
static int fence_token;
LXS(void *, eglCreateSyncKHR, void *d, unsigned type, const int *a) { (void)d; (void)type; (void)a; return OK((void *)&fence_token); }
LXS(unsigned, eglDestroySyncKHR, void *d, void *s) { (void)d; (void)s; return OK(1); }
LXS(unsigned, eglGetSyncAttribKHR, void *d, void *s, int attr, int *v) {   // Swappy (frame pacing) needs it
  (void)d; (void)s;
  if (v) *v = attr == 0x30F1 ? 0x30F2 : attr == 0x30F7 ? 0x30F9 : attr == 0x30F8 ? 0x30F0 : 0;   // signalled fence, prior commands
  return OK(1);
}
LXS(int, eglClientWaitSyncKHR, void *d, void *s, int flags, uint64_t t) { (void)d; (void)s; (void)flags; (void)t; return OK(0x30F6); }   // CONDITION_SATISFIED
LXS(int, eglDupNativeFenceFDANDROID, void *d, void *s) { (void)d; (void)s; return ERR(0x300C, -1); }
// for lx_vulkan.c: the window's CAEAGLLayer, where a Vulkan surface puts its CAMetalLayer
void *lx_window_layer(struct lx_window *w) { return w && w->magic == 0x5f776e64 ? w->layer : NULL; }
