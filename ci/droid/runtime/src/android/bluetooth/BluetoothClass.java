package android.bluetooth;

public final class BluetoothClass implements android.os.Parcelable {
    public static final int PROFILE_HEADSET = 0, PROFILE_A2DP = 1, PROFILE_HID = 3;
    public static final class Device { public static final int AUDIO_VIDEO_HEADPHONES = 0x0418, AUDIO_VIDEO_WEARABLE_HEADSET = 0x0404, WEARABLE_WRIST_WATCH = 0x0704;
        public static final class Major { public static final int MISC = 0, COMPUTER = 0x100, PHONE = 0x200, AUDIO_VIDEO = 0x400, PERIPHERAL = 0x500, IMAGING = 0x600, WEARABLE = 0x700, TOY = 0x800, HEALTH = 0x900, UNCATEGORIZED = 0x1F00; } }
    public static final class Service { public static final int AUDIO = 0x200000; }
    public int getDeviceClass() { return 0x1F00; }
    public int getMajorDeviceClass() { return 0x1F00; }
    public boolean hasService(int s) { return false; }
    public boolean doesClassMatch(int p) { return false; }
    public int describeContents() { return 0; }
    public void writeToParcel(android.os.Parcel p, int f) {}
    public static final Creator<BluetoothClass> CREATOR = new Creator<BluetoothClass>() { public BluetoothClass createFromParcel(android.os.Parcel p) { return new BluetoothClass(); } public BluetoothClass[] newArray(int n) { return new BluetoothClass[n]; } };
}
