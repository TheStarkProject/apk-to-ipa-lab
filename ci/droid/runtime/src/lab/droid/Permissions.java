package lab.droid;

import java.util.*;

/**
 * Android permissions on iPhone. Plain ones (internet, vibrate, wake lock...) are granted. Location, notifications,
 * the camera and the microphone are iPhone's own questions: requestPermissions shows iPhone's prompt and the app hears
 * the person's real answer, and checkSelfPermission says what they answered (not asked yet = not granted, so the app
 * asks, as on Android 6 and later). Photos and contacts come through iPhone's pickers, which need no permission, so
 * they are granted. Ones iPhone has no equivalent for (SMS, call log, overlays, installing apps...) are denied.
 */
public final class Permissions {
    /** the Features prompt that stands for an Android permission: "contacts", "calendar" or null */
    static String feature(String n) {
        if (n.equals("READ_CONTACTS") || n.equals("WRITE_CONTACTS") || n.equals("GET_ACCOUNTS")) return n.equals("GET_ACCOUNTS") ? null : "contacts";
        if (n.equals("READ_CALENDAR") || n.equals("WRITE_CALENDAR")) return "calendar";
        if (n.equals("BLUETOOTH_SCAN") || n.equals("BLUETOOTH_CONNECT")) return "bluetooth";
        return null;
    }
    /** iPhone's answer for a feature: 1 yes, 0 not asked, -1 no */
    static int access(String f) { return f.equals("bluetooth") ? (Ble.platform == null ? -1 : Ble.platform.access()) : Features.platform.access(f); }
    static void ask(String f, Features.Done<Boolean> d) { if (f.equals("bluetooth")) Ble.platform.requestAccess(d); else Features.platform.requestAccess(f, d); }
    static boolean isLocation(String n) { return n.equals("ACCESS_FINE_LOCATION") || n.equals("ACCESS_COARSE_LOCATION") || n.equals("ACCESS_BACKGROUND_LOCATION"); }
    /** the iPhone question behind an Android permission ("notifications", "camera", "microphone"), or null */
    static String iosKind(String n) {
        if (n.equals("POST_NOTIFICATIONS")) return "notifications";
        if (n.equals("CAMERA")) return "camera";
        if (n.equals("RECORD_AUDIO")) return "microphone";
        return null;
    }
    /** apps built for Android 5 and older were given their permissions at install and never ask: iPhone then asks when the feature is used */
    static boolean asksAtRunTime() {
        try { Object t = Droid.res == null ? null : Droid.res.manifest.get("targetSdk"); return t == null || Integer.parseInt(String.valueOf(t).trim()) >= 23; }
        catch (Throwable e) { return true; }
    }
    static String shortName(String p) { return p.substring(p.lastIndexOf('.') + 1); }
    public static boolean granted(String p) {
        if (p == null) return false;
        String n = p.substring(p.lastIndexOf('.') + 1);
        Extras x = Extras.Holder.extras;
        if (isLocation(n) && x != null && x.locationPermission() < 0) return false;   // the person said no in iPhone's prompt
        String f = feature(n); if (f != null && access(f) < 0) return false;
        String k = iosKind(n);
        if (k != null && x != null) {
            int st = x.permission(k);
            if (st != 0) return st > 0;
            // not asked yet: not granted, so the app asks (Android 13's notification permission works so too; an app that
            // never asks still posts, and iPhone asks when the first notification is shown), except that the camera and
            // microphone go to an app too old to ask, where iPhone asks when they are first used
            return !k.equals("notifications") && !asksAtRunTime();
        }
        // SEND_SMS: allowed, as every text goes through the Messages sheet the person sends themselves
        if (n.equals("READ_SMS") || n.equals("RECEIVE_SMS") || n.equals("READ_CALL_LOG") || n.equals("WRITE_CALL_LOG") || n.equals("CALL_PHONE") || n.equals("READ_PHONE_STATE")
                || n.equals("READ_PHONE_NUMBERS") || n.equals("SYSTEM_ALERT_WINDOW") || n.equals("REQUEST_INSTALL_PACKAGES") || n.equals("WRITE_SETTINGS") || n.equals("BIND_ACCESSIBILITY_SERVICE")
                || n.equals("QUERY_ALL_PACKAGES") || n.equals("PACKAGE_USAGE_STATS") || n.equals("MANAGE_EXTERNAL_STORAGE") && false || n.equals("READ_PRIVILEGED_PHONE_STATE")) return false;
        return true;
    }

    public interface Result { void done(int[] grants); }
    /**
     * Activity.requestPermissions: location shows iPhone's own prompt now (so the app hears the real answer); the rest
     * answer straight away as granted() says. Results come on the main thread.
     */
    public static void request(final String[] perms, final Result result) {
        final Extras x = Extras.Holder.extras;
        // iPhone's questions this request needs, one after another: contacts, calendar and Bluetooth (f:), location,
        // then the camera, microphone and notifications
        final List<String> kinds = new ArrayList<String>(), late = new ArrayList<String>();
        for (String p : perms) {
            if (p == null) continue;
            String n = shortName(p);
            String f = feature(n); if (f != null && !kinds.contains("f:" + f) && access(f) == 0) kinds.add("f:" + f);
            if (x == null) continue;
            if (isLocation(n)) { if (x.locationPermission() == 0 && !late.contains("location")) late.add(0, "location"); }
            else { String k = iosKind(n); if (k != null && x.permission(k) == 0 && !late.contains(k)) late.add(k); }
        }
        final Runnable answer = new Runnable() { public void run() {
            int[] r = new int[perms.length];
            for (int i = 0; i < perms.length; i++) r[i] = granted(perms[i]) ? 0 : -1;
            if (Droid.be != null && System.getenv("LAB_THREADS") != null) {
                StringBuilder b = new StringBuilder("droid: permissions answered:");
                for (int i = 0; i < perms.length; i++) b.append(' ').append(perms[i] == null ? "null" : shortName(perms[i])).append(r[i] == 0 ? "=granted" : "=denied");
                Droid.log(b.toString());
            }
            result.done(r);
        }};
        kinds.addAll(late);
        askNext(x, kinds, answer);
    }
    private static void askNext(final Extras x, final List<String> kinds, final Runnable answer) {
        if (kinds.isEmpty()) { Droid.be.post(answer, 0); return; }
        String k = kinds.remove(0);
        if (k.startsWith("f:")) { ask(k.substring(2), new Features.Done<Boolean>() { public void done(Boolean ok) { Droid.be.post(new Runnable() { public void run() { askNext(x, kinds, answer); } }, 0); } }); return; }
        Extras.Done<Boolean> next = new Extras.Done<Boolean>() { public void done(Boolean ok) { askNext(x, kinds, answer); } };
        if (k.equals("location")) x.requestLocationPermission(next); else x.requestPermission(k, next);
    }
}
