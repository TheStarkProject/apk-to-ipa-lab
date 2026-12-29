package android.bluetooth;

import android.content.Context;
import android.os.Parcel;
import android.os.Parcelable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** A Bluetooth Low Energy device the phone found (lab.droid.Ble): its address is made up from iPhone's identifier for it. */
public final class BluetoothDevice implements Parcelable {
    public static final String ACTION_FOUND = "android.bluetooth.device.action.FOUND", ACTION_ACL_CONNECTED = "android.bluetooth.device.action.ACL_CONNECTED",
        ACTION_ACL_DISCONNECTED = "android.bluetooth.device.action.ACL_DISCONNECTED", ACTION_BOND_STATE_CHANGED = "android.bluetooth.device.action.BOND_STATE_CHANGED",
        ACTION_PAIRING_REQUEST = "android.bluetooth.device.action.PAIRING_REQUEST", ACTION_NAME_CHANGED = "android.bluetooth.device.action.NAME_CHANGED",
        ACTION_UUID = "android.bluetooth.device.action.UUID", EXTRA_DEVICE = "android.bluetooth.device.extra.DEVICE", EXTRA_NAME = "android.bluetooth.device.extra.NAME",
        EXTRA_RSSI = "android.bluetooth.device.extra.RSSI", EXTRA_BOND_STATE = "android.bluetooth.device.extra.BOND_STATE",
        EXTRA_PREVIOUS_BOND_STATE = "android.bluetooth.device.extra.PREVIOUS_BOND_STATE", EXTRA_UUID = "android.bluetooth.device.extra.UUID";
    public static final int BOND_NONE = 10, BOND_BONDING = 11, BOND_BONDED = 12;
    public static final int DEVICE_TYPE_UNKNOWN = 0, DEVICE_TYPE_CLASSIC = 1, DEVICE_TYPE_LE = 2, DEVICE_TYPE_DUAL = 3;
    public static final int TRANSPORT_AUTO = 0, TRANSPORT_BREDR = 1, TRANSPORT_LE = 2;
    public static final int PHY_LE_1M = 1, PHY_LE_2M = 2, PHY_LE_CODED = 3, PHY_LE_1M_MASK = 1, PHY_LE_2M_MASK = 2, PHY_LE_CODED_MASK = 4, PHY_OPTION_NO_PREFERRED = 0;
    public static final int ADDRESS_TYPE_PUBLIC = 0, ADDRESS_TYPE_RANDOM = 1;
    private static final Map<String, BluetoothDevice> sAll = new HashMap<String, BluetoothDevice>();
    private final String mAddress; String mName;
    private BluetoothDevice(String a) { mAddress = a; }
    /** one object per address, as on Android (apps compare them with equals and keep them in sets) */
    public static synchronized BluetoothDevice lab$get(String address) { BluetoothDevice d = sAll.get(address); if (d == null) { d = new BluetoothDevice(address); sAll.put(address, d); } return d; }
    /** iPhone's identifier for this device, or null for an address the phone never saw */
    public String lab$id() { return lab.droid.Ble.id(mAddress); }
    public String getAddress() { return mAddress; }
    public String getName() {
        if (mName == null && lab.droid.Ble.platform != null && lab$id() != null) mName = lab.droid.Ble.platform.name(lab$id());
        return mName;
    }
    public String getAlias() { return getName(); }
    public int getType() { return DEVICE_TYPE_LE; }
    public int getAddressType() { return ADDRESS_TYPE_RANDOM; }
    public int getBondState() { return BOND_NONE; }
    /** iPhone pairs by itself when a device asks for encryption */
    public boolean createBond() { return false; }
    public boolean setPin(byte[] pin) { return false; }
    public boolean setPairingConfirmation(boolean c) { return false; }
    public boolean fetchUuidsWithSdp() { return false; }
    public android.os.ParcelUuid[] getUuids() { return null; }
    public BluetoothClass getBluetoothClass() { return new BluetoothClass(); }
    public BluetoothSocket createRfcommSocketToServiceRecord(UUID u) { return new BluetoothSocket(this); }
    public BluetoothSocket createInsecureRfcommSocketToServiceRecord(UUID u) { return new BluetoothSocket(this); }
    public BluetoothGatt connectGatt(Context c, boolean autoConnect, BluetoothGattCallback cb) { return connectGatt(c, autoConnect, cb, TRANSPORT_AUTO, PHY_LE_1M_MASK, null); }
    public BluetoothGatt connectGatt(Context c, boolean autoConnect, BluetoothGattCallback cb, int transport) { return connectGatt(c, autoConnect, cb, transport, PHY_LE_1M_MASK, null); }
    public BluetoothGatt connectGatt(Context c, boolean autoConnect, BluetoothGattCallback cb, int transport, int phy) { return connectGatt(c, autoConnect, cb, transport, phy, null); }
    public BluetoothGatt connectGatt(Context c, boolean autoConnect, BluetoothGattCallback cb, int transport, int phy, android.os.Handler h) {
        BluetoothGatt g = new BluetoothGatt(this, cb, h); g.connect(); return g;
    }
    @Override public boolean equals(Object o) { return o instanceof BluetoothDevice && ((BluetoothDevice) o).mAddress.equals(mAddress); }
    @Override public int hashCode() { return mAddress.hashCode(); }
    @Override public String toString() { return mAddress; }
    public int describeContents() { return 0; }
    public void writeToParcel(Parcel p, int f) { p.writeString(mAddress); }
    public static final Creator<BluetoothDevice> CREATOR = new Creator<BluetoothDevice>() {
        public BluetoothDevice createFromParcel(Parcel p) { return lab$get(p.readString()); }
        public BluetoothDevice[] newArray(int n) { return new BluetoothDevice[n]; }
    };
}
