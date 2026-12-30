package android.bluetooth.le;

import android.bluetooth.BluetoothDevice;

public final class ScanResult implements android.os.Parcelable {
    public static final int DATA_COMPLETE = 0, PHY_UNUSED = 0, SID_NOT_PRESENT = 255, TX_POWER_NOT_PRESENT = 127, PERIODIC_INTERVAL_NOT_PRESENT = 0;
    private final BluetoothDevice mDevice; private final ScanRecord mRecord; private final int mRssi; private final long mNanos; private final boolean mConnectable;
    public ScanResult(BluetoothDevice device, ScanRecord record, int rssi, long timestampNanos) { this(device, record, rssi, timestampNanos, true); }
    public ScanResult(BluetoothDevice device, ScanRecord record, int rssi, long timestampNanos, boolean connectable) { mDevice = device; mRecord = record; mRssi = rssi; mNanos = timestampNanos; mConnectable = connectable; }
    public BluetoothDevice getDevice() { return mDevice; }
    public ScanRecord getScanRecord() { return mRecord; }
    public int getRssi() { return mRssi; }
    public long getTimestampNanos() { return mNanos; }
    public boolean isConnectable() { return mConnectable; }
    public boolean isLegacy() { return true; }
    public int getDataStatus() { return DATA_COMPLETE; }
    public int getPrimaryPhy() { return 1; }
    public int getSecondaryPhy() { return PHY_UNUSED; }
    public int getAdvertisingSid() { return SID_NOT_PRESENT; }
    public int getTxPower() { return mRecord != null && mRecord.getTxPowerLevel() != Integer.MIN_VALUE ? mRecord.getTxPowerLevel() : TX_POWER_NOT_PRESENT; }
    public int getPeriodicAdvertisingInterval() { return PERIODIC_INTERVAL_NOT_PRESENT; }
    public int describeContents() { return 0; }
    public void writeToParcel(android.os.Parcel p, int f) { p.lab$put(this); }
    public static final Creator<ScanResult> CREATOR = new Creator<ScanResult>() { public ScanResult createFromParcel(android.os.Parcel p) { return (ScanResult) p.lab$take(); } public ScanResult[] newArray(int n) { return new ScanResult[n]; } };
    @Override public String toString() { return "ScanResult{device=" + mDevice + ", scanRecord=" + mRecord + ", rssi=" + mRssi + "}"; }
}
