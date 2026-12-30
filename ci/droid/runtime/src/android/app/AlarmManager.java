package android.app;

import lab.droid.Droid;

/**
 * Alarms run inside the app, and on iPhone's background wakes once the app has left the screen (lab.droid.Background);
 * repeating ones repeat. An alarm clock (setAlarmClock) is also set as an iPhone alarm where AlarmKit exists.
 */
public class AlarmManager {
    public static final int RTC_WAKEUP = 0, RTC = 1, ELAPSED_REALTIME_WAKEUP = 2, ELAPSED_REALTIME = 3;
    public static final long INTERVAL_FIFTEEN_MINUTES = 900000, INTERVAL_HALF_HOUR = 1800000, INTERVAL_HOUR = 3600000, INTERVAL_HALF_DAY = 43200000, INTERVAL_DAY = 86400000;
    public interface OnAlarmListener { void onAlarm(); }
    public static class AlarmClockInfo implements android.os.Parcelable { private final long mTime; final PendingIntent lab$op; public AlarmClockInfo(long t, PendingIntent p) { mTime = t; lab$op = p; } public long getTriggerTime() { return mTime; } public PendingIntent getShowIntent() { return lab$op; } public int describeContents() { return 0; } public void writeToParcel(android.os.Parcel p, int f) { p.lab$put(this); } }
    private static long delay(int type, long at) { return Math.max(0, type == RTC || type == RTC_WAKEUP ? at - System.currentTimeMillis() : at - android.os.SystemClock.elapsedRealtime()); }
    // one app, one alarm list: what is pending is shared by every AlarmManager the app gets
    private static final java.util.Map<Object, Runnable> sPending = new java.util.HashMap<Object, Runnable>();
    private static long wall(int type, long at) { return System.currentTimeMillis() + delay(type, at); }
    /** run op at the time (also on a background wake, lab.droid.Background), then again every interval if > 0 */
    private void plan(final int type, final long at, final long interval, final Object key, final Runnable fire) {
        final long when = wall(type, at);
        final Runnable[] self = new Runnable[1];
        Runnable r = lab.droid.Background.at(key, when, new Runnable() { public void run() {
            synchronized (sPending) { if (sPending.get(key) != self[0]) return; sPending.remove(key); }
            if (interval > 0) { long next = when + interval; while (next < System.currentTimeMillis()) next += interval; plan(RTC, next, interval, key, fire); }
            fire.run();
        } });
        self[0] = r;
        synchronized (sPending) { sPending.put(key, r); }
        Droid.be.post(r, Math.max(0, when - System.currentTimeMillis()));
    }
    private static Runnable send(final PendingIntent op) { return new Runnable() { public void run() { try { op.send(); } catch (Exception e) { Droid.report("alarm", e); } } }; }
    private static Object key(PendingIntent op) { return op.lab$intent() == null ? op : new lab.droid.Background.IntentKey(op.lab$intent()); }
    public void set(int type, long at, PendingIntent op) { plan(type, at, 0, key(op), send(op)); }
    public void setExact(int type, long at, PendingIntent op) { set(type, at, op); }
    public void setExactAndAllowWhileIdle(int type, long at, PendingIntent op) { set(type, at, op); }
    public void setAndAllowWhileIdle(int type, long at, PendingIntent op) { set(type, at, op); }
    public void setWindow(int type, long start, long len, PendingIntent op) { set(type, start, op); }
    public void setRepeating(int type, long at, long interval, PendingIntent op) { plan(type, at, Math.max(60000, interval), key(op), send(op)); }
    public void setInexactRepeating(int type, long at, long interval, PendingIntent op) { setRepeating(type, at, interval, op); }
    public void setAlarmClock(AlarmClockInfo info, PendingIntent op) { set(RTC, info.getTriggerTime(), op); sNextClock = info; lab.droid.Features.alarmClock(info.getTriggerTime(), info.getShowIntent()); }
    public void set(int type, long at, String tag, final OnAlarmListener l, android.os.Handler h) { plan(type, at, 0, l, new Runnable() { public void run() { l.onAlarm(); } }); }
    public void setExact(int type, long at, String tag, OnAlarmListener l, android.os.Handler h) { set(type, at, tag, l, h); }
    public void setWindow(int type, long start, long len, String tag, OnAlarmListener l, android.os.Handler h) { set(type, start, tag, l, h); }
    public void cancel(PendingIntent op) { Object k = key(op); synchronized (sPending) { sPending.remove(k); } lab.droid.Background.cancel(k); if (sNextClock != null && op.equals(sNextClock.lab$op)) { sNextClock = null; lab.droid.Features.alarmClock(0, null); } }
    public void cancel(OnAlarmListener l) { synchronized (sPending) { sPending.remove(l); } lab.droid.Background.cancel(l); }
    public void cancelAll() { synchronized (sPending) { for (Object k : sPending.keySet()) lab.droid.Background.cancel(k); sPending.clear(); } }
    private static AlarmClockInfo sNextClock;
    public boolean canScheduleExactAlarms() { return true; }
    public AlarmClockInfo getNextAlarmClock() { return sNextClock != null && sNextClock.getTriggerTime() > System.currentTimeMillis() ? sNextClock : null; }
    public void setTimeZone(String tz) {}
}
