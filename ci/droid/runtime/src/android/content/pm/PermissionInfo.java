package android.content.pm;

/** What PackageManager.getPermissionInfo tells about a permission: its protection level. Godot asks before it vibrates
 *  (PermissionsUtil.requestPermissions reads getProtection() of android.permission.VIBRATE) and stopped with a
 *  NullPointerException while there was no answer (Bounce Echo, Dec 28). */
public class PermissionInfo extends PackageItemInfo {
    public static final int PROTECTION_NORMAL = 0, PROTECTION_DANGEROUS = 1, PROTECTION_SIGNATURE = 2, PROTECTION_SIGNATURE_OR_SYSTEM = 3, PROTECTION_INTERNAL = 4;
    public static final int PROTECTION_MASK_BASE = 0xf, PROTECTION_MASK_FLAGS = 0xfff0, PROTECTION_FLAG_PRIVILEGED = 0x10, PROTECTION_FLAG_APPOP = 0x40;
    public static final int FLAG_COSTS_MONEY = 1, FLAG_HARD_RESTRICTED = 4, FLAG_SOFT_RESTRICTED = 8, FLAG_IMMUTABLY_RESTRICTED = 0x10, FLAG_INSTALLED = 0x40000000;
    public int protectionLevel, flags, descriptionRes;
    public String group;
    public CharSequence nonLocalizedDescription;
    public PermissionInfo() {}
    public PermissionInfo(PermissionInfo o) { name = o.name; packageName = o.packageName; protectionLevel = o.protectionLevel; flags = o.flags; group = o.group; }
    public int getProtection() { return protectionLevel & PROTECTION_MASK_BASE; }
    public int getProtectionFlags() { return protectionLevel & ~PROTECTION_MASK_BASE; }
    public CharSequence loadDescription(PackageManager pm) { return nonLocalizedDescription; }
    public String toString() { return "PermissionInfo{" + name + "}"; }

    /** Android's runtime ("dangerous") permissions; every other android.permission.* is granted at install */
    static final java.util.Set<String> DANGEROUS = new java.util.HashSet<String>(java.util.Arrays.asList(
        "READ_CALENDAR", "WRITE_CALENDAR", "CAMERA", "READ_CONTACTS", "WRITE_CONTACTS", "GET_ACCOUNTS", "ACCESS_FINE_LOCATION",
        "ACCESS_COARSE_LOCATION", "ACCESS_BACKGROUND_LOCATION", "RECORD_AUDIO", "READ_PHONE_STATE", "READ_PHONE_NUMBERS", "CALL_PHONE",
        "ANSWER_PHONE_CALLS", "READ_CALL_LOG", "WRITE_CALL_LOG", "ADD_VOICEMAIL", "USE_SIP", "BODY_SENSORS", "SEND_SMS", "RECEIVE_SMS",
        "READ_SMS", "RECEIVE_WAP_PUSH", "RECEIVE_MMS", "READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE", "ACTIVITY_RECOGNITION",
        "ACCESS_MEDIA_LOCATION", "BLUETOOTH_SCAN", "BLUETOOTH_CONNECT", "BLUETOOTH_ADVERTISE", "UWB_RANGING", "NEARBY_WIFI_DEVICES",
        "POST_NOTIFICATIONS", "READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO", "READ_MEDIA_AUDIO", "READ_MEDIA_VISUAL_USER_SELECTED", "BODY_SENSORS_BACKGROUND"));
    static PermissionInfo of(String perm) {
        PermissionInfo p = new PermissionInfo(); p.name = perm; p.packageName = "android"; p.flags = FLAG_INSTALLED;
        String s = perm == null ? "" : perm.startsWith("android.permission.") ? perm.substring(19) : perm;
        p.protectionLevel = DANGEROUS.contains(s) ? PROTECTION_DANGEROUS : PROTECTION_NORMAL;
        return p;
    }
}
