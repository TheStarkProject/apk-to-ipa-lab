package android.print;

public final class PrintJobInfo implements android.os.Parcelable {
    public static final int STATE_CREATED = 1, STATE_QUEUED = 2, STATE_STARTED = 3, STATE_BLOCKED = 4, STATE_COMPLETED = 5, STATE_FAILED = 6, STATE_CANCELED = 7;
    final PrintJobId mId; final String mLabel; final PrintAttributes mAttrs; volatile int mState = STATE_CREATED; final long mCreated = System.currentTimeMillis();
    PrintJobInfo(PrintJobId id, String label, PrintAttributes a) { mId = id; mLabel = label; mAttrs = a; }
    public PrintJobId getId() { return mId; }
    public String getLabel() { return mLabel; }
    public int getState() { return mState; }
    public PrintAttributes getAttributes() { return mAttrs; }
    public long getCreationTime() { return mCreated; }
    public int getCopies() { return 1; }
    public PageRange[] getPages() { return new PageRange[] { PageRange.ALL_PAGES }; }
    public int describeContents() { return 0; }
    public void writeToParcel(android.os.Parcel p, int f) { p.lab$put(this); }
}
