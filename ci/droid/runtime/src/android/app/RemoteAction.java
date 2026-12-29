package android.app;

/** A button for picture in picture or a notification (icon, title, what it runs). iPhone's picture in picture window
 *  has its own play, pause and skip buttons only, so these are kept but not shown. */
public final class RemoteAction implements android.os.Parcelable {
    private final android.graphics.drawable.Icon mIcon; private final CharSequence mTitle, mDesc; private final PendingIntent mIntent; private boolean mEnabled = true, mShowIcon = true;
    public RemoteAction(android.graphics.drawable.Icon icon, CharSequence title, CharSequence contentDescription, PendingIntent intent) { mIcon = icon; mTitle = title; mDesc = contentDescription; mIntent = intent; }
    public android.graphics.drawable.Icon getIcon() { return mIcon; }
    public CharSequence getTitle() { return mTitle; }
    public CharSequence getContentDescription() { return mDesc; }
    public PendingIntent getActionIntent() { return mIntent; }
    public boolean isEnabled() { return mEnabled; }
    public void setEnabled(boolean e) { mEnabled = e; }
    public boolean shouldShowIcon() { return mShowIcon; }
    public void setShouldShowIcon(boolean s) { mShowIcon = s; }
    public RemoteAction clone() { RemoteAction r = new RemoteAction(mIcon, mTitle, mDesc, mIntent); r.mEnabled = mEnabled; r.mShowIcon = mShowIcon; return r; }
    public int describeContents() { return 0; }
    public void writeToParcel(android.os.Parcel p, int f) { p.lab$put(this); }
    public static final Creator<RemoteAction> CREATOR = new Creator<RemoteAction>() {
        public RemoteAction createFromParcel(android.os.Parcel p) { return (RemoteAction) p.lab$take(); }
        public RemoteAction[] newArray(int n) { return new RemoteAction[n]; }
    };
}
