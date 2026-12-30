package android.bluetooth.le;

public final class ScanSettings implements android.os.Parcelable {
    public static final int SCAN_MODE_OPPORTUNISTIC = -1, SCAN_MODE_LOW_POWER = 0, SCAN_MODE_BALANCED = 1, SCAN_MODE_LOW_LATENCY = 2;
    public static final int CALLBACK_TYPE_ALL_MATCHES = 1, CALLBACK_TYPE_FIRST_MATCH = 2, CALLBACK_TYPE_MATCH_LOST = 4;
    public static final int MATCH_MODE_AGGRESSIVE = 1, MATCH_MODE_STICKY = 2, MATCH_NUM_ONE_ADVERTISEMENT = 1, MATCH_NUM_FEW_ADVERTISEMENT = 2, MATCH_NUM_MAX_ADVERTISEMENT = 3;
    public static final int PHY_LE_ALL_SUPPORTED = 255;
    final int mMode, mCallbackType; final long mDelay;
    ScanSettings(int mode, int cb, long delay) { mMode = mode; mCallbackType = cb; mDelay = delay; }
    public int getScanMode() { return mMode; }
    public int getCallbackType() { return mCallbackType; }
    public long getReportDelayMillis() { return mDelay; }
    public int getScanResultType() { return 0; }
    public boolean getLegacy() { return true; }
    public int getPhy() { return PHY_LE_ALL_SUPPORTED; }
    public int describeContents() { return 0; }
    public void writeToParcel(android.os.Parcel p, int f) { p.lab$put(this); }
    public static final Creator<ScanSettings> CREATOR = new Creator<ScanSettings>() { public ScanSettings createFromParcel(android.os.Parcel p) { return (ScanSettings) p.lab$take(); } public ScanSettings[] newArray(int n) { return new ScanSettings[n]; } };
    public static final class Builder {
        int mode = SCAN_MODE_LOW_POWER, cb = CALLBACK_TYPE_ALL_MATCHES; long delay;
        public Builder setScanMode(int m) { mode = m; return this; }
        public Builder setCallbackType(int t) { cb = t; return this; }
        public Builder setReportDelay(long ms) { delay = ms; return this; }
        public Builder setMatchMode(int m) { return this; }
        public Builder setNumOfMatches(int n) { return this; }
        public Builder setLegacy(boolean l) { return this; }
        public Builder setPhy(int p) { return this; }
        public ScanSettings build() { return new ScanSettings(mode, cb, delay); }
    }
}
