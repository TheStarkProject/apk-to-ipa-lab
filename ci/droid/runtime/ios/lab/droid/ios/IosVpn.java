package lab.droid.ios;

import java.io.File;
import java.nio.charset.Charset;
import lab.droid.Droid;
import lab.droid.Vpn;
import org.robovm.apple.dispatch.DispatchQueue;
import org.robovm.apple.foundation.*;
import org.robovm.rt.bro.Bro;
import org.robovm.rt.bro.StringMarshalers;
import org.robovm.rt.bro.annotation.*;
import org.robovm.rt.bro.ptr.BytePtr;

/**
 * An Android VPN app's VpnService as an iPhone VPN (lab.droid.Vpn), through libLabVpn.dylib (ci/droid/vpn.swift):
 *  - in the app: VpnService.prepare asks iOS to add the VPN, startService and stopService for the VPN service start and
 *    stop it (or hand it the intent), and the broadcasts its service sends come back while it is on;
 *  - in the VPN extension (PlugIns/VPN.appex): when iOS starts the tunnel the app's Application and its VPN service run
 *    here with no screen (TunnelBackend), and establish() gets the packet descriptor;
 *  - in the iPhone Simulator, which runs no VPNs: the service runs in the app and a test flow plays iOS's part.
 */
public final class IosVpn {
    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static boolean bound;

    @Library("LabVpn")
    static final class Lib {
        @Bridge(symbol = "lab_vpn_set_hook", optional = true) static native void setHook(@Pointer long hook);
        @Bridge(symbol = "lab_vpn_simulator", optional = true) static native int simulator();
        @Bridge(symbol = "lab_vpn_load", optional = true) static native void load();
        @Bridge(symbol = "lab_vpn_prepare", optional = true) static native void prepare(@org.robovm.rt.bro.annotation.Marshaler(StringMarshalers.AsUtf8ZMarshaler.class) String name);
        @Bridge(symbol = "lab_vpn_start", optional = true) static native void start(@org.robovm.rt.bro.annotation.Marshaler(StringMarshalers.AsUtf8ZMarshaler.class) String intent);
        @Bridge(symbol = "lab_vpn_stop", optional = true) static native void stop();
        @Bridge(symbol = "lab_vpn_reply", optional = true) static native void reply(int id, @org.robovm.rt.bro.annotation.Marshaler(StringMarshalers.AsUtf8ZMarshaler.class) String text);
        @Bridge(symbol = "lab_tunnel_establish", optional = true) static native int establish(@org.robovm.rt.bro.annotation.Marshaler(StringMarshalers.AsUtf8ZMarshaler.class) String json);
        @Bridge(symbol = "lab_tunnel_stopped", optional = true) static native void stopped();
        @Bridge(symbol = "lab_vpn_close", optional = true) static native void close(int fd);
        @Bridge(symbol = "lab_vpn_test_flow", optional = true) static native void testFlow();
        @Bridge(symbol = "lab_vpn_dns", optional = true) static native int dns(BytePtr out, int size);
        @Bridge(symbol = "lab_vpn_footprint", optional = true) static native long footprint();
    }

    /** MobiVM's garbage collector (Boehm's, inside the program) */
    @Library(Library.INTERNAL)
    static final class Gc { @Bridge(symbol = "GC_set_free_space_divisor", optional = true) static native void divisor(long n); }

    /** the library, beside the extension's program or in the app's Frameworks */
    private static synchronized boolean bind() {
        if (bound) return true;
        try {
            String b = NSBundle.getMainBundle().getBundlePath();
            Bro.addSearchPath(Ext.inExtension() ? b : new File(b, "Frameworks").getPath());
            Bro.bind(Lib.class);
            Lib.setHook(org.robovm.rt.VM.getCallbackMethodImpl(IosVpn.class.getDeclaredMethod("hook", int.class, BytePtr.class)));
            bound = true;
        } catch (Throwable t) { Foundation.log("droid-vpn: the VPN part (libLabVpn.dylib) didn't load: " + t); }
        return bound;
    }
    static boolean simulator() { try { return bind() && Lib.simulator() == 1; } catch (Throwable t) { return false; } }

    /** the platform part (lab.droid.Extensions): the raw descriptor calls for every app, and the VPN for a VPN app */
    public static void install() {
        IosPosix.install();
        if (Vpn.host != null || Vpn.vpnService() == null) return;
        if (!bind()) return;
        if (simulator()) { Vpn.host = new Here(); Droid.log("droid-vpn: the iPhone Simulator runs no VPNs: the VPN service runs in the app, with a test flow for iOS's side"); return; }
        Vpn.host = new App();
        Lib.load();
    }

    // ---- the app on a phone ----
    private static volatile boolean prepared;
    private static volatile Vpn.Done asking;
    static final class App implements Vpn.Host {
        public boolean remote() { return true; }
        public boolean prepared() { return prepared; }
        public void prepare(Vpn.Done done) { asking = done; Lib.prepare(label()); }
        public void start(String packed) { Droid.log("droid-vpn: start the VPN"); Lib.start(packed); }
        public void stop() { Droid.log("droid-vpn: stop the VPN"); Lib.stop(); }
        public int establish(String json) { return -1; }
        public void stopped() {}
        public void close(int fd) { Lib.close(fd); }
        public String dns() { return IosVpn.dns(); }
    }
    static String dns() {
        try { BytePtr b = org.robovm.rt.bro.Struct.allocate(BytePtr.class, 1024); Lib.dns(b, 1024); return b.toStringZ(UTF8); }
        catch (Throwable t) { Droid.log("droid-vpn: the phone's DNS servers not read: " + t); return null; }
    }
    static String label() {
        try { NSObject n = NSBundle.getMainBundle().getInfoDictionary().get(new NSString("CFBundleDisplayName")); if (n != null) return n.toString(); } catch (Throwable t) { }
        return String.valueOf(Droid.res == null ? "VPN" : Droid.res.pkg);
    }

    // ---- the VPN extension (and the Simulator's stand-in for it) ----
    static class Tunnel implements Vpn.Host {
        public boolean remote() { return false; }
        public boolean prepared() { return true; }
        public void prepare(Vpn.Done done) { done.ok(true, null); }
        public void start(String packed) {}
        public void stop() {}
        public int establish(String json) { return Lib.establish(json); }
        public void stopped() { Lib.stopped(); }
        public void close(int fd) { Lib.close(fd); }
        public String dns() { return IosVpn.dns(); }
    }
    /** the Simulator: the service in the app, its packets to the test flow */
    static final class Here extends Tunnel {
        public int establish(String json) { Lib.testFlow(); return Lib.establish(json); }
        public void stopped() { Droid.log("droid-vpn: the VPN service stopped"); }
    }

    /** the extension's start (Ext.main, before Apple's extension main makes LabTunnel): iOS's calls then reach hook() */
    static void extensionMain() {
        Vpn.inTunnel = true;
        // the heap grows less before collecting (Boehm's default 3 let a burst of packets take VPN Check from 41 to 57 MB
        // in the Simulator, past iOS's 50 MB for a packet tunnel)
        try { Bro.bind(Gc.class); Gc.divisor(8); } catch (Throwable t) { Foundation.log("droid-vpn: collector setting not made: " + t); }
        if (bind()) Vpn.host = new Tunnel();
    }
    private static boolean booted;
    /** the app's Application and providers in the extension, with no screen (once, at the tunnel's first start) */
    static void boot() {
        if (booted) return;
        booted = true;
        long t0 = System.nanoTime();
        try { lab.natives.Lx.start(); } catch (Throwable t) { Droid.log("droid-vpn: native libraries: " + t); }
        Droid.boot(new TunnelBackend());
        Droid.log("perf: VPN extension: the app started in " + (System.nanoTime() - t0) / 1000000 + " ms");
        DispatchQueue.getMainQueue().after(1500, java.util.concurrent.TimeUnit.MILLISECONDS, new Runnable() { public void run() { System.gc(); memory("started"); } });   // start-up's garbage, before iOS counts the extension's memory
        // iOS stops a packet tunnel past about 50 MB: its memory is logged, and garbage collected early when it nears that
        Thread t = new Thread(new Runnable() { public void run() {
            for (int n = 0; ; n++) {
                try { Thread.sleep(10000); } catch (InterruptedException e) { return; }
                long f = footprint();
                if (f > 40L << 20) System.gc();
                if (n % 30 == 0 || f > 40L << 20) memory(f > 40L << 20 ? "near the limit, collected" : "now");
            }
        } }, "lab-vpn-memory");
        t.setDaemon(true); t.start();
    }

    static long footprint() { try { return Lib.footprint(); } catch (Throwable t) { return -1; } }
    static void memory(String when) {
        Runtime r = Runtime.getRuntime();
        Droid.log("perf: VPN extension memory " + when + ": " + (footprint() >> 20) + " MB as iOS counts it (limit about 50), Java heap " + ((r.totalMemory() - r.freeMemory()) >> 20) + " of " + (r.totalMemory() >> 20) + " MB");
    }
    /** the Simulator check of the extension's own path: -LabVpnTunnel YES starts the app as its VPN extension would (no screen) */
    static boolean tunnelOnly() {
        try { return NSUserDefaults.getStandardUserDefaults().getBoolean("LabVpnTunnel"); } catch (Throwable t) { return false; }
    }
    static void startTunnelOnly() {
        Droid.log("droid-vpn: the app starts as its VPN extension (Simulator check)");
        Vpn.inTunnel = true;
        try { Bro.bind(Gc.class); Gc.divisor(8); } catch (Throwable t) { Foundation.log("droid-vpn: collector setting not made: " + t); }
        bind();
        boot();
        Vpn.host = new Here();
        Vpn.tunnelStart("");
    }

    /** what the Swift side tells: 10 added already?, 11 the VPN's state, 12 prepare's answer, 13 start failed, 14 broadcasts
     *  from the extension; in the extension 20 start, 21 stop (iOS's reason), 22 a message from the app ("id\ntext") */
    @Callback
    static void hook(final int event, BytePtr text) {
        final String s = text == null ? "" : text.toStringZ(UTF8);
        try {
            switch (event) {
                case 10: prepared = s.equals("prepared"); Foundation.log("droid-vpn: VPN " + (s.equals("prepared") ? "added already" : s)); return;
                case 11: Foundation.log("droid-vpn: VPN state " + state(s)); return;
                case 12: {
                    boolean ok = s.equals("ok"); if (ok) prepared = true;
                    Vpn.Done d = asking; asking = null;
                    if (d != null) d.ok(ok, ok ? null : s.startsWith("fail:") ? s.substring(5) : s);
                    return;
                }
                case 13: Foundation.log("droid-vpn: " + s); lab.droid.links.Links.toast(s.startsWith("fail:") ? s.substring(5) : s); return;
                case 14: Vpn.deliver(s); return;
                case 20: main(new Runnable() { public void run() { boot(); Vpn.tunnelStart(s); } }); return;
                case 21: {
                    int r = -1; try { r = Integer.parseInt(s.trim()); } catch (NumberFormatException e) { }
                    // the person switched it off, removed it or chose another VPN: Android's onRevoke
                    final boolean revoked = r == 1 || r == 5 || r == 9 || r == 10 || r == 11 || r == 12 || r == 13;
                    main(new Runnable() { public void run() { Vpn.tunnelStop(revoked); } });
                    return;
                }
                case 22: {
                    int nl = s.indexOf('\n');
                    final int id = Integer.parseInt(s.substring(0, nl));
                    final String msg = s.substring(nl + 1);
                    main(new Runnable() { public void run() {
                        String reply = "";
                        try { reply = msg.equals("stop") ? stopService() : Vpn.tunnelMessage(msg); }
                        finally { Lib.reply(id, reply); }
                    } });
                    return;
                }
                default: Foundation.log("droid-vpn: event " + event + " " + s);
            }
        } catch (Throwable t) { Foundation.log("droid-crash: VPN event " + event + ": " + t); }
    }
    /** the app's stopService, inside the extension: the service ends as on Android (onDestroy), and the VPN with it */
    private static String stopService() {
        for (android.app.Service s : lab.droid.Services.running()) if (s instanceof android.net.VpnService) lab.droid.Services.stopSelf(s);
        return Vpn.tunnelMessage("poll");
    }
    private static void main(Runnable r) { DispatchQueue.getMainQueue().async(r); }
    private static String state(String s) {
        switch (s) { case "0": return "invalid"; case "1": return "off"; case "2": return "connecting"; case "3": return "on"; case "4": return "reconnecting"; case "5": return "switching off"; default: return s; }
    }
}
