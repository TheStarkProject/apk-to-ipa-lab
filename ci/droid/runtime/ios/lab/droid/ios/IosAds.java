package lab.droid.ios;

import lab.droid.Droid;
import lab.droid.gms.AdsHost;

/**
 * Google's iPhone ads kit (GoogleMobileAds and UserMessagingPlatform, linked in by build.sh only when the app uses
 * Google's ads), through the small Objective-C layer in ci/ads/ios/LabAds.m. Its JNI functions are looked up when first
 * called, so an app built without the kit never reaches them.
 */
public final class IosAds implements AdsHost {
    /** tried at launch by lab.droid.Extensions */
    public static void install() {
        if (!(Droid.be instanceof IosBackend) || AdsHost.Holder.host != null) return;
        // build.sh adds kit=1 once Google's kit is linked in: without it the JNI functions aren't there
        java.util.Properties p = new java.util.Properties();
        try { java.io.FileInputStream in = new java.io.FileInputStream(new java.io.File(Droid.be.bundleDir(), "lab-ads.properties")); try { p.load(in); } finally { in.close(); } }
        catch (java.io.IOException e) { return; }
        if (!"1".equals(p.getProperty("kit"))) { Droid.log("droid-ads: Google's iPhone ads kit isn't linked into this build"); return; }
        AdsHost.Holder.host = new IosAds();
        if (System.nanoTime() == 42) ev(0, 0, null, 0, 0);   // keeps ev in the build: only the native side calls it
    }
    private static volatile Sink sink;
    /** from LabAds.m, on the main thread */
    static void ev(int id, int what, String text, double a, double b) {
        Sink s = sink;
        if (s != null) try { s.event(id, what, text, a, b); } catch (Throwable t) { Droid.report("ads event " + what, t); }
    }

    private static native void start0(String devices, int child, int underAge, String rating, int consent, int att);
    private static native void banner0(int id, long host, String unit, int kind, double w, double h);
    private static native void place0(int id);
    private static native void load0(int id, int kind, String unit);
    private static native void show0(int id);
    private static native void free0(int id);
    private static native void volume0(float v, int muted);
    private static native void inspector0();
    private static native void consent0(int id, int op, int underAge, int geography, String devices);
    private static native int state0(int what);
    private static native void nativeLoad0(int id, String unit, int count, int aspect, int adChoices, int startMuted, int customControls, int clickToExpand, int multiple);
    private static native String nativeText0(int ad, int what);
    private static native double nativeNum0(int ad, int what);
    private static native byte[] nativeImage0(int ad, int which);
    private static native void nativeShow0(long host, int ad, float[] rects);
    private static native void nativeVideo0(int ad, int op);
    private static native void nativeFree0(int ad);
    private static native void pref0(String key, String text, long number, int kind);

    public void sink(Sink s) { sink = s; }
    public void start(String devices, int child, int underAge, String rating, boolean consent, boolean att) {
        consentToKit();
        start0(devices == null ? "" : devices, child, underAge, rating == null ? "" : rating, consent ? 1 : 0, att ? 1 : 0);
    }
    public void banner(Object owner, int id, String unit, int kind, float w, float h) {
        consentToKit();
        INode n = (INode) ((android.view.View) owner).nv();
        banner0(id, n.real().getHandle(), unit, kind, w, h);
    }
    public void place(int id) { place0(id); }
    public void load(int id, int kind, String unit) { consentToKit(); load0(id, kind, unit); }
    public void show(int id) { show0(id); }
    public void free(int id) { free0(id); }
    public void volume(float v, int muted) { volume0(v, muted); }
    public void inspector() { inspector0(); }
    public void consent(int id, int op, boolean underAge, int geography, String devices) { consent0(id, op, underAge ? 1 : 0, geography, devices == null ? "" : devices); }
    public int state(int what) { return state0(what); }

    public void nativeLoad(int id, String unit, int count, int aspect, int adChoices, boolean startMuted, boolean customControls, boolean clickToExpand, boolean multiple) {
        consentToKit();
        nativeLoad0(id, unit, count, aspect, adChoices, startMuted ? 1 : 0, customControls ? 1 : 0, clickToExpand ? 1 : 0, multiple ? 1 : 0);
    }
    public String nativeText(int ad, int what) { return nativeText0(ad, what); }
    public double nativeNum(int ad, int what) { return nativeNum0(ad, what); }
    public byte[] nativeImage(int ad, int which) { return nativeImage0(ad, which); }
    public void nativeShow(Object overlay, int ad, float[] rects) {
        INode n = (INode) ((android.view.View) overlay).nv();
        nativeShow0(n.real().getHandle(), ad, rects);
    }
    public void nativeVideo(int ad, int op) { nativeVideo0(ad, op); }
    public void nativeFree(int ad) { nativeFree0(ad); }

    /**
     * The app's own consent message (Google's consent kit inside the app, renamed or not) keeps the person's answer in the
     * app's default preferences under the IAB keys (IABTCF_..., IABGPP_..., IABUSPrivacy_String), where Android ad kits read
     * it. Google's iPhone kit reads the same keys from the iPhone's user defaults: copy them over before each request.
     * Only those consent keys are copied, nothing else of the app's.
     */
    private static java.util.Map<String, Object> sentConsent = new java.util.HashMap<String, Object>();
    static void consentToKit() {
        try {
            android.content.Context c = Droid.app; if (c == null) return;
            java.util.Map<String, ?> all = android.preference.PreferenceManager.getDefaultSharedPreferences(c).getAll();
            java.util.Map<String, Object> now = new java.util.HashMap<String, Object>();
            for (java.util.Map.Entry<String, ?> e : all.entrySet()) {
                String k = e.getKey();
                if (k != null && (k.startsWith("IABTCF_") || k.startsWith("IABGPP_") || k.equals("IABUSPrivacy_String"))) now.put(k, e.getValue());
            }
            synchronized (IosAds.class) {
                for (String k : sentConsent.keySet()) if (!now.containsKey(k)) pref0(k, null, 0, 0);
                for (java.util.Map.Entry<String, Object> e : now.entrySet()) {
                    Object v = e.getValue();
                    if (v != null && v.equals(sentConsent.get(e.getKey()))) continue;
                    if (v instanceof Number || v instanceof Boolean) pref0(e.getKey(), null, v instanceof Boolean ? ((Boolean) v ? 1 : 0) : ((Number) v).longValue(), 2);
                    else if (v != null) pref0(e.getKey(), String.valueOf(v), 0, 1);
                }
                sentConsent = now;
            }
        } catch (Throwable t) { Droid.log("droid-ads: consent keys not copied: " + t); }
    }
}
