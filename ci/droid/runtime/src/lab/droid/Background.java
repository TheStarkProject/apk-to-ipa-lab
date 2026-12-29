package lab.droid;

import java.util.*;

/**
 * Android's background work on iPhone. The app's alarms (AlarmManager) and jobs (JobScheduler, which WorkManager
 * uses) are timers inside the app, and iPhone suspends an app soon after it leaves the screen. So:
 * - each timer is also noted here with its wall-clock time; when the app goes to the background the platform asks
 *   iPhone to wake it near the earliest (BGTaskScheduler app refresh), and a wake runs every timer that is due;
 * - leaving the screen keeps the app running a little longer (UIApplication background task, about 30 seconds), so a
 *   job or foreground service that is under way can finish;
 * - an app started again after iPhone ended it has lost its timers, as an Android app has after a restart, so it gets
 *   BOOT_COMPLETED (and LOCKED_BOOT_COMPLETED) the way Android apps are told to schedule their alarms again.
 * iPhone decides when a wake happens (often not at the exact time), so exact alarms while the app is closed are not
 * possible this way; alarm clocks use AlarmKit where it exists (lab.droid.Features alarm clocks).
 */
public final class Background {
    private Background() {}
    public interface Platform {
        /** ask iPhone to wake the app at or after this wall-clock time (0: no wake needed) */
        void wakeAt(long wallMs);
    }
    public static Platform platform;

    /** an alarm's key: alarms for intents that are filterEquals are the same alarm, as on Android */
    public static final class IntentKey {
        final android.content.Intent i;
        public IntentKey(android.content.Intent i) { this.i = i; }
        @Override public boolean equals(Object o) { return o instanceof IntentKey && i.filterEquals(((IntentKey) o).i); }
        @Override public int hashCode() { return i.filterHashCode(); }
    }
    private static final class Timer { final Runnable r; final long at; boolean ran; Timer(Runnable r, long at) { this.r = r; this.at = at; } }
    private static final Map<Object, Timer> timers = new LinkedHashMap<Object, Timer>();

    /**
     * run r at wall-clock time atMs (System.currentTimeMillis), in the app (Droid.be.post) or on a background wake,
     * whichever comes first; key replaces an earlier timer with the same key. Returns the runnable to post.
     */
    public static Runnable at(final Object key, final long atMs, final Runnable r) {
        final Timer t = new Timer(r, atMs);
        synchronized (timers) { timers.put(key, t); }
        return new Runnable() { public void run() { fire(key, t); } };
    }
    public static void cancel(Object key) { synchronized (timers) { timers.remove(key); } }
    private static void fire(Object key, Timer t) {
        synchronized (timers) { if (t.ran) return; t.ran = true; if (timers.get(key) == t) timers.remove(key); }
        t.r.run();
    }
    /** the earliest timer still waiting, or 0 */
    public static long next() {
        long n = 0;
        synchronized (timers) { for (Timer t : timers.values()) if (!t.ran && (n == 0 || t.at < n)) n = t.at; }
        return n;
    }
    /** iPhone woke the app in the background: run what is due (main thread). Returns how many ran. */
    public static int wake() {
        List<Map.Entry<Object, Timer>> due = new ArrayList<Map.Entry<Object, Timer>>();
        long now = System.currentTimeMillis();
        synchronized (timers) { for (Map.Entry<Object, Timer> e : timers.entrySet()) if (!e.getValue().ran && e.getValue().at <= now + 1000) due.add(e); }
        for (final Map.Entry<Object, Timer> e : due) Droid.guard("background wake", new Runnable() { public void run() { fire(e.getKey(), e.getValue()); } });
        Droid.log("droid: background wake ran " + due.size() + " due alarm(s) and job(s)");
        return due.size();
    }
    /** the app left the screen: ask for a wake at the next timer */
    public static void leaving() {
        long n = next();
        if (platform != null) platform.wakeAt(n);
        if (n > 0) Droid.log("droid: next alarm or job in " + Math.max(0, (n - System.currentTimeMillis()) / 1000) + " s; asked iPhone to wake the app then");
    }

    /** once the first screen is up: an app started again tells its boot receivers, as Android does after a restart */
    static void started() {
        java.io.File mark = new java.io.File(Droid.be.dataDir(), ".lab-started");
        boolean before = mark.isFile();
        if (!before) { try { mark.createNewFile(); } catch (java.io.IOException e) {} return; }   // first launch: nothing was scheduled yet
        Droid.be.post(new Runnable() { public void run() {
            for (String a : new String[] { "android.intent.action.LOCKED_BOOT_COMPLETED", "android.intent.action.BOOT_COMPLETED" }) {
                if (android.content.pm.PackageManager.lab$find("receiver", a) == null) continue;
                Droid.log("droid: " + a.substring(a.lastIndexOf('.') + 1) + " to the app's receivers (its alarms and jobs were lost when iPhone ended it)");
                Droid.app.sendBroadcast(new android.content.Intent(a));
            }
        }}, 1500);   // after the first screen has drawn, so starting is no slower
    }
}
