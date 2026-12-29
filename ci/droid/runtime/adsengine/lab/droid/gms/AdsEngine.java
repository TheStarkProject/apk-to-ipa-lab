package lab.droid.gms;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.net.Uri;
import android.os.*;
import android.view.View;
import android.view.ViewGroup;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.*;
import lab.droid.Droid;

/**
 * Google's ads engine, answered on top of Google's iPhone ads kit (AdsHost).
 *
 * Google's Android ads kit is two halves: the part the app calls (AdView, InterstitialAd.load, AdLoader, NativeAdView...)
 * and the engine that fetches and shows ads. The app's half finds the engine by name only, the class
 * com.google.android.gms.ads.internal.ClientApi, and then talks to it through binder calls with fixed numbers (the same
 * calls work with Play services' own copy of the engine, so they never change). The runtime's ClientApi answers those
 * calls here. Because nothing depends on the app's class names, this works for release builds whose shrinker (R8)
 * renamed and inlined Google's classes, and for any version of the kit. It also serves native ads in every build: the
 * app's NativeAdView registers its own asset views here, and the iPhone kit's native ad is laid over them.
 *
 * Call numbers are Google's (checked against play-services-ads 25.6.0's own stubs). Calls not answered here reply with
 * zeros, as an engine that has nothing to say would, and the run's notes list them once.
 */
public final class AdsEngine {
    private AdsEngine() {}
    static final String C = "com.google.android.gms.ads.internal.client.", F = "com.google.android.gms.ads.internal.formats.client.",
        RW = "com.google.android.gms.ads.internal.rewarded.client.", AO = "com.google.android.gms.ads.internal.appopen.client.";
    static final String AD_LISTENER = C + "IAdListener", LOAD_CB = C + "IAdLoadCallback", FULL_CB = C + "IFullScreenContentCallback",
        PAID = C + "IOnPaidEventListener", INIT_CB = "com.google.android.gms.ads.internal.initialization.IInitializationCallback",
        INSPECTOR_CB = C + "IOnAdInspectorClosedListener", VIDEO_CB = C + "IVideoLifecycleCallbacks",
        NATIVE_LOADED = F + "IOnUnifiedNativeAdLoadedListener", RW_LOAD_CB = RW + "IRewardedAdLoadCallback", RW_CB = RW + "IRewardedAdCallback",
        AO_LOAD_CB = AO + "IAppOpenAdLoadCallback", AO_FULL_CB = AO + "IAppOpenFullScreenContentCallback";

    // ---------------------------------------------------------------- plumbing
    private static final Set<String> noted = new HashSet<String>();
    static void note(String what) { synchronized (noted) { if (!noted.add(what)) return; } Droid.log("droid-ads: engine: " + what); }

    /** one engine object: answers its interface by call number; nothing local is attached, so the app talks to it the
     *  way it talks to Play services' engine (a proxy that sends numbered calls) */
    abstract static class B extends Binder {
        final String desc;
        B(String desc) { super(desc); this.desc = desc; }
        abstract boolean call(int code, Parcel in, Parcel out) throws Exception;
        @Override protected boolean onTransact(int code, Parcel in, Parcel out, int flags) throws RemoteException {
            if (code == INTERFACE_TRANSACTION || code == PING_TRANSACTION || code > 0xFFFFFF) return super.onTransact(code, in, out, flags);
            try { in.enforceInterface(desc); } catch (Throwable t) { /* our own descriptor; nothing to check */ }
            boolean done;
            try { done = call(code, in, out); }
            catch (Throwable t) { Droid.report("ads engine " + desc.substring(desc.lastIndexOf('.') + 1) + " call " + code, t); done = false; if (out != null) { out.setDataPosition(0); out.setDataSize(0); } }
            if (!done) {
                note(desc.substring(desc.lastIndexOf('.') + 1) + " call " + code + " isn't needed on iPhone (answered with nothing)");
                if (out != null) { out.writeNoException(); for (int i = 0; i < 4; i++) out.writeInt(0); }
            }
            return true;
        }
    }
    static void ok(Parcel out) { out.writeNoException(); }
    static void ok(Parcel out, int v) { out.writeNoException(); out.writeInt(v); }
    static void ok(Parcel out, boolean v) { ok(out, v ? 1 : 0); }
    static void ok(Parcel out, long v) { out.writeNoException(); out.writeLong(v); }
    static void ok(Parcel out, float v) { out.writeNoException(); out.writeFloat(v); }
    static void ok(Parcel out, double v) { out.writeNoException(); out.writeDouble(v); }
    static void ok(Parcel out, String v) { out.writeNoException(); out.writeString(v); }
    static void ok(Parcel out, IBinder v) { out.writeNoException(); out.writeStrongBinder(v); }
    static void none(Parcel out) { out.writeNoException(); out.writeInt(0); }   // a null Parcelable (or null binder)

    interface Args { void write(Parcel p); }
    /** call the app's callback object (one of Google's stubs in the app): its numbered call, as the engine would */
    static void send(IBinder cb, String desc, int code, Args a) {
        if (cb == null) return;
        Parcel d = Parcel.obtain(), r = Parcel.obtain();
        try {
            d.writeInterfaceToken(desc);
            if (a != null) a.write(d);
            cb.transact(code, d, r, 0);
            r.readException();
        } catch (Throwable t) { Droid.report("ad callback " + desc.substring(desc.lastIndexOf('.') + 1) + " " + code, t); }
        finally { d.recycle(); r.recycle(); }
    }
    static void send(IBinder cb, String desc, int code) { send(cb, desc, code, null); }

    /** Google's AdErrorParcel: 1 code, 2 message, 3 domain (written as a typed Parcelable) */
    static Args error(final int code, final String msg) {
        return new Args() { public void write(Parcel p) { p.writeInt(1); new SafeParcel.W(p).i(1, code).s(2, msg == null ? "" : msg).s(3, AdsCore.DOMAIN).end(); } };
    }
    static Args loadFailed(String text, double iosCode) { return error(AdsCore.androidCode(iosCode), text == null ? "No ad" : text); }
    /** Google's AdValueParcel: 1 ad type, 2 precision, 3 currency, 4 micros */
    static Args value(final String currency, final double micros, final double precision) {
        return new Args() { public void write(Parcel p) { p.writeInt(1); new SafeParcel.W(p).i(1, 0).i(2, (int) precision).s(3, currency == null ? "USD" : currency).l(4, (long) micros).end(); } };
    }
    static IBinder listener(Parcel in) { return in.readStrongBinder(); }

    // ---- IObjectWrapper: what the app wraps, unwrapped; what we hand back, in a wrapper the app's ObjectWrapper reads ----
    private static volatile Class<?> appWrapper;
    /** the object inside the app's ObjectWrapper (one field, whatever the shrinker called it) */
    static Object unwrap(IBinder b) {
        if (b == null) return null;
        if (b instanceof Wrap) return ((Wrap) b).o;
        Field one = null; int n = 0;
        for (Field f : b.getClass().getDeclaredFields()) if (!f.isSynthetic() && !Modifier.isStatic(f.getModifiers())) { n++; one = f; }
        if (n != 1) { note("can't unwrap " + b.getClass().getName()); return null; }
        if (appWrapper == null) appWrapper = b.getClass();
        try { one.setAccessible(true); return one.get(b); } catch (Exception e) { note("unwrap failed: " + e); return null; }
    }
    /** our side of IObjectWrapper: one private field, which is how the app's ObjectWrapper.unwrap reads a wrapper it didn't make */
    static final class Wrap extends Binder {
        private final Object o;
        Wrap(Object o) { super("com.google.android.gms.dynamic.IObjectWrapper"); this.o = o; }
    }
    static IBinder wrap(Object o) {
        if (o == null) return null;
        Class<?> k = appWrapper;   // the app's own wrapper class when we've seen one: its unwrap reads that directly
        if (k != null) {
            try { for (java.lang.reflect.Constructor<?> c : k.getDeclaredConstructors()) {
                Class<?>[] p = c.getParameterTypes();
                if (p.length == 1 && p[0] == Object.class) { c.setAccessible(true); return (IBinder) c.newInstance(o); }
            } } catch (Throwable t) { /* ours below */ }
        }
        return new Wrap(o);
    }
    static Context context(Parcel in) { Object o = unwrap(in.readStrongBinder()); return o instanceof Context ? (Context) o : null; }

    /** Google's AdRequestParcel: only the settings the iPhone kit takes at start (7 child-directed, 20 under age, 21 rating) */
    static void request(Parcel in) {
        SafeParcel.R r; int at = in.dataPosition();
        try { r = SafeParcel.readIn(in); } catch (Throwable t) { note("couldn't read an ad request at " + at + ": " + t); return; }
        if (r == null || AdsCore.ready()) return;
        if (r.has(7) && AdsCore.child < 0) AdsCore.child = r.i(7, -1);
        if (r.has(20) && AdsCore.underAge < 0) AdsCore.underAge = r.i(20, -1);
        String rt = r.s(21); if (rt != null && rt.length() > 0 && (AdsCore.rating == null || AdsCore.rating.length() == 0)) AdsCore.rating = rt;
    }

    /** a small IResponseInfo: 1 adapter class, 2 response id, 3 adapter responses, 4 loaded adapter, 5 extras, 6 ad source */
    static final class Response extends B {
        volatile String id;
        Response() { super(C + "IResponseInfo"); }
        boolean call(int code, Parcel in, Parcel out) {
            switch (code) {
                case 1: ok(out, "com.google.ads.mediation.admob.AdMobAdapter"); return true;
                case 2: ok(out, id); return true;
                case 3: out.writeNoException(); out.writeInt(0); return true;   // an empty list
                case 4: case 5: none(out); return true;
                case 6: ok(out, "AdMob Network"); return true;
            }
            return false;
        }
    }

    // ---------------------------------------------------------------- IClientApi
    /** com.google.android.gms.ads.internal.client.IClientApi, called by the runtime's ClientApi */
    public static boolean clientApi(int code, Parcel in, Parcel out) {
        switch (code) {
            case 1: case 2: case 13: {   // banner, interstitial, app open ad managers (context, AdSizeParcel, unit, adapters, version)
                Context c = context(in);
                SafeParcel.R size = null; try { size = SafeParcel.readIn(in); } catch (Throwable t) { /* none */ }
                String unit = in.readString();
                // the AdSizeParcel's format names the kind ("interstitial_mb", "app_open"/"app_open_ad", else a banner size);
                // the call number is the fallback (1 banner, 2 interstitial, 13 app open)
                String f = size == null ? null : size.s(2);
                int kind = f != null && f.startsWith("interstitial") ? Manager.INTERSTITIAL : f != null && f.startsWith("app_open") ? Manager.APP_OPEN
                         : f != null && f.length() > 0 ? Manager.BANNER : code == 2 ? Manager.INTERSTITIAL : code == 13 ? Manager.APP_OPEN : Manager.BANNER;
                ok(out, new Manager(kind, c, size, unit));
                return true;
            }
            case 3: { Context c = context(in); String unit = in.readString(); ok(out, new LoaderBuilder(c, unit)); return true; }   // AdLoader
            case 5: {   // the delegate of a NativeAdView (the ad view, its overlay frame)
                Object v = unwrap(in.readStrongBinder()), o = unwrap(in.readStrongBinder());
                ok(out, v instanceof View ? new NativeViewDelegate((View) v, o instanceof View ? (View) o : null) : null);
                return true;
            }
            case 9: ok(out, Settings.get()); return true;   // MobileAds settings (context, version)
            case 12: { Context c = context(in); String unit = in.readString(); ok(out, new Rewarded(c, unit)); return true; }
            default:
                note("ClientApi call " + code + " (an ad format the iPhone kit doesn't have here) answered with nothing");
                ok(out, (IBinder) null); return true;
        }
    }

    // ---------------------------------------------------------------- MobileAds settings
    static final class Settings extends B {
        private static Settings one;
        static synchronized Settings get() { if (one == null) one = new Settings(); return one; }
        private final List<IBinder> waiting = new ArrayList<IBinder>();
        private float volume = 1; private boolean muted;
        Settings() { super(C + "IMobileAdsSettingManager"); }
        boolean call(int code, Parcel in, Parcel out) {
            switch (code) {
                case 1: ok(out); begin(); return true;                                               // initialize
                case 2: { volume = in.readFloat(); AdsHost h = AdsCore.host(); if (h != null) h.volume(volume, -1); ok(out); return true; }
                case 4: { muted = in.readInt() != 0; AdsHost h = AdsCore.host(); if (h != null) h.volume(-1, muted ? 1 : 0); ok(out); return true; }
                case 7: ok(out, volume); return true;
                case 8: ok(out, muted); return true;
                case 9: ok(out, "afma-sdk-i-ios"); return true;
                case 10: AdsCore.flag("mediation adapters (" + in.readString() + ") don't run on iPhone: only Google's own ads show"); ok(out); return true;
                case 12: { final IBinder cb = in.readStrongBinder(); ok(out); synchronized (this) { waiting.add(cb); } begin(); return true; }   // add an initialization callback
                case 13: out.writeNoException(); statuses(out); return true;                          // adapter statuses
                case 14: {                                                                            // RequestConfigurationParcel: 1 child, 2 under age
                    SafeParcel.R r = SafeParcel.readIn(in);
                    if (r != null) { AdsCore.child = r.i(1, -1); AdsCore.underAge = r.i(2, -1); }
                    ok(out); return true;
                }
                case 16: {                                                                            // ad inspector
                    final IBinder cb = in.readStrongBinder(); ok(out);
                    final AdsHost h = AdsCore.host();
                    if (h == null) { send(cb, INSPECTOR_CB, 1, error(0, AdsCore.noKitWhy())); return true; }
                    final int[] id = { 0 };
                    AdsCore.listenAt(0, new AdsCore.Listener() { public void event(int what, String text, double a, double b) {
                        if (what == 4) send(cb, INSPECTOR_CB, 1, text == null ? new Args() { public void write(Parcel p) { p.writeInt(0); } } : error(0, text));
                    } });
                    h.inspector(); return true;
                }
                case 3: case 5: case 6: case 11: case 15: case 17: case 18: case 19: in.setDataPosition(in.dataSize()); ok(out); return true;
            }
            return false;
        }
        void begin() {
            AdsCore.start(new Runnable() { public void run() {
                IBinder[] cbs; synchronized (Settings.this) { cbs = waiting.toArray(new IBinder[0]); waiting.clear(); }
                for (IBinder cb : cbs) send(cb, INIT_CB, 1, new Args() { public void write(Parcel p) { statuses(p); } });
            } });
        }
        /** a typed list of Google's AdapterStatusParcel: 1 class, 2 ready, 3 latency, 4 description */
        static void statuses(Parcel p) {
            p.writeInt(1); p.writeInt(1);
            new SafeParcel.W(p).s(1, "com.google.android.gms.ads.MobileAds").b(2, AdsCore.host() != null).i(3, 0).s(4, AdsCore.host() != null ? "Google's iPhone ads kit" : AdsCore.noKitWhy()).end();
        }
    }

    // ---------------------------------------------------------------- IAdManager: banner, interstitial, app open
    /** the view Google's engine hands a banner ad view: the iPhone kit's banner goes inside it */
    static final class BannerView extends ViewGroup {
        float wDp, hDp;
        BannerView(Context c) { super(c); setWillNotDraw(true); }
        @Override protected void onMeasure(int ws, int hs) {
            float d = getResources().getDisplayMetrics().density;
            setMeasuredDimension(resolveSize(Math.round(wDp * d), ws), resolveSize(Math.round(hDp * d), hs));
        }
        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) { if (changed && owner != null) owner.placed(); }
        Manager owner;
    }

    static final class Manager extends B implements AdsCore.Listener {
        static final int BANNER = 0, INTERSTITIAL = 1, APP_OPEN = 2;
        final int kind, id; final Context ctx; final String unit;
        SafeParcel.R size; BannerView view;
        IBinder adListener, loadCb, fullCb, paid, appOpenCb, appOpenFull;
        boolean loaded, loading; long placement; final Response info = new Response();
        AppOpen appOpen;
        Manager(int kind, Context ctx, SafeParcel.R size, String unit) {
            super(C + "IAdManager");
            this.kind = kind; this.ctx = ctx; this.size = size; this.unit = unit;
            id = AdsCore.listen(this);
            if (kind == BANNER && ctx != null) { view = new BannerView(ctx); view.owner = this; sizeView(); }
        }
        int format() { return kind == BANNER ? AdsCore.BANNER : kind == INTERSTITIAL ? AdsCore.INTERSTITIAL : AdsCore.APP_OPEN; }
        void sizeView() {
            if (view == null) return;
            float[] wh = dp(); view.wDp = wh[0]; view.hDp = wh[1]; view.requestLayout();
        }
        /** the banner's size in dp: AdSizeParcel's own (2 format, 3 height, 6 width, 9 fluid, 5 auto height, 12 full width) */
        float[] dp() {
            float sw = 320;
            try { android.util.DisplayMetrics m = ctx.getResources().getDisplayMetrics(); sw = m.widthPixels / m.density; } catch (Throwable t) { /* 320 */ }
            int w = size == null ? 320 : size.i(6, 320), h = size == null ? 50 : size.i(3, 50);
            boolean full = size != null && (size.b(12, false) || w < 0);
            float W = full || w <= 0 ? sw : w, H = h > 0 ? h : 50;
            return new float[] { W, H };
        }
        int bannerKind() {
            if (size == null) return 0;
            if (size.b(9, false)) return 3;
            if (size.b(16, false)) return 2;
            if (size.b(15, false)) return 1;
            return 0;
        }
        void placed() { AdsHost h = AdsCore.host(); if (h != null && loaded) h.place(id); }

        boolean call(int code, Parcel in, Parcel out) {
            switch (code) {
                case 1: ok(out, view == null ? null : wrap(view)); return true;                       // getView
                case 2: free(); ok(out); return true;                                                 // destroy
                case 3: ok(out, loaded); return true;                                                 // isReady
                case 4: request(in); ok(out, true); load(); return true;                              // loadAd
                case 5: case 6: ok(out); return true;                                                 // pause, resume
                case 7: adListener = listener(in); ok(out); return true;
                case 12: none(out); return true;                                                      // getAdSize: the app keeps its own
                case 13: { try { size = SafeParcel.readIn(in); } catch (Throwable t) { /* keep */ } sizeView(); ok(out); return true; }
                case 18: case 35: ok(out, (String) null); return true;                                // mediation adapter names
                case 23: ok(out, loading); return true;                                               // isLoading
                case 26: ok(out, (IBinder) null); return true;                                        // video controller: none for these
                case 31: ok(out, unit); return true;                                                  // ad unit id
                case 40: appOpenCb = listener(in); ok(out); return true;                              // app open load callback
                case 41: ok(out, info); return true;                                                  // response info
                case 42: paid = listener(in); ok(out); return true;
                case 43: request(in); loadCb = listener(in); ok(out); load();                        // loadAd with a callback
                    if (loadCb == null) note("IAdManager loadAd came with no load callback (request read to " + in.dataPosition() + " of " + in.dataSize() + ", kind " + kind + " " + unit + ")");
                    return true;
                case 44: unwrap(in.readStrongBinder()); ok(out); show(); return true;                 // show (activity)
                case 45: fullCb = listener(in); ok(out); return true;
                case 9: ok(out); show(); return true;                                                 // show (old)
                case 47: ok(out, placement); return true;
                case 48: placement = in.readLong(); ok(out); return true;
                case 8: case 10: case 11: case 14: case 15: case 19: case 20: case 21: case 22: case 24: case 25: case 29: case 30: case 34:
                case 36: case 38: case 39:
                    in.setDataPosition(in.dataSize()); ok(out); return true;                          // listeners and settings the iPhone kit has no use for
            }
            return false;
        }
        void load() {
            loading = true;
            AdsCore.start(new Runnable() { public void run() {
                AdsHost h = AdsCore.host();
                String ios = AdsCore.unit(unit, format());
                if (h == null || ios == null) { loading = false; failed(h == null ? AdsCore.noKitWhy() : "No iPhone ad unit for " + unit, 1); return; }
                if (kind == BANNER) {
                    float[] wh = dp(); int k = bannerKind();
                    if (k == 1 && ios.equals(AdsCore.IOS_TEST[0])) ios = AdsCore.IOS_TEST_ADAPTIVE_BANNER;
                    Droid.log("droid-ads: engine banner " + unit + " -> " + ios + " (" + wh[0] + "x" + wh[1] + ", kind " + k + ")");
                    h.banner(view, id, ios, k, wh[0], wh[1]);
                } else {
                    Droid.log("droid-ads: engine " + (kind == INTERSTITIAL ? "interstitial " : "app open ") + unit + " -> " + ios);
                    h.load(id, kind == INTERSTITIAL ? 0 : 3, ios);
                }
            } });
        }
        void show() { AdsHost h = AdsCore.host(); if (h != null && loaded) h.show(id); else fullFailed("The ad isn't ready to be shown"); }
        void free() { AdsHost h = AdsCore.host(); if (h != null) h.free(id); AdsCore.forget(id); }
        void failed(String text, double iosCode) {
            Droid.log("droid-ads: engine ad failed: " + text);
            send(adListener, AD_LISTENER, 8, loadFailed(text, iosCode));
            send(loadCb, LOAD_CB, 2, loadFailed(text, iosCode));
            send(appOpenCb, AO_LOAD_CB, 3, loadFailed(text, iosCode));
        }
        void fullFailed(String text) {
            send(fullCb, FULL_CB, 1, error(0, text));
            send(appOpenFull, AO_FULL_CB, 3, error(0, text));
        }
        public void event(int what, String text, double a, double b) {
            switch (what) {
                case 10:
                    loading = false; loaded = true; info.id = text;
                    if (adListener == null && loadCb == null && appOpenCb == null) note("an ad loaded with nobody in the app to tell");
                    if (view != null) { if (a > 0) view.wDp = (float) a; if (b > 0) view.hDp = (float) b; view.requestLayout(); }
                    send(adListener, AD_LISTENER, 4);
                    send(loadCb, LOAD_CB, 1);
                    if (appOpenCb != null) { if (appOpen == null) appOpen = new AppOpen(this); final AppOpen ao = appOpen;
                        send(appOpenCb, AO_LOAD_CB, 1, new Args() { public void write(Parcel p) { p.writeStrongBinder(ao); } }); }
                    break;
                case 11: loading = false; failed(text, a); break;
                case 12: send(adListener, AD_LISTENER, 7); send(fullCb, FULL_CB, 4); send(appOpenFull, AO_FULL_CB, 4); break;
                case 13: send(adListener, AD_LISTENER, 6); send(fullCb, FULL_CB, 5); send(appOpenFull, AO_FULL_CB, 5); break;
                case 14: send(adListener, AD_LISTENER, 5); send(fullCb, FULL_CB, 2); send(appOpenFull, AO_FULL_CB, 1); break;
                case 15: loaded = kind == BANNER; send(adListener, AD_LISTENER, 1); send(fullCb, FULL_CB, 3); send(appOpenFull, AO_FULL_CB, 2); break;
                case 16: send(fullCb, FULL_CB, 1, error((int) a, text)); send(appOpenFull, AO_FULL_CB, 3, error((int) a, text)); break;
                case 18: send(paid, PAID, 1, value(text, a, b)); break;
            }
        }
    }

    /** IAppOpenAd: what the app's AppOpenAd holds once loaded */
    static final class AppOpen extends B {
        final Manager m;
        AppOpen(Manager m) { super(AO + "IAppOpenAd"); this.m = m; }
        boolean call(int code, Parcel in, Parcel out) {
            switch (code) {
                case 2: ok(out, (IBinder) null); return true;
                case 3: in.readStrongBinder(); ok(out); return true;
                case 4: unwrap(in.readStrongBinder()); m.appOpenFull = in.readStrongBinder(); ok(out); m.show(); return true;   // show (activity, callback)
                case 5: ok(out, m.info); return true;
                case 6: in.readInt(); ok(out); return true;
                case 7: m.paid = in.readStrongBinder(); ok(out); return true;
                case 8: ok(out, m.unit); return true;
                case 9: ok(out, m.placement); return true;
                case 10: m.placement = in.readLong(); ok(out); return true;
            }
            return false;
        }
    }

    // ---------------------------------------------------------------- IRewardedAd: rewarded and rewarded interstitial
    static final class RewardItem extends B {
        final String type; final int amount;
        RewardItem(String type, double amount) { super(RW + "IRewardItem"); this.type = type == null ? "" : type; this.amount = (int) Math.round(amount); }
        boolean call(int code, Parcel in, Parcel out) {
            if (code == 1) { ok(out, type); return true; }
            if (code == 2) { ok(out, amount); return true; }
            return false;
        }
    }
    static final class Rewarded extends B implements AdsCore.Listener {
        final Context ctx; final String unit; final int id;
        IBinder loadCb, cb, paid; boolean loaded, interstitial; long placement; RewardItem reward = new RewardItem("", 0);
        final Response info = new Response();
        Rewarded(Context ctx, String unit) { super(RW + "IRewardedAd"); this.ctx = ctx; this.unit = unit; id = AdsCore.listen(this); }
        boolean call(int code, Parcel in, Parcel out) {
            switch (code) {
                case 1: case 14: request(in); loadCb = in.readStrongBinder(); ok(out); load(code == 14); return true;   // load, load as rewarded interstitial
                case 2: cb = in.readStrongBinder(); ok(out); return true;                                // the show callback
                case 3: ok(out, loaded); return true;
                case 4: case 16: ok(out, code == 16 ? unit : null); return true;
                case 5: unwrap(in.readStrongBinder()); ok(out); show(); return true;                     // show (activity)
                case 10: unwrap(in.readStrongBinder()); in.readInt(); ok(out); show(); return true;      // show (activity, immersive)
                case 9: none(out); return true;                                                          // ad metadata
                case 11: ok(out, reward); return true;
                case 12: ok(out, info); return true;
                case 13: paid = in.readStrongBinder(); ok(out); return true;
                case 17: ok(out, placement); return true;
                case 18: placement = in.readLong(); ok(out); return true;
                case 6: case 7: case 8: case 15: in.setDataPosition(in.dataSize()); ok(out); return true;
            }
            return false;
        }
        void load(final boolean asInterstitial) {
            interstitial = asInterstitial;
            AdsCore.start(new Runnable() { public void run() {
                AdsHost h = AdsCore.host();
                int f = asInterstitial ? AdsCore.REWARDED_INTERSTITIAL : AdsCore.REWARDED;
                String ios = AdsCore.unit(unit, f);
                if (h == null || ios == null) { send(loadCb, RW_LOAD_CB, 3, loadFailed(h == null ? AdsCore.noKitWhy() : "No iPhone ad unit for " + unit, 1)); return; }
                Droid.log("droid-ads: engine " + AdsCore.FORMAT[f] + " " + unit + " -> " + ios);
                h.load(id, asInterstitial ? 2 : 1, ios);
            } });
        }
        void show() {
            AdsHost h = AdsCore.host();
            if (h != null && loaded) h.show(id); else send(cb, RW_CB, 5, error(0, "The ad isn't ready to be shown"));
        }
        public void event(int what, String text, double a, double b) {
            switch (what) {
                case 10: loaded = true; reward = new RewardItem(text, a); send(loadCb, RW_LOAD_CB, 1); break;
                case 11: send(loadCb, RW_LOAD_CB, 3, loadFailed(text, a)); break;
                case 12: send(cb, RW_CB, 6); break;
                case 13: send(cb, RW_CB, 7); break;
                case 14: send(cb, RW_CB, 1); break;
                case 15: loaded = false; send(cb, RW_CB, 2); break;
                case 16: send(cb, RW_CB, 5, error((int) a, text)); break;
                case 17: { final RewardItem r = new RewardItem(text, a); send(cb, RW_CB, 3, new Args() { public void write(Parcel p) { p.writeStrongBinder(r); } }); break; }
                case 18: send(paid, PAID, 1, value(text, a, b)); break;
            }
        }
    }

    // ---------------------------------------------------------------- native ads: AdLoader
    static final class LoaderBuilder extends B {
        final Context ctx; final String unit;
        IBinder adListener, nativeListener;
        int aspect = -1, adChoices = -1; boolean startMuted = true, customControls, clickToExpand, multiple;
        LoaderBuilder(Context ctx, String unit) { super(C + "IAdLoaderBuilder"); this.ctx = ctx; this.unit = unit; }
        boolean call(int code, Parcel in, Parcel out) {
            switch (code) {
                case 1: ok(out, new Loader(this)); return true;                                         // build
                case 2: adListener = in.readStrongBinder(); ok(out); return true;
                case 10: nativeListener = in.readStrongBinder(); ok(out); return true;                  // forNativeAd
                case 6: {                                                                                // NativeAdOptionsParcel
                    SafeParcel.R r = SafeParcel.readIn(in);
                    if (r != null) {
                        multiple = r.b(4, false); adChoices = r.i(5, -1); aspect = r.has(8) ? r.i(8, -1) : -1;
                        SafeParcel.R v = r.obj(6);
                        if (v != null) { startMuted = v.b(2, true); customControls = v.b(3, false); clickToExpand = v.b(4, false); }
                    }
                    ok(out); return true;
                }
                case 5: AdsCore.flag("custom native ad formats (Ad Manager) aren't swapped to the iPhone kit: they never load"); in.setDataPosition(in.dataSize()); ok(out); return true;
                case 8: AdsCore.flag("banners through AdLoader (Ad Manager) aren't swapped to the iPhone kit: they never load"); in.setDataPosition(in.dataSize()); ok(out); return true;
                case 3: case 4: case 7: case 9: case 13: case 14: case 15: in.setDataPosition(in.dataSize()); ok(out); return true;
            }
            return false;
        }
    }
    static final class Loader extends B implements AdsCore.Listener {
        final LoaderBuilder b; int id; boolean loading;
        Loader(LoaderBuilder b) { super(C + "IAdLoader"); this.b = b; }
        boolean call(int code, Parcel in, Parcel out) {
            switch (code) {
                case 1: request(in); ok(out); load(1); return true;
                case 5: { request(in); int n = in.readInt(); ok(out); load(Math.max(1, Math.min(5, n))); return true; }
                case 3: ok(out, loading); return true;
                case 2: case 4: ok(out, (String) null); return true;
            }
            return false;
        }
        void load(final int count) {
            if (b.nativeListener == null) { send(b.adListener, AD_LISTENER, 8, error(3, "This app's ad loader asks for no ad format the iPhone kit has here")); return; }
            loading = true;
            if (id == 0) id = AdsCore.listen(this);
            AdsCore.start(new Runnable() { public void run() {
                AdsHost h = AdsCore.host();
                String ios = AdsCore.unit(b.unit, AdsCore.NATIVE);
                if (h == null || ios == null) { loading = false; send(b.adListener, AD_LISTENER, 8, loadFailed(h == null ? AdsCore.noKitWhy() : "No iPhone ad unit for " + b.unit, 1)); return; }
                Droid.log("droid-ads: engine native " + b.unit + " -> " + ios + " (" + count + ")");
                h.nativeLoad(id, ios, count, b.aspect, b.adChoices, b.startMuted, b.customControls, b.clickToExpand, b.multiple);
            } });
        }
        public void event(int what, String text, double a, double x) {
            switch (what) {
                case 20: {
                    final NativeAd ad = new NativeAd((int) a, b);
                    Droid.log("droid-ads: native ad loaded: " + ad.text(0));
                    send(b.nativeListener, NATIVE_LOADED, 1, new Args() { public void write(Parcel p) { p.writeStrongBinder(ad); } });
                    break;
                }
                case 21: loading = false; break;
                case 11: loading = false; Droid.log("droid-ads: native ad failed: " + text); send(b.adListener, AD_LISTENER, 8, loadFailed(text, a)); break;
            }
        }
    }

    /** IUnifiedNativeAd: one loaded native ad, its assets read from the iPhone kit's ad */
    static final class NativeAd extends B implements AdsCore.Listener {
        final int key; final LoaderBuilder b;
        IBinder paid, videoCbs; long placement; boolean freed;
        final Response info = new Response(); final Video video; final Media media;
        private Image icon; private List<IBinder> images;
        NativeAd(int key, LoaderBuilder b) {
            super(F + "IUnifiedNativeAd"); this.key = key; this.b = b;
            AdsCore.listenAt(key, this);
            info.id = text(6); video = new Video(this); media = new Media(this);
        }
        String text(int what) { AdsHost h = AdsCore.host(); return h == null ? null : h.nativeText(key, what); }
        double num(int what) { AdsHost h = AdsCore.host(); return h == null ? 0 : h.nativeNum(key, what); }
        Image icon() { if (icon == null && num(6) > 0) icon = new Image(this, -1); return icon; }
        List<IBinder> images() {
            if (images == null) { images = new ArrayList<IBinder>(); int n = (int) num(5); for (int i = 0; i < n; i++) images.add(new Image(this, i)); }
            return images;
        }
        boolean call(int code, Parcel in, Parcel out) {
            switch (code) {
                case 2: ok(out, text(0)); return true;                                               // headline
                case 3: out.writeNoException(); out.writeList(images()); return true;                // images
                case 4: ok(out, text(1)); return true;                                               // body
                case 5: ok(out, icon()); return true;                                                // icon
                case 6: ok(out, text(2)); return true;                                               // call to action
                case 7: ok(out, text(3)); return true;                                               // advertiser
                case 8: ok(out, num(0)); return true;                                                // star rating
                case 9: ok(out, text(4)); return true;                                               // store
                case 10: ok(out, text(5)); return true;                                              // price
                case 11: ok(out, video); return true;                                                // video controller
                case 12: ok(out, (String) null); return true;                                        // mediation adapter
                case 13: free(); ok(out); return true;                                               // destroy
                case 14: ok(out, (IBinder) null); return true;                                       // attribution info
                case 15: case 17: in.setDataPosition(in.dataSize()); ok(out); return true;           // performClick, reportTouchEvent: the iPhone kit takes its own taps
                case 16: in.setDataPosition(in.dataSize()); ok(out, false); return true;             // recordImpression: the iPhone kit records them itself
                case 18: ok(out, wrap(this)); return true;                                           // the ad, for NativeAdView.setNativeAd
                case 19: ok(out, (IBinder) null); return true;
                case 20: none(out); return true;                                                     // extras
                case 21: in.readStrongBinder(); ok(out); return true;
                case 22: case 27: case 28: ok(out); return true;
                case 23: out.writeNoException(); out.writeList(new ArrayList<Object>()); return true; // mute reasons
                case 24: case 30: ok(out, false); return true;
                case 25: case 26: in.readStrongBinder(); ok(out); return true;
                case 29: ok(out, media); return true;                                                // media content
                case 31: ok(out, info); return true;
                case 32: paid = in.readStrongBinder(); ok(out); return true;
                case 33: in.setDataPosition(in.dataSize()); ok(out); return true;
                case 34: ok(out, placement); return true;
                case 35: placement = in.readLong(); ok(out); return true;
            }
            return false;
        }
        void free() { if (freed) return; freed = true; AdsHost h = AdsCore.host(); if (h != null) h.nativeFree(key); AdsCore.forget(key); }
        public void event(int what, String text, double a, double x) {
            switch (what) {
                case 12: send(b.adListener, AD_LISTENER, 7); break;
                case 13: send(b.adListener, AD_LISTENER, 6); break;
                case 14: send(b.adListener, AD_LISTENER, 5); break;
                case 15: send(b.adListener, AD_LISTENER, 1); break;
                case 18: send(paid, PAID, 1, value(text, a, x)); break;
                case 26: send(videoCbs, VIDEO_CB, 1); break;
                case 22: send(videoCbs, VIDEO_CB, 2); break;
                case 23: send(videoCbs, VIDEO_CB, 3); break;
                case 24: send(videoCbs, VIDEO_CB, 4); break;
                case 25: { final boolean m = a != 0; send(videoCbs, VIDEO_CB, 5, new Args() { public void write(Parcel p) { p.writeInt(m ? 1 : 0); } }); break; }
            }
        }
    }

    /** INativeAdImage: 1 drawable, 2 web address, 3 scale, 4 width, 5 height */
    static final class Image extends B {
        final NativeAd ad; final int which; private BitmapDrawable drawable; private boolean tried;
        Image(NativeAd ad, int which) { super(F + "INativeAdImage"); this.ad = ad; this.which = which; }
        BitmapDrawable drawable() {
            if (!tried) {
                tried = true;
                AdsHost h = AdsCore.host(); byte[] png = h == null ? null : h.nativeImage(ad.key, which);
                if (png != null) try {
                    Bitmap bmp = BitmapFactory.decodeByteArray(png, 0, png.length);
                    if (bmp != null) drawable = ad.b.ctx != null ? new BitmapDrawable(ad.b.ctx.getResources(), bmp) : new BitmapDrawable(bmp);
                } catch (Throwable t) { Droid.report("native ad image", t); }
            }
            return drawable;
        }
        boolean call(int code, Parcel in, Parcel out) {
            switch (code) {
                case 1: ok(out, wrap(drawable())); return true;
                case 2: { String u = ad.text(100 + which); out.writeNoException(); if (u == null) out.writeInt(0); else { out.writeInt(1); Uri.parse(u).writeToParcel(out, 0); } return true; }
                case 3: { double s = ad.num(100 + which); ok(out, s > 0 ? s : 1.0); return true; }
                case 4: ok(out, (int) ad.num(200 + which)); return true;
                case 5: ok(out, (int) ad.num(300 + which)); return true;
                case 6: out.writeNoException(); out.writeMap(null); return true;
            }
            return false;
        }
    }

    /** IMediaContent: 2 aspect ratio, 3 set main image, 4 main image, 5 length, 6 position, 7 video controller, 8 has video */
    static final class Media extends B {
        final NativeAd ad; private Object mainImage; private boolean set;
        Media(NativeAd ad) { super(F + "IMediaContent"); this.ad = ad; }
        boolean call(int code, Parcel in, Parcel out) {
            switch (code) {
                case 2: ok(out, (float) ad.num(1)); return true;
                case 3: mainImage = unwrap(in.readStrongBinder()); set = true; ok(out); return true;
                case 4: { Object d = set ? mainImage : new Image(ad, -2).drawable(); ok(out, wrap(d)); return true; }
                case 5: ok(out, (float) ad.num(3)); return true;
                case 6: ok(out, (float) ad.num(4)); return true;
                case 7: ok(out, ad.num(2) > 0 ? ad.video : null); return true;
                case 8: ok(out, ad.num(2) > 0); return true;
                case 9: in.readStrongBinder(); ok(out); return true;
                case 10: ok(out, true); return true;
            }
            return false;
        }
    }

    /** IVideoController of a native ad's video */
    static final class Video extends B {
        final NativeAd ad;
        Video(NativeAd ad) { super(C + "IVideoController"); this.ad = ad; }
        void op(int op) { AdsHost h = AdsCore.host(); if (h != null) h.nativeVideo(ad.key, op); }
        boolean call(int code, Parcel in, Parcel out) {
            switch (code) {
                case 1: op(0); ok(out); return true;                                     // play
                case 2: op(1); ok(out); return true;                                     // pause
                case 3: op(in.readInt() != 0 ? 3 : 4); ok(out); return true;             // mute
                case 4: ok(out, ad.num(8) > 0); return true;                             // is muted
                case 5: ok(out, (int) ad.num(7)); return true;                           // playback state
                case 6: case 9: ok(out, (float) ad.num(1)); return true;
                case 7: ok(out, (float) ad.num(3)); return true;
                case 8: ad.videoCbs = in.readStrongBinder(); ok(out); return true;
                case 10: ok(out, ad.b.customControls); return true;
                case 11: ok(out, ad.videoCbs); return true;
                case 12: ok(out, ad.b.clickToExpand); return true;
                case 13: op(2); ok(out); return true;                                    // stop
            }
            return false;
        }
    }

    /**
     * INativeAdViewDelegate: the app's NativeAdView. It names its asset views (Google's numbers: 3001 headline, 3002 call
     * to action, 3003 icon, 3004 body, 3005 advertiser, 3006 store, 3007 price, 3008 image, 3009 star rating, 3010 media,
     * 3011 AdChoices) and then the ad; the iPhone kit's native ad view is laid over the app's own, with its taps, its
     * impression counting, its media and its AdChoices mark where the app's views are.
     */
    static final class NativeViewDelegate extends B implements View.OnLayoutChangeListener {
        static final String[] ASSETS = { "3001", "3002", "3003", "3004", "3005", "3006", "3007", "3008", "3009", "3010", "3011" };
        final View adView, overlay; final Map<String, View> assets = new HashMap<String, View>();
        NativeAd ad; boolean listening;
        NativeViewDelegate(View adView, View overlay) { super(F + "INativeAdViewDelegate"); this.adView = adView; this.overlay = overlay != null ? overlay : adView; }
        boolean call(int code, Parcel in, Parcel out) {
            switch (code) {
                case 1: { String name = in.readString(); Object v = unwrap(in.readStrongBinder()); if (v instanceof View) assets.put(name, (View) v); else assets.remove(name); ok(out); show(); return true; }
                case 2: { String name = in.readString(); ok(out, assets.get(name) == null ? null : wrap(assets.get(name))); return true; }
                case 3: { Object a = unwrap(in.readStrongBinder()); ok(out); if (a instanceof NativeAd) { ad = (NativeAd) a; show(); } return true; }
                case 4: ok(out); ad = null; return true;                                   // destroy (the ad itself stays the app's to destroy)
                case 5: unwrap(in.readStrongBinder()); in.readInt(); ok(out); show(); return true;   // visibility changed
                case 6: case 7: case 9: in.readStrongBinder(); ok(out); return true;
                case 8: in.readStrongBinder(); ok(out); show(); return true;               // media content set on the media view
            }
            return false;
        }
        void show() {
            if (ad == null || ad.freed) return;
            if (!listening) { listening = true; adView.addOnLayoutChangeListener(this); }
            AdsHost h = AdsCore.host(); if (h == null) return;
            h.nativeShow(overlay, ad.key, rects());
        }
        /** each asset view's place inside the overlay, in dp */
        float[] rects() {
            float[] r = new float[ASSETS.length * 4];
            float d = overlay.getResources().getDisplayMetrics().density;
            int[] o = new int[2]; overlay.getLocationInWindow(o);
            for (int i = 0; i < ASSETS.length; i++) {
                View v = assets.get(ASSETS[i]);
                if (v == null || !v.isShown() || v.getWidth() <= 0 || v.getHeight() <= 0) continue;
                int[] l = new int[2]; v.getLocationInWindow(l);
                r[i * 4] = (l[0] - o[0]) / d; r[i * 4 + 1] = (l[1] - o[1]) / d; r[i * 4 + 2] = v.getWidth() / d; r[i * 4 + 3] = v.getHeight() / d;
            }
            return r;
        }
        public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) { show(); }
    }
}
