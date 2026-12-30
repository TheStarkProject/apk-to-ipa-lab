package android.bluetooth;

import java.util.UUID;

public class BluetoothGattDescriptor implements android.os.Parcelable {
    public static final byte[] ENABLE_NOTIFICATION_VALUE = { 0x01, 0x00 }, ENABLE_INDICATION_VALUE = { 0x02, 0x00 }, DISABLE_NOTIFICATION_VALUE = { 0x00, 0x00 };
    public static final int PERMISSION_READ = 1, PERMISSION_READ_ENCRYPTED = 2, PERMISSION_WRITE = 16, PERMISSION_WRITE_ENCRYPTED = 32;
    /** the Client Characteristic Configuration descriptor, which turns notifications on (iPhone: setNotifyValue) */
    public static final UUID CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
    private final UUID mUuid; private final int mPerm; BluetoothGattCharacteristic mChr; int mHandle; byte[] mValue;
    public BluetoothGattDescriptor(UUID uuid, int permissions) { mUuid = uuid; mPerm = permissions; }
    public UUID getUuid() { return mUuid; }
    public int getPermissions() { return mPerm; }
    public BluetoothGattCharacteristic getCharacteristic() { return mChr; }
    public int getInstanceId() { return mHandle; }
    @Deprecated public byte[] getValue() { return mValue; }
    @Deprecated public boolean setValue(byte[] v) { mValue = v; return true; }
    public int describeContents() { return 0; }
    public void writeToParcel(android.os.Parcel p, int f) { p.lab$put(this); }
    public static final Creator<BluetoothGattDescriptor> CREATOR = new Creator<BluetoothGattDescriptor>() {
        public BluetoothGattDescriptor createFromParcel(android.os.Parcel p) { return (BluetoothGattDescriptor) p.lab$take(); } public BluetoothGattDescriptor[] newArray(int n) { return new BluetoothGattDescriptor[n]; } };
}
