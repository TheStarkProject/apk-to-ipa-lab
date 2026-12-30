package lab.droid;

import android.app.Activity;
import android.app.Service;
import android.content.Intent;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;
import java.io.*;
import java.util.*;

/**
 * An Android VPN app's VpnService on an iPhone VPN. On a phone the service runs in the app's VPN extension (a packet
 * tunnel, PlugIns/VPN.appex, which carries a copy of the app's program): the app's startService and stopService go there
 * (start the tunnel, or a message to it), and iOS starts the extension, which runs the service; establish() then gives
 * it a descriptor for packets that the platform moves to and from iOS's packet flow. Broadcasts the service sends go back
 * to the app. Where there is no extension (the iPhone Simulator, which can't run VPNs) the service runs in the app.
 * The platform part (lab.droid.ios.IosVpn) sets host; without one, the app's VPN can't be switched on.
 */
public final class Vpn {
    /** VpnService.prepare's intent: the person allows the app's VPN (iOS asks "Add VPN Configurations?") */
    public static final String PREPARE = "lab.droid.vpn.PREPARE";

    public interface Host {
        /** the service runs in the VPN extension, not in this process (the app on a phone) */
        boolean remote();
        boolean prepared();
        /** ask the person to allow the VPN; done.ok(true) once allowed (done may be called on any thread) */
        void prepare(Done done);
        /** the app's startService for its VPN service: start the VPN with this intent, or send it to the running one */
        void start(String packed);
        /** the app's stopService for its VPN service */
        void stop();
        /** in the process that runs the service: the tunnel with these settings; a packet descriptor, or -1 */
        int establish(String settingsJson);
        /** the service stopped: the VPN goes off */
        void stopped();
        /** close a descriptor establish gave */
        void close(int fd);
        /** the phone's own DNS servers, comma-separated */
        String dns();
    }
    public interface Done { void ok(boolean allowed, String why); }

    public static volatile Host host;
    /** this process is the VPN extension, which runs the service */
    public static volatile boolean inTunnel;
    /** the VPN is on (this process made the tunnel, or iOS says the app's VPN is connected): apps see a VPN network */
    public static volatile boolean up;

    /** the phone's DNS servers (LinkProperties.getDnsServers): DNS-blocking VPN apps forward their queries to them */
    public static List<java.net.InetAddress> systemDns() {
        List<java.net.InetAddress> out = new ArrayList<java.net.InetAddress>();
        Host h = host;
        String s = h == null ? null : h.dns();
        if (s != null) for (String a : s.split(",")) { a = a.trim(); int pct = a.indexOf('%'); if (pct > 0) a = a.substring(0, pct); if (!a.isEmpty()) try { out.add(java.net.InetAddress.getByName(a)); } catch (Exception e) { } }
        return out;
    }
    public static boolean prepared() { Host h = host; return h != null && h.prepared(); }

    /** the settings an app's VpnService.Builder collects */
    public static final class Settings {
        public String session;
        public int mtu;
        public boolean blocking = true;
        public String proxyHost;
        public int proxyPort;
        public final List<String> addresses = new ArrayList<String>(), routes = new ArrayList<String>(), excluded = new ArrayList<String>(),
            dns = new ArrayList<String>(), searchDomains = new ArrayList<String>();
        String json() {
            StringBuilder b = new StringBuilder("{");
            b.append("\"session\":").append(Json.quote(session == null ? "" : session)).append(",\"mtu\":").append(mtu).append(",\"blocking\":").append(blocking);
            if (proxyHost != null) b.append(",\"proxyHost\":").append(Json.quote(proxyHost)).append(",\"proxyPort\":").append(proxyPort);
            list(b, "addresses", addresses); list(b, "routes", routes); list(b, "excluded", excluded); list(b, "dns", dns); list(b, "searchDomains", searchDomains);
            return b.append('}').toString();
        }
        private static void list(StringBuilder b, String k, List<String> v) {
            b.append(",\"").append(k).append("\":[");
            for (int i = 0; i < v.size(); i++) b.append(i == 0 ? "" : ",").append(Json.quote(v.get(i)));
            b.append(']');
        }
    }

    public static java.net.InetAddress ip(String s) {
        try { return java.net.InetAddress.getByName(s); } catch (java.net.UnknownHostException e) { throw new IllegalArgumentException("Bad address " + s); }
    }
    public static void perApp() { Droid.missing("VPN for some apps only (addAllowedApplication): an iPhone VPN covers every app unless the phone is managed (MDM)"); }

    /** the app's VpnService.Builder.establish() */
    public static ParcelFileDescriptor establish(VpnService s, Settings settings) {
        Host h = host;
        if (h == null) { Droid.missing("VPN: this build can't make an iPhone VPN (no Network Extension)"); return null; }
        if (h.remote()) { Droid.log("droid-vpn: establish() in the app: the VPN runs in its extension, ask it with startService"); return null; }
        if (settings.addresses.isEmpty()) throw new IllegalArgumentException("At least one address must be specified");
        String json = settings.json();
        Droid.log("droid-vpn: establish " + json);
        long t0 = System.nanoTime();
        int fd = h.establish(json);
        Droid.log("droid-vpn: tunnel " + (fd >= 0 ? "up" : "not up") + " in " + (System.nanoTime() - t0) / 1000000 + " ms");
        if (fd < 0) return null;
        String a = settings.addresses.get(0); int cut = a.indexOf('/');
        System.setProperty("lab.vpn.tun", cut > 0 ? a.substring(0, cut) : a);   // the app sees a tun0 interface (rtadd's LabNetworkInterface)
        up = true;
        return ParcelFileDescriptor.lab$socket(fd, settings.blocking);
    }

    /** startService / stopService for one of the app's services: true when it is the VPN service and went to the extension */
    static boolean start(String cls, Intent intent) {
        Host h = host;
        if (h == null || !h.remote() || !isVpn(cls)) return false;
        if (intent.getComponent() == null) intent.setComponent(new android.content.ComponentName(Droid.res.pkg, cls));
        h.start(pack(intent));
        return true;
    }
    static boolean stop(String cls) {
        Host h = host;
        if (h == null || !h.remote() || !isVpn(cls)) return false;
        h.stop();
        return true;
    }
    static boolean isVpn(String cls) {
        try { return VpnService.class.isAssignableFrom(Class.forName(cls)); } catch (Throwable t) { return false; }
    }
    /** a service stopped (stopSelf, stopService): when it is the VPN service in the extension, the VPN goes off */
    static void stopped(Service s) {
        if (!(s instanceof VpnService)) return;
        System.clearProperty("lab.vpn.tun"); up = false;
        Host h = host; if (h != null && !h.remote()) h.stopped();
    }

    // ---- in the extension: what iOS asks of the tunnel ----

    /** iOS started the tunnel (the person switched it on, or the app asked) with the app's startService intent */
    public static void tunnelStart(String packed) {
        Intent i = packed == null || packed.isEmpty() ? null : unpack(packed);
        if (i == null) {   // switched on in Settings: the service with no command, as Android's always-on VPN starts it
            String cls = vpnService();
            if (cls == null) { Droid.log("droid-vpn: the app has no VPN service"); Host h = host; if (h != null) h.stopped(); return; }
            i = new Intent(VpnService.SERVICE_INTERFACE); i.setComponent(new android.content.ComponentName(Droid.res.pkg, cls));
        }
        Droid.log("droid-vpn: tunnel start " + i);
        Services.start(Droid.app, i);
    }
    /** a message from the app: another startService intent for the running service, or its poll for broadcasts */
    public static String tunnelMessage(String packed) {
        if (packed.startsWith("poll")) return outbox();
        Intent i = unpack(packed);
        if (i != null) Services.start(Droid.app, i);
        return outbox();
    }
    /** iOS stops the tunnel: the person switched it off (onRevoke, as when Android's VPN is turned off in Settings), or the app asked */
    public static void tunnelStop(boolean revoked) {
        for (final Service s : Services.running()) {
            if (!(s instanceof VpnService)) continue;
            if (revoked) Droid.guard("VpnService.onRevoke", new Runnable() { public void run() { ((VpnService) s).onRevoke(); } });
            Services.stopSelf(s);
        }
    }
    /** the app's VPN service (the one that takes android.net.VpnService, or needs BIND_VPN_SERVICE) */
    public static String vpnService() {
        for (Map.Entry<String, Object> e : Res.map(Droid.res.manifest.get("components")).entrySet()) {
            Map<String, Object> c = Res.map(e.getValue());
            if (!"service".equals(Res.str(c.get("kind")))) continue;
            Object a = c.get("actions");
            if ("android.permission.BIND_VPN_SERVICE".equals(Res.str(c.get("permission"))) || (a instanceof List && ((List<?>) a).contains(VpnService.SERVICE_INTERFACE))) return e.getKey();
        }
        return null;
    }

    // ---- broadcasts from the extension back to the app (it asks for them while the VPN is on) ----
    private static final List<String> OUT = new ArrayList<String>();
    /** a broadcast the service sent (local: through LocalBroadcastManager): the app gets it too */
    public static void relay(Intent i, boolean local) {
        if (!inTunnel) return;
        synchronized (OUT) { if (OUT.size() < 200) OUT.add((local ? "L" : "B") + pack(i)); }
    }
    static String outbox() {
        synchronized (OUT) {
            StringBuilder b = new StringBuilder();
            for (String s : OUT) b.append(s.replace("\n", "\\n")).append('\n');
            OUT.clear();
            return b.toString();
        }
    }
    /** in the app: the broadcasts the extension sent, each to the app's own receivers */
    public static void deliver(String box) {
        if (box == null || box.isEmpty()) return;
        for (String line : box.split("\n")) {
            if (line.length() < 2) continue;
            final boolean local = line.charAt(0) == 'L';
            final Intent i = unpack(line.substring(1).replace("\\n", "\n"));
            if (i == null) continue;
            Droid.runOnMain(new Runnable() { public void run() {
                if (local) LocalBroadcasts.fromTunnel(i); else Broadcasts.send(Droid.app, i);
            } });
        }
    }
    // ---- intents across the two processes: toUri, and the extras it can't carry as serialized Java ----
    static String pack(Intent i) {
        StringBuilder b = new StringBuilder(i.toUri(Intent.URI_INTENT_SCHEME));
        android.os.Bundle ex = i.getExtras();
        if (ex != null) for (String k : ex.keySet()) {
            Object v = ex.get(k);
            if (v == null || v instanceof String || v instanceof Boolean || v instanceof Number || v instanceof Character) continue;
            if (!(v instanceof Serializable)) { Droid.missing("VPN: an intent extra the app and its VPN extension can't share (" + v.getClass().getName() + ")"); continue; }
            try {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                ObjectOutputStream o = new ObjectOutputStream(bo); o.writeObject(v); o.close();
                b.append('\t').append(k.replace("\t", " ")).append('\t').append(android.util.Base64.encodeToString(bo.toByteArray(), android.util.Base64.NO_WRAP));
            } catch (Throwable t) { Droid.missing("VPN: intent extra " + k + " not shared: " + t); }
        }
        return b.toString();
    }
    static Intent unpack(String s) {
        String[] p = s.split("\t");
        Intent i;
        try { i = Intent.parseUri(p[0], Intent.URI_INTENT_SCHEME); } catch (Throwable t) { Droid.log("droid-vpn: intent not read: " + t); return null; }
        for (int k = 1; k + 1 < p.length; k += 2) {
            try { i.putExtra(p[k], (Serializable) new ObjectInputStream(new ByteArrayInputStream(android.util.Base64.decode(p[k + 1], android.util.Base64.NO_WRAP))).readObject()); }
            catch (Throwable t) { Droid.log("droid-vpn: intent extra " + p[k] + " not read: " + t); }
        }
        return i;
    }

    // ---- VpnService.prepare's intent, as startActivityForResult ----
    static void ask(final int requestCode, final Activity from) {
        final Host h = host;
        if (h == null) { Droid.missing("VPN: this build can't make an iPhone VPN (no Network Extension)"); result(from, requestCode, false); return; }
        if (h.prepared()) { result(from, requestCode, true); return; }
        h.prepare(new Done() { public void ok(boolean allowed, String why) {
            Droid.log("droid-vpn: VPN " + (allowed ? "allowed" : "not allowed: " + why));
            if (!allowed && why != null && !why.isEmpty() && from != null) explain(from, why);
            result(from, requestCode, allowed);
        } });
    }
    private static void result(final Activity from, final int req, final boolean ok) {
        if (from == null || req < 0) return;
        Droid.runOnMain(new Runnable() { public void run() { Droid.guard("onActivityResult", new Runnable() { public void run() { from.deliverResult(req, ok ? Activity.RESULT_OK : Activity.RESULT_CANCELED, null); } }); } });
    }
    private static void explain(final Activity from, final String why) {
        Droid.runOnMain(new Runnable() { public void run() {
            try { new android.app.AlertDialog.Builder(from).setTitle("VPN not available").setMessage(why).setPositiveButton(android.R.string.ok, null).show(); }
            catch (Throwable t) { Droid.log("droid-vpn: " + why); }
        } });
    }
}
