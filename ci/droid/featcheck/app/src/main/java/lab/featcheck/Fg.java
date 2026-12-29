package lab.featcheck;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import androidx.core.app.NotificationCompat;

/** A foreground service with an ongoing progress notification, as downloaders and sync apps run: a Live Activity on iPhone. */
public class Fg extends Service {
    static final int ID = 42;
    final Handler h = new Handler(Looper.getMainLooper());
    Notification card(int pct) {
        return new NotificationCompat.Builder(this, MainActivity.CH).setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Feat Check download").setContentText(pct + "% of 3 files").setSubText("Feat Check")
            .setProgress(100, pct, false).setOngoing(true).setOnlyAlertOnce(true).build();
    }
    @Override public int onStartCommand(Intent i, int f, int id) {
        startForeground(ID, card(0));
        final NotificationManager nm = getSystemService(NotificationManager.class);
        for (int k = 1; k <= 4; k++) {
            final int pct = k * 25;
            h.postDelayed(new Runnable() { public void run() {
                if (pct < 100) { nm.notify(ID, card(pct)); return; }
                stopForeground(STOP_FOREGROUND_REMOVE); stopSelf();
                MainActivity.report("foreground service", true, "ran to 100% and ended");
            } }, k * 1500L);
        }
        return START_NOT_STICKY;
    }
    @Override public IBinder onBind(Intent i) { return null; }
}
