package android.print;

import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import java.io.File;
import java.util.*;
import lab.droid.Droid;
import lab.droid.Features;

/**
 * Printing as iPhone's print sheet (AirPrint). The app's PrintDocumentAdapter lays the document out and writes it as
 * a PDF, as on Android, and the sheet prints that PDF; a web page (WebView.createPrintDocumentAdapter) prints itself.
 */
public final class PrintManager {
    private static final List<PrintJob> sJobs = new ArrayList<PrintJob>();
    public PrintManager() {}
    public List<PrintJob> getPrintJobs() { synchronized (sJobs) { return new ArrayList<PrintJob>(sJobs); } }
    public boolean isPrintServiceEnabled() { return true; }

    public PrintJob print(final String name, final PrintDocumentAdapter adapter, PrintAttributes attrs) {
        // UNKNOWN_PORTRAIT/LANDSCAPE (PrintHelper) only hint the orientation; the real paper comes from the print system
        boolean real = attrs != null && attrs.getMediaSize() != null && !attrs.getMediaSize().getId().startsWith("UNKNOWN_");
        final PrintAttributes a = real ? attrs : defaults(attrs);
        final PrintJob job = new PrintJob(new PrintJobInfo(new PrintJobId(UUID.randomUUID().toString()), name, a));
        synchronized (sJobs) { sJobs.add(job); }
        Droid.runOnMain(new Runnable() { public void run() { Droid.guard("print " + name, new Runnable() { public void run() { run1(name, adapter, a, job); } }); } });
        return job;
    }
    private static PrintAttributes defaults(PrintAttributes given) {
        String c = Locale.getDefault().getCountry();
        boolean letter = c.equals("US") || c.equals("CA") || c.equals("MX") || c.equals("PH") || c.equals("CL") || c.equals("CO");
        PrintAttributes.MediaSize m = letter ? PrintAttributes.MediaSize.NA_LETTER : PrintAttributes.MediaSize.ISO_A4;
        if (given != null && given.getMediaSize() != null && !given.getMediaSize().isPortrait()) m = m.asLandscape();
        return new PrintAttributes.Builder().setMediaSize(m)
            .setResolution(new PrintAttributes.Resolution("lab", "300 dpi", 300, 300)).setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .setColorMode(given != null && given.getColorMode() == PrintAttributes.COLOR_MODE_MONOCHROME ? PrintAttributes.COLOR_MODE_MONOCHROME : PrintAttributes.COLOR_MODE_COLOR).build();
    }
    private void run1(final String name, final PrintDocumentAdapter adapter, final PrintAttributes a, final PrintJob job) {
        if (adapter instanceof android.webkit.WebView.LabPrintAdapter && ((android.webkit.WebView.LabPrintAdapter) adapter).print(name)) { job.mInfo.mState = PrintJobInfo.STATE_QUEUED; return; }
        final CancellationSignal cancel = new CancellationSignal();
        adapter.onStart();
        adapter.onLayout(null, a, cancel, new PrintDocumentAdapter.LayoutResultCallback() {
            @Override public void onLayoutFinished(PrintDocumentInfo info, boolean changed) {
                final File f = new File(Droid.app.getCacheDir(), "print-" + System.currentTimeMillis() + ".pdf");
                final ParcelFileDescriptor pfd;
                try { pfd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_WRITE | ParcelFileDescriptor.MODE_CREATE | ParcelFileDescriptor.MODE_TRUNCATE); }
                catch (Exception e) { fail(adapter, job, "can't make the print file: " + e); return; }
                adapter.onWrite(new PageRange[] { PageRange.ALL_PAGES }, pfd, cancel, new PrintDocumentAdapter.WriteResultCallback() {
                    @Override public void onWriteFinished(PageRange[] pages) {
                        try { pfd.close(); } catch (Exception e) {}
                        job.mInfo.mState = PrintJobInfo.STATE_QUEUED;
                        Droid.log("droid: print " + name + ": " + f.length() + " bytes of PDF to the print sheet");
                        Features.platform.print(name, f, new Features.Done<Boolean>() { public void done(Boolean ok) {
                            job.mInfo.mState = ok != null && ok ? PrintJobInfo.STATE_COMPLETED : PrintJobInfo.STATE_CANCELED;
                            adapter.onFinish(); f.delete();
                        }});
                    }
                    @Override public void onWriteFailed(CharSequence e) { try { pfd.close(); } catch (Exception x) {} fail(adapter, job, String.valueOf(e)); }
                    @Override public void onWriteCancelled() { try { pfd.close(); } catch (Exception x) {} job.mInfo.mState = PrintJobInfo.STATE_CANCELED; adapter.onFinish(); }
                });
            }
            @Override public void onLayoutFailed(CharSequence e) { fail(adapter, job, String.valueOf(e)); }
            @Override public void onLayoutCancelled() { job.mInfo.mState = PrintJobInfo.STATE_CANCELED; adapter.onFinish(); }
        }, new Bundle());
    }
    private static void fail(PrintDocumentAdapter a, PrintJob job, String why) { Droid.log("droid: print failed: " + why); job.mInfo.mState = PrintJobInfo.STATE_FAILED; a.onFinish(); }
}
