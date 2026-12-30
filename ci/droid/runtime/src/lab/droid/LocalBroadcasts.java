package lab.droid;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import java.util.*;

/**
 * LocalBroadcastManager (AndroidX's and the old support library's stand in for the app's own copy): broadcasts inside the
 * app, as the library does them (receivers matched by filter, delivered on the main thread after the send returns).
 * In the VPN extension each one also goes back to the app (lab.droid.Vpn), where its receivers run.
 */
public final class LocalBroadcasts {
    private final Context app;
    private final Map<BroadcastReceiver, List<IntentFilter>> receivers = new HashMap<BroadcastReceiver, List<IntentFilter>>();
    private final List<Object[]> pending = new ArrayList<Object[]>();
    private boolean posted;
    public LocalBroadcasts(Context c) { app = c.getApplicationContext() != null ? c.getApplicationContext() : c; }

    public void register(BroadcastReceiver r, IntentFilter f) {
        synchronized (receivers) { List<IntentFilter> l = receivers.get(r); if (l == null) receivers.put(r, l = new ArrayList<IntentFilter>()); l.add(f); }
    }
    public void unregister(BroadcastReceiver r) { synchronized (receivers) { receivers.remove(r); } }
    /** true when a receiver took it */
    public boolean send(Intent intent) { return send(intent, true); }
    boolean send(Intent intent, boolean relay) {
        if (relay) Vpn.relay(intent, true);
        List<BroadcastReceiver> hit = new ArrayList<BroadcastReceiver>();
        synchronized (receivers) {
            for (Map.Entry<BroadcastReceiver, List<IntentFilter>> e : receivers.entrySet())
                for (IntentFilter f : e.getValue()) if (f.match(null, intent, false, "LocalBroadcastManager") >= 0) { hit.add(e.getKey()); break; }
            if (hit.isEmpty()) return false;
            pending.add(new Object[] { intent, hit });
            if (!posted) { posted = true; Droid.be.post(new Runnable() { public void run() { runPending(); } }, 0); }
        }
        return true;
    }
    public void sendSync(Intent intent) { if (send(intent)) runPending(); }
    void runPending() {
        while (true) {
            Object[][] batch;
            synchronized (receivers) { posted = false; if (pending.isEmpty()) return; batch = pending.toArray(new Object[0][]); pending.clear(); }
            for (Object[] b : batch) {
                final Intent i = (Intent) b[0];
                @SuppressWarnings("unchecked") List<BroadcastReceiver> rs = (List<BroadcastReceiver>) b[1];
                for (final BroadcastReceiver r : rs) {
                    boolean still; synchronized (receivers) { still = receivers.containsKey(r); }   // unregistered meanwhile: as the library, not delivered
                    if (still) Droid.guard("onReceive", new Runnable() { public void run() { r.onReceive(app, i); } });
                }
            }
        }
    }

    // the two libraries' instances, so a broadcast from the VPN extension reaches the right one's receivers
    static final List<LocalBroadcasts> ALL = new ArrayList<LocalBroadcasts>();
    public static LocalBroadcasts made(LocalBroadcasts l) { synchronized (ALL) { ALL.add(l); } return l; }
    static void fromTunnel(Intent i) { List<LocalBroadcasts> all; synchronized (ALL) { all = new ArrayList<LocalBroadcasts>(ALL); } for (LocalBroadcasts l : all) l.send(i, false); }
}
