package android.graphics.pdf;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import java.io.*;
import java.util.*;
import java.util.zip.Deflater;

/**
 * Android's PDF writer. Each page is drawn on an ordinary Canvas over a bitmap at twice the page's size in points
 * (144 dpi), and written as a picture filling that page, so whatever an app draws comes out as it looks on screen.
 * shortcut: pages are pictures, not text a PDF reader can select; enough for printing and sharing, upgrade with a
 * vector PDF canvas if an app needs selectable text.
 */
public class PdfDocument {
    static final int SCALE = 2;
    private final List<Page> mPages = new ArrayList<Page>(); private Page mCurrent; private boolean mClosed;
    public PdfDocument() {}
    public Page startPage(PageInfo info) {
        if (mClosed) throw new IllegalStateException("document is closed!");
        if (mCurrent != null) throw new IllegalStateException("Previous page not finished!");
        mCurrent = new Page(info); return mCurrent;
    }
    public void finishPage(Page p) {
        if (p == null || p != mCurrent) throw new IllegalStateException("invalid page");
        p.mCanvas = null; mPages.add(p); mCurrent = null;
    }
    public List<PageInfo> getPages() { List<PageInfo> r = new ArrayList<PageInfo>(); for (Page p : mPages) r.add(p.mInfo); return r; }
    public void close() { mClosed = true; for (Page p : mPages) if (p.mBitmap != null) p.mBitmap.recycle(); mPages.clear(); }

    public void writeTo(OutputStream out) throws IOException {
        if (mClosed) throw new IllegalStateException("document is closed!");
        Writer w = new Writer(out);
        int n = mPages.size();
        // objects: 1 catalog, 2 pages, then per page: page, content, image
        w.obj(1, "<< /Type /Catalog /Pages 2 0 R >>");
        StringBuilder kids = new StringBuilder();
        for (int i = 0; i < n; i++) kids.append(3 + i * 3).append(" 0 R ");
        w.obj(2, "<< /Type /Pages /Count " + n + " /Kids [ " + kids + "] >>");
        for (int i = 0; i < n; i++) {
            Page p = mPages.get(i); int pw = p.mInfo.getPageWidth(), ph = p.mInfo.getPageHeight(); int o = 3 + i * 3;
            w.obj(o, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 " + pw + " " + ph + "] /Resources << /XObject << /Im0 " + (o + 2) + " 0 R >> >> /Contents " + (o + 1) + " 0 R >>");
            w.stream(o + 1, "", ("q " + pw + " 0 0 " + ph + " 0 0 cm /Im0 Do Q").getBytes("US-ASCII"));
            Bitmap b = p.mBitmap; int bw = b.getWidth(), bh = b.getHeight(); int[] px = new int[bw * bh]; b.getPixels(px, 0, bw, 0, 0, bw, bh);
            byte[] rgb = new byte[bw * bh * 3];
            for (int k = 0, j = 0; k < px.length; k++) {   // over white, as paper is
                int c = px[k], a = c >>> 24;
                rgb[j++] = (byte) (((c >> 16 & 255) * a + 255 * (255 - a)) / 255); rgb[j++] = (byte) (((c >> 8 & 255) * a + 255 * (255 - a)) / 255); rgb[j++] = (byte) (((c & 255) * a + 255 * (255 - a)) / 255);
            }
            w.stream(o + 2, "/Type /XObject /Subtype /Image /Width " + bw + " /Height " + bh + " /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /FlateDecode ", deflate(rgb));
        }
        w.end(2 + n * 3);
    }
    private static byte[] deflate(byte[] in) {
        Deflater d = new Deflater(6); d.setInput(in); d.finish();
        ByteArrayOutputStream o = new ByteArrayOutputStream(in.length / 4 + 64); byte[] buf = new byte[65536];
        while (!d.finished()) { int k = d.deflate(buf); o.write(buf, 0, k); }
        d.end(); return o.toByteArray();
    }
    private static final class Writer {
        final OutputStream out; long pos; final Map<Integer, Long> at = new TreeMap<Integer, Long>();
        Writer(OutputStream o) throws IOException { out = o; raw("%PDF-1.4\n%\u00e2\u00e3\u00cf\u00d3\n".getBytes("ISO-8859-1")); }
        void raw(byte[] b) throws IOException { out.write(b); pos += b.length; }
        void obj(int id, String body) throws IOException { at.put(id, pos); raw((id + " 0 obj\n" + body + "\nendobj\n").getBytes("ISO-8859-1")); }
        void stream(int id, String dict, byte[] data) throws IOException {
            at.put(id, pos); raw((id + " 0 obj\n<< " + dict + "/Length " + data.length + " >>\nstream\n").getBytes("ISO-8859-1")); raw(data); raw("\nendstream\nendobj\n".getBytes("ISO-8859-1"));
        }
        void end(int last) throws IOException {
            long x = pos; StringBuilder s = new StringBuilder("xref\n0 " + (last + 1) + "\n0000000000 65535 f \n");
            for (int i = 1; i <= last; i++) s.append(String.format(Locale.ROOT, "%010d 00000 n \n", at.containsKey(i) ? at.get(i) : 0L));
            s.append("trailer\n<< /Size ").append(last + 1).append(" /Root 1 0 R >>\nstartxref\n").append(x).append("\n%%EOF\n");
            raw(s.toString().getBytes("ISO-8859-1")); out.flush();
        }
    }

    public static final class Page {
        final PageInfo mInfo; Bitmap mBitmap; Canvas mCanvas;
        Page(PageInfo i) {
            mInfo = i; mBitmap = Bitmap.createBitmap(Math.max(1, i.getPageWidth() * SCALE), Math.max(1, i.getPageHeight() * SCALE), Bitmap.Config.ARGB_8888);
            mCanvas = new Canvas(mBitmap); mCanvas.scale(SCALE, SCALE);
            Rect c = i.getContentRect(); if (c != null) { mCanvas.translate(c.left, c.top); mCanvas.clipRect(0, 0, c.width(), c.height()); }
        }
        public Canvas getCanvas() { return mCanvas; }
        public PageInfo getInfo() { return mInfo; }
    }
    public static final class PageInfo {
        final int mW, mH, mNum; Rect mContent;
        PageInfo(int w, int h, int n) { mW = w; mH = h; mNum = n; }
        public int getPageWidth() { return mW; }
        public int getPageHeight() { return mH; }
        public int getPageNumber() { return mNum; }
        public Rect getContentRect() { return mContent == null ? new Rect(0, 0, mW, mH) : mContent; }
        public static final class Builder {
            private final PageInfo p;
            public Builder(int pageWidth, int pageHeight, int pageNumber) {
                if (pageWidth <= 0 || pageHeight <= 0) throw new IllegalArgumentException("page size must be positive"); p = new PageInfo(pageWidth, pageHeight, pageNumber);
            }
            public Builder setContentRect(Rect r) { p.mContent = r; return this; }
            public PageInfo create() { return p; }
        }
    }
}
