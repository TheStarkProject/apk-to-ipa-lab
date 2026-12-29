package lab.droid;

import java.io.*;
import java.util.*;

/**
 * iPhone moves an app's folders when it is updated: the data folder and the app itself get new names
 * (/var/mobile/Containers/Data/Application/<new id>/...). Android apps often keep whole paths in their settings and
 * databases (a downloaded episode, a saved picture, the folder they chose), and after an update those paths would point
 * at nothing. Each start writes where the folders are (.lab-paths in the data folder); when they moved since, the old
 * places are mapped to the new ones, and every path Java opens, checks, renames, deletes or creates goes to the new
 * place (System property lab.moved, read by ci/droid/rtadd/libcore/io/LabBlockGuardOs.java).
 */
public final class Moved {
    private Moved() {}
    static void put(Map<String, String> m, String k, File f) {
        if (f == null) return;
        String a = f.getAbsolutePath(), c = canon(f); m.put(k, a); if (!c.equals(a)) m.put(k + "-real", c);
    }
    static String canon(File f) { if (f == null) return null; try { return f.getCanonicalPath(); } catch (IOException e) { return f.getAbsolutePath(); } }
    public static void check(Backend b) {
        try {
            File data = b.dataDir();
            Map<String, String> now = new LinkedHashMap<String, String>();
            File up = data.getParentFile() == null ? null : data.getParentFile().getParentFile();   // Documents/droid-data -> the app's own container
            String home = System.getProperty("user.home");
            // each as the app sees it (an iPhone's /var/mobile/...) and as it really is (/private/var/mobile/...): saved paths can be either
            put(now, "data", data);
            if (up != null) put(now, "container", up);
            put(now, "bundle", b.bundleDir());
            if (home != null && home.length() > 1) put(now, "home", new File(home));
            File note = new File(data, ".lab-paths");
            List<String[]> moves = new ArrayList<String[]>();   // old prefix -> new prefix
            Map<String, String> before = new HashMap<String, String>();
            if (note.isFile()) {
                BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(note), "UTF-8"));
                for (String l; (l = r.readLine()) != null; ) {
                    String[] f = l.split("\t");
                    if (f.length == 2) before.put(f[0], f[1]);
                    else if (f.length == 3 && f[0].equals("moved")) moves.add(new String[] { f[1], f[2] });
                }
                r.close();
            }
            boolean changed = false;
            for (Map.Entry<String, String> e : now.entrySet()) {
                String old = before.get(e.getKey());
                if (old == null || old.equals(e.getValue())) continue;
                changed = true;
                // earlier moves now lead here too; the newest is first
                for (String[] m : moves) if (m[1].equals(old) || m[1].startsWith(old + "/")) m[1] = e.getValue() + m[1].substring(old.length());
                moves.add(0, new String[] { old, e.getValue() });
                Droid.log("droid: the app's " + e.getKey() + " folder moved (an update): " + old + " -> " + e.getValue() + "; saved paths to the old place still work");
            }
            while (moves.size() > 24) moves.remove(moves.size() - 1);
            if (changed || !note.isFile()) {
                StringBuilder s = new StringBuilder();
                for (Map.Entry<String, String> e : now.entrySet()) s.append(e.getKey()).append('\t').append(e.getValue()).append('\n');
                for (String[] m : moves) s.append("moved\t").append(m[0]).append('\t').append(m[1]).append('\n');
                File tmp = new File(data, ".lab-paths.tmp");
                Writer w = new OutputStreamWriter(new FileOutputStream(tmp), "UTF-8"); w.write(s.toString()); w.close();
                if (!tmp.renameTo(note)) { note.delete(); tmp.renameTo(note); }
            }
            if (!moves.isEmpty()) {
                // longest old prefix first, so a folder inside another maps by its own entry
                Collections.sort(moves, new Comparator<String[]>() { public int compare(String[] x, String[] y) { return y[0].length() - x[0].length(); } });
                StringBuilder p = new StringBuilder();
                for (String[] m : moves) p.append(m[0]).append('\t').append(m[1]).append('\n');
                System.setProperty("lab.moved", p.toString());
            }
        } catch (Throwable t) { Droid.log("droid: folder check failed: " + t); }
    }
    /** a path to an old place, at the new one (also for code outside java.io: media players, native code given a path) */
    public static String at(String p) {
        String m = System.getProperty("lab.moved");
        if (p == null || m == null || p.isEmpty() || p.charAt(0) != '/') return p;
        for (String l : m.split("\n")) {
            int t = l.indexOf('\t'); if (t <= 0) continue;
            String old = l.substring(0, t);
            if (p.equals(old) || p.startsWith(old + "/")) return l.substring(t + 1) + p.substring(old.length());
        }
        return p;
    }
    /** a file:// address to an old place, at the new one; any other address as it is */
    public static String url(String u) {
        if (u == null || !u.startsWith("file://")) return u;
        String rest = u.substring(7); String fixed = at(rest);
        return fixed == rest ? u : "file://" + fixed;
    }
}
