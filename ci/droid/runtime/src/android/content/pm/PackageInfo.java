package android.content.pm;

public class PackageInfo {
    public static final android.os.Parcelable.Creator<PackageInfo> CREATOR = new android.os.Parcel.lab$Ref<PackageInfo>(PackageInfo.class);
    public String packageName, versionName, sharedUserId;
    public int versionCode, baseRevisionCode;
    public long firstInstallTime, lastUpdateTime;
    public ApplicationInfo applicationInfo;
    public ActivityInfo[] activities;
    public String[] requestedPermissions;
    public int[] requestedPermissionsFlags;
    public static final int REQUESTED_PERMISSION_REQUIRED = 1, REQUESTED_PERMISSION_GRANTED = 2, REQUESTED_PERMISSION_NEVER_FOR_LOCATION = 0x10000;
    public Signature[] signatures;
    public SigningInfo signingInfo = new SigningInfo();
    public long getLongVersionCode() { return versionCode; }
    public void setLongVersionCode(long v) { versionCode = (int) v; }
}
