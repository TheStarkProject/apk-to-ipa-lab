package lab.droid;

import android.app.Activity;

/**
 * Picture in picture: the video playing now (an AVPlayerLayer or the MediaCodec video layer on iPhone,
 * lab.droid.ios.IosPip) floats over other apps. enterPictureInPictureMode starts it; an activity that declares
 * supportsPictureInPicture, or set PictureInPictureParams, has iPhone start it by itself when the app goes to the
 * background while the video plays (as Android apps do from onUserLeaveHint or with auto-enter). The app hears
 * onPictureInPictureModeChanged both ways, as on Android.
 */
public final class Pip {
    private Pip() {}
    public interface Platform { boolean enter(); void auto(boolean on); boolean active(); }
    public static Platform platform;
    private static Activity sIn;
    public static boolean enter(Activity a) { auto(a); return platform != null && platform.enter(); }
    public static void auto(Activity a) { if (platform != null) platform.auto(true); }
    /** the activity started: one that declares picture in picture may float when the app goes to the background */
    public static void resumed(Activity a) {
        java.util.Map<String, Object> c = android.content.pm.PackageManager.lab$component(a.getClass().getName());
        if (c != null && "true".equals(String.valueOf(c.get("pip")))) auto(a);
    }
    public static boolean active(Activity a) { return a == sIn && platform != null && platform.active(); }
    /** iPhone started or stopped picture in picture */
    public static void changed(final boolean on) {
        Droid.runOnMain(new Runnable() { public void run() {
            final Activity a = on ? Droid.top() : sIn;
            sIn = on ? a : null;
            if (a == null) return;
            Droid.log("droid: picture in picture " + (on ? "on" : "off") + " for " + a.getClass().getName());
            Droid.guard("onPictureInPictureModeChanged", new Runnable() { public void run() { a.onPictureInPictureModeChanged(on, a.getResources().getConfiguration()); } });
        }});
    }
}
