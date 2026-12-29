package lab.droid.ios;

import java.io.File;
import lab.droid.Droid;
import lab.droid.Extras;
import org.robovm.apple.coreanimation.CALayer;
import org.robovm.apple.coreanimation.CAMetalLayer;
import org.robovm.apple.coregraphics.CGRect;
import org.robovm.apple.foundation.*;
import org.robovm.apple.uikit.UIView;
import org.robovm.objc.annotation.Method;
import org.robovm.rt.VM;
import org.robovm.rt.bro.Bro;
import org.robovm.rt.bro.annotation.*;

/**
 * OpenGL ES drawn through Metal: ANGLE (Google's OpenGL ES on Metal, BSD-3-Clause), the app's Frameworks/libLabGL.dylib
 * (ci/natives/lx/angle). The Java side's EGL (GLSurfaceView, Godot, EGL14) makes its contexts and surfaces there, and
 * IosGlM sends its GL calls there; the translated native code (lx_egl.c) opens the same library, so one ANGLE serves both.
 * On when the app has the library and Info.plist LabGL isn't Apple/NO (LAB_GL=apple also keeps Apple's OpenGL ES).
 * A window surface is a CAMetalLayer view over the Android view; framebuffer 0 is ANGLE's own.
 */
final class IosAngle {
    static final boolean ON = decide();
    private static boolean decide() {
        try {
            String fw = NSBundle.getMainBundle().getPrivateFrameworksPath();
            if (fw == null || !new File(fw, "libLabGL.dylib").exists()) return false;
            String e = System.getenv("LAB_GL");
            if (e != null && (e.equalsIgnoreCase("apple") || e.equals("0"))) { Droid.log("droid-gl: Apple's OpenGL ES (LAB_GL)"); return false; }
            NSObject v = NSBundle.getMainBundle().getInfoDictionary().get(new NSString("LabGL"));
            if (v instanceof NSNumber && !((NSNumber) v).booleanValue()) { Droid.log("droid-gl: Apple's OpenGL ES (LabGL)"); return false; }
            if (v instanceof NSString && v.toString().matches("(?i)apple|no|false|0")) { Droid.log("droid-gl: Apple's OpenGL ES (LabGL)"); return false; }
            Bro.addSearchPath(fw);
            return true;
        } catch (Throwable t) { return false; }
    }

    @Library("LabGL")
    static final class E {
        static { Bro.bind(E.class); }
        @Bridge(symbol = "EGL_GetPlatformDisplay") static native @Pointer long platformDisplay(int platform, @Pointer long nativeDisplay, @Pointer long attribs);
        @Bridge(symbol = "EGL_Initialize") static native int initialize(@Pointer long d, @Pointer long major, @Pointer long minor);
        @Bridge(symbol = "EGL_ChooseConfig") static native int chooseConfig(@Pointer long d, @Pointer long attribs, @Pointer long configs, int size, @Pointer long num);
        @Bridge(symbol = "EGL_CreateContext") static native @Pointer long createContext(@Pointer long d, @Pointer long config, @Pointer long share, @Pointer long attribs);
        @Bridge(symbol = "EGL_DestroyContext") static native int destroyContext(@Pointer long d, @Pointer long c);
        @Bridge(symbol = "EGL_CreateWindowSurface") static native @Pointer long createWindowSurface(@Pointer long d, @Pointer long config, @Pointer long window, @Pointer long attribs);
        @Bridge(symbol = "EGL_CreatePbufferSurface") static native @Pointer long createPbufferSurface(@Pointer long d, @Pointer long config, @Pointer long attribs);
        @Bridge(symbol = "EGL_DestroySurface") static native int destroySurface(@Pointer long d, @Pointer long s);
        @Bridge(symbol = "EGL_MakeCurrent") static native int makeCurrent(@Pointer long d, @Pointer long draw, @Pointer long read, @Pointer long c);
        @Bridge(symbol = "EGL_GetCurrentContext") static native @Pointer long currentContext();
        @Bridge(symbol = "EGL_SwapBuffers") static native int swapBuffers(@Pointer long d, @Pointer long s);
        @Bridge(symbol = "EGL_QuerySurface") static native int querySurface(@Pointer long d, @Pointer long s, int attr, @Pointer long value);
        @Bridge(symbol = "EGL_GetError") static native int error();
    }
    private static long A(Object a) { return VM.getArrayValuesAddress(a); }

    /** ANGLE's display on Metal: the same one lx_egl.c opens (same platform and attributes) */
    private static long display;
    static synchronized long display() {
        if (display == 0) {
            long[] at = { 0x3203 /* PLATFORM_ANGLE_TYPE */, 0x3489 /* METAL */, 0x3038 };
            long d = E.platformDisplay(0x3202 /* PLATFORM_ANGLE */, 0, A(at));
            int[] v = new int[2];
            if (d != 0 && E.initialize(d, A(v), A(v) + 4) != 0) { display = d; Droid.log("droid-gl: OpenGL ES " + v[0] + "." + v[1] + " drawn through Metal (ANGLE)"); }
            else Droid.log("droid-gl: ANGLE's Metal display didn't start (0x" + Integer.toHexString(E.error()) + ")");
        }
        return display;
    }
    /** a config with 8-bit colour and at least this depth, stencil and multisampling, for windows and pbuffers */
    static long config(int depth, int stencil, int samples) {
        long d = display(); if (d == 0) return 0;
        int[] at = { 0x3024, 8, 0x3023, 8, 0x3022, 8, 0x3021, 8, 0x3025, depth, 0x3026, stencil, 0x3033, 0x5, 0x3031, samples, 0x3032, samples > 0 ? 1 : 0, 0x3038 };
        long[] out = new long[1]; int[] n = new int[1];
        if (E.chooseConfig(d, A(at), A(out), 1, A(n)) != 0 && n[0] > 0) return out[0];
        if (samples > 0) { Droid.missing("GL multisampling (drawn without it)"); return config(depth, stencil, 0); }
        Droid.log("droid-gl: ANGLE has no config with depth " + depth + ", stencil " + stencil);
        return 0;
    }

    /** a context, made without a config (EGL_KHR_no_config_context) so it draws in any of our surfaces */
    static final class Ctx { final long h; final int version; Ctx(long h, int v) { this.h = h; version = v; } }
    static Object context(int version, Object share) {
        long d = display(); if (d == 0) return null;
        long sh = share instanceof Ctx ? ((Ctx) share).h : 0;
        int[] at = { 0x3098, version >= 3 ? 3 : version < 2 ? 1 : 2, 0x30FB, 0, 0x3038 };
        long c = E.createContext(d, 0, sh, A(at));
        if (c == 0) { Droid.log("droid-gl: ANGLE made no OpenGL ES " + at[1] + " context (0x" + Integer.toHexString(E.error()) + ")"); return null; }
        return new Ctx(c, at[1]);
    }
    static void destroy(Object c) {
        if (!(c instanceof Ctx)) return;
        long d = display(); if (E.currentContext() == ((Ctx) c).h) E.makeCurrent(d, 0, 0, 0);
        E.destroyContext(d, ((Ctx) c).h);
    }
    static boolean makeCurrent(Object context, Extras.GlSurface surface) {
        long d = display(); if (d == 0) return false;
        if (context == null) { IosGlM.ES1.remove(); return E.makeCurrent(d, 0, 0, 0) != 0; }
        Ctx c = (Ctx) context;
        long s = surface == null ? 0 : ((Surface) surface).handle();
        if (surface != null && s == 0) return false;
        if (E.makeCurrent(d, s, s, c.h) == 0) { Droid.log("droid-gl: ANGLE's eglMakeCurrent failed (0x" + Integer.toHexString(E.error()) + ")"); return false; }
        if (c.version == 1) IosGlM.ES1.set(Boolean.TRUE); else IosGlM.ES1.remove();
        return true;
    }

    /** a view whose layer is a CAMetalLayer, laid over the Android view's own UIView and sized with it */
    static final class MetalView extends UIView {
        MetalView(CGRect r) { super(r); }
        @Method(selector = "layerClass") public static Class<? extends CALayer> getLayerClass() { return CAMetalLayer.class; }
    }

    /** an EGL window (a MetalView's layer) or pbuffer surface; the window's is made on first use, on the GL thread */
    static final class Surface implements Extras.GlSurface {
        final IosExtras ex; final UIView view; final long layer; final int depth, stencil, samples, pw, ph;
        private long h; private volatile boolean released; private long shown, firstShown;
        Surface(IosExtras ex, UIView view, long layer, int w, int h, int depth, int stencil, int samples) {
            this.ex = ex; this.view = view; this.layer = layer; pw = w; ph = h; this.depth = depth; this.stencil = stencil; this.samples = samples;
        }
        synchronized long handle() {
            if (released) return 0;
            if (h == 0) {
                long d = display(), c = config(depth, stencil, samples);
                if (d == 0 || c == 0) return 0;
                if (layer != 0) { int[] at = { 0x3038 }; h = E.createWindowSurface(d, c, layer, A(at)); }
                else { int[] at = { 0x3057, Math.max(1, pw), 0x3056, Math.max(1, ph), 0x3038 }; h = E.createPbufferSurface(d, c, A(at)); }
                if (h == 0) Droid.log("droid-gl: ANGLE made no " + (layer != 0 ? "window" : "offscreen") + " surface (0x" + Integer.toHexString(E.error()) + ")");
                else Droid.log("droid-gl: " + (layer != 0 ? "window" : "offscreen") + " surface on Metal, " + width() + "x" + height());
            }
            return h;
        }
        private int q(int attr) { int[] v = new int[1]; long s = h; if (s == 0) return 0; E.querySurface(display(), s, attr, A(v)); return v[0]; }
        public int width() { int w = q(0x3057); return w > 0 ? w : pw; }
        public int height() { int v = q(0x3056); return v > 0 ? v : ph; }
        public void swap() {
            long s = h; if (released || s == 0) return;
            E.swapBuffers(display(), s);
            if (layer == 0) return;
            if (Droid.perf) {   // how often the app's own GL drawing reaches the screen (as IosGlSurface reports it)
                long now = System.nanoTime(); if (shown++ == 0) firstShown = now;
                if (shown == 1 || shown == 10 || shown == 100 || shown % 1000 == 0)
                    Droid.log("perf: GL frames shown " + shown + ", " + (shown > 1 ? String.format("%.1f fps since the first", (shown - 1) * 1e9 / (now - firstShown)) : "first one") + " (" + width() + "x" + height() + ", Metal)");
            }
        }
        public synchronized void release() {
            if (released) return;
            released = true;
            if (h != 0) { E.destroySurface(display(), h); h = 0; }
            if (view != null) ex.be.post(new Runnable() { public void run() { view.removeFromSuperview(); } }, 0);
        }
    }
}
