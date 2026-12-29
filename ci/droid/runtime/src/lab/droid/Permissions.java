package lab.droid;

/**
 * Android permissions on iPhone. Plain ones (internet, vibrate, wake lock...) are granted. Location, notifications,
 * the camera and the microphone are iPhone's own questions: requestPermissions shows iPhone's prompt and the app hears
 * the person's real answer, and checkSelfPermission says what they answered (not asked yet = not granted, so the app
 * asks, as on Android 6 and later). Photos and contacts come through iPhone's pickers, which need no permission, so
 * they are granted. Ones iPhone has no equivalent for (SMS, call log, overlays, installing apps...) are denied.
 */
public final class Permissions {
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
        String k = iosKind(n);
        if (k != null && x != null) {
            int st = x.permission(k);
            if (st != 0) return st > 0;
            // not asked yet: not granted, so the app asks (Android 13's notification permission works so too; an app that
            // never asks still posts, and iPhone asks when the first notification is shown), except that the camera and
            // microphone go to an app too old to ask, where iPhone asks when they are first used
            return !k.equals("notifications") && !asksAtRunTime();
        }
        if (n.equals("SEND_SMS") || n.equals("READ_SMS") || n.equals("RECEIVE_SMS") || n.equals("READ_CALL_LOG") || n.equals("WRITE_CALL_LOG") || n.equals("CALL_PHONE") || n.equals("READ_PHONE_STATE")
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
        // iPhone's questions this request needs, one after another (location first, then camera, microphone, notifications)
        final java.util.List<String> kinds = new java.util.ArrayList<String>();
        for (String p : perms) {
            if (p == null) continue;
            String n = shortName(p);
            if (x == null) continue;
            if (isLocation(n)) { if (x.locationPermission() == 0 && !kinds.contains("location")) kinds.add("location"); }
            else { String k = iosKind(n); if (k != null && x.permission(k) == 0 && !kinds.contains(k)) kinds.add(k); }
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
        askNext(x, kinds, answer);
    }
    private static void askNext(final Extras x, final java.util.List<String> kinds, final Runnable answer) {
        if (kinds.isEmpty()) { Droid.be.post(answer, 0); return; }
        String k = kinds.remove(0);
        Extras.Done<Boolean> next = new Extras.Done<Boolean>() { public void done(Boolean ok) { askNext(x, kinds, answer); } };
        if (k.equals("location")) x.requestLocationPermission(next); else x.requestPermission(k, next);
    }
}
