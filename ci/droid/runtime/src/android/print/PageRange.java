package android.print;

public final class PageRange implements android.os.Parcelable {
    public static final PageRange ALL_PAGES = new PageRange(0, Integer.MAX_VALUE);
    private final int s, e;
    public PageRange(int start, int end) { if (start < 0 || end < start) throw new IllegalArgumentException("bad range"); s = start; e = end; }
    public int getStart() { return s; }
    public int getEnd() { return e; }
    public int describeContents() { return 0; }
    public void writeToParcel(android.os.Parcel p, int f) { p.lab$put(this); }
}
