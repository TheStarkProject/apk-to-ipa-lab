package java.net;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;

/**
 * Android's VPN shows the app a network interface named tun0 while its tunnel is up; iPhone's is utun3 or so, and in
 * the Simulator (where the service runs in the app) there is none. VPN apps look theirs up by that name: AdAway's
 * VpnConnectionMonitor throws "Failed to find a network interface" without one, and its VPN thread died right after
 * every establish() (Dec 30). lab.droid.Vpn sets lab.vpn.tun (the tunnel's first address) while the tunnel is up;
 * ../../../RtAdd.java puts these two in place of NetworkInterface's own.
 */
public final class LabNetworkInterface {
    private LabNetworkInterface() {}
    static final String TUN = "tun0";
    static final int INDEX = 1000;

    public static Enumeration<NetworkInterface> getNetworkInterfaces$over() throws SocketException {
        List<NetworkInterface> out = new ArrayList<NetworkInterface>();
        @SuppressWarnings("unchecked") List<NetworkInterface> all = (List<NetworkInterface>) call(null, "getNetworkInterfacesList", new Class<?>[0]);
        if (all != null) out.addAll(all);
        NetworkInterface t = tun();
        if (t != null) out.add(t);
        return Collections.enumeration(out);
    }

    public static boolean isUp$over(NetworkInterface n) throws SocketException {
        if (TUN.equals(n.getName()) && n.getIndex() == INDEX) return System.getProperty("lab.vpn.tun") != null;
        return (Boolean) call(n, "hasFlag", new Class<?>[] { int.class }, 1);   // IFF_UP, as NetworkInterface's own isUp
    }

    private static NetworkInterface tun() {
        String a = System.getProperty("lab.vpn.tun");
        if (a == null) return null;
        List<InetAddress> addrs = new ArrayList<InetAddress>();
        List<InterfaceAddress> bound = new ArrayList<InterfaceAddress>();
        try { addrs.add(InetAddress.getByName(a)); } catch (Exception e) { }
        try {
            java.lang.reflect.Constructor<NetworkInterface> c = NetworkInterface.class.getDeclaredConstructor(String.class, int.class, List.class, List.class);
            c.setAccessible(true);
            return c.newInstance(TUN, INDEX, addrs, bound);
        } catch (Exception e) { return null; }
    }

    private static Object call(Object on, String name, Class<?>[] types, Object... args) throws SocketException {
        try {
            Method m = NetworkInterface.class.getDeclaredMethod(name, types);
            m.setAccessible(true);
            return m.invoke(on, args);
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof SocketException) throw (SocketException) e.getCause();
            throw new SocketException(String.valueOf(e.getCause()));
        } catch (Exception e) {
            throw new SocketException("NetworkInterface." + name + ": " + e);
        }
    }
}
