package lab.lifecheck;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentCallbacks2;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;

/**
 * One screen of plain lines the Simulator steps read (ci/sim/steps/LifeCheck.txt):
 *   "Launch N" and "Saved data: ok" (settings, a file and a database all count the launches; one lost = LOST),
 *   "Life order: ok" (every lifecycle step in Android's order), "Trim memory: ...", the answers to iPhone's
 *   notification and camera prompts, "Opened from notification: yes", and "Churn: N rounds" for the long run.
 * Every change is also a "lifecheck:" line in the app's output.
 */
public class MainActivity extends Activity {
    static final String TAG = "lifecheck";
    final Handler h = new Handler(Looper.getMainLooper());
    TextView launch, saved, life, order, trim, notifPerm, camPerm, opened, churn;
    // lifecycle bookkeeping: counts and Android's order (created -> started -> resumed -> paused -> stopped -> restarted/started)
    static int created, started, resumed, paused, stopped, restarted, savedState;
    static String state = "none", wrong = null;
    static int trims, lastTrim = -1;

    static void log(String s) { Log.i(TAG, s); System.out.println("lifecheck: " + s); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        step("created", "none", "destroyed"); created++;
        LinearLayout col = new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL);
        int p = (int) (16 * getResources().getDisplayMetrics().density); col.setPadding(p, p, p, p);
        launch = line(col); saved = line(col); life = line(col); order = line(col); trim = line(col);
        notifPerm = line(col); camPerm = line(col); opened = line(col); churn = line(col);
        button(col, "Ask notifications", new View.OnClickListener() { public void onClick(View v) { ask("android.permission.POST_NOTIFICATIONS", 1); } });
        button(col, "Ask camera", new View.OnClickListener() { public void onClick(View v) { ask("android.permission.CAMERA", 2); } });
        button(col, "Notify", new View.OnClickListener() { public void onClick(View v) { notifyNow(); } });
        // posts 3 s later, so the banner comes while another app is in front
        button(col, "Notify soon", new View.OnClickListener() { public void onClick(View v) { log("notification in 3 s"); h.postDelayed(new Runnable() { public void run() { notifyNow(); } }, 3000); } });
        button(col, "Start churn", new View.OnClickListener() { public void onClick(View v) { startChurn(); } });
        ScrollView sv = new ScrollView(this); sv.addView(col); setContentView(sv);
        checkSaved();
        opened.setText("Opened from notification: " + (fromNotification(getIntent()) ? "yes" : "no"));
        showPerms(); showLife(); showTrim();
        churn.setText("Churn: not started");
        // the lab's quick memory look starts the long run by itself (the Simulator sometimes refuses every tap)
        try { if (System.getenv("LAB_CHURN") != null) h.postDelayed(new Runnable() { public void run() { startChurn(); } }, 3000); } catch (Throwable t) { }
    }
    TextView line(LinearLayout col) { TextView t = new TextView(this); t.setTextSize(16); t.setPadding(0, 6, 0, 6); col.addView(t); return t; }
    void button(LinearLayout col, String label, View.OnClickListener l) { Button b = new Button(this); b.setText(label); b.setAllCaps(false); b.setOnClickListener(l); col.addView(b); }

    // ---- saved data: settings, a file and a database each count the launches; they must agree ----
    void checkSaved() {
        SharedPreferences sp = getSharedPreferences("life", MODE_PRIVATE);
        int pc = sp.getInt("launches", 0);
        String colour = sp.getString("colour", null);
        File f = new File(getFilesDir(), "launches.txt");
        int fc = 0;
        try { if (f.exists()) { FileInputStream in = new FileInputStream(f); byte[] buf = new byte[64]; int n = in.read(buf); in.close(); fc = Integer.parseInt(new String(buf, 0, Math.max(0, n), "UTF-8").trim()); } }
        catch (Throwable t) { fc = -1; log("file unreadable: " + t); }
        File ext = getExternalFilesDir(null); File ef = ext == null ? null : new File(ext, "external.txt");
        int ec = ef != null && ef.exists() ? (int) ef.length() : 0;   // one byte per launch
        int dc = -1;
        SQLiteDatabase db = null;
        try {
            db = openOrCreateDatabase("life.db", MODE_PRIVATE, null);
            db.execSQL("CREATE TABLE IF NOT EXISTS launches (n INTEGER PRIMARY KEY, at INTEGER)");
            Cursor c = db.rawQuery("SELECT COUNT(*) FROM launches", null); if (c.moveToFirst()) dc = c.getInt(0); c.close();
        } catch (Throwable t) { log("database unreadable: " + t); }
        boolean first = pc == 0 && fc == 0 && dc == 0 && ec == 0 && colour == null;
        boolean ok = pc == fc && fc == dc && dc == ec && (pc == 0 || "teal".equals(colour));
        String what = "settings " + pc + ", file " + fc + ", database " + dc + ", external file " + ec + ", colour " + colour;
        int now = pc + 1;
        // the next launch's numbers, all together
        sp.edit().putInt("launches", now).putString("colour", "teal").commit();
        try { FileOutputStream o = new FileOutputStream(f); o.write(String.valueOf(now).getBytes("UTF-8")); o.close(); } catch (Throwable t) { log("file not written: " + t); }
        try { if (ef != null) { FileOutputStream o = new FileOutputStream(ef, true); o.write('x'); o.close(); } } catch (Throwable t) { log("external file not written: " + t); }
        try { if (db != null) { db.execSQL("INSERT INTO launches (n, at) VALUES (" + now + ", " + System.currentTimeMillis() + ")"); db.close(); } } catch (Throwable t) { log("database not written: " + t); }
        launch.setText("Launch " + now);
        saved.setText(first ? "Saved data: first launch" : ok ? "Saved data: ok (" + pc + " earlier launches kept)" : "Saved data: LOST (" + what + ")");
        log("launch " + now + "; saved data " + (first ? "first launch" : ok ? "ok" : "LOST") + " (" + what + ")");
    }

    // ---- lifecycle: counts and Android's order ----
    static void step(String to, String... from) {
        boolean fine = false; for (String f : from) if (f.equals(state)) fine = true;
        if (!fine && wrong == null) wrong = to + " after " + state;
        log("life: " + to + (fine ? "" : " (WRONG: after " + state + ")"));
        state = to;
    }
    @Override protected void onRestart() { super.onRestart(); step("restarted", "stopped"); restarted++; showLife(); }
    @Override protected void onStart() { super.onStart(); step("started", "created", "restarted"); started++; showLife(); }
    @Override protected void onResume() { super.onResume(); step("resumed", "started", "paused"); resumed++; showLife(); showPerms(); }
    @Override protected void onPause() { super.onPause(); step("paused", "resumed"); paused++; showLife(); }
    @Override protected void onStop() { super.onStop(); step("stopped", "paused"); stopped++; showLife(); }
    @Override protected void onDestroy() { super.onDestroy(); step("destroyed", "stopped", "created"); stopping = true; }
    @Override protected void onSaveInstanceState(Bundle out) { super.onSaveInstanceState(out); savedState++; out.putInt("launch", created); log("life: state saved"); }
    void showLife() {
        if (life == null) return;
        life.setText("Life: created " + created + ", started " + started + ", resumed " + resumed + ", paused " + paused + ", stopped " + stopped + ", restarted " + restarted + ", state saved " + savedState);
        order.setText(wrong == null ? "Life order: ok" : "Life order: WRONG (" + wrong + ")");
    }
    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level); trims++; lastTrim = level; log("trim memory " + level + (level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ? " (screen hidden)" : ""));
        showTrim();
    }
    void showTrim() { if (trim != null) trim.setText(trims == 0 ? "Trim memory: none yet" : "Trim memory: " + trims + " times, last level " + lastTrim); }

    // ---- permissions: iPhone's prompts ----
    void ask(String perm, int code) {
        log("asking " + perm);
        if (Build.VERSION.SDK_INT >= 23) requestPermissions(new String[] { perm }, code);
    }
    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        log("permission answer " + (perms.length > 0 ? perms[0] : "?") + " = " + (res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED ? "granted" : "denied"));
        showPerms();
    }
    String perm(String p) { return Build.VERSION.SDK_INT < 23 || checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED ? "granted" : "not granted"; }
    void showPerms() {
        if (notifPerm == null) return;
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        notifPerm.setText("Notifications permission: " + (Build.VERSION.SDK_INT >= 33 ? perm("android.permission.POST_NOTIFICATIONS") : "n/a") + (nm != null && !nm.areNotificationsEnabled() ? " (turned off)" : ""));
        camPerm.setText("Camera permission: " + perm("android.permission.CAMERA"));
    }

    // ---- a notification whose tap opens this screen ----
    void notifyNow() {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(new NotificationChannel("life", "Life Check", NotificationManager.IMPORTANCE_DEFAULT));
        Intent i = new Intent(this, MainActivity.class).putExtra("from", "notification").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, 7, i, PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
        Notification.Builder nb = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, "life") : new Notification.Builder(this);
        Notification n = nb.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Life Check").setContentText("Tap to open Life Check").setContentIntent(pi).setAutoCancel(true).build();
        nm.notify(42, n);
        log("notification posted");
    }
    static boolean fromNotification(Intent i) { return i != null && "notification".equals(i.getStringExtra("from")); }
    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i); setIntent(i);
        log("new intent" + (fromNotification(i) ? " from the notification" : ""));
        if (fromNotification(i)) opened.setText("Opened from notification: yes, " + (++fromTaps) + (fromTaps == 1 ? " time" : " times"));
    }

    // ---- the long run: screens opened and closed, pictures drawn, files and rows written, all thrown away ----
    static int rounds, fromTaps; static boolean running, stopping;
    void startChurn() {
        if (running) return; running = true; log("churn started");
        h.post(new Runnable() { public void run() {
            if (stopping) return;
            rounds++;
            // a picture drawn and dropped
            Bitmap bm = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bm); Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG); pt.setTextSize(24);
            c.drawColor((int) (0xFF000000L | (rounds * 2654435761L & 0xFFFFFF)));
            c.drawText("round " + rounds, 20, 128, pt); bm.recycle();
            // another screen opened (it closes itself)
            if (rounds % 4 == 0) startActivity(new Intent(MainActivity.this, pageKind()).putExtra("round", rounds));
            // a scratch row and file
            if (rounds % 10 == 0) scratch();
            if (rounds % 25 == 0) {
                Runtime rt = Runtime.getRuntime(); long used = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);
                churn.setText("Churn: " + rounds + " rounds, Java heap " + used + " MB"); log("churn " + rounds + " rounds, java heap " + used + " MB");
            }
            h.postDelayed(this, 250);
        } });
    }
    /** LAB_CHURN=bisect: the screens take turns (rows + view timer, text + view timer, rows + Handler timer) so the leak check shows which kind stays */
    static Class<?> pageKind() {
        String m = null; try { m = System.getenv("LAB_CHURN"); } catch (Throwable t) { }
        if (!"bisect".equals(m)) return PageActivity.class;
        int k = (rounds / 4) % 3;
        return k == 0 ? PageActivity.class : k == 1 ? PagePlain.class : PageList.class;
    }
    void scratch() {
        try {
            SQLiteDatabase db = openOrCreateDatabase("scratch.db", MODE_PRIVATE, null);
            db.execSQL("CREATE TABLE IF NOT EXISTS s (k INTEGER PRIMARY KEY, v TEXT)");
            db.execSQL("INSERT OR REPLACE INTO s (k, v) VALUES (" + (rounds % 50) + ", 'round " + rounds + "')");
            db.close();
            File f = new File(getCacheDir(), "scratch-" + (rounds % 5) + ".bin");
            FileOutputStream o = new FileOutputStream(f); o.write(new byte[16384]); o.close();
        } catch (Throwable t) { log("scratch failed: " + t); }
    }
}
