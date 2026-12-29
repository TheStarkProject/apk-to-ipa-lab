package lab.droid.ios;

import java.util.*;
import lab.droid.Droid;
import lab.droid.NotifyHub;
import org.robovm.apple.foundation.*;
import org.robovm.objc.block.*;
import org.robovm.apple.usernotifications.*;

/**
 * Android notifications (NotificationManager, AlarmManager reminders) as iOS local notifications, with their action
 * buttons (UNNotificationAction), reply fields (UNTextInputNotificationAction), taps and swipes going back to the app's
 * PendingIntents through lab.droid.NotifyHub.
 */
final class Notifications {
    private Notifications() {}
    /** iPhone's answer for this app's notifications: 0 not asked yet, 1 allowed, -1 turned off (kept fresh: refresh) */
    private static volatile int state;
    private static volatile boolean known;
    static int state() { if (!known) refresh(250); return state; }
    /** read iPhone's notification setting again; waits up to waitMs for it (its answer comes on another thread) */
    static void refresh(long waitMs) {
        final java.util.concurrent.CountDownLatch l = new java.util.concurrent.CountDownLatch(1);
        try {
            UNUserNotificationCenter.currentNotificationCenter().getNotificationSettings(new VoidBlock1<UNNotificationSettings>() { public void invoke(UNNotificationSettings s) {
                UNAuthorizationStatus a = s.getAuthorizationStatus();
                state = a == UNAuthorizationStatus.NotDetermined ? 0 : a == UNAuthorizationStatus.Denied ? -1 : 1; known = true; l.countDown();
            } });
            if (waitMs > 0) l.await(waitMs, java.util.concurrent.TimeUnit.MILLISECONDS);
        } catch (Throwable t) { Droid.log("droid: notification settings unreadable: " + t); known = true; }
    }
    /** iPhone's notification prompt (Android 13's POST_NOTIFICATIONS request, or the app's first notification) */
    static void ask(final VoidBooleanBlock done) {
        UNUserNotificationCenter.currentNotificationCenter().requestAuthorization(UNAuthorizationOptions.with(UNAuthorizationOptions.Alert, UNAuthorizationOptions.Sound, UNAuthorizationOptions.Badge), new VoidBlock2<Boolean, NSError>() {
            public void invoke(Boolean ok, NSError e) { state = ok != null && ok ? 1 : -1; known = true; if (done != null) done.invoke(ok != null && ok); }
        });
    }
    static void setup() {
        refresh(0);
        try {
            UNUserNotificationCenter.currentNotificationCenter().setDelegate(new UNUserNotificationCenterDelegateAdapter() {
                @Override public void willPresentNotification(UNUserNotificationCenter c, UNNotification n, VoidBlock1<UNNotificationPresentationOptions> done) {
                    // a push while the app is open goes to the app (as Firebase messages do on Android) and isn't shown as a banner
                    if (n.getRequest().getTrigger() instanceof UNPushNotificationTrigger) { IosExtras.pushReceived(n.getRequest().getContent()); done.invoke(UNNotificationPresentationOptions.None); return; }
                    done.invoke(UNNotificationPresentationOptions.with(UNNotificationPresentationOptions.Banner, UNNotificationPresentationOptions.Sound, UNNotificationPresentationOptions.List));
                }
                @Override public void didReceiveNotificationResponse(UNUserNotificationCenter c, UNNotificationResponse r, Runnable done) {
                    // a tapped push opens the app with its data, as on Android
                    if (r.getNotification().getRequest().getTrigger() instanceof UNPushNotificationTrigger) IosExtras.pushOpened(r.getNotification().getRequest().getContent());
                    else responded(r);
                    // a button that runs in the background (a broadcast or a service) gets a few seconds before iPhone suspends the app again
                    if (done != null) { final Runnable d = done; NSOperationQueue.getMainQueue().addOperation(new Runnable() { public void run() { later(d, 3); } }); }
                }
            });
            // Live Activities outlive the app: ones from before it was ended stand for notifications that are gone
            org.robovm.apple.dispatch.DispatchQueue.getGlobalQueue(org.robovm.apple.dispatch.DispatchQueue.PRIORITY_BACKGROUND, 0).after(2, java.util.concurrent.TimeUnit.SECONDS, new Runnable() { public void run() { IosLive.end(-1); } });
            NotifyHub.platform = new NotifyHub.Platform() {
                public void post(NotifyHub.Card c) { Notifications.post(c); }
                public void cancel(int id) { Notifications.cancel(id); }
                public boolean ongoing(int id, String title, String text, String sub, double progress, Map<String, String> tap) { return IosLive.update(id, title, text, sub, progress); }
                public void endOngoing(int id) { IosLive.end(id); }
            };
        } catch (Throwable t) { Droid.log("droid: notifications unavailable: " + t); }
    }
    private static void later(final Runnable r, double s) {
        org.robovm.apple.dispatch.DispatchQueue.getMainQueue().after(Math.round(s * 1000), java.util.concurrent.TimeUnit.MILLISECONDS, r);
    }
    /** a tap, swipe or button on one of the app's own notifications */
    private static void responded(UNNotificationResponse r) {
        UNNotificationRequest q = r.getNotification().getRequest();
        NSDictionary<?, ?> ui = q.getContent().getUserInfo();
        if (ui == null || ui.get(new NSString("lab.id")) == null) return;   // a plain one from before (Backend.notify)
        Map<String, String> info = new LinkedHashMap<String, String>();
        for (Object k : ui.keySet()) { Object v = ui.get(k); if (v != null) info.put(k.toString(), v.toString()); }
        int id; try { id = Integer.parseInt(info.get("lab.id")); } catch (Exception e) { return; }
        String a = r.getActionIdentifier(); int action;
        if ("com.apple.UNNotificationDefaultActionIdentifier".equals(a)) action = -1;
        else if ("com.apple.UNNotificationDismissActionIdentifier".equals(a)) action = -2;
        else if (a != null && a.startsWith("a")) { try { action = Integer.parseInt(a.substring(1)); } catch (Exception e) { return; } }
        else return;
        String text = r instanceof UNTextInputNotificationResponse ? ((UNTextInputNotificationResponse) r).getUserText() : null;
        NotifyHub.tapped(id, action, text, info);
    }

    // categories: one per set of buttons, all registered together (iPhone keeps the newest set)
    private static final Map<String, UNNotificationCategory> categories = new LinkedHashMap<String, UNNotificationCategory>();
    private static String category(NotifyHub.Card c) {
        boolean dismiss = c.info.containsKey("delete") || c.info.containsKey("autocancel");
        if (c.actions.length == 0 && !dismiss) return null;
        StringBuilder key = new StringBuilder("lab");
        for (int i = 0; i < c.actions.length; i++) key.append('|').append(c.actions[i]).append(c.replyHints[i] == null ? "" : "\u0001" + c.replyHints[i]).append(c.info.get("a" + i + ".kind"));
        if (dismiss) key.append("|dismiss");
        final String id = "lab-" + Integer.toHexString(key.toString().hashCode());
        synchronized (categories) {
            if (categories.containsKey(id)) return id;
            NSMutableArray<UNNotificationAction> acts = new NSMutableArray<UNNotificationAction>();
            for (int i = 0; i < c.actions.length; i++) {
                // a button whose PendingIntent starts an activity brings the app forward; a broadcast or service runs behind
                boolean fg = "0".equals(c.info.get("a" + i + ".kind"));
                UNNotificationActionOptions o = fg ? UNNotificationActionOptions.Foreground : UNNotificationActionOptions.None;
                if (c.replyHints[i] != null) {
                    String hint = c.replyHints[i].length() > 0 ? c.replyHints[i] : c.actions[i];
                    acts.add(new UNTextInputNotificationAction("a" + i, c.actions[i], o, c.actions[i], hint));
                } else acts.add(new UNNotificationAction("a" + i, c.actions[i], o));
            }
            categories.put(id, new UNNotificationCategory(id, acts, new NSArray<NSString>(), dismiss ? UNNotificationCategoryOptions.CustomDismissAction : UNNotificationCategoryOptions.None));
            UNUserNotificationCenter.currentNotificationCenter().setNotificationCategories(new NSSet<UNNotificationCategory>(categories.values()));
        }
        return id;
    }
    static void post(final NotifyHub.Card c) {
        final UNUserNotificationCenter center = UNUserNotificationCenter.currentNotificationCenter();
        Runnable add = new Runnable() { public void run() {
            UNMutableNotificationContent content = new UNMutableNotificationContent();
            content.setTitle(c.title == null ? "" : c.title); content.setBody(c.text == null ? "" : c.text);
            if (c.subtitle != null) content.setSubtitle(c.subtitle);
            if (c.group != null) content.setThreadIdentifier(c.group);
            if (!c.silent) content.setSound(UNNotificationSound.getDefaultSound());
            if (c.badge >= 0) content.setBadge(NSNumber.valueOf(c.badge));
            NSMutableDictionary<NSString, NSString> ui = new NSMutableDictionary<NSString, NSString>();
            ui.put(new NSString("lab.id"), new NSString(String.valueOf(c.id)));
            for (Map.Entry<String, String> e : c.info.entrySet()) ui.put(new NSString(e.getKey()), new NSString(e.getValue()));
            content.setUserInfo(ui);
            String cat = category(c);
            if (cat != null) content.setCategoryIdentifier(cat);
            if (c.picture != null) {
                try { content.setAttachments(new NSArray<UNNotificationAttachment>(new UNNotificationAttachment("picture", new NSURL(new java.io.File(c.picture)), null))); }
                catch (Throwable t) { Droid.log("droid: notification picture: " + t); }
            }
            // no trigger: shown now (an update with the same id replaces the one showing)
            center.addNotificationRequest(new UNNotificationRequest("droid-" + c.id, content, null), new VoidBlock1<NSError>() { public void invoke(NSError e) {
                Droid.log(e == null ? "droid: notification shown: droid-" + c.id : "droid: notification refused: " + e.getLocalizedDescription());
            } });
        }};
        int st = state();
        if (st > 0) { add.run(); return; }
        if (st < 0) { Droid.log("droid: notifications not allowed (turned off for this app)"); return; }
        final Runnable then = add;
        ask(new VoidBooleanBlock() { public void invoke(boolean ok) { if (ok) then.run(); else Droid.log("droid: notifications not allowed"); } });
    }
    static void show(final int id, final String title, final String text, final long delayMs) {
        final UNUserNotificationCenter c = UNUserNotificationCenter.currentNotificationCenter();
        Runnable add = new Runnable() { public void run() {
            UNMutableNotificationContent content = new UNMutableNotificationContent();
            content.setTitle(title == null ? "" : title); content.setBody(text == null ? "" : text); content.setSound(UNNotificationSound.getDefaultSound());
            UNTimeIntervalNotificationTrigger trig = new UNTimeIntervalNotificationTrigger(Math.max(1, delayMs / 1000.0), false);
            c.addNotificationRequest(new UNNotificationRequest("droid-" + id, content, trig), new VoidBlock1<NSError>() { public void invoke(NSError e) {
                Droid.log(e == null ? "droid: notification shown: droid-" + id : "droid: notification refused: " + e.getLocalizedDescription());
            } });
        }};
        int st = state();
        if (st > 0) { add.run(); return; }
        if (st < 0) { Droid.log("droid: notifications not allowed (turned off for this app)"); return; }
        final Runnable then = add;
        ask(new VoidBooleanBlock() { public void invoke(boolean ok) { if (ok) then.run(); else Droid.log("droid: notifications not allowed"); } });
    }
    static void cancel(int id) {
        UNUserNotificationCenter c = UNUserNotificationCenter.currentNotificationCenter();
        c.removePendingNotificationRequests(new NSArray<NSString>(new NSString("droid-" + id)));
        c.removeDeliveredNotifications(new NSArray<NSString>(new NSString("droid-" + id)));
    }
}
