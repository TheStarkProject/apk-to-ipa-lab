package lab.droid;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Bluetooth Low Energy as a central (scan, connect, GATT reads, writes and notifications) through the phone's
 * CoreBluetooth (lab.droid.ios.IosBle). iPhone never shows apps a device's real address: each device gets a stable
 * made-up one from the identifier iPhone gives it. Classic Bluetooth (serial ports, RFCOMM) has no iPhone match.
 * Callbacks reach the app on a thread of their own, as Android's come on a binder thread.
 */
public final class Ble {
    private Ble() {}
    public static final class Desc { public int handle; public String uuid; }
    public static final class Chr { public int handle; public String uuid; public int props; public List<Desc> descs = new ArrayList<Desc>(); }
    public static final class Svc { public String uuid; public boolean primary = true; public List<Chr> chars = new ArrayList<Chr>(); }
    public interface Scan { void found(String id, String name, int rssi, byte[] adv, boolean connectable); void failed(int code); }
    public interface Link {
        void state(boolean connected, int status);
        void services(List<Svc> services, int status);
        void read(int handle, byte[] value, int status);
        void wrote(int handle, int status);
        void changed(int handle, byte[] value);
        void descRead(int handle, byte[] value, int status);
        void notifying(int handle, boolean on, int status);
        void rssi(int rssi, int status);
    }
    public interface Platform {
        /** 1 allowed, 0 not asked yet, -1 refused (iPhone's Bluetooth prompt) */
        int access();
        void requestAccess(Features.Done<Boolean> done);
        boolean on();
        void scan(Scan s);
        void stopScan();
        void connect(String id, Link l);
        void disconnect(String id);
        void discover(String id);
        void read(String id, int handle);
        void write(String id, int handle, byte[] value, boolean withResponse);
        void notify(String id, int handle, boolean on);
        void readDesc(String id, int handle);
        void rssi(String id);
        int mtu(String id);
        String name(String id);
    }
    public static Platform platform;
    private static final ExecutorService sCalls = Executors.newSingleThreadExecutor(new java.util.concurrent.ThreadFactory() {
        public Thread newThread(Runnable r) { Thread t = new Thread(r, "Binder:ble"); t.setDaemon(true); return t; } });
    /** to the app on its callback thread */
    public static void call(final String what, final Runnable r) { sCalls.execute(new Runnable() { public void run() { Droid.guard(what, r); } }); }

    /** iPhone's identifier for a device as an Android address: the same device always gets the same one */
    public static String address(String id) {
        long h = 1125899906842597L; for (int i = 0; i < id.length(); i++) h = 31 * h + id.charAt(i);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 6; i++) { int v = (int) (h >>> (i * 8)) & 0xFF; if (i == 0) v = (v | 0xC0) & 0xFE; if (i > 0) b.append(':'); b.append(String.format("%02X", v)); }   // a "random static" address, as BLE devices use
        synchronized (sIds) { sIds.put(b.toString(), id); }
        return b.toString();
    }
    public static String id(String address) { synchronized (sIds) { return sIds.get(address); } }
    private static final java.util.Map<String, String> sIds = new java.util.HashMap<String, String>();
    /** "180D" or a full UUID, as Android's 128-bit form */
    public static java.util.UUID uuid(String s) {
        String u = s.trim();
        if (u.length() == 4) u = "0000" + u + "-0000-1000-8000-00805F9B34FB";
        else if (u.length() == 8) u = u + "-0000-1000-8000-00805F9B34FB";
        return java.util.UUID.fromString(u);
    }
}
