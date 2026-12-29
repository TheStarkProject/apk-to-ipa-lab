package lab.droid.ios;

import lab.droid.Droid;
import org.robovm.apple.foundation.*;
import org.robovm.objc.block.*;
import org.robovm.apple.usernotifications.*;

/** Android notifications (NotificationManager, AlarmManager reminders) as iOS local notifications. */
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
                    else {
                        // a tapped notification of the app's own (droid-ID) runs its content intent, as Android does: the
                        // app opens on the screen the notification is about (a chat, an episode, a reminder)
                        String rid = r.getNotification().getRequest().getIdentifier();
                        String act = r.getActionIdentifier();
                        if (rid != null && rid.startsWith("droid-") && (act == null || act.equals("com.apple.UNNotificationDefaultActionIdentifier"))) {
                            try { final int id = Integer.parseInt(rid.substring(6)); Droid.be.post(new Runnable() { public void run() { android.app.NotificationManager.lab$tapped(id); } }, 0); }
                            catch (NumberFormatException e) { /* not one of ours */ }
                        }
                    }
                    if (done != null) done.run();
                }
            });
        } catch (Throwable t) { Droid.log("droid: notifications unavailable: " + t); }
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
