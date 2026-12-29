package lab.droid.ios;

import java.io.File;
import java.util.Map;
import lab.droid.Droid;
import org.robovm.apple.foundation.NSBundle;
import org.robovm.rt.bro.Bro;
import org.robovm.rt.bro.annotation.Bridge;
import org.robovm.rt.bro.annotation.Library;
import org.robovm.rt.bro.ptr.BytePtr;

/**
 * Ongoing Android notifications (downloads, syncs, timers, a foreground service at work) as Live Activities on the
 * Lock Screen and in the Dynamic Island. ActivityKit is Swift only, so the converter's small Swift library
 * (Frameworks/libLabWidgets.dylib, built with the widget extension that draws them) starts, updates and ends them; each
 * call carries the notification as JSON. Phones before iOS 16.1, or with Live Activities off, answer false.
 */
@Library("LabWidgets")
final class IosLive {
    private IosLive() {}
    private static boolean bound, tried;
    private static final java.util.Set<Integer> shown = new java.util.HashSet<Integer>();
    private static synchronized boolean bind() {
        if (tried) return bound;
        tried = true;
        try {
            if (!new File(NSBundle.getMainBundle().getBundlePath(), "Frameworks/libLabWidgets.dylib").isFile()) return false;
            Bro.addSearchPath(new File(NSBundle.getMainBundle().getBundlePath(), "Frameworks").getPath()); Bro.bind(IosLive.class); bound = true;
        } catch (Throwable t) { Droid.log("droid: Live Activities unavailable: " + t); }
        return bound;
    }
    @Bridge(symbol = "lab_live_update", optional = true) private static native int lab_live_update(int id, BytePtr json);
    @Bridge(symbol = "lab_live_end", optional = true) private static native void lab_live_end(int id);

    static boolean update(int id, String title, String text, String sub, double progress) {
        if (!bind()) return false;
        String app = String.valueOf(NSBundle.getMainBundle().getInfoDictionary().get(new org.robovm.apple.foundation.NSString("CFBundleDisplayName")));
        String json = "{\"title\":" + q(title) + ",\"text\":" + q(text) + ",\"sub\":" + q(sub) + ",\"progress\":" + progress + ",\"app\":" + q(app) + "}";
        try {
            boolean ok = lab_live_update(id, BytePtr.toBytePtrZ(json, java.nio.charset.Charset.forName("UTF-8"))) == 1;
            synchronized (shown) { if (shown.add(id)) Droid.log("droid: live activity " + id + (ok ? " shown: " + title : " not shown (Live Activities off, or the app wasn't on screen)")); }
            return ok;
        } catch (Throwable t) { Droid.log("droid: live activity: " + t); return false; }
    }
    static void end(int id) { synchronized (shown) { if (id < 0) shown.clear(); else shown.remove(id); }
        if (bind()) try { lab_live_end(id); } catch (Throwable t) { Droid.log("droid: live activity end: " + t); } }
    private static String q(String s) {
        if (s == null) return "\"\"";
        StringBuilder b = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) { char c = s.charAt(i); if (c == '"' || c == '\\') b.append('\\').append(c); else if (c < 32) b.append(String.format("\\u%04x", (int) c)); else b.append(c); }
        return b.append('"').toString();
    }
}
