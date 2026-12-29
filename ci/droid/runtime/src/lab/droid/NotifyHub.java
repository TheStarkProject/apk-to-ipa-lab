package lab.droid;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.Intent;
import android.os.Bundle;
import java.util.*;

/**
 * Android notifications with what the person can do on them: tapping one runs its contentIntent, its action buttons
 * run their PendingIntents, a reply action (RemoteInput) takes typed text, and swiping one away runs its deleteIntent.
 * The platform (iPhone: UNUserNotificationCenter, the headless bench: a list) shows a {@link Card} and calls
 * {@link #tapped} back. Each card carries its intents as Android "intent:" URIs in {@link Card#info}, which iPhone keeps
 * with the notification, so a tap still works after the app was closed and started again by the tap.
 */
public final class NotifyHub {
    private NotifyHub() {}
    /** what one notification shows */
    public static final class Card {
        public int id;
        public String title, subtitle, text, group;
        /** button titles, and for each the prompt of its text field (a reply action) or null */
        public String[] actions = new String[0], replyHints = new String[0];
        /** no sound (a low-importance channel, or an update with setOnlyAlertOnce) */
        public boolean silent;
        /** a picture shown with it (BigPictureStyle or the large icon), as a PNG file, or null */
        public String picture;
        /** app icon badge number, or -1 to leave it */
        public int badge = -1;
        /** kept with the notification and given back to tapped(): the intents to run */
        public final Map<String, String> info = new LinkedHashMap<String, String>();
    }
    public interface Platform { void post(Card c); void cancel(int id); }
    /** set by the platform part at startup; null: plain notifications through Backend.notify */
    public static Platform platform;

    private static final Map<Integer, Notification> live = new HashMap<Integer, Notification>();
    private static final List<Object[]> pending = new ArrayList<Object[]>();
    private static boolean ready;

    /** show n as the native notification id (Notification.lab$post) */
    public static void post(int id, Notification n, String title, String text) {
        if (platform == null) { Droid.be.notify(id, title, text, 0); return; }
        Card c = new Card();
        c.id = id; c.title = title; c.text = text; c.group = n.getGroup();
        CharSequence sub = n.extras.getCharSequence(Notification.EXTRA_SUB_TEXT);
        if (sub != null) c.subtitle = sub.toString();
        Notification old;
        synchronized (live) { old = live.put(id, n); }
        android.app.NotificationChannel ch = n.getChannelId() == null || Droid.app == null ? null
            : android.app.NotificationManager.from(Droid.app).getNotificationChannel(n.getChannelId());
        c.silent = (ch != null && ch.getImportance() <= android.app.NotificationManager.IMPORTANCE_LOW)
            || (old != null && (n.flags & Notification.FLAG_ONLY_ALERT_ONCE) != 0) || n.priority <= Notification.PRIORITY_LOW && ch == null;
        if (n.number > 0) c.badge = n.number;
        put(c.info, "tap", n.contentIntent);
        put(c.info, "delete", n.deleteIntent);
        if ((n.flags & Notification.FLAG_AUTO_CANCEL) != 0) c.info.put("autocancel", "1");
        Notification.Action[] as = n.actions == null ? new Notification.Action[0] : n.actions;
        List<String> titles = new ArrayList<String>(), hints = new ArrayList<String>();
        for (Notification.Action a : as) {
            if (a == null || a.title == null || a.actionIntent == null || a.isContextual()) continue;
            int k = titles.size();
            if (k == 4) break;   // iPhone shows up to four buttons
            titles.add(a.title.toString());
            RemoteInput[] in = a.getRemoteInputs();
            RemoteInput r = in == null ? null : firstFree(in);
            hints.add(r == null ? null : r.getLabel() == null ? "" : r.getLabel().toString());
            put(c.info, "a" + k, a.actionIntent);
            if (r != null) c.info.put("a" + k + ".key", r.getResultKey());
        }
        c.actions = titles.toArray(new String[0]); c.replyHints = hints.toArray(new String[0]);
        c.picture = picture(n);
        final Platform p = platform; final Card card = c;
        Droid.guard("notification", new Runnable() { public void run() { p.post(card); } });
    }
    public static void cancel(int id) {
        synchronized (live) { live.remove(id); }
        if (platform != null) platform.cancel(id); else Droid.be.cancelNotification(id);
    }

    private static RemoteInput firstFree(RemoteInput[] in) { for (RemoteInput r : in) if (r != null && r.getAllowFreeFormInput()) return r; return null; }
    private static void put(Map<String, String> info, String k, PendingIntent p) {
        if (p == null || p.lab$intent() == null) return;
        info.put(k, p.lab$intent().toUri(Intent.URI_INTENT_SCHEME));
        info.put(k + ".kind", String.valueOf(p.lab$kind()));
    }
    private static String picture(Notification n) {
        try {
            Object o = n.extras.get(Notification.EXTRA_PICTURE);
            if (!(o instanceof android.graphics.Bitmap)) return null;   // the large icon alone stays off: iPhone shows the app's icon
            android.graphics.Bitmap b = (android.graphics.Bitmap) o;
            int w = b.getWidth(), h = b.getHeight(); int[] px = new int[w * h];
            b.getPixels(px, 0, w, 0, 0, w, h);
            return Png.file(px, 0, w, w, h);
        } catch (Throwable t) { return null; }
    }

    /**
     * The person acted on notification id: action -1 is a tap on it, -2 a dismissal, 0.. a button; reply is the text
     * typed into a reply button (or null). info is what the card carried (also after a restart). Any thread.
     */
    public static void tapped(final int id, final int action, final String reply, final Map<String, String> info) {
        synchronized (pending) { if (!ready) { pending.add(new Object[] { id, action, reply, info }); return; } }
        Droid.runOnMain(new Runnable() { public void run() { Droid.guard("notification tap", new Runnable() { public void run() { run1(id, action, reply, info); } }); } });
    }
    private static void run1(int id, int action, String reply, Map<String, String> info) {
        String k = action == -1 ? "tap" : action == -2 ? "delete" : "a" + action;
        // a swipe, or a tap on an auto-cancel one, takes it off the app's list (getActiveNotifications) as on Android
        if (action == -2 || (action == -1 && info.containsKey("autocancel"))) { synchronized (live) { live.remove(id); } android.app.NotificationManager.lab$forget(id); }
        String uri = info.get(k);
        if (uri == null) { Droid.log("notification " + id + ": nothing to run for " + k); return; }
        Intent i;
        try { i = Intent.parseUri(uri, Intent.URI_INTENT_SCHEME); } catch (Exception e) { Droid.report("notification intent", e); return; }
        String key = info.get(k + ".key");
        if (key != null && reply != null) {
            Bundle b = new Bundle(); b.putCharSequence(key, reply);
            RemoteInput.addResultsToIntent(new RemoteInput[] { new RemoteInput.Builder(key).build() }, i, b);
        }
        int kind = 0; try { kind = Integer.parseInt(info.get(k + ".kind")); } catch (Exception e) {}
        if (kind == 0) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Droid.log("notification " + id + ": " + k + " -> " + (kind == 0 ? "activity" : kind == 1 ? "broadcast" : "service") + " " + i);
        if (kind == 0) Droid.app.startActivity(i); else if (kind == 1) Droid.app.sendBroadcast(i); else Droid.app.startService(i);
    }
    /** the app's first screen is up: run taps that came before it (the tap that started the app) */
    public static void ready() {
        List<Object[]> l;
        synchronized (pending) { ready = true; l = new ArrayList<Object[]>(pending); pending.clear(); }
        for (Object[] o : l) { @SuppressWarnings("unchecked") Map<String, String> m = (Map<String, String>) o[3]; tapped((Integer) o[0], (Integer) o[1], (String) o[2], m); }
    }
}
