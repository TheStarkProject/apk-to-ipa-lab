package android.graphics;

import java.io.*;

/**
 * Decodes rectangles of a large image (map tiles, zoomable photos, data images read pixel by pixel). The lab keeps the
 * image as a file and a region as a crop of it, so nothing is decoded until the app draws it or reads its pixels;
 * then only that crop is read (Bitmap's pixel path). Regions that run past the image's edge come back at the size asked
 * for, with the part outside the image left transparent, as on Android.
 */
public final class BitmapRegionDecoder {
    private Bitmap mSrc;
    private boolean mRecycled;

    private BitmapRegionDecoder(Bitmap src) { mSrc = src; }

    private static BitmapRegionDecoder of(Bitmap b) throws IOException {
        if (b == null || b.getWidth() <= 0 || b.getHeight() <= 0) throw new IOException("Image format not supported");
        return new BitmapRegionDecoder(b);
    }

    public static BitmapRegionDecoder newInstance(byte[] data, int offset, int length, boolean isShareable) throws IOException { return newInstance(data, offset, length); }
    public static BitmapRegionDecoder newInstance(byte[] data, int offset, int length) throws IOException {
        if (data == null) throw new NullPointerException();
        if ((offset | length) < 0 || data.length < offset + length) throw new ArrayIndexOutOfBoundsException();
        return of(BitmapFactory.decodeByteArray(data, offset, length));
    }
    public static BitmapRegionDecoder newInstance(FileDescriptor fd, boolean isShareable) throws IOException { return newInstance(new FileInputStream(fd)); }
    public static BitmapRegionDecoder newInstance(android.os.ParcelFileDescriptor pfd) throws IOException { return newInstance(pfd.getFileDescriptor(), false); }
    public static BitmapRegionDecoder newInstance(InputStream is, boolean isShareable) throws IOException { return newInstance(is); }
    public static BitmapRegionDecoder newInstance(InputStream is) throws IOException {
        if (is == null) throw new NullPointerException();
        return of(BitmapFactory.decodeStream(is));
    }
    public static BitmapRegionDecoder newInstance(String pathName, boolean isShareable) throws IOException { return newInstance(pathName); }
    public static BitmapRegionDecoder newInstance(String pathName) throws IOException {
        if (pathName == null) throw new NullPointerException();
        if (!new File(pathName).isFile()) throw new FileNotFoundException(pathName);
        return of(BitmapFactory.decodeFile(pathName));
    }

    public Bitmap decodeRegion(Rect rect, BitmapFactory.Options options) {
        if (mRecycled) throw new IllegalStateException("decodeRegion called on recycled region decoder");
        int w = mSrc.getWidth(), h = mSrc.getHeight();
        if (rect.right <= 0 || rect.bottom <= 0 || rect.left >= w || rect.top >= h || rect.width() <= 0 || rect.height() <= 0)
            throw new IllegalArgumentException("rectangle is outside the image");
        int sample = options == null ? 1 : Math.max(1, options.inSampleSize);
        int outW = Math.max(1, (rect.width() + sample - 1) / sample), outH = Math.max(1, (rect.height() + sample - 1) / sample);
        if (options != null) {
            options.outWidth = outW; options.outHeight = outH; options.outMimeType = mimeType(); options.outConfig = Bitmap.Config.ARGB_8888;
            if (options.inJustDecodeBounds) return null;
        }
        int l = Math.max(0, rect.left), t = Math.max(0, rect.top), r = Math.min(w, rect.right), b = Math.min(h, rect.bottom);
        Bitmap crop = Bitmap.createBitmap(mSrc, l, t, r - l, b - t);
        Bitmap out;
        if (l == rect.left && t == rect.top && r == rect.right && b == rect.bottom) {
            out = sample > 1 ? Bitmap.createScaledBitmap(crop, outW, outH, true) : crop;
        } else {
            // part of the region lies outside the image: the inside lands where it belongs, the rest stays clear
            out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888);
            float s = 1f / sample;
            crop.lab$draw(out.lab$recording(), (l - rect.left) * s, (t - rect.top) * s, (r - rect.left) * s, (b - rect.top) * s, 255);
        }
        if (options != null && options.inMutable) out.mMutable = true;
        return out;
    }

    private String mimeType() {
        String p = mSrc.lab$path();
        if (p == null) return null;
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(p, o);
        return o.outMimeType;
    }
    public int getWidth() { if (mRecycled) throw new IllegalStateException("getWidth called on recycled region decoder"); return mSrc.getWidth(); }
    public int getHeight() { if (mRecycled) throw new IllegalStateException("getHeight called on recycled region decoder"); return mSrc.getHeight(); }
    public void recycle() { mRecycled = true; }
    public boolean isRecycled() { return mRecycled; }
    public void close() { recycle(); }   // API 36: AutoCloseable
}
