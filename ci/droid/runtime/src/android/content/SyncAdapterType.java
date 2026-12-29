package android.content;

/** A sync adapter Android knows of. iPhone has no system sync: ContentResolver lists none (OpenTasks, Dec 29). */
public class SyncAdapterType implements android.os.Parcelable {
    public final String authority, accountType;
    public final boolean isKey;
    private final boolean userVisible, uploads;
    public SyncAdapterType(String authority, String accountType, boolean userVisible, boolean supportsUploading) {
        this.authority = authority; this.accountType = accountType; this.userVisible = userVisible; this.uploads = supportsUploading; isKey = false;
    }
    public static SyncAdapterType newKey(String authority, String accountType) { return new SyncAdapterType(authority, accountType, false, false); }
    public boolean supportsUploading() { return uploads; }
    public boolean isUserVisible() { return userVisible; }
    public boolean allowParallelSyncs() { return false; }
    public boolean isAlwaysSyncable() { return false; }
    public String getSettingsActivity() { return null; }
    public int describeContents() { return 0; }
    public void writeToParcel(android.os.Parcel p, int f) { p.writeString(authority); p.writeString(accountType); }
    @Override public String toString() { return "SyncAdapterType {name=" + authority + ", type=" + accountType + "}"; }
}
