package android.app;

/** Picture in picture settings; on iPhone the video's own shape sets the window's, and auto-enter means iPhone starts
 *  picture in picture by itself when the app goes to the background while its video plays (lab.droid.Pip). */
public final class PictureInPictureParams implements android.os.Parcelable {
    final boolean mAuto; final android.util.Rational mRatio;
    PictureInPictureParams(boolean auto, android.util.Rational ratio) { mAuto = auto; mRatio = ratio; }
    public boolean isAutoEnterEnabled() { return mAuto; }
    public android.util.Rational getAspectRatio() { return mRatio; }
    public boolean isSeamlessResizeEnabled() { return true; }
    public java.util.List<RemoteAction> getActions() { return java.util.Collections.emptyList(); }
    public int describeContents() { return 0; }
    public void writeToParcel(android.os.Parcel p, int f) { p.lab$put(this); }
    public static final Creator<PictureInPictureParams> CREATOR = new Creator<PictureInPictureParams>() {
        public PictureInPictureParams createFromParcel(android.os.Parcel p) { return (PictureInPictureParams) p.lab$take(); }
        public PictureInPictureParams[] newArray(int n) { return new PictureInPictureParams[n]; }
    };
    public static class Builder {
        private boolean auto; private android.util.Rational ratio;
        public Builder() {}
        public Builder(PictureInPictureParams o) { auto = o.mAuto; ratio = o.mRatio; }
        public Builder setAspectRatio(android.util.Rational r) { ratio = r; return this; }
        public Builder setExpandedAspectRatio(android.util.Rational r) { return this; }
        public Builder setAutoEnterEnabled(boolean on) { auto = on; return this; }
        public Builder setSeamlessResizeEnabled(boolean on) { return this; }
        public Builder setSourceRectHint(android.graphics.Rect r) { return this; }
        public Builder setActions(java.util.List<RemoteAction> a) { return this; }
        public Builder setCloseAction(RemoteAction a) { return this; }
        public Builder setTitle(CharSequence t) { return this; }
        public Builder setSubtitle(CharSequence t) { return this; }
        public PictureInPictureParams build() { return new PictureInPictureParams(auto, ratio); }
    }
}
