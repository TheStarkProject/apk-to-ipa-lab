package lab.droid.ios;

import java.io.ByteArrayOutputStream;
import java.util.*;
import lab.droid.Ble;
import lab.droid.Droid;
import lab.droid.Features;
import org.robovm.apple.corebluetooth.*;
import org.robovm.apple.dispatch.DispatchQueue;
import org.robovm.apple.foundation.*;

/**
 * Bluetooth Low Energy through CoreBluetooth (lab.droid.Ble). The central manager starts on the first Bluetooth call,
 * which is when iPhone asks the person; each advertisement is turned back into the AD structures Android apps parse.
 * Characteristics and descriptors get small numbers (handles) the Java side uses to name them.
 */
final class IosBle implements Ble.Platform {
    private CBCentralManager mgr; private final List<Runnable> whenOn = new ArrayList<Runnable>(); private final List<Features.Done<Boolean>> asked = new ArrayList<Features.Done<Boolean>>();
    private Ble.Scan scan;
    private final Map<String, CBPeripheral> seen = new HashMap<String, CBPeripheral>();
    private final Map<String, Ble.Link> links = new HashMap<String, Ble.Link>();
    private final Map<String, Map<Integer, CBCharacteristic>> chars = new HashMap<String, Map<Integer, CBCharacteristic>>();
    private final Map<String, Map<Integer, CBDescriptor>> descs = new HashMap<String, Map<Integer, CBDescriptor>>();
    private final Map<Long, Integer> handles = new HashMap<Long, Integer>();
    private final Map<String, int[]> pending = new HashMap<String, int[]>();
    private int next = 1;
    private CBCentralManagerDelegateAdapter cd; private CBPeripheralDelegateAdapter pd;   // CoreBluetooth holds delegates weakly

    static void install() { Ble.platform = new IosBle(); }
    private static void main(Runnable r) { IosAv.main(r); }
    private static String id(CBPeer p) { return p.getIdentifier().asString(); }
    private static String uuid(CBUUID u) { return u.getUUIDString(); }

    /** the manager exists from the first call (that shows iPhone's Bluetooth prompt); r runs once Bluetooth is on */
    private void ready(final Runnable r) {
        main(new Runnable() { public void run() {
            if (mgr == null) {
                cd = new CBCentralManagerDelegateAdapter() {
                    @Override public void didUpdateState(CBCentralManager m) {
                        boolean on = m.getState() == CBManagerState.PoweredOn;
                        Droid.log("droid: Bluetooth " + m.getState());
                        List<Features.Done<Boolean>> a = new ArrayList<Features.Done<Boolean>>(asked); asked.clear();
                        for (Features.Done<Boolean> d : a) d.done(access() > 0);
                        if (on) { List<Runnable> w = new ArrayList<Runnable>(whenOn); whenOn.clear(); for (Runnable x : w) x.run(); }
                        else if (m.getState() != CBManagerState.Unknown && m.getState() != CBManagerState.Resetting) {
                            whenOn.clear();
                            if (waitingScan != null) { Ble.Scan s = waitingScan; waitingScan = null; s.failed(3); }   // SCAN_FAILED_INTERNAL_ERROR, as with Bluetooth off
                            if (scan != null) { Ble.Scan s = scan; scan = null; s.failed(2); }
                            for (Ble.Link l : new ArrayList<Ble.Link>(links.values())) l.state(false, 133);
                        }
                    }
                    @Override public void didDiscoverPeripheral(CBCentralManager m, CBPeripheral p, CBAdvertisementData ad, NSNumber rssi) {
                        String i = id(p); seen.put(i, p);
                        if (scan != null) scan.found(i, p.getName(), rssi == null ? -127 : rssi.intValue(), adv(ad), safeConnectable(ad));
                    }
                    @Override public void didConnectPeripheral(CBCentralManager m, CBPeripheral p) { Ble.Link l = links.get(id(p)); if (l != null) l.state(true, 0); }
                    @Override public void didFailToConnectPeripheral(CBCentralManager m, CBPeripheral p, NSError e) { Ble.Link l = links.get(id(p)); if (l != null) l.state(false, 133); }
                    @Override public void didDisconnectPeripheral(CBCentralManager m, CBPeripheral p, NSError e) { Ble.Link l = links.get(id(p)); if (l != null) l.state(false, e == null ? 0 : 8); }
                };
                pd = peripheralDelegate();
                mgr = new CBCentralManager(cd, null);
            }
            if (r == null) return;
            if (mgr.getState() == CBManagerState.PoweredOn) r.run(); else whenOn.add(r);
        }});
    }
    private static boolean safeConnectable(CBAdvertisementData ad) { try { return ad.isConnectable(); } catch (Throwable t) { return true; } }

    public int access() {
        try {
            CBManagerAuthorization a = CBCentralManager.authorization();
            return a == CBManagerAuthorization.AllowedAlways ? 1 : a == CBManagerAuthorization.NotDetermined ? 0 : -1;
        } catch (Throwable t) { return 1; }
    }
    public void requestAccess(final Features.Done<Boolean> done) {
        if (access() != 0) { done.done(access() > 0); return; }
        main(new Runnable() { public void run() { asked.add(done); ready(null); } });
    }
    public boolean on() { if (access() < 0) return false; ready(null); return mgr == null || mgr.getState() != CBManagerState.PoweredOff && mgr.getState() != CBManagerState.Unsupported; }

    private Ble.Scan waitingScan;
    public void scan(final Ble.Scan s) {
        main(new Runnable() { public void run() { waitingScan = s; } });
        ready(new Runnable() { public void run() { waitingScan = null; scan = s; mgr.scanForPeripherals(null, new CBCentralManagerScanOptions().setAllowsDuplicates(true)); } });
    }
    public void stopScan() { main(new Runnable() { public void run() { scan = null; if (mgr != null) mgr.stopScan(); } }); }

    public void connect(final String id, final Ble.Link l) {
        ready(new Runnable() { public void run() {
            CBPeripheral p = peripheral(id);
            if (p == null) { l.state(false, 133); return; }
            links.put(id, l); p.setDelegate(pd);
            mgr.connectPeripheral(p, null);
        }});
    }
    private CBPeripheral peripheral(String id) {
        CBPeripheral p = seen.get(id);
        if (p == null && mgr != null) {   // a device from an earlier run, known by its identifier
            NSArray<CBPeripheral> got = mgr.retrievePeripheralsWithId(new NSArray<NSUUID>(new NSUUID(id)));
            if (got != null && got.size() > 0) { p = got.get(0); seen.put(id, p); }
        }
        return p;
    }
    public void disconnect(final String id) { main(new Runnable() { public void run() { CBPeripheral p = seen.get(id); if (p != null && mgr != null) mgr.cancelPeripheralConnection(p); } }); }

    public void discover(final String id) {
        main(new Runnable() { public void run() { CBPeripheral p = seen.get(id); if (p == null) return;
            chars.put(id, new HashMap<Integer, CBCharacteristic>()); descs.put(id, new HashMap<Integer, CBDescriptor>()); pending.put(id, new int[] { 1 });
            p.discoverServices(null); } });
    }
    private CBPeripheralDelegateAdapter peripheralDelegate() {
        return new CBPeripheralDelegateAdapter() {
            @Override public void didDiscoverServices(CBPeripheral p, NSError e) {
                String i = id(p); int[] left = pending.get(i); if (left == null) return;
                if (e != null || p.getServices() == null) { left[0] = 0; links.get(i).services(new ArrayList<Ble.Svc>(), 129); return; }
                left[0] = p.getServices().size();
                for (CBService s : p.getServices()) p.discoverCharacteristics(null, s);
                if (left[0] == 0) done(p);
            }
            @Override public void didDiscoverCharacteristics(CBPeripheral p, CBService s, NSError e) {
                String i = id(p); int[] left = pending.get(i); if (left == null) return;
                left[0]--;
                if (s.getCharacteristics() != null) for (CBCharacteristic c : s.getCharacteristics()) { left[0]++; p.discoverDescriptors(c); }
                if (left[0] == 0) done(p);
            }
            @Override public void didDiscoverDescriptors(CBPeripheral p, CBCharacteristic c, NSError e) {
                int[] left = pending.get(id(p)); if (left == null) return;
                if (--left[0] == 0) done(p);
            }
            @Override public void didUpdateValue(CBPeripheral p, CBCharacteristic c, NSError e) {
                Ble.Link l = links.get(id(p)); Integer h = handles.get(c.getHandle()); if (l == null || h == null) return;
                byte[] v = c.getValue() == null ? new byte[0] : c.getValue().getBytes();
                if (readWait.remove(h)) l.read(h, v, e == null ? 0 : 2); else if (e == null) l.changed(h, v);
            }
            @Override public void didWriteValue(CBPeripheral p, CBCharacteristic c, NSError e) {
                Ble.Link l = links.get(id(p)); Integer h = handles.get(c.getHandle()); if (l != null && h != null) l.wrote(h, e == null ? 0 : 3);
            }
            @Override public void didUpdateNotificationState(CBPeripheral p, CBCharacteristic c, NSError e) {
                Ble.Link l = links.get(id(p)); Integer h = handles.get(c.getHandle()); if (l != null && h != null) l.notifying(h, c.isNotifying(), e == null ? 0 : 3);
            }
            @Override public void didUpdateValue(CBPeripheral p, CBDescriptor d, NSError e) {
                Ble.Link l = links.get(id(p)); Integer h = handles.get(d.getHandle()); if (l == null || h == null) return;
                NSObject v = d.getValue();
                byte[] b = v instanceof NSData ? ((NSData) v).getBytes() : v instanceof NSString ? v.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)
                    : v instanceof NSNumber ? new byte[] { (byte) ((NSNumber) v).intValue(), (byte) (((NSNumber) v).intValue() >> 8) } : new byte[0];
                l.descRead(h, b, e == null ? 0 : 2);
            }
            @Override public void didReadRSSI(CBPeripheral p, NSNumber rssi, NSError e) { Ble.Link l = links.get(id(p)); if (l != null) l.rssi(rssi == null ? -127 : rssi.intValue(), e == null ? 0 : 257); }
        };
    }
    private final Set<Integer> readWait = new HashSet<Integer>();
    private void done(CBPeripheral p) {
        String i = id(p); pending.remove(i);
        List<Ble.Svc> out = new ArrayList<Ble.Svc>();
        if (p.getServices() != null) for (CBService s : p.getServices()) {
            Ble.Svc bs = new Ble.Svc(); bs.uuid = uuid(s.getUUID()); bs.primary = s.isPrimary();
            if (s.getCharacteristics() != null) for (CBCharacteristic c : s.getCharacteristics()) {
                Ble.Chr bc = new Ble.Chr(); bc.handle = handle(c.getHandle()); bc.uuid = uuid(c.getUUID()); bc.props = (int) (c.getProperties().value() & 0xFF);
                chars.get(i).put(bc.handle, c);
                if (c.getDescriptors() != null) for (CBDescriptor d : c.getDescriptors()) { Ble.Desc bd = new Ble.Desc(); bd.handle = handle(d.getHandle()); bd.uuid = uuid(d.getUUID()); descs.get(i).put(bd.handle, d); bc.descs.add(bd); }
                bs.chars.add(bc);
            }
            out.add(bs);
        }
        Ble.Link l = links.get(i); if (l != null) l.services(out, 0);
    }
    private int handle(long objc) { Integer h = handles.get(objc); if (h == null) { h = next++; handles.put(objc, h); } return h; }

    public void read(final String id, final int h) { main(new Runnable() { public void run() { CBCharacteristic c = chr(id, h); if (c == null) return; readWait.add(h); seen.get(id).readValue(c); } }); }
    public void write(final String id, final int h, final byte[] v, final boolean resp) {
        main(new Runnable() { public void run() { CBCharacteristic c = chr(id, h); if (c == null) return;
            seen.get(id).writeValue(new NSData(v), c, resp ? CBCharacteristicWriteType.WithResponse : CBCharacteristicWriteType.WithoutResponse); } });
    }
    public void notify(final String id, final int h, final boolean on) { main(new Runnable() { public void run() { CBCharacteristic c = chr(id, h); if (c != null) seen.get(id).setNotifyValue(on, c); } }); }
    public void readDesc(final String id, final int h) { main(new Runnable() { public void run() { Map<Integer, CBDescriptor> m = descs.get(id); CBDescriptor d = m == null ? null : m.get(h); if (d != null) seen.get(id).readValue(d); } }); }
    public void rssi(final String id) { main(new Runnable() { public void run() { CBPeripheral p = seen.get(id); if (p != null) p.readRSSI(); } }); }
    public int mtu(String id) { CBPeripheral p = seen.get(id); try { return p == null ? 23 : (int) p.maximumWriteValueLengthForType(CBCharacteristicWriteType.WithoutResponse) + 3; } catch (Throwable t) { return 23; } }
    public String name(String id) { CBPeripheral p = seen.get(id); return p == null ? null : p.getName(); }
    private CBCharacteristic chr(String id, int h) { Map<Integer, CBCharacteristic> m = chars.get(id); return m == null ? null : m.get(h); }

    /** the advertisement as Android's AD structures (name, services, service data, manufacturer data, power) */
    @SuppressWarnings("unchecked")
    private static byte[] adv(CBAdvertisementData ad) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try {
            ad(o, 0x01, new byte[] { 0x06 });
            String n = ad.getLocalName(); if (n != null) ad(o, 0x09, n.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            NSArray<?> us = ad.getServiceUUIDs();
            if (us != null) { ByteArrayOutputStream s16 = new ByteArrayOutputStream(), s128 = new ByteArrayOutputStream();
                for (Object u : us) { byte[] b = le(((CBUUID) u)); (b.length == 2 ? s16 : s128).write(b, 0, b.length); }
                if (s16.size() > 0) ad(o, 0x03, s16.toByteArray()); if (s128.size() > 0) ad(o, 0x07, s128.toByteArray()); }
            NSObject sd = ad.get(new NSString("kCBAdvDataServiceData"));
            if (sd instanceof NSDictionary) for (Map.Entry<?, ?> e : ((NSDictionary<NSObject, NSObject>) sd).entrySet()) {
                byte[] u = le((CBUUID) e.getKey()), d = ((NSData) e.getValue()).getBytes(), all = new byte[u.length + d.length];
                System.arraycopy(u, 0, all, 0, u.length); System.arraycopy(d, 0, all, u.length, d.length);
                ad(o, u.length == 2 ? 0x16 : 0x21, all);
            }
            NSData md = ad.getManufacturerData(); if (md != null) ad(o, 0xFF, md.getBytes());
            if (ad.has(new NSString("kCBAdvDataTxPowerLevel"))) ad(o, 0x0A, new byte[] { (byte) ad.getTxPowerLevel() });
        } catch (Throwable t) { Droid.log("droid: Bluetooth advertisement: " + t); }
        return o.toByteArray();
    }
    private static void ad(ByteArrayOutputStream o, int type, byte[] d) { if (d.length > 250) return; o.write(d.length + 1); o.write(type); o.write(d, 0, d.length); }
    /** a CBUUID as the little-endian bytes of an AD structure (2 bytes for Bluetooth's own 16-bit ones) */
    private static byte[] le(CBUUID u) {
        String s = u.getUUIDString().replace("-", "");
        byte[] b = new byte[s.length() / 2]; for (int i = 0; i < b.length; i++) b[b.length - 1 - i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16);
        return b;
    }
}
