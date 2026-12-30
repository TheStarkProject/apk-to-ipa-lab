package lab.featcheck;

import android.app.AlarmManager;
import android.app.KeyguardManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.CalendarContract;
import android.provider.ContactsContract;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.telephony.SmsManager;
import android.util.Log;
import android.view.HapticFeedbackConstants;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.app.RemoteInput;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;
import androidx.print.PrintHelper;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;
import java.util.*;

/**
 * Feat Check: an ordinary Android app using the platform features the translator maps to iPhone's own (notification
 * taps, buttons and replies; haptics; alarms, jobs and WorkManager; the biometric prompt; texting; contacts; calendar;
 * speech; brightness; printing), through the AndroidX libraries real apps use. Each check writes one line: PASS,
 * INFO (depends on the device) or FAIL. The notification checks wait for the bench's notifytap steps.
 */
public class MainActivity extends FragmentActivity {
    static MainActivity sMe;
    static final Handler main = new Handler(Looper.getMainLooper());
    static final Set<String> sDone = new HashSet<String>();
    static final String CH = "checks";
    LinearLayout list;

    static void report(String name, boolean ok, String detail) { line(ok ? "PASS" : "FAIL", name, detail); }
    static void info(String name, String detail) { line("INFO", name, detail); }
    static void line(final String kind, final String name, final String detail) {
        synchronized (sDone) { if (!sDone.add(name)) return; }
        Log.i("FeatCheck", kind + " " + name + ": " + detail);
        main.post(new Runnable() { public void run() {
            if (sMe == null) return;
            TextView t = new TextView(sMe); t.setText(kind + " " + name + ": " + detail); t.setTextSize(13); t.setPadding(24, 6, 24, 6);
            t.setTextColor(kind.equals("FAIL") ? 0xFFB00020 : kind.equals("PASS") ? 0xFF1B5E20 : 0xFF444444);
            sMe.list.addView(t);
        }});
    }
    void check(final String name, long delay, final Runnable r) {
        main.postDelayed(new Runnable() { public void run() { try { r.run(); } catch (Throwable t) { report(name, false, t.toString()); } } }, delay);
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        sMe = this;
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this); title.setText("Feat Check: iPhone's own features"); title.setTextSize(18); title.setPadding(24, 48, 24, 12);
        root.addView(title);
        Button again = new Button(this); again.setText("Unlock again"); again.setOnClickListener(new android.view.View.OnClickListener() { public void onClick(android.view.View v) { biometric("biometric again"); } });
        root.addView(again);
        ScrollView sv = new ScrollView(this); list = new LinearLayout(this); list.setOrientation(LinearLayout.VERTICAL); sv.addView(list);
        root.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);

        ((android.hardware.input.InputManager) getSystemService(INPUT_SERVICE)).registerInputDeviceListener(new android.hardware.input.InputManager.InputDeviceListener() {
            public void onInputDeviceAdded(int id) { android.view.InputDevice d = android.view.InputDevice.getDevice(id);
                report("gamepad connect", d != null && (d.getSources() & android.view.InputDevice.SOURCE_GAMEPAD) == android.view.InputDevice.SOURCE_GAMEPAD, d == null ? "no device" : d.getName() + ", player " + d.getControllerNumber()); }
            public void onInputDeviceRemoved(int id) {}
            public void onInputDeviceChanged(int id) {}
        }, null);
        if (android.os.Build.VERSION.SDK_INT >= 23) requestPermissions(new String[] { android.Manifest.permission.READ_CONTACTS, android.Manifest.permission.READ_CALENDAR,
            android.Manifest.permission.WRITE_CALENDAR, android.Manifest.permission.RECORD_AUDIO }, 1);
        check("notification posted", 0, new Runnable() { public void run() { notification(); } });
        check("haptics", 100, new Runnable() { public void run() { haptics(); } });
        check("alarm", 200, new Runnable() { public void run() { alarm(); } });
        check("job", 300, new Runnable() { public void run() { job(); } });
        check("work", 400, new Runnable() { public void run() { WorkManager.getInstance(MainActivity.this).enqueue(OneTimeWorkRequest.from(Worker1.class)); } });
        check("biometric", 600, new Runnable() { public void run() { biometric("biometric"); } });
        check("sms send", 3000, new Runnable() { public void run() { sms(); } });
        check("contacts query", 3400, new Runnable() { public void run() { contacts(); } });
        check("contact pick", 3600, new Runnable() { public void run() { pickContact(); } });
        check("calendar query", 4800, new Runnable() { public void run() { calendar(); } });
        check("calendar insert intent", 5000, new Runnable() { public void run() { calendarIntent(); } });
        check("speech", 6200, new Runnable() { public void run() { speech(); } });
        check("speech intent", 7600, new Runnable() { public void run() { speechIntent(); } });
        check("brightness", 8800, new Runnable() { public void run() { brightness(); } });
        check("print", 9000, new Runnable() { public void run() { print(); } });
        check("bonjour find", 9600, new Runnable() { public void run() { bonjour(); } });
        check("bluetooth", 9800, new Runnable() { public void run() { bluetooth(); } });
        check("foreground service", 9400, new Runnable() { public void run() { startForegroundService(new android.content.Intent(MainActivity.this, Fg.class)); } });
    }

    // ---- local network services (NsdManager): find printers, announce one of our own ----
    void bonjour() {
        final android.net.nsd.NsdManager nsd = (android.net.nsd.NsdManager) getSystemService(NSD_SERVICE);
        nsd.discoverServices("_ipp._tcp", android.net.nsd.NsdManager.PROTOCOL_DNS_SD, new android.net.nsd.NsdManager.DiscoveryListener() {
            public void onStartDiscoveryFailed(String t, int c) { report("bonjour find", false, "search failed " + c); }
            public void onStopDiscoveryFailed(String t, int c) {}
            public void onDiscoveryStarted(String t) { info("bonjour search", t); }
            public void onDiscoveryStopped(String t) {}
            public void onServiceLost(android.net.nsd.NsdServiceInfo i) {}
            public void onServiceFound(final android.net.nsd.NsdServiceInfo i) {
                final android.net.nsd.NsdManager.DiscoveryListener me = this;
                nsd.resolveService(i, new android.net.nsd.NsdManager.ResolveListener() {
                    public void onResolveFailed(android.net.nsd.NsdServiceInfo x, int c) { report("bonjour find", false, "found " + x.getServiceName() + ", resolve failed " + c); }
                    public void onServiceResolved(android.net.nsd.NsdServiceInfo x) { report("bonjour find", x.getPort() > 0 && x.getHost() != null, x.getServiceName() + " at " + x.getHost() + ":" + x.getPort()); nsd.stopServiceDiscovery(me); }
                });
            }
        });
        android.net.nsd.NsdServiceInfo mine = new android.net.nsd.NsdServiceInfo();
        mine.setServiceName("Feat Check"); mine.setServiceType("_featcheck._tcp"); mine.setPort(41234); mine.setAttribute("v", "1");
        nsd.registerService(mine, android.net.nsd.NsdManager.PROTOCOL_DNS_SD, new android.net.nsd.NsdManager.RegistrationListener() {
            public void onRegistrationFailed(android.net.nsd.NsdServiceInfo i, int c) { report("bonjour announce", false, "failed " + c); }
            public void onUnregistrationFailed(android.net.nsd.NsdServiceInfo i, int c) {}
            public void onServiceRegistered(android.net.nsd.NsdServiceInfo i) { report("bonjour announce", true, "as " + i.getServiceName()); }
            public void onServiceUnregistered(android.net.nsd.NsdServiceInfo i) {}
        });
    }

    // ---- Bluetooth LE: find a heart rate strap, read it, hear its beats ----
    static final java.util.UUID HR = java.util.UUID.fromString("0000180d-0000-1000-8000-00805f9b34fb"), HR_M = java.util.UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb"),
        BAT = java.util.UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb"), BAT_L = java.util.UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb"),
        CCCD = java.util.UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
    void bluetooth() {
        android.bluetooth.BluetoothManager bm = (android.bluetooth.BluetoothManager) getSystemService(BLUETOOTH_SERVICE);
        final android.bluetooth.BluetoothAdapter a = bm == null ? null : bm.getAdapter();
        if (a == null || !a.isEnabled()) { info("bluetooth", "no adapter, or Bluetooth is off (as in the Simulator)"); return; }
        final android.bluetooth.le.BluetoothLeScanner sc = a.getBluetoothLeScanner();
        java.util.List<android.bluetooth.le.ScanFilter> f = java.util.Collections.singletonList(new android.bluetooth.le.ScanFilter.Builder().setServiceUuid(new android.os.ParcelUuid(HR)).build());
        sc.startScan(f, new android.bluetooth.le.ScanSettings.Builder().setScanMode(android.bluetooth.le.ScanSettings.SCAN_MODE_LOW_LATENCY).build(), new android.bluetooth.le.ScanCallback() {
            boolean got;
            @Override public void onScanResult(int type, android.bluetooth.le.ScanResult r) {
                if (got) return; got = true; sc.stopScan(this);
                android.bluetooth.le.ScanRecord rec = r.getScanRecord();
                report("bluetooth scan", rec != null && "Bench HR".equals(rec.getDeviceName()) || rec != null && rec.getServiceUuids() != null, r.getDevice().getAddress() + " " + (rec == null ? "" : rec.getDeviceName()) + " rssi " + r.getRssi());
                r.getDevice().connectGatt(MainActivity.this, false, new android.bluetooth.BluetoothGattCallback() {
                    int beats;
                    @Override public void onConnectionStateChange(android.bluetooth.BluetoothGatt g, int st, int ns) { if (ns == android.bluetooth.BluetoothProfile.STATE_CONNECTED) g.discoverServices(); }
                    @Override public void onServicesDiscovered(android.bluetooth.BluetoothGatt g, int st) {
                        android.bluetooth.BluetoothGattService b = g.getService(BAT);
                        if (b == null) { report("bluetooth read", false, "no battery service"); return; }
                        g.readCharacteristic(b.getCharacteristic(BAT_L));
                    }
                    @Override public void onCharacteristicRead(android.bluetooth.BluetoothGatt g, android.bluetooth.BluetoothGattCharacteristic c, byte[] v, int st) {
                        report("bluetooth read", st == 0 && v.length == 1, "battery " + (v.length > 0 ? (v[0] & 0xFF) : -1) + "%");
                        android.bluetooth.BluetoothGattCharacteristic m = g.getService(HR).getCharacteristic(HR_M);
                        g.setCharacteristicNotification(m, true);
                        g.writeDescriptor(m.getDescriptor(CCCD), android.bluetooth.BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
                    }
                    @Override public void onCharacteristicChanged(android.bluetooth.BluetoothGatt g, android.bluetooth.BluetoothGattCharacteristic c, byte[] v) {
                        if (++beats == 2) { report("bluetooth notify", true, "heart rate " + (v[1] & 0xFF)); g.disconnect(); g.close(); }
                    }
                });
            }
            @Override public void onScanFailed(int code) { report("bluetooth scan", false, "failed " + code); }
        });
    }

    // ---- game controllers: buttons as keys, sticks as joystick motion ----
    @Override public boolean onKeyDown(int code, android.view.KeyEvent e) {
        if (code == android.view.KeyEvent.KEYCODE_BUTTON_A && (e.getSource() & android.view.InputDevice.SOURCE_GAMEPAD) == android.view.InputDevice.SOURCE_GAMEPAD) { report("gamepad button", true, "A from device " + e.getDeviceId()); return true; }
        return super.onKeyDown(code, e);
    }
    @Override public boolean onGenericMotionEvent(android.view.MotionEvent e) {
        if ((e.getSource() & android.view.InputDevice.SOURCE_JOYSTICK) == android.view.InputDevice.SOURCE_JOYSTICK && Math.abs(e.getAxisValue(android.view.MotionEvent.AXIS_X)) > 0.4f) {
            report("gamepad stick", true, "left stick x " + e.getAxisValue(android.view.MotionEvent.AXIS_X)); return true; }
        return super.onGenericMotionEvent(e);
    }

    // ---- notifications: tapped, a button and a reply come from the bench's notifytap steps ----
    void notification() {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(new NotificationChannel(CH, "Checks", NotificationManager.IMPORTANCE_DEFAULT));
        int f = Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0;
        PendingIntent tap = PendingIntent.getActivity(this, 1, new Intent(this, TapActivity.class).putExtra("from", "notification"), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent done = PendingIntent.getBroadcast(this, 2, new Intent(this, Receiver.class).setAction("lab.featcheck.DONE"), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent reply = PendingIntent.getBroadcast(this, 3, new Intent(this, Receiver.class).setAction("lab.featcheck.REPLY"), f | PendingIntent.FLAG_UPDATE_CURRENT);
        RemoteInput in = new RemoteInput.Builder("reply_text").setLabel("Your reply").build();
        NotificationCompat.Builder nb = new NotificationCompat.Builder(this, CH).setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Check notification").setContentText("Tap me, or use a button").setContentIntent(tap).setAutoCancel(true)
            .addAction(new NotificationCompat.Action.Builder(0, "Mark done", done).build())
            .addAction(new NotificationCompat.Action.Builder(0, "Reply", reply).addRemoteInput(in).build());
        NotificationManagerCompat.from(this).notify(7, nb.build());
        report("notification posted", true, "with 2 buttons");
    }
    void haptics() {
        boolean a = getWindow().getDecorView().performHapticFeedback(HapticFeedbackConstants.CONFIRM);
        Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(new long[] { 0, 80, 60, 120 }, new int[] { 0, 255, 0, 128 }, -1));
        if (Build.VERSION.SDK_INT >= 29) v.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK));
        report("haptics", a, "feedback " + a + ", amplitude control " + (Build.VERSION.SDK_INT >= 26 && v.hasAmplitudeControl()));
    }
    void alarm() {
        AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
        PendingIntent p = PendingIntent.getBroadcast(this, 4, new Intent(this, Receiver.class).setAction("lab.featcheck.ALARM"), PendingIntent.FLAG_IMMUTABLE);
        am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 1500, p);
        PendingIntent clock = PendingIntent.getActivity(this, 5, new Intent(this, TapActivity.class), PendingIntent.FLAG_IMMUTABLE);
        am.setAlarmClock(new AlarmManager.AlarmClockInfo(System.currentTimeMillis() + 3600000, clock), clock);
        AlarmManager.AlarmClockInfo next = am.getNextAlarmClock();
        report("alarm clock", next != null, next == null ? "none" : "next at " + new Date(next.getTriggerTime()));
        am.cancel(clock);
    }
    void job() {
        JobScheduler js = (JobScheduler) getSystemService(Context.JOB_SCHEDULER_SERVICE);
        js.schedule(new JobInfo.Builder(42, new ComponentName(this, Job.class)).setMinimumLatency(1000).build());
    }
    void biometric(final String name) {
        int can = BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK);
        info("biometric available", can == BiometricManager.BIOMETRIC_SUCCESS ? "yes" : "code " + can);
        BiometricPrompt bp = new BiometricPrompt(this, ContextCompat.getMainExecutor(this), new BiometricPrompt.AuthenticationCallback() {
            @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r) { report(name, true, "type " + r.getAuthenticationType()); afterUnlock(); }
            @Override public void onAuthenticationError(int code, CharSequence msg) { report(name, false, code + " " + msg); afterUnlock(); }
        });
        bp.authenticate(new BiometricPrompt.PromptInfo.Builder().setTitle("Unlock Feat Check").setSubtitle("Confirm it's you").setNegativeButtonText("Cancel").build());
    }
    // one iPhone unlock prompt at a time: a second one cancels the first, so the passcode check waits for Face ID's answer
    boolean keyguardAsked;
    void afterUnlock() { if (keyguardAsked) return; keyguardAsked = true; check("keyguard", 1000, new Runnable() { public void run() { keyguard(); } }); }
    void keyguard() {
        KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        Intent i = km.createConfirmDeviceCredentialIntent("Confirm", "Enter your passcode");
        if (i == null) { info("keyguard", "no passcode set"); return; }
        startActivityForResult(i, 10);
    }
    void sms() {
        PendingIntent sent = PendingIntent.getBroadcast(this, 6, new Intent(this, Receiver.class).setAction("lab.featcheck.SENT"), PendingIntent.FLAG_IMMUTABLE);
        SmsManager.getDefault().sendTextMessage("+15550100", null, "Hello from Feat Check", sent, null);
    }
    void contacts() {
        Cursor c = getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            new String[] { ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.TYPE },
            null, null, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC");
        if (c == null) { report("contacts query", false, "no cursor"); return; }
        StringBuilder b = new StringBuilder(); int n = c.getCount();
        while (c.moveToNext()) b.append(c.getString(0)).append(" ").append(c.getString(1)).append("; ");
        c.close();
        report("contacts query", n >= 1, n + " numbers: " + b);
    }
    void pickContact() { startActivityForResult(new Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI), 11); }
    void calendar() {
        long now = System.currentTimeMillis();
        Uri.Builder u = CalendarContract.Instances.CONTENT_URI.buildUpon();
        android.content.ContentUris.appendId(u, now - 86400000L); android.content.ContentUris.appendId(u, now + 7 * 86400000L);
        Cursor c = getContentResolver().query(u.build(), new String[] { CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.EVENT_ID }, null, null, CalendarContract.Instances.BEGIN);
        StringBuilder b = new StringBuilder(); int n = c == null ? 0 : c.getCount();
        if (c != null) { while (c.moveToNext()) b.append(c.getString(0)).append("; "); c.close(); }
        info("calendar events this week", n + ": " + b);
        Cursor cal = getContentResolver().query(CalendarContract.Calendars.CONTENT_URI, new String[] { CalendarContract.Calendars._ID, CalendarContract.Calendars.CALENDAR_DISPLAY_NAME }, null, null, null);
        long calId = -1; if (cal != null) { if (cal.moveToFirst()) calId = cal.getLong(0); cal.close(); }
        if (calId < 0) { info("calendar query", "no calendar to write to"); return; }
        ContentValues v = new ContentValues();
        v.put(CalendarContract.Events.CALENDAR_ID, calId); v.put(CalendarContract.Events.TITLE, "Feat Check event");
        v.put(CalendarContract.Events.DTSTART, now + 2 * 86400000L); v.put(CalendarContract.Events.DTEND, now + 2 * 86400000L + 1800000); v.put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().getID());
        Uri e = getContentResolver().insert(CalendarContract.Events.CONTENT_URI, v);
        report("calendar query", e != null, "inserted " + e);
        if (e != null) report("calendar delete", getContentResolver().delete(e, null, null) == 1, "removed it again");
    }
    void calendarIntent() {
        Intent i = new Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI).putExtra(CalendarContract.Events.TITLE, "Lunch with Ada")
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, System.currentTimeMillis() + 86400000L).putExtra(CalendarContract.EXTRA_EVENT_END_TIME, System.currentTimeMillis() + 86400000L + 3600000);
        startActivityForResult(i, 12);
    }
    SpeechRecognizer sr;
    void speech() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { info("speech", "not available"); return; }
        sr = SpeechRecognizer.createSpeechRecognizer(this);
        sr.setRecognitionListener(new RecognitionListener() {
            public void onReadyForSpeech(Bundle p) {}
            public void onBeginningOfSpeech() {}
            public void onRmsChanged(float db) {}
            public void onBufferReceived(byte[] b) {}
            public void onEndOfSpeech() {}
            public void onError(int e) { report("speech", false, "error " + e); }
            public void onResults(Bundle r) { ArrayList<String> t = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION); report("speech", t != null && !t.isEmpty(), "heard: " + t); sr.destroy(); }
            public void onPartialResults(Bundle r) { info("speech partial", String.valueOf(r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION))); }
            public void onEvent(int t, Bundle p) {}
        });
        sr.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM));
    }
    void speechIntent() { startActivityForResult(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_PROMPT, "Say something"), 13); }
    void brightness() {
        WindowManager.LayoutParams lp = getWindow().getAttributes(); lp.screenBrightness = 0.8f; getWindow().setAttributes(lp);
        info("brightness", "asked for 0.8");
    }
    void print() {
        Bitmap bm = Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(bm); c.drawColor(Color.rgb(30, 136, 229));
        PrintHelper ph = new PrintHelper(this); ph.setScaleMode(PrintHelper.SCALE_MODE_FIT);
        ph.printBitmap("Feat Check page", bm, new PrintHelper.OnPrintFinishCallback() { public void onFinish() { java.util.List<android.print.PrintJob> js = ((android.print.PrintManager) getSystemService(PRINT_SERVICE)).getPrintJobs();
            boolean bad = !js.isEmpty() && (js.get(js.size() - 1).isFailed() || js.get(js.size() - 1).isCancelled());
            report("print", !bad, bad ? "the print job failed" : "the print sheet took the page"); } });
    }

    @Override protected void onActivityResult(int req, int code, Intent data) {
        super.onActivityResult(req, code, data);
        if (req == 10) report("keyguard", code == RESULT_OK, "result " + code);
        if (req == 12) report("calendar insert intent", code == RESULT_OK, "result " + code);
        if (req == 13) { ArrayList<String> t = data == null ? null : data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS); report("speech intent", t != null && !t.isEmpty(), "heard: " + t); }
        if (req == 11) {
            if (code != RESULT_OK || data == null || data.getData() == null) { report("contact pick", false, "result " + code); return; }
            Cursor c = getContentResolver().query(data.getData(), new String[] { ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME }, null, null, null);
            String num = null, name = null; if (c != null) { if (c.moveToFirst()) { num = c.getString(0); name = c.getString(1); } c.close(); }
            report("contact pick", num != null, name + " " + num + " from " + data.getData());
        }
    }
}
