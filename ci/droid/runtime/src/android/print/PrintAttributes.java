package android.print;

import android.os.Parcel;
import android.os.Parcelable;

public final class PrintAttributes implements Parcelable {
    public static final int COLOR_MODE_MONOCHROME = 1, COLOR_MODE_COLOR = 2, DUPLEX_MODE_NONE = 1, DUPLEX_MODE_LONG_EDGE = 2, DUPLEX_MODE_SHORT_EDGE = 4;
    MediaSize mSize; Resolution mRes; Margins mMargins; int mColor = COLOR_MODE_COLOR, mDuplex = DUPLEX_MODE_NONE;
    PrintAttributes() {}
    public MediaSize getMediaSize() { return mSize; }
    public Resolution getResolution() { return mRes; }
    public Margins getMinMargins() { return mMargins; }
    public int getColorMode() { return mColor; }
    public int getDuplexMode() { return mDuplex; }
    public int describeContents() { return 0; }
    public void writeToParcel(Parcel p, int f) { p.lab$put(this); }
    public static final class MediaSize {
        public static final MediaSize ISO_A4 = new MediaSize("ISO_A4", "A4", 8270, 11690), ISO_A5 = new MediaSize("ISO_A5", "A5", 5830, 8270), ISO_A3 = new MediaSize("ISO_A3", "A3", 11690, 16540),
            NA_LETTER = new MediaSize("NA_LETTER", "Letter", 8500, 11000), NA_LEGAL = new MediaSize("NA_LEGAL", "Legal", 8500, 14000), UNKNOWN_PORTRAIT = new MediaSize("UNKNOWN_PORTRAIT", "Unknown", 1, Integer.MAX_VALUE),
            UNKNOWN_LANDSCAPE = new MediaSize("UNKNOWN_LANDSCAPE", "Unknown", Integer.MAX_VALUE, 1), NA_INDEX_4X6 = new MediaSize("NA_INDEX_4X6", "4x6", 4000, 6000), JPN_HAGAKI = new MediaSize("JPN_HAGAKI", "Hagaki", 3940, 5830);
        private final String mId, mLabel; private final int mW, mH;
        public MediaSize(String id, String label, int widthMils, int heightMils) { mId = id; mLabel = label; mW = widthMils; mH = heightMils; }
        public String getId() { return mId; }
        public String getLabel(android.content.pm.PackageManager pm) { return mLabel; }
        public int getWidthMils() { return mW; }
        public int getHeightMils() { return mH; }
        public boolean isPortrait() { return mH >= mW; }
        public MediaSize asPortrait() { return isPortrait() ? this : new MediaSize(mId, mLabel, Math.min(mW, mH), Math.max(mW, mH)); }
        public MediaSize asLandscape() { return !isPortrait() ? this : new MediaSize(mId, mLabel, Math.max(mW, mH), Math.min(mW, mH)); }
    }
    public static final class Resolution {
        private final String mId, mLabel; private final int mH, mV;
        public Resolution(String id, String label, int h, int v) { mId = id; mLabel = label; mH = h; mV = v; }
        public String getId() { return mId; }
        public String getLabel() { return mLabel; }
        public int getHorizontalDpi() { return mH; }
        public int getVerticalDpi() { return mV; }
    }
    public static final class Margins {
        public static final Margins NO_MARGINS = new Margins(0, 0, 0, 0);
        private final int l, t, r, b;
        public Margins(int leftMils, int topMils, int rightMils, int bottomMils) { l = leftMils; t = topMils; r = rightMils; b = bottomMils; }
        public int getLeftMils() { return l; }
        public int getTopMils() { return t; }
        public int getRightMils() { return r; }
        public int getBottomMils() { return b; }
    }
    public static final class Builder {
        private final PrintAttributes a = new PrintAttributes();
        public Builder setMediaSize(MediaSize s) { a.mSize = s; return this; }
        public Builder setResolution(Resolution r) { a.mRes = r; return this; }
        public Builder setMinMargins(Margins m) { a.mMargins = m; return this; }
        public Builder setColorMode(int c) { a.mColor = c; return this; }
        public Builder setDuplexMode(int d) { a.mDuplex = d; return this; }
        public PrintAttributes build() { return a; }
    }
}
