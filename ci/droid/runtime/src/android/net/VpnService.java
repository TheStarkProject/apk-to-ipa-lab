package android.net;

import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;

/**
 * Android's VPN service, on an iPhone VPN (lab.droid.Vpn). On iPhone the service runs inside the app's VPN extension (a
 * Network Extension packet tunnel, PlugIns/VPN.appex), where iOS starts it when the person switches the VPN on; the app
 * asks for it with startService as on Android. establish() hands the app a descriptor it reads and writes IP packets on,
 * as Android's tun device: the extension moves them to and from iOS's packet flow. The extension's own sockets don't go
 * through the tunnel, so protect() has nothing to do.
 */
public class VpnService extends Service {
    public static final String SERVICE_INTERFACE = "android.net.VpnService";
    public static final String SERVICE_META_DATA_SUPPORTS_ALWAYS_ON = "android.net.VpnService.SUPPORTS_ALWAYS_ON";

    /** null when the person has already allowed the app's VPN; else the intent to ask them with startActivityForResult */
    public static Intent prepare(Context context) { return lab.droid.Vpn.prepared() ? null : new Intent(lab.droid.Vpn.PREPARE); }
    public IBinder onBind(Intent intent) { return null; }
    /** the person switched the VPN off (in Settings, or another VPN took over) */
    public void onRevoke() { stopSelf(); }
    public boolean protect(int socket) { return true; }
    public boolean protect(Socket socket) { return true; }
    public boolean protect(DatagramSocket socket) { return true; }
    public boolean addAddress(InetAddress address, int prefixLength) { return false; }
    public boolean removeAddress(InetAddress address, int prefixLength) { return false; }
    public boolean setUnderlyingNetworks(Network[] networks) { return true; }
    public final boolean isAlwaysOn() { return false; }
    public final boolean isLockdownEnabled() { return false; }

    private static int check(InetAddress a, int len) {
        if (len < 0 || len > (a instanceof Inet4Address ? 32 : 128)) throw new IllegalArgumentException("Bad prefix length " + len);
        return len;
    }

    public class Builder {
        final lab.droid.Vpn.Settings s = new lab.droid.Vpn.Settings();
        public Builder() {}
        public Builder setSession(String session) { s.session = session; return this; }
        public Builder setConfigureIntent(PendingIntent intent) { return this; }
        public Builder setMtu(int mtu) { if (mtu <= 0) throw new IllegalArgumentException("Bad mtu"); s.mtu = mtu; return this; }
        public Builder setMetered(boolean metered) { return this; }
        public Builder setHttpProxy(ProxyInfo proxy) { s.proxyHost = proxy == null ? null : proxy.getHost(); s.proxyPort = proxy == null ? 0 : proxy.getPort(); return this; }
        public Builder addAddress(InetAddress address, int prefixLength) { s.addresses.add(address.getHostAddress() + "/" + check(address, prefixLength)); return this; }
        public Builder addAddress(String address, int prefixLength) { return addAddress(lab.droid.Vpn.ip(address), prefixLength); }
        public Builder addRoute(InetAddress address, int prefixLength) { s.routes.add(address.getHostAddress() + "/" + check(address, prefixLength)); return this; }
        public Builder addRoute(String address, int prefixLength) { return addRoute(lab.droid.Vpn.ip(address), prefixLength); }
        public Builder addRoute(IpPrefix prefix) { return addRoute(prefix.getAddress(), prefix.getPrefixLength()); }
        public Builder excludeRoute(IpPrefix prefix) { s.excluded.add(prefix.getAddress().getHostAddress() + "/" + prefix.getPrefixLength()); return this; }
        public Builder addDnsServer(InetAddress address) { s.dns.add(address.getHostAddress()); return this; }
        public Builder addDnsServer(String address) { return addDnsServer(lab.droid.Vpn.ip(address)); }
        public Builder addSearchDomain(String domain) { s.searchDomains.add(domain); return this; }
        public Builder allowFamily(int family) { return this; }
        // per-app VPNs need a managed (MDM) iPhone: every app's traffic goes through the tunnel
        public Builder addAllowedApplication(String packageName) throws android.content.pm.PackageManager.NameNotFoundException { lab.droid.Vpn.perApp(); return this; }
        public Builder addDisallowedApplication(String packageName) throws android.content.pm.PackageManager.NameNotFoundException { lab.droid.Vpn.perApp(); return this; }
        public Builder allowBypass() { return this; }
        public Builder setBlocking(boolean blocking) { s.blocking = blocking; return this; }
        public Builder setUnderlyingNetworks(Network[] networks) { return this; }
        /** the tunnel with these settings: a descriptor for IP packets, or null when the VPN isn't allowed or can't start */
        public ParcelFileDescriptor establish() { return lab.droid.Vpn.establish(VpnService.this, s); }
    }
}
