package lab.droid;

import android.app.PendingIntent;

/**
 * Smaller Android features with an iPhone match, each a call the runtime's Android classes make and the platform part
 * (lab.droid.ios.IosFeatures) answers. Without a platform part (the Linux bench) each logs what it would do.
 */
public final class Features {
    private Features() {}
    /** the platform's answers; every method may be left as it is (the bench) */
    public static class Platform {
        /** an alarm clock at wall time ms (0: none); show is what tapping it opens */
        public void alarmClock(long wallMs, String title) {}
        /** the screen's brightness 0-1, or -1 to give it back to the person's setting */
        public void brightness(float level) {}
        /** the screen's brightness now, 0-1 */
        public float brightness() { return 0.5f; }
        /** the flashlight on or off; false where there is none */
        public boolean torch(boolean on) { return false; }
        public boolean hasTorch() { return false; }
    }
    public static Platform platform = new Platform();

    public static void alarmClock(long wallMs, PendingIntent show) {
        String title = Droid.res == null ? "Alarm" : String.valueOf(Droid.res.manifest.get("label"));
        Droid.log("droid: alarm clock " + (wallMs == 0 ? "cleared" : "at " + new java.util.Date(wallMs)));
        platform.alarmClock(wallMs, title);
    }
}
