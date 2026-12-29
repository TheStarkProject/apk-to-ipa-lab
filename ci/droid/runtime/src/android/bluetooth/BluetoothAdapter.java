package android.bluetooth;

import android.bluetooth.le.BluetoothLeScanner;
import java.util.*;

/** The phone's Bluetooth for Bluetooth Low Energy (lab.droid.Ble, CoreBluetooth on iPhone). No paired classic
 *  devices, no discoverability, and the app can't switch Bluetooth on or off: iPhone keeps those to Settings. */
public final class BluetoothAdapter {
    public static final String ACTION_STATE_CHANGED = "android.bluetooth.adapter.action.STATE_CHANGED", ACTION_REQUEST_ENABLE = "android.bluetooth.adapter.action.REQUEST_ENABLE",
        ACTION_CONNECTION_STATE_CHANGED = "android.bluetooth.adapter.action.CONNECTION_STATE_CHANGED", EXTRA_STATE = "android.bluetooth.adapter.extra.STATE",
        EXTRA_PREVIOUS_STATE = "android.bluetooth.adapter.extra.PREVIOUS_STATE", ACTION_DISCOVERY_STARTED = "android.bluetooth.adapter.action.DISCOVERY_STARTED",
        ACTION_DISCOVERY_FINISHED = "android.bluetooth.adapter.action.DISCOVERY_FINISHED", ACTION_REQUEST_DISCOVERABLE = "android.bluetooth.adapter.action.REQUEST_DISCOVERABLE",
        EXTRA_DISCOVERABLE_DURATION = "android.bluetooth.adapter.extra.DISCOVERABLE_DURATION", ACTION_LOCAL_NAME_CHANGED = "android.bluetooth.adapter.action.LOCAL_NAME_CHANGED",
        EXTRA_CONNECTION_STATE = "android.bluetooth.adapter.extra.CONNECTION_STATE", EXTRA_PREVIOUS_CONNECTION_STATE = "android.bluetooth.adapter.extra.PREVIOUS_CONNECTION_STATE";
    public static final int STATE_OFF = 10, STATE_TURNING_ON = 11, STATE_ON = 12, STATE_TURNING_OFF = 13, ERROR = Integer.MIN_VALUE;
    public static final int SCAN_MODE_NONE = 20, SCAN_MODE_CONNECTABLE = 21, SCAN_MODE_CONNECTABLE_DISCOVERABLE = 23;
    private static BluetoothAdapter sIt; private BluetoothLeScanner mScanner;
    private BluetoothAdapter() {}
    public static synchronized BluetoothAdapter getDefaultAdapter() { if (lab.droid.Ble.platform == null) return null; if (sIt == null) sIt = new BluetoothAdapter(); return sIt; }
    public static boolean checkBluetoothAddress(String a) {
        if (a == null || a.length() != 17) return false;
        for (int i = 0; i < 17; i++) { char c = a.charAt(i); if (i % 3 == 2 ? c != ':' : Character.digit(c, 16) < 0 || Character.isLowerCase(c)) return false; }
        return true;
    }
    public boolean isEnabled() { return lab.droid.Ble.platform != null && lab.droid.Ble.platform.on(); }
    public int getState() { return isEnabled() ? STATE_ON : STATE_OFF; }
    public boolean enable() { return false; }
    public boolean disable() { return false; }
    public String getName() { return "iPhone"; }
    public String getAddress() { return "02:00:00:00:00:00"; }
    public boolean setName(String n) { return false; }
    public int getScanMode() { return SCAN_MODE_CONNECTABLE; }
    public boolean isDiscovering() { return false; }
    public boolean startDiscovery() { return false; }
    public boolean cancelDiscovery() { return true; }
    public Set<BluetoothDevice> getBondedDevices() { return new HashSet<BluetoothDevice>(); }
    public boolean isMultipleAdvertisementSupported() { return false; }
    public boolean isOffloadedFilteringSupported() { return false; }
    public boolean isOffloadedScanBatchingSupported() { return false; }
    public boolean isLe2MPhySupported() { return true; }
    public boolean isLeCodedPhySupported() { return false; }
    public boolean isLeExtendedAdvertisingSupported() { return false; }
    public int getLeMaximumAdvertisingDataLength() { return 31; }
    public synchronized BluetoothLeScanner getBluetoothLeScanner() { if (!isEnabled()) return null; if (mScanner == null) mScanner = new BluetoothLeScanner(); return mScanner; }
    public android.bluetooth.le.BluetoothLeAdvertiser getBluetoothLeAdvertiser() { return null; }
    public BluetoothDevice getRemoteDevice(String address) { if (!checkBluetoothAddress(address)) throw new IllegalArgumentException(address + " is not a valid Bluetooth address"); return BluetoothDevice.lab$get(address); }
    public BluetoothDevice getRemoteDevice(byte[] a) { return getRemoteDevice(String.format("%02X:%02X:%02X:%02X:%02X:%02X", a[0], a[1], a[2], a[3], a[4], a[5])); }
    public int getProfileConnectionState(int profile) { return BluetoothProfile.STATE_DISCONNECTED; }
    public boolean getProfileProxy(android.content.Context c, BluetoothProfile.ServiceListener l, int profile) { return false; }
    public void closeProfileProxy(int profile, BluetoothProfile proxy) {}
    public BluetoothServerSocket listenUsingRfcommWithServiceRecord(String name, UUID uuid) throws java.io.IOException { throw new java.io.IOException("Classic Bluetooth (RFCOMM) isn't available on iPhone"); }
    public BluetoothServerSocket listenUsingInsecureRfcommWithServiceRecord(String name, UUID uuid) throws java.io.IOException { return listenUsingRfcommWithServiceRecord(name, uuid); }

    /** the old scan (API 18): every advertisement to the callback */
    public interface LeScanCallback { void onLeScan(BluetoothDevice device, int rssi, byte[] scanRecord); }
    private final Map<LeScanCallback, android.bluetooth.le.ScanCallback> mOld = new HashMap<LeScanCallback, android.bluetooth.le.ScanCallback>();
    public boolean startLeScan(LeScanCallback cb) { return startLeScan(null, cb); }
    public boolean startLeScan(final UUID[] services, final LeScanCallback cb) {
        BluetoothLeScanner s = getBluetoothLeScanner(); if (s == null) return false;
        android.bluetooth.le.ScanCallback n = new android.bluetooth.le.ScanCallback() {
            @Override public void onScanResult(int type, android.bluetooth.le.ScanResult r) {
                if (services != null && services.length > 0) { List<android.os.ParcelUuid> have = r.getScanRecord() == null ? null : r.getScanRecord().getServiceUuids(); boolean ok = false;
                    if (have != null) for (UUID u : services) if (have.contains(new android.os.ParcelUuid(u))) ok = true; if (!ok) return; }
                cb.onLeScan(r.getDevice(), r.getRssi(), r.getScanRecord() == null ? new byte[0] : r.getScanRecord().getBytes());
            }
        };
        synchronized (mOld) { mOld.put(cb, n); }
        s.startScan(n); return true;
    }
    public void stopLeScan(LeScanCallback cb) { android.bluetooth.le.ScanCallback n; synchronized (mOld) { n = mOld.remove(cb); } if (n != null && mScanner != null) mScanner.stopScan(n); }
}
