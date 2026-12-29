package android.media;

public final class RouteDiscoveryPreference implements android.os.Parcelable {
    public static final android.os.Parcelable.Creator<RouteDiscoveryPreference> CREATOR = new android.os.Parcel.lab$Ref<RouteDiscoveryPreference>(RouteDiscoveryPreference.class);
    private final java.util.List<String> features; private final boolean active;
    RouteDiscoveryPreference(java.util.List<String> f, boolean a) { features = f; active = a; }
    public java.util.List<String> getPreferredFeatures() { return features; }
    public boolean shouldPerformActiveScan() { return active; }
    public void writeToParcel(android.os.Parcel p, int f) { p.lab$put(this); }
    public int describeContents() { return 0; }
    public static final class Builder {
        private java.util.List<String> f; private boolean a;
        public Builder(java.util.List<String> features, boolean activeScan) { f = features; a = activeScan; }
        public Builder(RouteDiscoveryPreference p) { f = p.features; a = p.active; }
        public Builder setPreferredFeatures(java.util.List<String> features) { f = features; return this; }
        public Builder setShouldPerformActiveScan(boolean b) { a = b; return this; }
        public RouteDiscoveryPreference build() { return new RouteDiscoveryPreference(f, a); }
    }
}
