package lab.droid.ios;

import java.net.InetAddress;
import java.util.*;
import lab.droid.Droid;
import lab.droid.Nsd;
import org.robovm.apple.foundation.*;

/** Android's NsdManager on the phone's Bonjour: NSNetServiceBrowser to find, NSNetService to resolve and to announce. */
final class IosNsd implements Nsd.Platform {
    // Bonjour holds its delegates weakly: every browser, service and delegate stays here while in use
    private final Set<Object> keep = Collections.synchronizedSet(new HashSet<Object>());
    static void install() { Nsd.platform = new IosNsd(); }

    public Object browse(final String type, final Nsd.Found f) {
        final NSNetServiceBrowser b = new NSNetServiceBrowser();
        NSNetServiceBrowserDelegateAdapter d = new NSNetServiceBrowserDelegateAdapter() {
            @Override public void didFindService(NSNetServiceBrowser br, NSNetService s, boolean more) { f.found(s.getName(), s.getType()); }
            @Override public void didRemoveService(NSNetServiceBrowser br, NSNetService s, boolean more) { f.lost(s.getName(), s.getType()); }
            @Override public void didNotSearch(NSNetServiceBrowser br, NSDictionary<NSString, NSNumber> err) {
                Droid.log("droid: Bonjour search for " + type + " refused: " + err + " (is the type in NSBonjourServices, and local network access allowed?)"); f.failed(0); }
        };
        b.setDelegate(d);
        Object[] h = { b, d }; keep.add(h);
        b.searchForServices(type, "local.");
        return h;
    }
    public void stopBrowse(Object handle) { Object[] h = (Object[]) handle; ((NSNetServiceBrowser) h[0]).stop(); keep.remove(h); }

    public void resolve(String name, String type, final Nsd.Resolved r) {
        final NSNetService s = new NSNetService("local.", type, name);
        final Object[] h = new Object[2];
        NSNetServiceDelegateAdapter d = new NSNetServiceDelegateAdapter() {
            @Override public void didResolve(NSNetService svc) {
                keep.remove(h); svc.stop();
                List<InetAddress> l = new ArrayList<InetAddress>();
                if (svc.getAddresses() != null) for (NSData a : svc.getAddresses()) { InetAddress ia = address(a.getBytes()); if (ia != null) l.add(ia); }
                Map<String, byte[]> txt = new LinkedHashMap<String, byte[]>();
                try { NSData t = svc.getTXTRecordData(); if (t != null) { NSDictionary<NSString, NSData> m = NSNetService.getDictionaryFromTXTRecordData(t); if (m != null) for (Map.Entry<NSString, NSData> e : m.entrySet()) txt.put(e.getKey().toString(), e.getValue() == null ? null : e.getValue().getBytes()); } } catch (Throwable x) { }
                r.resolved(svc.getHostName(), l.toArray(new InetAddress[0]), (int) svc.getPort(), txt);
            }
            @Override public void didNotResolve(NSNetService svc, NSNetServiceErrorUserInfo err) { keep.remove(h); r.failed(0); }
        };
        h[0] = s; h[1] = d; keep.add(h);
        s.setDelegate(d);
        s.resolve(10);
    }
    /** a sockaddr_in or sockaddr_in6 (Darwin: length, family, port, address) */
    private static InetAddress address(byte[] a) {
        try {
            if (a.length >= 8 && a[1] == 2) return InetAddress.getByAddress(Arrays.copyOfRange(a, 4, 8));
            if (a.length >= 24 && a[1] == 30) return InetAddress.getByAddress(Arrays.copyOfRange(a, 8, 24));
        } catch (Exception e) { }
        return null;
    }

    public Object publish(String name, String type, int port, Map<String, byte[]> txt, final Nsd.Published p) {
        final NSNetService s = new NSNetService("local.", type, name == null ? "" : name, port);
        if (txt != null && !txt.isEmpty()) {
            Map<NSString, NSData> m = new HashMap<NSString, NSData>();
            for (Map.Entry<String, byte[]> e : txt.entrySet()) m.put(new NSString(e.getKey()), new NSData(e.getValue() == null ? new byte[0] : e.getValue()));
            try { s.setTXTRecordData(NSNetService.getDataFromTXTRecordDictionary(new NSDictionary<NSString, NSData>(m))); } catch (Throwable x) { Droid.log("droid: Bonjour TXT record: " + x); }
        }
        final Object[] h = new Object[2];
        NSNetServiceDelegateAdapter d = new NSNetServiceDelegateAdapter() {
            @Override public void didPublish(NSNetService svc) { p.published(svc.getName()); }
            @Override public void didNotPublish(NSNetService svc, NSNetServiceErrorUserInfo err) { keep.remove(h); p.failed(0); }
        };
        h[0] = s; h[1] = d; keep.add(h);
        s.setDelegate(d);
        s.publish();
        return h;
    }
    public void unpublish(Object handle) { Object[] h = (Object[]) handle; ((NSNetService) h[0]).stop(); keep.remove(h); }
}
