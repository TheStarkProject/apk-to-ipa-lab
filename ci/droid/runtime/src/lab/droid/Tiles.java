package lab.droid;

import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import java.io.*;
import java.util.*;

/**
 * The app's Quick Settings tiles (TileService) as Control Center controls on iPhone (iOS 18). The controls live in the
 * widget extension (ci/droid/appex.py) and read each tile's label and state from tiles.json in the app group; tapping
 * one opens the app at lab-tile?n=N, which runs that tile's onClick. Tiles are read once a little after the app starts
 * (onStartListening, then onStopListening, as when Android's panel opens and closes) and after each click.
 */
public final class Tiles {
    private Tiles() {}
    private static List<String> sServices;
    private static final Map<String, Tile> sTiles = new HashMap<String, Tile>();

    /** the app's tile services, in manifest order: control N is the N-th */
    public static synchronized List<String> services() {
        if (sServices != null) return sServices;
        List<String> l = new ArrayList<String>();
        if (Droid.res != null) for (Map.Entry<String, Object> e : Res.map(Droid.res.manifest.get("components")).entrySet()) {
            Map<String, Object> c = Res.map(e.getValue()); Object a = c.get("actions");
            if ("service".equals(Res.str(c.get("kind"))) && a instanceof List && ((List<?>) a).contains(TileService.ACTION_QS_TILE) && !"false".equals(Res.str(c.get("enabled")))) l.add(e.getKey());
        }
        return sServices = l;
    }
    public static synchronized Tile tileFor(String cls) {
        Tile t = sTiles.get(cls);
        if (t == null) {
            String label = null;
            Map<String, Object> c = android.content.pm.PackageManager.lab$component(cls);
            Object l = c == null ? null : c.get("label");
            if (l != null) try { String s = String.valueOf(l); label = s.startsWith("@") ? Droid.app.getString(Droid.app.getResources().getIdentifier(s.substring(s.lastIndexOf('/') + 1), "string", Droid.res.pkg)) : s; } catch (Throwable x) { label = null; }
            t = newTile(cls, label != null ? label : Features.appLabel());
            sTiles.put(cls, t);
        }
        return t;
    }
    private static Tile newTile(String cls, String label) {
        try { java.lang.reflect.Constructor<Tile> k = Tile.class.getDeclaredConstructor(String.class, CharSequence.class); k.setAccessible(true); return k.newInstance(cls, label); }
        catch (Exception e) { throw new RuntimeException(e); }
    }
    public static void update(Tile t) { write(); }
    /** tiles.json in the app group: one entry a tile, in the controls' order */
    static synchronized void write() {
        List<String> ss = services();
        if (ss.isEmpty() || Droid.be == null) return;
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < ss.size(); i++) {
            Tile t = tileFor(ss.get(i));
            if (i > 0) b.append(',');
            b.append("{\"label\":").append(q(t.getLabel())).append(",\"sub\":").append(q(t.getSubtitle() != null ? t.getSubtitle() : t.getStateDescription())).append(",\"state\":").append(t.getState()).append('}');
        }
        b.append(']');
        try { File f = new File(Widgets.folder(), "tiles.json"); FileOutputStream o = new FileOutputStream(f); o.write(b.toString().getBytes("UTF-8")); o.close(); }
        catch (IOException e) { Droid.log("droid: tiles: " + e); }
        if (Widgets.reload != null) Widgets.reload.run();
    }
    private static String q(CharSequence c) {
        if (c == null) return "null";
        String s = c.toString(); StringBuilder b = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) { char ch = s.charAt(i); if (ch == '"' || ch == '\\') b.append('\\').append(ch); else if (ch < 32) b.append(' '); else b.append(ch); }
        return b.append('"').toString();
    }
    private static void listen(final String cls, final boolean click) {
        Droid.runOnMain(new Runnable() { public void run() { Droid.guard("tile " + cls, new Runnable() { public void run() {
            android.app.Service s = Services.get(cls);
            if (!(s instanceof TileService)) { Droid.log("droid: tile service " + cls + " not created"); return; }
            TileService ts = (TileService) s;
            ts.onStartListening();
            if (click) ts.onClick();
            ts.onStopListening();
            write();
        }}); } });
    }
    /** a control was tapped in Control Center (the app opened at lab-tile?n=N) */
    public static boolean link(String url) {
        if (url == null || !url.contains("://lab-tile")) return false;
        int i = url.indexOf("n="); int n = -1;
        if (i >= 0) try { n = Integer.parseInt(url.substring(i + 2).replaceAll("[^0-9].*$", "")); } catch (Exception e) {}
        List<String> ss = services();
        if (n >= 0 && n < ss.size()) { final String cls = ss.get(n); later(new Runnable() { public void run() { listen(cls, true); } }); }
        return true;
    }
    private static boolean sReady; private static final List<Runnable> sWaiting = new ArrayList<Runnable>();
    private static synchronized void later(Runnable r) { if (sReady) r.run(); else sWaiting.add(r); }
    /** Droid.start: read every tile once the first screen has drawn */
    static void started() {
        if (services().isEmpty()) return;
        Droid.be.post(new Runnable() { public void run() {
            List<Runnable> w; synchronized (Tiles.class) { sReady = true; w = new ArrayList<Runnable>(sWaiting); sWaiting.clear(); }
            for (String cls : services()) listen(cls, false);
            for (Runnable r : w) r.run();
        }}, 2000);
    }
    public static void refreshLater(final String cls) {
        if (cls == null || !services().contains(cls)) return;
        Droid.be.post(new Runnable() { public void run() { listen(cls, false); } }, 0);
    }
}
