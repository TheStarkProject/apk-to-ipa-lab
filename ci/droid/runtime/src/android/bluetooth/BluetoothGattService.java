package android.bluetooth;

import java.util.*;

public class BluetoothGattService implements android.os.Parcelable {
    public static final int SERVICE_TYPE_PRIMARY = 0, SERVICE_TYPE_SECONDARY = 1;
    private final UUID mUuid; private final int mType; int mInstance;
    final List<BluetoothGattCharacteristic> mChars = new ArrayList<BluetoothGattCharacteristic>();
    public BluetoothGattService(UUID uuid, int type) { mUuid = uuid; mType = type; }
    public UUID getUuid() { return mUuid; }
    public int getType() { return mType; }
    public int getInstanceId() { return mInstance; }
    public List<BluetoothGattCharacteristic> getCharacteristics() { return mChars; }
    public BluetoothGattCharacteristic getCharacteristic(UUID u) { for (BluetoothGattCharacteristic c : mChars) if (c.getUuid().equals(u)) return c; return null; }
    public boolean addCharacteristic(BluetoothGattCharacteristic c) { c.mService = this; return mChars.add(c); }
    public List<BluetoothGattService> getIncludedServices() { return new ArrayList<BluetoothGattService>(); }
    public boolean addService(BluetoothGattService s) { return false; }
    public int describeContents() { return 0; }
    public void writeToParcel(android.os.Parcel p, int f) { p.lab$put(this); }
    public static final Creator<BluetoothGattService> CREATOR = new Creator<BluetoothGattService>() {
        public BluetoothGattService createFromParcel(android.os.Parcel p) { return (BluetoothGattService) p.lab$take(); } public BluetoothGattService[] newArray(int n) { return new BluetoothGattService[n]; } };
}
