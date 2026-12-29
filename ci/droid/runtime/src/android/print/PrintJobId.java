package android.print;

public final class PrintJobId implements android.os.Parcelable {
    final String v; PrintJobId(String v) { this.v = v; }
    @Override public boolean equals(Object o) { return o instanceof PrintJobId && v.equals(((PrintJobId) o).v); }
    @Override public int hashCode() { return v.hashCode(); }
    public int describeContents() { return 0; }
    public void writeToParcel(android.os.Parcel p, int f) { p.lab$put(this); }
}
