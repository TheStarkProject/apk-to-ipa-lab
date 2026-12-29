package lab.droid;

import java.util.*;

/**
 * Android permissions on iPhone. Plain ones (internet, vibrate, wake lock...) are granted. Ones iPhone asks the user
 * about (camera, microphone, location, photos, contacts) are granted here and iPhone shows its own prompt when the
 * feature is first used. Ones iPhone has no equivalent for (SMS, call log, overlays, installing apps...) are denied.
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
    public static boolean granted(String p) {
        if (p == null) return false;
        String n = p.substring(p.lastIndexOf('.') + 1);
        Extras x = Extras.Holder.extras;
        if (isLocation(n) && x != null && x.locationPermission() < 0) return false;   // the person said no in iPhone's prompt
        String f = feature(n); if (f != null && access(f) < 0) return false;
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
        boolean ask = false;
        final List<String> features = new ArrayList<String>();
        for (String p : perms) {
            if (p == null) continue;
            String n = p.substring(p.lastIndexOf('.') + 1);
            if (isLocation(n)) ask = true;
            String f = feature(n); if (f != null && !features.contains(f) && access(f) == 0) features.add(f);
        }
        final Runnable answer = new Runnable() { public void run() {
            int[] r = new int[perms.length];
            for (int i = 0; i < perms.length; i++) r[i] = granted(perms[i]) ? 0 : -1;
            result.done(r);
        }};
        // iPhone's prompts one after another (contacts, calendar, then location), then the app hears every answer
        final Runnable[] next = new Runnable[1];
        final boolean askLocation = ask && x != null && x.locationPermission() == 0;
        next[0] = new Runnable() { public void run() {
            if (!features.isEmpty()) { String f = features.remove(0); ask(f, new Features.Done<Boolean>() { public void done(Boolean ok) { Droid.be.post(next[0], 0); } }); return; }
            if (askLocation && x.locationPermission() == 0) { x.requestLocationPermission(new Extras.Done<Boolean>() { public void done(Boolean ok) { Droid.be.post(answer, 0); } }); return; }
            answer.run();
        }};
        Droid.be.post(next[0], 0);
    }
}
