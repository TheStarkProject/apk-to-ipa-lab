package android.bluetooth.le;

import android.os.ParcelUuid;
import java.util.Arrays;
import java.util.UUID;

public final class ScanFilter implements android.os.Parcelable {
    private String mName, mAddress; private ParcelUuid mUuid, mUuidMask, mDataUuid; private byte[] mData, mDataMask, mMaker, mMakerMask; private int mMakerId = -1;
    private ScanFilter() {}
    public String getDeviceName() { return mName; }
    public String getDeviceAddress() { return mAddress; }
    public ParcelUuid getServiceUuid() { return mUuid; }
    public ParcelUuid getServiceUuidMask() { return mUuidMask; }
    public ParcelUuid getServiceDataUuid() { return mDataUuid; }
    public byte[] getServiceData() { return mData; }
    public byte[] getServiceDataMask() { return mDataMask; }
    public int getManufacturerId() { return mMakerId; }
    public byte[] getManufacturerData() { return mMaker; }
    public byte[] getManufacturerDataMask() { return mMakerMask; }
    public boolean isAllFieldsEmpty() { return mName == null && mAddress == null && mUuid == null && mDataUuid == null && mMakerId < 0; }
    public boolean matches(ScanResult r) {
        if (r == null) return false;
        ScanRecord rec = r.getScanRecord();
        if (mAddress != null && !mAddress.equals(r.getDevice().getAddress())) return false;
        if (mName != null && (rec == null || !mName.equals(rec.getDeviceName())) && !mName.equals(r.getDevice().getName())) return false;
        if (mUuid != null) {
            if (rec == null || rec.getServiceUuids() == null) return false;
            boolean ok = false; for (ParcelUuid u : rec.getServiceUuids()) if (masked(u.getUuid(), mUuid.getUuid(), mUuidMask)) ok = true;
            if (!ok) return false;
        }
        if (mDataUuid != null && (rec == null || !bytes(rec.getServiceData(mDataUuid), mData, mDataMask))) return false;
        if (mMakerId >= 0 && (rec == null || !bytes(rec.getManufacturerSpecificData(mMakerId), mMaker, mMakerMask))) return false;
        return true;
    }
    private static boolean masked(UUID have, UUID want, ParcelUuid mask) {
        if (mask == null) return have.equals(want);
        UUID m = mask.getUuid();
        return (have.getMostSignificantBits() & m.getMostSignificantBits()) == (want.getMostSignificantBits() & m.getMostSignificantBits())
            && (have.getLeastSignificantBits() & m.getLeastSignificantBits()) == (want.getLeastSignificantBits() & m.getLeastSignificantBits());
    }
    private static boolean bytes(byte[] have, byte[] want, byte[] mask) {
        if (have == null) return false;
        if (want == null) return true;
        if (have.length < want.length) return false;
        for (int i = 0; i < want.length; i++) { int m = mask == null ? 0xFF : mask[i] & 0xFF; if ((have[i] & m) != (want[i] & m)) return false; }
        return true;
    }
    public int describeContents() { return 0; }
    public void writeToParcel(android.os.Parcel p, int f) { p.lab$put(this); }
    public static final Creator<ScanFilter> CREATOR = new Creator<ScanFilter>() { public ScanFilter createFromParcel(android.os.Parcel p) { return (ScanFilter) p.lab$take(); } public ScanFilter[] newArray(int n) { return new ScanFilter[n]; } };
    public static final class Builder {
        private final ScanFilter f = new ScanFilter();
        public Builder setDeviceName(String n) { f.mName = n; return this; }
        public Builder setDeviceAddress(String a) { f.mAddress = a; return this; }
        public Builder setServiceUuid(ParcelUuid u) { f.mUuid = u; f.mUuidMask = null; return this; }
        public Builder setServiceUuid(ParcelUuid u, ParcelUuid mask) { f.mUuid = u; f.mUuidMask = mask; return this; }
        public Builder setServiceSolicitationUuid(ParcelUuid u) { return this; }
        public Builder setServiceData(ParcelUuid u, byte[] d) { f.mDataUuid = u; f.mData = d; return this; }
        public Builder setServiceData(ParcelUuid u, byte[] d, byte[] mask) { f.mDataUuid = u; f.mData = d; f.mDataMask = mask; return this; }
        public Builder setManufacturerData(int id, byte[] d) { f.mMakerId = id; f.mMaker = d; return this; }
        public Builder setManufacturerData(int id, byte[] d, byte[] mask) { f.mMakerId = id; f.mMaker = d; f.mMakerMask = mask; return this; }
        public ScanFilter build() { return f; }
    }
}
