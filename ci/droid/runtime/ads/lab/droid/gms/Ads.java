package lab.droid.gms;

import android.os.Handler;
import android.os.Looper;
import com.google.android.gms.ads.*;
import com.google.android.gms.ads.rewarded.RewardItem;
import java.io.File;
import java.io.FileInputStream;
import java.lang.reflect.*;
import java.util.*;
import lab.droid.Droid;

/**
 * Google's Android ads kit, swapped for Google's own iPhone ads kit. build.sh builds this part in (runtime/ads) only
 * for an app that uses Google's ads; the runtime's copies of the Android ads classes (AdView, InterstitialAd,
 * RewardedAd, MobileAds...) then replace the app's and come here. The developer's iPhone ad codes are in
 * droid/lab-ads.properties (written from the converter's "ads" setting): an Android ad unit is never sent to the iPhone
 * kit. With no iPhone codes, Google's own test ads show, and the run's notes say so.
 */
public final class Ads {
    private Ads() {}
    public static final int BANNER = AdsCore.BANNER, INTERSTITIAL = AdsCore.INTERSTITIAL, REWARDED = AdsCore.REWARDED,
        REWARDED_INTERSTITIAL = AdsCore.REWARDED_INTERSTITIAL, APP_OPEN = AdsCore.APP_OPEN, NATIVE = AdsCore.NATIVE;
    /** Google's iPhone test ad units (developers.google.com/admob/ios/test-ads) */
    public static final String[] IOS_TEST = AdsCore.IOS_TEST;
    public static final String IOS_TEST_ADAPTIVE_BANNER = AdsCore.IOS_TEST_ADAPTIVE_BANNER;
    public static final String GOOGLE_TEST_PUBLISHER = AdsCore.GOOGLE_TEST_PUBLISHER;
    public static final String DOMAIN = AdsCore.DOMAIN;

    static final String[] FORMAT = AdsCore.FORMAT;
    /** the listener table, the kit and its start are shared with Google's engine seam (lab.droid.gms.AdsCore) */
    public interface Listener extends AdsCore.Listener {}

    public static Properties cfg() { return AdsCore.cfg(); }
    /** the platform's ads kit, with the shared listener table listening to it */
    public static AdsHost host() { return AdsCore.host(); }
    public static Handler main() { return AdsCore.main(); }
    public static void onMain(Runnable r) { AdsCore.onMain(r); }
    public static void flag(String what) { AdsCore.flag(what); }
    /** why no ad can load when there's no kit to ask: no network (the converter's offline setting) or no kit in the build */
    public static int noKitCode() { return lab.droid.Offline.on() ? AdRequest.ERROR_CODE_NETWORK_ERROR : AdRequest.ERROR_CODE_NO_FILL; }
    public static String noKitWhy() { return AdsCore.noKitWhy(); }

    public static int listen(Listener l) { return AdsCore.listen(l); }
    public static void forget(int id) { AdsCore.forget(id); }

    /** start the iPhone kit once (MobileAds.initialize, or the first ad if the app never calls it); r runs once it's up */
    public static void start(Runnable r) {
        try {
            RequestConfiguration rc = MobileAds.getRequestConfiguration();
            if (rc != null) {
                AdsCore.child = rc.getTagForChildDirectedTreatment(); AdsCore.underAge = rc.getTagForUnderAgeOfConsent();
                String rt = rc.getMaxAdContentRating(); AdsCore.rating = rt == null ? "" : rt;
            }
        } catch (Throwable t) { /* older kit */ }
        AdsCore.start(r);
    }

    /** the iPhone ad unit for one of the app's Android ad units, or null (then the ad fails to load, as with no fill) */
    public static String unit(String android, int format) { return AdsCore.unit(android, format); }

    // ---- the app's own result objects, made the way its version of the ads kit makes them ----
    public static int androidCode(double iosCode) { return AdsCore.androidCode(iosCode); }
    public static LoadAdError loadError(int code, String msg) {
        try { return new LoadAdError(code, msg, DOMAIN, null, null); }
        catch (Throwable t) {
            for (Constructor<?> k : LoadAdError.class.getDeclaredConstructors()) {
                try {
                    Class<?>[] p = k.getParameterTypes(); Object[] v = new Object[p.length];
                    for (int i = 0; i < p.length; i++) v[i] = p[i] == int.class ? (Object) code : p[i] == String.class ? (i == 1 ? msg : DOMAIN) : null;
                    k.setAccessible(true); return (LoadAdError) k.newInstance(v);
                } catch (Throwable t2) { /* next */ }
            }
            return null;
        }
    }
    public static AdError adError(int code, String msg) {
        try { return new AdError(code, msg, DOMAIN); } catch (Throwable t) { return null; }
    }
    /** AdValue has no public constructor: its own factory (an obfuscated static method taking int, String, long) */
    public static AdValue adValue(int precision, String currency, long micros) {
        try {
            for (Method m : AdValue.class.getDeclaredMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (Modifier.isStatic(m.getModifiers()) && m.getReturnType() == AdValue.class && p.length == 3 && p[0] == int.class && p[1] == String.class && p[2] == long.class) {
                    m.setAccessible(true); return (AdValue) m.invoke(null, precision, currency, micros);
                }
            }
            for (Constructor<?> k : AdValue.class.getDeclaredConstructors()) {
                Class<?>[] p = k.getParameterTypes();
                if (p.length == 3 && p[0] == int.class && p[1] == String.class && p[2] == long.class) { k.setAccessible(true); return (AdValue) k.newInstance(precision, currency, micros); }
            }
        } catch (Throwable t) { /* below */ }
        return null;
    }
    /** iPhone precision (0 unknown, 1 estimated, 2 publisher provided, 3 precise) is Android's numbering too */
    public static void paid(OnPaidEventListener l, String currency, double micros, double precision) {
        if (l == null) return;
        AdValue v = adValue((int) precision, currency == null ? "USD" : currency, (long) micros);
        if (v != null) l.onPaidEvent(v); else flag("paid events can't be passed on (this app's ads kit makes ad values another way)");
    }
    public static RewardItem reward(final String type, final double amount) {
        return new RewardItem() {
            public String getType() { return type == null ? "" : type; }
            public int getAmount() { return (int) Math.round(amount); }
        };
    }

    // ---- AdListener, any version: onAdFailedToLoad(LoadAdError) since 19.4, onAdFailedToLoad(int) before ----
    public static void failed(AdListener l, int code, String msg) {
        if (l == null) return;
        LoadAdError e = loadError(code, msg);
        try { if (e != null) { l.onAdFailedToLoad(e); return; } } catch (AbstractMethodError x) { /* old */ } catch (NoSuchMethodError x) { /* old */ }
        try { Method m = l.getClass().getMethod("onAdFailedToLoad", int.class); m.invoke(l, code); } catch (Throwable t) { /* none */ }
    }
    public static void call(Object l, String name) {
        if (l == null) return;
        try { l.getClass().getMethod(name).invoke(l); }
        catch (NoSuchMethodException e) { /* that version has no such callback */ }
        catch (InvocationTargetException e) { Droid.report("ad callback " + name, e.getCause()); }
        catch (Throwable t) { Droid.report("ad callback " + name, t); }
    }
}
