package lab.droid.ios;

import lab.droid.Background;
import lab.droid.Droid;
import org.robovm.apple.backgroundtasks.*;
import org.robovm.apple.foundation.*;
import org.robovm.apple.uikit.*;

/**
 * lab.droid.Background on iPhone: a BGTaskScheduler app-refresh wake near the app's next alarm or job (the identifier
 * is lab.droid.refresh, listed in Info.plist by plistextra.py), and some 30 seconds more running when the app
 * leaves the screen so work under way can finish.
 */
final class IosBackground {
    private IosBackground() {}
    static String id;
    private static long bgTask = -1;

    /** in didFinishLaunching (iPhone wants the wake handler before launching ends) */
    static void register(final UIApplication app) {
        id = "lab.droid.refresh";   // fixed: sideloading tools often change the bundle id
        Object ids = NSBundle.getMainBundle().getInfoDictionary().get(new NSString("BGTaskSchedulerPermittedIdentifiers"));
        if (ids == null || !ids.toString().contains(id)) { id = null; return; }   // this app has no alarms or jobs to wake for
        try {
            BGTaskScheduler.getSharedScheduler().registerForTask(id, null, new org.robovm.objc.block.VoidBlock1<BGTask>() { public void invoke(final BGTask t) { woke(t); } });
        } catch (Throwable t) { Droid.log("droid: background wakes unavailable: " + t); id = null; return; }
        Background.platform = new Background.Platform() { public void wakeAt(long wallMs) { submit(wallMs); } };
    }
    private static void submit(long wallMs) {
        if (id == null) return;
        BGTaskScheduler s = BGTaskScheduler.getSharedScheduler();
        s.cancelTaskRequest(id);
        if (wallMs <= 0) return;
        BGAppRefreshTaskRequest r = new BGAppRefreshTaskRequest(id);
        r.setEarliestBeginDate(new NSDate(new java.util.Date(Math.max(wallMs, System.currentTimeMillis() + 60000))));
        if (!s.submitTaskRequest(r, null)) Droid.log("droid: iPhone turned down a background wake (Background App Refresh off, or the Simulator)");
    }
    private static void woke(final BGTask t) {
        final boolean[] done = { false };
        final Runnable finish = new Runnable() { public void run() {
            synchronized (done) { if (done[0]) return; done[0] = true; }
            submit(Background.next());   // and the wake after that
            t.setTaskCompleted(true);
        }};
        t.setExpirationHandler(finish);
        // started cold by the wake: the app (and its boot receivers, which schedule again) get a few seconds first
        final long first = Droid.app == null ? 4000 : 0;
        org.robovm.apple.dispatch.DispatchQueue.getMainQueue().after(first, java.util.concurrent.TimeUnit.MILLISECONDS, new Runnable() { public void run() {
            if (Droid.app != null) Background.wake();
            // the jobs it started run on the app's own threads: give them most of iPhone's half minute
            org.robovm.apple.dispatch.DispatchQueue.getMainQueue().after(20, java.util.concurrent.TimeUnit.SECONDS, finish);
        }});
    }
    /** didEnterBackground: keep running a little (iPhone gives about 30 s), then let go */
    static void leaving(final UIApplication app) {
        if (bgTask != -1) return;
        bgTask = app.beginBackgroundTask("android work", new Runnable() { public void run() { end(app); } });
        org.robovm.apple.dispatch.DispatchQueue.getMainQueue().after(25, java.util.concurrent.TimeUnit.SECONDS, new Runnable() { public void run() { end(app); } });
    }
    static void back(UIApplication app) { end(app); }
    private static void end(UIApplication app) { if (bgTask != -1) { long t = bgTask; bgTask = -1; app.endBackgroundTask(t); } }
}
