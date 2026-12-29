package android.bluetooth;

import java.util.*;

public class BluetoothGattCharacteristic implements android.os.Parcelable {
    public static final int PROPERTY_BROADCAST = 1, PROPERTY_READ = 2, PROPERTY_WRITE_NO_RESPONSE = 4, PROPERTY_WRITE = 8, PROPERTY_NOTIFY = 16, PROPERTY_INDICATE = 32,
        PROPERTY_SIGNED_WRITE = 64, PROPERTY_EXTENDED_PROPS = 128;
    public static final int PERMISSION_READ = 1, PERMISSION_READ_ENCRYPTED = 2, PERMISSION_WRITE = 16, PERMISSION_WRITE_ENCRYPTED = 32;
    public static final int WRITE_TYPE_NO_RESPONSE = 1, WRITE_TYPE_DEFAULT = 2, WRITE_TYPE_SIGNED = 4;
    public static final int FORMAT_UINT8 = 0x11, FORMAT_UINT16 = 0x12, FORMAT_UINT32 = 0x14, FORMAT_SINT8 = 0x21, FORMAT_SINT16 = 0x22, FORMAT_SINT32 = 0x24, FORMAT_SFLOAT = 0x32, FORMAT_FLOAT = 0x34;
    private final UUID mUuid; private final int mProps, mPerm; int mHandle; int mWriteType; byte[] mValue; BluetoothGattService mService;
    final List<BluetoothGattDescriptor> mDescs = new ArrayList<BluetoothGattDescriptor>();
    public BluetoothGattCharacteristic(UUID uuid, int properties, int permissions) { mUuid = uuid; mProps = properties; mPerm = permissions; mWriteType = (properties & PROPERTY_WRITE_NO_RESPONSE) != 0 && (properties & PROPERTY_WRITE) == 0 ? WRITE_TYPE_NO_RESPONSE : WRITE_TYPE_DEFAULT; }
    public UUID getUuid() { return mUuid; }
    public int getProperties() { return mProps; }
    public int getPermissions() { return mPerm; }
    public int getInstanceId() { return mHandle; }
    public BluetoothGattService getService() { return mService; }
    public int getWriteType() { return mWriteType; }
    public void setWriteType(int t) { mWriteType = t; }
    public List<BluetoothGattDescriptor> getDescriptors() { return mDescs; }
    public BluetoothGattDescriptor getDescriptor(UUID u) { for (BluetoothGattDescriptor d : mDescs) if (d.getUuid().equals(u)) return d; return null; }
    public boolean addDescriptor(BluetoothGattDescriptor d) { d.mChr = this; return mDescs.add(d); }
    @Deprecated public byte[] getValue() { return mValue; }
    @Deprecated public boolean setValue(byte[] v) { mValue = v; return true; }
    @Deprecated public boolean setValue(String s) { mValue = s.getBytes(java.nio.charset.StandardCharsets.UTF_8); return true; }
    @Deprecated public boolean setValue(int value, int format, int offset) {
        int len = offset + (format & 0xF); if (mValue == null || mValue.length < len) mValue = mValue == null ? new byte[len] : Arrays.copyOf(mValue, len);
        switch (format) {
            case FORMAT_SINT8: case FORMAT_UINT8: mValue[offset] = (byte) value; break;
            case FORMAT_SINT16: case FORMAT_UINT16: mValue[offset] = (byte) value; mValue[offset + 1] = (byte) (value >> 8); break;
            case FORMAT_SINT32: case FORMAT_UINT32: for (int i = 0; i < 4; i++) mValue[offset + i] = (byte) (value >> (8 * i)); break;
            default: return false;
        }
        return true;
    }
    @Deprecated public boolean setValue(int mantissa, int exponent, int format, int offset) {
        if (format == FORMAT_SFLOAT) return setValue((mantissa & 0xFFF) | ((exponent & 0xF) << 12), FORMAT_UINT16, offset);
        if (format == FORMAT_FLOAT) return setValue((mantissa & 0xFFFFFF) | ((exponent & 0xFF) << 24), FORMAT_UINT32, offset);
        return false;
    }
    @Deprecated public Integer getIntValue(int format, int offset) {
        if (mValue == null || offset + (format & 0xF) > mValue.length) return null;
        byte[] v = mValue;
        switch (format) {
            case FORMAT_UINT8: return v[offset] & 0xFF;
            case FORMAT_UINT16: return (v[offset] & 0xFF) | (v[offset + 1] & 0xFF) << 8;
            case FORMAT_UINT32: return (v[offset] & 0xFF) | (v[offset + 1] & 0xFF) << 8 | (v[offset + 2] & 0xFF) << 16 | (v[offset + 3] & 0xFF) << 24;
            case FORMAT_SINT8: return (int) v[offset];
            case FORMAT_SINT16: return (int) (short) ((v[offset] & 0xFF) | (v[offset + 1] & 0xFF) << 8);
            case FORMAT_SINT32: return (v[offset] & 0xFF) | (v[offset + 1] & 0xFF) << 8 | (v[offset + 2] & 0xFF) << 16 | v[offset + 3] << 24;
        }
        return null;
    }
    @Deprecated public Float getFloatValue(int format, int offset) {
        if (mValue == null) return null;
        if (format == FORMAT_SFLOAT && offset + 2 <= mValue.length) { int raw = (mValue[offset] & 0xFF) | (mValue[offset + 1] & 0xFF) << 8; int m = raw & 0xFFF, e = raw >> 12; if (m >= 0x800) m -= 0x1000; if (e >= 8) e -= 16; return (float) (m * Math.pow(10, e)); }
        if (format == FORMAT_FLOAT && offset + 4 <= mValue.length) { int m = (mValue[offset] & 0xFF) | (mValue[offset + 1] & 0xFF) << 8 | (mValue[offset + 2] & 0xFF) << 16; if (m >= 0x800000) m -= 0x1000000; int e = mValue[offset + 3]; return (float) (m * Math.pow(10, e)); }
        return null;
    }
    @Deprecated public String getStringValue(int offset) { if (mValue == null || offset > mValue.length) return null; return new String(mValue, offset, mValue.length - offset, java.nio.charset.StandardCharsets.UTF_8); }
    public int describeContents() { return 0; }
    public void writeToParcel(android.os.Parcel p, int f) { p.lab$put(this); }
    public static final Creator<BluetoothGattCharacteristic> CREATOR = new Creator<BluetoothGattCharacteristic>() {
        public BluetoothGattCharacteristic createFromParcel(android.os.Parcel p) { return (BluetoothGattCharacteristic) p.lab$take(); } public BluetoothGattCharacteristic[] newArray(int n) { return new BluetoothGattCharacteristic[n]; } };
}
