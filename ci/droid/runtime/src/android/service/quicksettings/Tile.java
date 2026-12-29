package android.service.quicksettings;

import android.graphics.drawable.Icon;

/** A Quick Settings tile's look (label, state); updateTile() shows it in iPhone's Control Center (lab.droid.Tiles). */
public final class Tile implements android.os.Parcelable {
    public static final int STATE_UNAVAILABLE = 0, STATE_INACTIVE = 1, STATE_ACTIVE = 2;
    final String lab$service; private CharSequence mLabel, mSubtitle, mDesc, mStateDesc; private Icon mIcon; private int mState = STATE_INACTIVE;
    Tile(String service, CharSequence label) { lab$service = service; mLabel = label; }
    public CharSequence getLabel() { return mLabel; }
    public void setLabel(CharSequence l) { mLabel = l; }
    public CharSequence getSubtitle() { return mSubtitle; }
    public void setSubtitle(CharSequence s) { mSubtitle = s; }
    public CharSequence getContentDescription() { return mDesc; }
    public void setContentDescription(CharSequence d) { mDesc = d; }
    public CharSequence getStateDescription() { return mStateDesc; }
    public void setStateDescription(CharSequence d) { mStateDesc = d; }
    public Icon getIcon() { return mIcon; }
    public void setIcon(Icon i) { mIcon = i; }
    public int getState() { return mState; }
    public void setState(int s) { mState = s; }
    public void setActivityLaunchForClick(android.app.PendingIntent p) {}
    public void updateTile() { lab.droid.Tiles.update(this); }
    public int describeContents() { return 0; }
    public void writeToParcel(android.os.Parcel p, int f) { p.lab$put(this); }
}
