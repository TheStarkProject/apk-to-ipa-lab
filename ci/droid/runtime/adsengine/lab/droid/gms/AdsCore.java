package lab.droid.gms;

import android.os.Handler;
import android.os.Looper;
import java.io.File;
import java.io.FileInputStream;
import java.util.*;
import lab.droid.Droid;

/**
 * What every route to Google's iPhone ads kit shares, with no Android ads class in it: the developer's iPhone ad codes
 * (droid/lab-ads.properties), the one listener table the platform's kit (AdsHost) reports to, starting the kit once, and
 * which iPhone ad unit an Android one becomes. lab.droid.gms.Ads (the runtime's copies of Google's public ads classes)
 * and lab.droid.gms.AdsEngine (Google's own engine seam, for shrunk apps and native ads) both build on it.
 */
public final class AdsCore {
    private AdsCore() {}
    public static final int BANNER = 0, INTERSTITIAL = 1, REWARDED = 2, REWARDED_INTERSTITIAL = 3, APP_OPEN = 4, NATIVE = 5;
    static final String[] FORMAT = { "banner", "interstitial", "rewarded", "rewardedinterstitial", "appopen", "native" };
    /** Google's iPhone test ad units (developers.google.com/admob/ios/test-ads) */
    public static final String[] IOS_TEST = { "ca-app-pub-3940256099942544/2934735716", "ca-app-pub-3940256099942544/4411468910",
        "ca-app-pub-3940256099942544/1712485313", "ca-app-pub-3940256099942544/6978759866", "ca-app-pub-3940256099942544/5575463023",
        "ca-app-pub-3940256099942544/3986624511" };
    public static final String IOS_TEST_ADAPTIVE_BANNER = "ca-app-pub-3940256099942544/2435281174";
    public static final String GOOGLE_TEST_PUBLISHER = "ca-app-pub-3940256099942544";
    public static final String DOMAIN = "com.google.android.gms.ads";

    public interface Listener { void event(int what, String text, double a, double b); }

    /** the app's request settings, from whichever route saw them first (RequestConfiguration or the ad requests) */
    public static volatile int child = -1, underAge = -1;
    public static volatile String rating = "";

    private static Properties cfg;
    private static Handler main;
    private static final Map<Integer, Listener> listeners = new HashMap<Integer, Listener>();
    private static int next = 1;
    private static boolean started, ready;
    private static final List<Runnable> whenStarted = new ArrayList<Runnable>();

    public static synchronized Properties cfg() {
        if (cfg == null) {
            cfg = new Properties();
            try { FileInputStream in = new FileInputStream(new File(Droid.be.bundleDir(), "lab-ads.properties")); try { cfg.load(in); } finally { in.close(); } }
            catch (Throwable t) { Droid.log("droid-ads: no lab-ads.properties (" + t + ")"); }
        }
        return cfg;
    }
    private static AdsHost sinked;
    /** the platform's ads kit, with this class listening to it (set before any call, consent checks included) */
    public static AdsHost host() {
        if (lab.droid.Offline.on()) return null;   // no network: every ad fails to load, as with no fill
        AdsHost h = AdsHost.Holder.host;
        if (h != null && sinked != h) { synchronized (AdsCore.class) { if (sinked != h) { h.sink(SINK); sinked = h; } } }
        return h;
    }
    public static synchronized Handler main() { if (main == null) main = new Handler(Looper.getMainLooper()); return main; }
    public static void onMain(Runnable r) { if (Looper.myLooper() == Looper.getMainLooper()) r.run(); else main().post(r); }
    public static void flag(String what) { Gms.flag("ads: " + what); }
    public static boolean offline() { return lab.droid.Offline.on(); }
    public static String noKitWhy() { return offline() ? "Network error (offline)" : "Google's iPhone ads kit isn't in this build"; }

    public static synchronized int listen(Listener l) { int id = next++; listeners.put(id, l); return id; }
    /** listen on an id the platform chose (a native ad's own id) */
    public static synchronized void listenAt(int id, Listener l) { listeners.put(id, l); }
    public static synchronized void forget(int id) { listeners.remove(id); }
    private static final AdsHost.Sink SINK = new AdsHost.Sink() {
        public void event(final int id, final int what, final String text, final double a, final double b) {
            onMain(new Runnable() { public void run() { dispatch(id, what, text, a, b); } });
        }
    };
    static void dispatch(int id, int what, String text, double a, double b) {
        if (id == 0) {
            if (what == 1) { Runnable[] rs; synchronized (AdsCore.class) { ready = true; rs = whenStarted.toArray(new Runnable[0]); whenStarted.clear(); }
                Droid.log("droid-ads: iPhone ads kit started"); for (Runnable r : rs) r.run(); }
            else if (what == 2) Droid.log("droid-ads: consent message: " + text);
            else if (what == 3) flag("the person didn't give consent for ads, so none are requested");
            Listener l; synchronized (AdsCore.class) { l = listeners.get(0); }
            if (l != null) l.event(what, text, a, b);
            return;
        }
        Listener l; synchronized (AdsCore.class) { l = listeners.get(id); }
        if (l == null) return;
        try { l.event(what, text, a, b); } catch (Throwable t) { Droid.report("ad callback", t); }
    }
    public static synchronized boolean ready() { return ready; }

    /** start the iPhone kit once (MobileAds.initialize, or the first ad if the app never calls it); r runs once it's up */
    public static void start(Runnable r) {
        if (offline()) { flag("the converter's offline setting is on, so no ads load (as on a phone with no network)"); if (r != null) onMain(r); return; }
        AdsHost h = host();
        if (h == null) { flag("Google's iPhone ads kit isn't in this build, so ads can't load"); if (r != null) onMain(r); return; }
        boolean go;
        synchronized (AdsCore.class) {
            if (ready) { if (r != null) onMain(r); return; }
            if (r != null) whenStarted.add(r);
            go = !started; started = true;
        }
        if (!go) return;
        Properties c = cfg();
        if ("1".equals(c.getProperty("test"))) flag("no iPhone ad codes were given to the converter, so Google's test ads show (they earn nothing)");
        boolean consent = "auto".equals(c.getProperty("consent", "auto")) && !"1".equals(c.getProperty("ump")) && !"1".equals(c.getProperty("test"));
        boolean att = "ask".equals(c.getProperty("att"));
        Droid.log("droid-ads: starting Google's iPhone ads kit (app " + c.getProperty("app") + (consent ? ", consent message first" : "") + (att ? ", tracking prompt" : "") + ")");
        String rt = rating;
        h.start(c.getProperty("devices", ""), child, underAge, rt == null ? "" : rt, consent, att);
    }

    /** the iPhone ad unit for one of the app's Android ad units, or null (then the ad fails to load, as with no fill) */
    public static String unit(String android, int format) {
        Properties c = cfg();
        if (android != null) { String m = c.getProperty("map." + android.trim()); if (m != null && m.length() > 0) return m.trim(); }
        if (android != null && android.startsWith(GOOGLE_TEST_PUBLISHER + "/")) return IOS_TEST[format];   // Google's Android test unit: its iPhone twin
        String f = c.getProperty(FORMAT[format]);
        if (f != null && f.length() > 0) return f.trim();
        if ("1".equals(c.getProperty("test"))) return IOS_TEST[format];
        flag("no iPhone ad unit for the app's " + FORMAT[format] + " unit " + android + ": add one to the converter's ads setting (" + FORMAT[format] + "=ca-app-pub-...)");
        return null;
    }

    /** Android's error code (AdRequest.ERROR_CODE_*) for one of the iPhone kit's */
    public static int androidCode(double iosCode) {
        switch ((int) iosCode) {
            case 0: case 12: return 1;   // invalid request
            case 1: return 3;            // no fill
            case 2: case 5: return 2;    // network error
            case 9: return 9;            // mediation no fill
            case 20: return 8;           // app id missing
            default: return 0;           // internal error
        }
    }
}
