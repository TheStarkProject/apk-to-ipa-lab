package android.bluetooth;

import java.util.*;
import lab.droid.Ble;

/** A GATT connection (lab.droid.Ble): one request at a time, as on Android; results come to the callback on its own thread. */
public final class BluetoothGatt implements BluetoothProfile {
    public static final int GATT_SUCCESS = 0, GATT_READ_NOT_PERMITTED = 2, GATT_WRITE_NOT_PERMITTED = 3, GATT_INSUFFICIENT_AUTHENTICATION = 5, GATT_REQUEST_NOT_SUPPORTED = 6,
        GATT_INVALID_OFFSET = 7, GATT_INSUFFICIENT_AUTHORIZATION = 8, GATT_INVALID_ATTRIBUTE_LENGTH = 13, GATT_INSUFFICIENT_ENCRYPTION = 15, GATT_CONNECTION_CONGESTED = 143,
        GATT_CONNECTION_TIMEOUT = 147, GATT_FAILURE = 257;
    public static final int CONNECTION_PRIORITY_BALANCED = 0, CONNECTION_PRIORITY_HIGH = 1, CONNECTION_PRIORITY_LOW_POWER = 2, CONNECTION_PRIORITY_DCK = 3;
    private static final List<BluetoothGatt> sOpen = new ArrayList<BluetoothGatt>();
    private final BluetoothDevice mDevice; private final BluetoothGattCallback mCb;
    private final List<BluetoothGattService> mServices = new ArrayList<BluetoothGattService>();
    private final Map<Integer, BluetoothGattCharacteristic> mChars = new HashMap<Integer, BluetoothGattCharacteristic>();
    private final Map<Integer, BluetoothGattDescriptor> mDescs = new HashMap<Integer, BluetoothGattDescriptor>();
    private final Map<Integer, BluetoothGattDescriptor> mCccdWrites = new HashMap<Integer, BluetoothGattDescriptor>();
    private volatile boolean mConnected, mClosed;
    BluetoothGatt(BluetoothDevice d, BluetoothGattCallback cb, android.os.Handler h) { mDevice = d; mCb = cb; }

    static List<BluetoothDevice> lab$connected() { List<BluetoothDevice> l = new ArrayList<BluetoothDevice>(); synchronized (sOpen) { for (BluetoothGatt g : sOpen) if (g.mConnected) l.add(g.mDevice); } return l; }
    private String id() { return mDevice.lab$id(); }
    private void later(String what, Runnable r) { if (!mClosed) Ble.call(what, r); }

    public BluetoothDevice getDevice() { return mDevice; }
    public boolean connect() {
        final String id = id();
        if (id == null || Ble.platform == null) { later("onConnectionStateChange", new Runnable() { public void run() { mCb.onConnectionStateChange(BluetoothGatt.this, GATT_FAILURE, STATE_DISCONNECTED); } }); return false; }
        synchronized (sOpen) { if (!sOpen.contains(this)) sOpen.add(this); }
        Ble.platform.connect(id, new Ble.Link() {
            public void state(final boolean on, final int status) { mConnected = on; later("onConnectionStateChange", new Runnable() { public void run() { mCb.onConnectionStateChange(BluetoothGatt.this, status, on ? STATE_CONNECTED : STATE_DISCONNECTED); } }); }
            public void services(List<Ble.Svc> svcs, final int status) { tree(svcs); later("onServicesDiscovered", new Runnable() { public void run() { mCb.onServicesDiscovered(BluetoothGatt.this, status); } }); }
            public void read(int h, final byte[] v, final int status) { final BluetoothGattCharacteristic c = mChars.get(h); if (c == null) return; if (status == 0) c.mValue = v;
                later("onCharacteristicRead", new Runnable() { public void run() { mCb.onCharacteristicRead(BluetoothGatt.this, c, v == null ? new byte[0] : v, status); } }); }
            public void wrote(int h, final int status) { final BluetoothGattCharacteristic c = mChars.get(h); if (c == null) return; later("onCharacteristicWrite", new Runnable() { public void run() { mCb.onCharacteristicWrite(BluetoothGatt.this, c, status); } }); }
            public void changed(int h, final byte[] v) { final BluetoothGattCharacteristic c = mChars.get(h); if (c == null) return;
                later("onCharacteristicChanged", new Runnable() { public void run() { c.mValue = v; mCb.onCharacteristicChanged(BluetoothGatt.this, c, v); } }); }
            public void descRead(int h, final byte[] v, final int status) { final BluetoothGattDescriptor d = mDescs.get(h); if (d == null) return; if (status == 0) d.mValue = v;
                later("onDescriptorRead", new Runnable() { public void run() { mCb.onDescriptorRead(BluetoothGatt.this, d, status, v == null ? new byte[0] : v); } }); }
            public void notifying(int h, boolean on, final int status) { final BluetoothGattDescriptor d; synchronized (mCccdWrites) { d = mCccdWrites.remove(h); } if (d == null) return;
                later("onDescriptorWrite", new Runnable() { public void run() { mCb.onDescriptorWrite(BluetoothGatt.this, d, status); } }); }
            public void rssi(final int r, final int status) { later("onReadRemoteRssi", new Runnable() { public void run() { mCb.onReadRemoteRssi(BluetoothGatt.this, r, status); } }); }
        });
        return true;
    }
    private synchronized void tree(List<Ble.Svc> svcs) {
        mServices.clear(); mChars.clear(); mDescs.clear(); int n = 0;
        for (Ble.Svc s : svcs) {
            BluetoothGattService gs = new BluetoothGattService(Ble.uuid(s.uuid), s.primary ? BluetoothGattService.SERVICE_TYPE_PRIMARY : BluetoothGattService.SERVICE_TYPE_SECONDARY); gs.mInstance = n++;
            for (Ble.Chr c : s.chars) {
                BluetoothGattCharacteristic gc = new BluetoothGattCharacteristic(Ble.uuid(c.uuid), c.props, 0); gc.mHandle = c.handle; gs.addCharacteristic(gc); mChars.put(c.handle, gc);
                for (Ble.Desc d : c.descs) { BluetoothGattDescriptor gd = new BluetoothGattDescriptor(Ble.uuid(d.uuid), 0); gd.mHandle = d.handle; gc.addDescriptor(gd); mDescs.put(d.handle, gd); }
                // iPhone hides the notification switch (2902) from apps; Android apps write it, so it is always there
                if ((c.props & 0x30) != 0 && gc.getDescriptor(BluetoothGattDescriptor.CCCD) == null) { BluetoothGattDescriptor gd = new BluetoothGattDescriptor(BluetoothGattDescriptor.CCCD, 0); gd.mHandle = -c.handle; gc.addDescriptor(gd); }
            }
            mServices.add(gs);
        }
    }
    public void disconnect() { if (id() != null && Ble.platform != null) Ble.platform.disconnect(id()); }
    public void close() { mClosed = true; disconnect(); synchronized (sOpen) { sOpen.remove(this); } }
    public boolean discoverServices() { if (!mConnected) return false; Ble.platform.discover(id()); return true; }
    public synchronized List<BluetoothGattService> getServices() { return new ArrayList<BluetoothGattService>(mServices); }
    public synchronized BluetoothGattService getService(UUID u) { for (BluetoothGattService s : mServices) if (s.getUuid().equals(u)) return s; return null; }
    public boolean readCharacteristic(BluetoothGattCharacteristic c) { if (!mConnected || c == null || (c.getProperties() & BluetoothGattCharacteristic.PROPERTY_READ) == 0) return false; Ble.platform.read(id(), c.mHandle); return true; }
    @Deprecated public boolean writeCharacteristic(BluetoothGattCharacteristic c) { return c != null && writeCharacteristic(c, c.mValue, c.getWriteType()) == 0; }
    public int writeCharacteristic(BluetoothGattCharacteristic c, byte[] value, int writeType) {
        if (!mConnected || c == null || value == null) return 201;   // BluetoothStatusCodes.ERROR_GATT_WRITE_NOT_ALLOWED
        c.mValue = value;
        final boolean resp = writeType != BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE;
        Ble.platform.write(id(), c.mHandle, value, resp);
        if (!resp) { final BluetoothGattCharacteristic cc = c; later("onCharacteristicWrite", new Runnable() { public void run() { mCb.onCharacteristicWrite(BluetoothGatt.this, cc, GATT_SUCCESS); } }); }
        return 0;
    }
    public boolean readDescriptor(BluetoothGattDescriptor d) {
        if (!mConnected || d == null) return false;
        if (d.mHandle < 0) { final BluetoothGattDescriptor dd = d; later("onDescriptorRead", new Runnable() { public void run() { byte[] v = dd.mValue == null ? BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE : dd.mValue; mCb.onDescriptorRead(BluetoothGatt.this, dd, GATT_SUCCESS, v); } }); return true; }
        Ble.platform.readDesc(id(), d.mHandle); return true;
    }
    @Deprecated public boolean writeDescriptor(BluetoothGattDescriptor d) { return d != null && writeDescriptor(d, d.mValue) == 0; }
    /** the notification switch turns iPhone's notifications on or off; other descriptors are iPhone's to write */
    public int writeDescriptor(BluetoothGattDescriptor d, byte[] value) {
        if (!mConnected || d == null || value == null) return 201;
        d.mValue = value;
        if (d.getUuid().equals(BluetoothGattDescriptor.CCCD) && d.getCharacteristic() != null) {
            int h = d.getCharacteristic().mHandle;
            synchronized (mCccdWrites) { mCccdWrites.put(h, d); }
            Ble.platform.notify(id(), h, value.length > 0 && (value[0] & 3) != 0);
            return 0;
        }
        final BluetoothGattDescriptor dd = d;
        later("onDescriptorWrite", new Runnable() { public void run() { mCb.onDescriptorWrite(BluetoothGatt.this, dd, GATT_WRITE_NOT_PERMITTED); } });
        return 0;
    }
    /** only says which notifications reach the app, as on Android (the descriptor write switches the device's) */
    public boolean setCharacteristicNotification(BluetoothGattCharacteristic c, boolean on) { return c != null && mConnected; }
    public boolean requestMtu(final int mtu) {
        if (!mConnected) return false;
        final int got = Math.min(mtu, Ble.platform.mtu(id()));
        later("onMtuChanged", new Runnable() { public void run() { mCb.onMtuChanged(BluetoothGatt.this, got, GATT_SUCCESS); } });
        return true;
    }
    public boolean readRemoteRssi() { if (!mConnected) return false; Ble.platform.rssi(id()); return true; }
    public boolean requestConnectionPriority(int p) { return mConnected; }
    public void setPreferredPhy(int tx, int rx, int options) { later("onPhyUpdate", new Runnable() { public void run() { mCb.onPhyUpdate(BluetoothGatt.this, 1, 1, GATT_SUCCESS); } }); }
    public void readPhy() { later("onPhyRead", new Runnable() { public void run() { mCb.onPhyRead(BluetoothGatt.this, 1, 1, GATT_SUCCESS); } }); }
    public boolean beginReliableWrite() { return false; }
    public boolean executeReliableWrite() { return false; }
    public void abortReliableWrite() {}
    public boolean refresh() { return true; }
    public List<BluetoothDevice> getConnectedDevices() { throw new UnsupportedOperationException("Use BluetoothManager#getConnectedDevices instead."); }
    public List<BluetoothDevice> getDevicesMatchingConnectionStates(int[] s) { throw new UnsupportedOperationException("Use BluetoothManager#getDevicesMatchingConnectionStates instead."); }
    public int getConnectionState(BluetoothDevice d) { throw new UnsupportedOperationException("Use BluetoothManager#getConnectionState instead."); }
}
