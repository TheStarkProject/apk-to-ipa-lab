package android.net.nsd;

import java.net.InetAddress;
import java.util.*;
import lab.droid.Droid;

/**
 * Finding and announcing services on the local network (mDNS / Bonjour), through the phone's Bonjour (lab.droid.Nsd).
 * Callbacks come on the main thread, after the call returns, as on Android.
 */
public final class NsdManager {
    public static final int PROTOCOL_DNS_SD = 1;
    public static final int FAILURE_INTERNAL_ERROR = 0, FAILURE_ALREADY_ACTIVE = 3, FAILURE_MAX_LIMIT = 4, FAILURE_OPERATION_NOT_RUNNING = 5, FAILURE_BAD_PARAMETERS = 6;
    public static final String ACTION_NSD_STATE_CHANGED = "android.net.nsd.STATE_CHANGED", EXTRA_NSD_STATE = "nsd_state";
    public static final int NSD_STATE_DISABLED = 1, NSD_STATE_ENABLED = 2;

    public interface DiscoveryListener {
        void onStartDiscoveryFailed(String serviceType, int errorCode);
        void onStopDiscoveryFailed(String serviceType, int errorCode);
        void onDiscoveryStarted(String serviceType);
        void onDiscoveryStopped(String serviceType);
        void onServiceFound(NsdServiceInfo serviceInfo);
        void onServiceLost(NsdServiceInfo serviceInfo);
    }
    public interface RegistrationListener {
        void onRegistrationFailed(NsdServiceInfo serviceInfo, int errorCode);
        void onUnregistrationFailed(NsdServiceInfo serviceInfo, int errorCode);
        void onServiceRegistered(NsdServiceInfo serviceInfo);
        void onServiceUnregistered(NsdServiceInfo serviceInfo);
    }
    public interface ResolveListener {
        void onResolveFailed(NsdServiceInfo serviceInfo, int errorCode);
        void onServiceResolved(NsdServiceInfo serviceInfo);
    }
    public interface ServiceInfoCallback {
        void onServiceInfoCallbackRegistrationFailed(int errorCode);
        void onServiceUpdated(NsdServiceInfo serviceInfo);
        void onServiceLost();
        void onServiceInfoCallbackUnregistered();
    }

    private final Map<Object, Object[]> mActive = new IdentityHashMap<Object, Object[]>();   // listener -> {type, platform handle}
    private static boolean sTold;
    private static void tell() { if (!sTold) { sTold = true; Droid.missing("NsdManager: no Bonjour on this build; searches find nothing"); } }
    private static void post(Runnable r) { if (Droid.be != null) Droid.be.post(r, 0); else r.run(); }

    public void discoverServices(final String serviceType, int protocolType, final DiscoveryListener l) {
        if (l == null || serviceType == null || serviceType.isEmpty()) throw new IllegalArgumentException("listener and service type are required");
        final Object[] slot = { serviceType, null };
        synchronized (mActive) { if (mActive.containsKey(l)) throw new IllegalArgumentException("listener already in use"); mActive.put(l, slot); }
        post(new Runnable() { public void run() { l.onDiscoveryStarted(serviceType); } });
        if (lab.droid.Nsd.platform == null) { tell(); return; }
        final String t = lab.droid.Nsd.type(serviceType);
        slot[1] = lab.droid.Nsd.platform.browse(t, new lab.droid.Nsd.Found() {
            public void found(String name, String type) { final NsdServiceInfo i = info(name, type); post(new Runnable() { public void run() { if (active(l)) l.onServiceFound(i); } }); }
            public void lost(String name, String type) { final NsdServiceInfo i = info(name, type); post(new Runnable() { public void run() { if (active(l)) l.onServiceLost(i); } }); }
            public void failed(final int code) { synchronized (mActive) { mActive.remove(l); } post(new Runnable() { public void run() { l.onStartDiscoveryFailed(serviceType, FAILURE_INTERNAL_ERROR); } }); }
        });
    }
    private boolean active(Object l) { synchronized (mActive) { return mActive.containsKey(l); } }
    private static NsdServiceInfo info(String name, String type) { NsdServiceInfo i = new NsdServiceInfo(); i.setServiceName(name); i.setServiceType(type); return i; }
    public void discoverServices(String serviceType, int protocolType, android.net.Network network, java.util.concurrent.Executor e, DiscoveryListener l) { discoverServices(serviceType, protocolType, l); }
    public void discoverServices(String serviceType, int protocolType, android.net.NetworkRequest req, java.util.concurrent.Executor e, DiscoveryListener l) { discoverServices(serviceType, protocolType, l); }
    public void stopServiceDiscovery(final DiscoveryListener l) {
        final Object[] slot; synchronized (mActive) { slot = mActive.remove(l); }
        if (slot == null) throw new IllegalArgumentException("listener not registered");
        if (slot[1] != null && lab.droid.Nsd.platform != null) lab.droid.Nsd.platform.stopBrowse(slot[1]);
        post(new Runnable() { public void run() { l.onDiscoveryStopped((String) slot[0]); } });
    }
    public void registerService(final NsdServiceInfo info, int protocolType, final RegistrationListener l) {
        if (l == null || info == null) throw new IllegalArgumentException("listener and service info are required");
        final Object[] slot = { String.valueOf(info.getServiceType()), null };
        synchronized (mActive) { if (mActive.containsKey(l)) throw new IllegalArgumentException("listener already in use"); mActive.put(l, slot); }
        if (lab.droid.Nsd.platform == null) { tell(); post(new Runnable() { public void run() { l.onServiceRegistered(info); } }); return; }
        slot[1] = lab.droid.Nsd.platform.publish(info.getServiceName(), lab.droid.Nsd.type(info.getServiceType()), info.getPort(), info.getAttributes(), new lab.droid.Nsd.Published() {
            public void published(String name) { info.setServiceName(name); post(new Runnable() { public void run() { l.onServiceRegistered(info); } }); }
            public void failed(int code) { synchronized (mActive) { mActive.remove(l); } post(new Runnable() { public void run() { l.onRegistrationFailed(info, FAILURE_INTERNAL_ERROR); } }); }
        });
    }
    public void registerService(NsdServiceInfo info, int protocolType, java.util.concurrent.Executor e, RegistrationListener l) { registerService(info, protocolType, l); }
    public void unregisterService(final RegistrationListener l) {
        final Object[] slot; synchronized (mActive) { slot = mActive.remove(l); }
        if (slot == null) throw new IllegalArgumentException("listener not registered");
        if (slot[1] != null && lab.droid.Nsd.platform != null) lab.droid.Nsd.platform.unpublish(slot[1]);
        post(new Runnable() { public void run() { l.onServiceUnregistered(new NsdServiceInfo()); } });
    }
    public void resolveService(final NsdServiceInfo info, final ResolveListener l) {
        if (lab.droid.Nsd.platform == null || info.getServiceName() == null || info.getServiceType() == null) { post(new Runnable() { public void run() { l.onResolveFailed(info, FAILURE_INTERNAL_ERROR); } }); return; }
        lab.droid.Nsd.platform.resolve(info.getServiceName(), lab.droid.Nsd.type(info.getServiceType()), new lab.droid.Nsd.Resolved() {
            public void resolved(String host, InetAddress[] addrs, int port, Map<String, byte[]> txt) {
                final NsdServiceInfo r = info(info.getServiceName(), info.getServiceType());
                List<InetAddress> l4 = new ArrayList<InetAddress>(); for (InetAddress a : addrs) if (a instanceof java.net.Inet4Address) l4.add(a); for (InetAddress a : addrs) if (!(a instanceof java.net.Inet4Address)) l4.add(a);
                r.setHostAddresses(l4); r.setPort(port); r.lab$hostName(host);
                if (txt != null) for (Map.Entry<String, byte[]> e : txt.entrySet()) try { r.setAttribute(e.getKey(), e.getValue()); } catch (IllegalArgumentException x) { }
                post(new Runnable() { public void run() { l.onServiceResolved(r); } });
            }
            public void failed(int code) { post(new Runnable() { public void run() { l.onResolveFailed(info, FAILURE_INTERNAL_ERROR); } }); }
        });
    }
    public void resolveService(NsdServiceInfo info, java.util.concurrent.Executor e, ResolveListener l) { resolveService(info, l); }
    public void stopServiceResolution(ResolveListener l) { }
    public void registerServiceInfoCallback(final NsdServiceInfo info, java.util.concurrent.Executor e, final ServiceInfoCallback cb) {
        resolveService(info, new ResolveListener() {
            public void onResolveFailed(NsdServiceInfo i, int code) { cb.onServiceInfoCallbackRegistrationFailed(code); }
            public void onServiceResolved(NsdServiceInfo i) { cb.onServiceUpdated(i); }
        });
    }
    public void unregisterServiceInfoCallback(ServiceInfoCallback cb) { post(new Runnable() { public void run() { } }); }
}
