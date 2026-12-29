package android.print;

public final class PrintDocumentInfo implements android.os.Parcelable {
    public static final int PAGE_COUNT_UNKNOWN = -1, CONTENT_TYPE_UNKNOWN = -1, CONTENT_TYPE_DOCUMENT = 0, CONTENT_TYPE_PHOTO = 1;
    String mName; int mPages = PAGE_COUNT_UNKNOWN, mType = CONTENT_TYPE_DOCUMENT;
    public String getName() { return mName; }
    public int getPageCount() { return mPages; }
    public int getContentType() { return mType; }
    public long getDataSize() { return 0; }
    public int describeContents() { return 0; }
    public void writeToParcel(android.os.Parcel p, int f) { p.lab$put(this); }
    public static final class Builder {
        private final PrintDocumentInfo i = new PrintDocumentInfo();
        public Builder(String name) { if (name == null || name.isEmpty()) throw new IllegalArgumentException("name cannot be empty"); i.mName = name; }
        public Builder setPageCount(int n) { i.mPages = n; return this; }
        public Builder setContentType(int t) { i.mType = t; return this; }
        public PrintDocumentInfo build() { return i; }
    }
}
