package lab.droid.headless;

import java.util.*;
import lab.droid.Droid;
import lab.droid.NotifyHub;

/**
 * The bench's notification shade: what the app posted (logged as "headless: notification ..."), and the steps lines
 * "notifytap <text>" (tap the newest notification whose title or text holds text), "notifytap <text> | <button>" and
 * "notifytap <text> | <button> | <reply>" (a button, with typed text for a reply button), "notifyswipe <text>".
 */
final class HeadlessNotes {
    private HeadlessNotes() {}
    static final List<NotifyHub.Card> shown = new ArrayList<NotifyHub.Card>();
    static void install() {
        NotifyHub.platform = new NotifyHub.Platform() {
            public void post(NotifyHub.Card c) {
                synchronized (shown) { cancel1(c.id); shown.add(c); }
                Droid.log("headless: notification " + c.title + " / " + c.text + (c.actions.length > 0 ? " [" + String.join(", ", c.actions) + "]" : "")
                    + (c.silent ? " (silent)" : "") + (c.group != null ? " group " + c.group : "") + (c.picture != null ? " with picture" : ""));
            }
            public void cancel(int id) { synchronized (shown) { cancel1(id); } }
            public boolean ongoing(int id, String title, String text, String sub, double progress, Map<String, String> tap) {
                Droid.log("headless: live activity " + id + " " + title + " / " + text + (progress >= 0 ? " " + Math.round(progress * 100) + "%" : progress == -2 ? " (working)" : "")); return true;
            }
            public void endOngoing(int id) { Droid.log("headless: live activity " + id + " ended"); }
        };
    }
    private static void cancel1(int id) { for (Iterator<NotifyHub.Card> it = shown.iterator(); it.hasNext(); ) if (it.next().id == id) it.remove(); }
    /** the steps line: true when a matching notification (and button) was there */
    static String tap(String arg, boolean swipe) {
        String[] p = arg.split("\\s*\\|\\s*", 3);
        NotifyHub.Card c = null;
        synchronized (shown) {
            for (int i = shown.size() - 1; i >= 0; i--) { NotifyHub.Card x = shown.get(i); if ((x.title + "\n" + x.text).contains(p[0])) { c = x; break; } }
            if (c == null) return "FAIL (no notification with " + p[0] + "; showing: " + titles() + ")";
            if (swipe || p.length == 1) shown.remove(c);   // iPhone takes it off the list when tapped or swiped
        }
        int action = swipe ? -2 : -1;
        if (!swipe && p.length > 1) {
            action = Arrays.asList(c.actions).indexOf(p[1]);
            if (action < 0) return "FAIL (no button " + p[1] + "; buttons: " + Arrays.toString(c.actions) + ")";
        }
        NotifyHub.tapped(c.id, action, p.length > 2 ? p[2] : null, c.info);
        return "ok";
    }
    private static String titles() { StringBuilder b = new StringBuilder(); for (NotifyHub.Card x : shown) b.append(b.length() > 0 ? ", " : "").append(x.title); return b.length() == 0 ? "none" : b.toString(); }
}
