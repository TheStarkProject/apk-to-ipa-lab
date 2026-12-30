package lab.droid.ios;

import android.view.View;
import java.io.File;
import java.util.concurrent.TimeUnit;
import lab.droid.*;
import org.robovm.apple.dispatch.DispatchQueue;
import org.robovm.apple.foundation.Foundation;
import org.robovm.apple.foundation.NSString;
import org.robovm.apple.foundation.NSThread;

/**
 * The platform for the app inside its VPN extension: a packet tunnel has no screen, so views are kept as nothing (an
 * app's service may still make some, for a notification), and the work runs on the extension's main queue. It keeps
 * the extension small: iOS stops a packet tunnel that uses more than about 50 MB.
 */
final class TunnelBackend implements Backend {
    private final File bundle = new File(Ext.appBundle(), "droid"), data = Ext.dataDir();
    private final IosAudio audio = new IosAudio();
    private Sql sql;

    public NView create(String kind, View owner) { return new Nothing(); }
    public void setRoot(NView root) {}
    public float density() { return 3; }
    public int screenWidth() { return 1179; }
    public int screenHeight() { return 2556; }
    public float refreshRate() { return 60; }
    public void post(final Runnable r, long delayMs) {
        Runnable safe = new Runnable() { public void run() { try { r.run(); } catch (Throwable t) { Droid.report("VPN extension", t); } } };
        if (delayMs <= 0) DispatchQueue.getMainQueue().async(safe); else DispatchQueue.getMainQueue().after(delayMs, TimeUnit.MILLISECONDS, safe);
    }
    public void nextFrame(Runnable r) { post(r, 16); }
    public boolean isMainThread() { return NSThread.isCurrentThreadMainThread(); }
    public File dataDir() { return data; }
    public File bundleDir() { return bundle; }
    public void setOnBack(Runnable r) {}
    public void log(String line) { Foundation.log("%@", new NSString(line)); }
    public float[] measureText(String text, float sizePx, int font, int maxWidthPx, int maxLines) {
        int n = text == null ? 0 : text.length();
        return new float[] { Math.min(maxWidthPx > 0 ? maxWidthPx : Integer.MAX_VALUE, n * sizePx * 0.55f), sizePx * 1.2f };
    }
    public void hideKeyboard() {}
    public void startTextInput(TextInput t) {}
    public void stopTextInput(TextInput t) {}
    public void openUrl(String url) { Droid.missing("opening a link from the VPN extension (it has no screen): " + url); }
    public void share(String text) {}
    public void vibrate(long ms) {}
    public String clipboard() { return ""; }
    public void setClipboard(String text) {}
    public void setOrientation(String o) {}
    public boolean isLandscape() { return false; }
    public void notify(int id, String title, String text, long delayMs) { Notifications.show(id, title, text, delayMs); }
    public void cancelNotification(int id) { Notifications.cancel(id); }
    public void keepAwake(boolean on) {}
    public int[] imageSize(String path) { return null; }
    public synchronized Sql sql() { if (sql == null) sql = new NativeSql(); return sql; }
    public Audio audio() { return audio; }
    private Av av;
    public synchronized Av av() { if (av == null) av = new IosAv(); return av; }

    /** a view with no screen behind it */
    static final class Nothing implements NView {
        private String text = "";
        private boolean checked;
        public void setFrame(int x, int y, int w, int h) {}
        public void add(NView child) {}
        public void addBefore(NView child, NView before) {}
        public void remove(NView child) {}
        public void setBackground(Bg bg) {}
        public void setVisible(boolean v) {}
        public void setAlpha(float a) {}
        public void setTransform(float scaleX, float scaleY, float rotationDegrees) {}
        public void setEnabled(boolean e) {}
        public void setText(String t) { text = t == null ? "" : t; }
        public String getText() { return text; }
        public void setTextStyle(int argb, float sizePx, int font, int gravity, int maxLines) {}
        public void setHint(String h, int argb) {}
        public void setInputType(int inputType) {}
        public void setChecked(boolean c) { checked = c; }
        public boolean isChecked() { return checked; }
        public void setImage(String path, int scaleType, int tint) {}
        public void setProgress(int value, int max) {}
        public void setContentSize(int w, int h) {}
        public void scrollTo(int x, int y) {}
        public void setOnTap(Runnable r) {}
        public void setOnLongPress(Runnable r) {}
        public void setOnChange(Runnable r) {}
        public void setTint(int argb) {}
        public void setImageTint(int argb) {}
        public void invalidate() {}
        public void setOwnerDraws(boolean b) {}
        public void setTouchSink(TouchSink sink) {}
        public void focusField() {}
    }
}
