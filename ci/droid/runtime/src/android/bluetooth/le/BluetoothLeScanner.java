package android.bluetooth.le;

import android.bluetooth.BluetoothDevice;
import java.util.*;
import lab.droid.Ble;

/** Scanning (lab.droid.Ble): every advertisement the phone hears, matched against the app's filters. iPhone hands the
 *  same device's advertisements on as they come (duplicates allowed), so CALLBACK_TYPE_ALL_MATCHES sees updates. */
public final class BluetoothLeScanner {
    private final Map<ScanCallback, Object[]> mScans = new LinkedHashMap<ScanCallback, Object[]>();   // callback -> {filters, settings, seen}
    private boolean mRunning;
    public BluetoothLeScanner() {}
    public void startScan(ScanCallback cb) { startScan(null, new ScanSettings.Builder().build(), cb); }
    public void startScan(List<ScanFilter> filters, ScanSettings settings, final ScanCallback cb) {
        if (cb == null) throw new IllegalArgumentException("callback is null");
        synchronized (mScans) {
            if (mScans.containsKey(cb)) { Ble.call("onScanFailed", new Runnable() { public void run() { cb.onScanFailed(ScanCallback.SCAN_FAILED_ALREADY_STARTED); } }); return; }
            mScans.put(cb, new Object[] { filters, settings == null ? new ScanSettings.Builder().build() : settings, new HashSet<String>() });
            if (mRunning) return; mRunning = true;
        }
        Ble.platform.scan(new Ble.Scan() {
            public void found(String id, String name, int rssi, byte[] adv, boolean connectable) {
                BluetoothDevice d = BluetoothDevice.lab$get(Ble.address(id));
                final ScanResult r = new ScanResult(d, ScanRecord.parseFromBytes(adv), rssi, android.os.SystemClock.elapsedRealtimeNanos(), connectable);
                Map<ScanCallback, Object[]> now; synchronized (mScans) { now = new LinkedHashMap<ScanCallback, Object[]>(mScans); }
                for (final Map.Entry<ScanCallback, Object[]> e : now.entrySet()) {
                    @SuppressWarnings("unchecked") List<ScanFilter> fs = (List<ScanFilter>) e.getValue()[0];
                    if (fs != null && !fs.isEmpty()) { boolean ok = false; for (ScanFilter f : fs) if (f.matches(r)) { ok = true; break; } if (!ok) continue; }
                    final ScanSettings s = (ScanSettings) e.getValue()[1];
                    @SuppressWarnings("unchecked") Set<String> seen = (Set<String>) e.getValue()[2];
                    if ((s.getCallbackType() & ScanSettings.CALLBACK_TYPE_FIRST_MATCH) != 0 && !seen.add(d.getAddress())) continue;
                    final int type = (s.getCallbackType() & ScanSettings.CALLBACK_TYPE_ALL_MATCHES) != 0 ? ScanSettings.CALLBACK_TYPE_ALL_MATCHES : ScanSettings.CALLBACK_TYPE_FIRST_MATCH;
                    Ble.call("onScanResult", new Runnable() { public void run() {
                        if (s.getReportDelayMillis() > 0) e.getKey().onBatchScanResults(Collections.singletonList(r)); else e.getKey().onScanResult(type, r); } });
                }
            }
            public void failed(final int code) {
                Map<ScanCallback, Object[]> now; synchronized (mScans) { now = new LinkedHashMap<ScanCallback, Object[]>(mScans); mScans.clear(); mRunning = false; }
                for (final ScanCallback c : now.keySet()) Ble.call("onScanFailed", new Runnable() { public void run() { c.onScanFailed(code); } });
            }
        });
    }
    public void stopScan(ScanCallback cb) {
        synchronized (mScans) { mScans.remove(cb); if (!mScans.isEmpty() || !mRunning) return; mRunning = false; }
        Ble.platform.stopScan();
    }
    public void stopScan(android.app.PendingIntent p) {}
    public void flushPendingScanResults(ScanCallback cb) {}
}
