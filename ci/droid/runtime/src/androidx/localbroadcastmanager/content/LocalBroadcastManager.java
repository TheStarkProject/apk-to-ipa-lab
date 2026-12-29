package androidx.localbroadcastmanager.content;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;

/** AndroidX's in-app broadcasts, on lab.droid.LocalBroadcasts (which also carries them out of the iPhone VPN extension) */
public final class LocalBroadcastManager {
    private static LocalBroadcastManager sInstance;
    private final lab.droid.LocalBroadcasts l;
    private LocalBroadcastManager(Context c) { l = lab.droid.LocalBroadcasts.made(new lab.droid.LocalBroadcasts(c)); }
    public static LocalBroadcastManager getInstance(Context context) { synchronized (LocalBroadcastManager.class) { if (sInstance == null) sInstance = new LocalBroadcastManager(context); return sInstance; } }
    public void registerReceiver(BroadcastReceiver receiver, IntentFilter filter) { l.register(receiver, filter); }
    public void unregisterReceiver(BroadcastReceiver receiver) { l.unregister(receiver); }
    public boolean sendBroadcast(Intent intent) { return l.send(intent); }
    public void sendBroadcastSync(Intent intent) { l.sendSync(intent); }
}
