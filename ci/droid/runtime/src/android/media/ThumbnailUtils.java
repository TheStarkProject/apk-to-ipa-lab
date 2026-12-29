package android.media;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

/** Thumbnails: a centre crop of a bitmap scaled to the size asked for; images read from their file. */
public class ThumbnailUtils {
    public static final int OPTIONS_RECYCLE_INPUT = 2;
    public ThumbnailUtils() {}
    public static Bitmap extractThumbnail(Bitmap src, int w, int h) { return extractThumbnail(src, w, h, 0); }
    public static Bitmap extractThumbnail(Bitmap src, int w, int h, int options) {
        if (src == null || w <= 0 || h <= 0) return null;
        int sw = src.getWidth(), sh = src.getHeight();
        float scale = Math.max(w / (float) sw, h / (float) sh);
        int cw = Math.max(1, Math.min(sw, Math.round(w / scale))), ch = Math.max(1, Math.min(sh, Math.round(h / scale)));
        Bitmap crop = Bitmap.createBitmap(src, (sw - cw) / 2, (sh - ch) / 2, cw, ch);
        Bitmap out = cw == w && ch == h ? crop : Bitmap.createScaledBitmap(crop, w, h, true);
        if (out != crop && crop != src) crop.recycle();
        if ((options & OPTIONS_RECYCLE_INPUT) != 0 && out != src) src.recycle();
        return out;
    }
    public static Bitmap createImageThumbnail(String path, int kind) {
        Bitmap b = BitmapFactory.decodeFile(path);
        if (b == null) return null;
        int size = kind == 3 ? 96 : 512;   // MICRO_KIND 96 px, MINI_KIND 512 px on the long side
        if (kind == 3) return extractThumbnail(b, size, size, OPTIONS_RECYCLE_INPUT);
        float s = Math.min(1f, size / (float) Math.max(b.getWidth(), b.getHeight()));
        return s >= 1f ? b : Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth() * s)), Math.max(1, Math.round(b.getHeight() * s)), true);
    }
    public static Bitmap createImageThumbnail(java.io.File f, android.util.Size size, android.os.CancellationSignal c) throws java.io.IOException {
        Bitmap b = BitmapFactory.decodeFile(f.getPath());
        if (b == null) throw new java.io.IOException("can't read image " + f);
        float s = Math.min(1f, Math.min(size.getWidth() / (float) b.getWidth(), size.getHeight() / (float) b.getHeight()));
        return s >= 1f ? b : Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth() * s)), Math.max(1, Math.round(b.getHeight() * s)), true);
    }
}
