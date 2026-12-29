package android.media;

/** a place media can play: here only the phone itself */
public final class MediaRoute2Info implements android.os.Parcelable {
    public static final int TYPE_UNKNOWN = 0, TYPE_BUILTIN_SPEAKER = 2, PLAYBACK_VOLUME_FIXED = 0, PLAYBACK_VOLUME_VARIABLE = 1, CONNECTION_STATE_DISCONNECTED = 0, CONNECTION_STATE_CONNECTING = 1, CONNECTION_STATE_CONNECTED = 2;
    public static final String FEATURE_LIVE_AUDIO = "android.media.route.feature.LIVE_AUDIO", FEATURE_LIVE_VIDEO = "android.media.route.feature.LIVE_VIDEO", FEATURE_REMOTE_PLAYBACK = "android.media.route.feature.REMOTE_PLAYBACK";
    public static final android.os.Parcelable.Creator<MediaRoute2Info> CREATOR = new android.os.Parcel.lab$Ref<MediaRoute2Info>(MediaRoute2Info.class);
    static final MediaRoute2Info PHONE = new MediaRoute2Info("DEVICE_ROUTE", "Phone", TYPE_BUILTIN_SPEAKER);
    private final String id, name; private final int type;
    MediaRoute2Info(String id, String name, int type) { this.id = id; this.name = name; this.type = type; }
    public String getId() { return id; }
    public CharSequence getName() { return name; }
    public int getType() { return type; }
    public boolean isSystemRoute() { return true; }
    public int getConnectionState() { return CONNECTION_STATE_CONNECTED; }
    public java.util.List<String> getFeatures() { return java.util.Arrays.asList(FEATURE_LIVE_AUDIO, FEATURE_LIVE_VIDEO); }
    public int getVolumeHandling() { return PLAYBACK_VOLUME_VARIABLE; }
    public int getVolumeMax() { return 15; }
    public int getVolume() { return 10; }
    public String getClientPackageName() { return null; }
    public android.os.Bundle getExtras() { return null; }
    public void writeToParcel(android.os.Parcel p, int f) { p.lab$put(this); }
    public int describeContents() { return 0; }
    @Override public String toString() { return "MediaRoute2Info{" + id + "}"; }
}
