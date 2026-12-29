package lab.droid;

import android.app.PendingIntent;
import java.util.List;

/**
 * Smaller Android features with an iPhone match, each a call the runtime's Android classes make and the platform part
 * (lab.droid.ios.IosFeatures) answers. Without a platform part (the Linux bench) each answers as a phone without that
 * hardware would, and logs what it would do.
 *   BiometricPrompt, FingerprintManager, KeyguardManager      -> Face ID / Touch ID / passcode (LocalAuthentication)
 *   SmsManager.sendTextMessage, sms: and smsto: intents       -> the Messages compose sheet (the person taps Send)
 *   picking a contact (ACTION_PICK on contacts or phones)     -> the contact picker; ContactsContract reads -> Contacts
 *   adding an event (ACTION_INSERT on events), CalendarContract -> the event editor and the calendars (EventKit)
 *   SpeechRecognizer and RECOGNIZE_SPEECH                     -> iPhone's speech recognition (Speech framework)
 *   WindowManager.LayoutParams.screenBrightness               -> the screen's brightness while the app is on screen
 *   PrintManager and PrintHelper                              -> the print sheet (AirPrint)
 *   AlarmManager.setAlarmClock                                -> an iPhone alarm (AlarmKit, iOS 26) where it exists
 */
public final class Features {
    private Features() {}
    public interface Done<T> { void done(T result); }
    /** speech recognition events; all on the main thread */
    public interface SpeechSink {
        void ready();
        void speaking();
        void partial(String text);
        /** the final texts, best first, with a confidence each (0-1) */
        void results(String[] texts, float[] confidence);
        /** Android's SpeechRecognizer error codes (ERROR_NO_MATCH 7, ERROR_INSUFFICIENT_PERMISSIONS 9, ...) */
        void error(int code);
        void ended();
        void level(float rmsDb);
    }

    /** the platform's answers; every method may be left as it is (the bench, or a phone without the feature) */
    public static class Platform {
        // ---- iPhone's own permission prompts (contacts, calendar) ----
        /** 1 allowed, 0 not asked yet, -1 refused, for "contacts" or "calendar" */
        public int access(String what) { return 1; }
        public void requestAccess(String what, Done<Boolean> done) { done.done(true); }
        // ---- unlocking ----
        /** 0 ready, 11 nothing enrolled (Face ID not set up), 12 no hardware, 14 no passcode set */
        public int biometrics(boolean allowPasscode) { return 12; }
        /** a passcode is set on the phone */
        public boolean passcode() { return false; }
        /** ask to unlock: done gets {code, message, type}: code 0 success (type 1 passcode, 2 Face ID / Touch ID),
         *  10 cancelled by the person, 13 the cancel button, 7 locked out, others BiometricPrompt's error codes */
        public void unlock(String reason, String cancelTitle, boolean allowPasscode, Done<Object[]> done) { done.done(new Object[] { 12, "No biometric hardware", 0 }); }
        public void cancelUnlock() {}
        // ---- messages ----
        /** the Messages compose sheet with recipients and text: done 1 sent, 0 cancelled, -1 failed or no Messages */
        public void composeSms(String[] to, String body, Done<Integer> done) { done.done(-1); }
        // ---- contacts ----
        /** the contact picker: done gets the chosen contact as rows (see ContactsProvider.row), or null if cancelled */
        public void pickContact(String want, Done<List<String[]>> done) { done.done(null); }
        /** every contact as rows (ContactsProvider.row), or null when not allowed; blocking, not on main */
        public List<String[]> contacts() { return null; }
        // ---- calendar ----
        /** the event editor, filled in: done true when saved */
        public void addEvent(String title, long beginMs, long endMs, boolean allDay, String location, String notes, Done<Boolean> done) { done.done(false); }
        /** events between two times: each {id, calendarId, title, beginMs, endMs, allDay 0/1, location, notes}; null when not allowed */
        public List<String[]> events(long fromMs, long toMs) { return null; }
        /** the calendars: each {id, title, color (argb), writable 0/1, account}; null when not allowed */
        public List<String[]> calendars() { return null; }
        /** add an event to a calendar without the editor (CalendarContract insert): its id, or null */
        public String insertEvent(String calendarId, String title, long beginMs, long endMs, boolean allDay, String location, String notes) { return null; }
        public boolean deleteEvent(String id) { return false; }
        // ---- speech ----
        public boolean speechAvailable() { return false; }
        public void listen(String language, boolean partial, boolean offline, SpeechSink sink) { sink.error(5); }
        public void stopListening(boolean cancel) {}
        /** RECOGNIZE_SPEECH: a listening sheet over the app; done gets the texts heard (best first), or null if cancelled */
        public void dictate(String language, String prompt, Done<String[]> done) { done.done(null); }
        // ---- screen ----
        public void brightness(float level) {}
        // ---- print ----
        /** the print sheet for a PDF or image file: done true when it was sent to a printer */
        public void print(String jobName, java.io.File file, Done<Boolean> done) { done.done(false); }
        // ---- alarms ----
        /** an iPhone alarm at wall time ms (0: take it away); true where the phone has AlarmKit */
        public boolean alarmClock(long wallMs, String title) { return false; }
    }
    public static Platform platform = new Platform();

    public static void alarmClock(long wallMs, PendingIntent show) {
        String title = Droid.res == null ? "Alarm" : appLabel();
        boolean set = platform.alarmClock(wallMs, title);
        Droid.log("droid: alarm clock " + (wallMs == 0 ? "cleared" : "at " + new java.util.Date(wallMs)) + (set ? " (iPhone alarm)" : " (in the app only)"));
    }
    public static String appLabel() {
        try {
            Object l = Droid.res.manifest.get("label");
            String s = l == null ? null : String.valueOf(l);
            if (s != null && s.startsWith("@")) s = Droid.app.getString(Droid.app.getResources().getIdentifier(s.substring(s.lastIndexOf('/') + 1), "string", Droid.res.pkg));
            return s == null || s.isEmpty() ? "Alarm" : s;
        } catch (Throwable t) { return "Alarm"; }
    }

    // ---- screen brightness, kept while the app is on screen and given back when it leaves ----
    private static float sBrightness = -1;
    public static void brightness(float level) {
        float l = level < 0 ? -1 : Math.min(1, level);
        if (l == sBrightness) return;
        sBrightness = l;
        platform.brightness(l);
    }
    /** Droid.lifecycle: leaving gives the person's brightness back, coming back sets the app's again */
    static void lifecycle(String what) {
        if (sBrightness < 0) return;
        if (what.equals("stop")) platform.brightness(-1);
        else if (what.equals("start")) platform.brightness(sBrightness);
    }
}
