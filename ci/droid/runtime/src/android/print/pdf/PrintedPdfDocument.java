package android.print.pdf;

import android.content.Context;
import android.graphics.Rect;
import android.graphics.pdf.PdfDocument;
import android.print.PrintAttributes;

/** A PdfDocument whose pages have the print job's paper size and margins. */
public class PrintedPdfDocument extends PdfDocument {
    private final int mW, mH; private final Rect mContent;
    public PrintedPdfDocument(Context c, PrintAttributes a) {
        PrintAttributes.MediaSize s = a.getMediaSize() == null ? PrintAttributes.MediaSize.ISO_A4 : a.getMediaSize();
        mW = (int) (s.getWidthMils() / 1000f * 72); mH = (int) (s.getHeightMils() / 1000f * 72);
        PrintAttributes.Margins m = a.getMinMargins() == null ? PrintAttributes.Margins.NO_MARGINS : a.getMinMargins();
        mContent = new Rect((int) (m.getLeftMils() / 1000f * 72), (int) (m.getTopMils() / 1000f * 72), mW - (int) (m.getRightMils() / 1000f * 72), mH - (int) (m.getBottomMils() / 1000f * 72));
    }
    public Page startPage(int pageNumber) { return startPage(new PageInfo.Builder(mW, mH, pageNumber).setContentRect(mContent).create()); }
    public int getPageWidth() { return mW; }
    public int getPageHeight() { return mH; }
    public Rect getPageContentRect() { return mContent; }
}
