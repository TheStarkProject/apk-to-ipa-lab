import java.io.*;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.util.*;

/**
 * Reads the app's methods the way MobiVM's compiler does (Soot, from robovm-dist-compiler.jar) and lists the ones it
 * can't read, with their bytecode. MobiVM stops the whole build on the first such method and prints only its usage
 * text (CPU Info, Dec 15: soot InternalTypingException while turning a lambda's method into Jimple), so this finds
 * them on Linux, before a Mac is needed.
 *
 *   java -cp ASM:asm-util:robovm-dist-compiler.jar:tools SootCheck app.jar sootClasspath out.md [all]
 *
 * Every class is read (MobiVM's lambda step reads every method of every class it compiles; apps from dex have no
 * invokedynamic left, D8 took it out), for at most SOOTCHECK_SECONDS (default 600); "indy" reads only classes with
 * invokedynamic.
 */
public class SootCheck {
    static volatile String current; static volatile long currentAt;
    public static void main(String[] a) throws Exception {
        if (a[0].equals("merge")) { merge(a); return; }
        String appJar = a[0], cp = a[1], out = a[2]; boolean all = !(a.length > 3 && a[3].equals("indy"));
        // SOOTCHECK_SHARD=i/n: this JVM reads every n-th class from the i-th (Soot is one per JVM, so build.sh runs n of
        // them side by side on the machine's cores and merges their parts: SootCheck merge out.md part...)
        String shard = System.getenv("SOOTCHECK_SHARD"); int si = 0, sn = 1;
        if (shard != null && shard.matches("\\d+/\\d+")) { si = Integer.parseInt(shard.split("/")[0]); sn = Integer.parseInt(shard.split("/")[1]); }
        long limit = Long.parseLong(System.getenv().getOrDefault("SOOTCHECK_SECONDS", "600")) * 1000; int done = 0; boolean cut = false;
        Map<String, byte[]> classes = new TreeMap<String, byte[]>();
        try (ZipFile z = new ZipFile(appJar)) {
            for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements(); ) {
                ZipEntry en = e.nextElement();
                if (!en.getName().endsWith(".class")) continue;
                byte[] b = readAll(z.getInputStream(en));
                if (all || hasIndy(b)) classes.put(en.getName().replace('/', '.').replaceAll("\\.class$", ""), b);
            }
        }
        int total = classes.size();
        if (sn > 1) { int k = 0; for (Iterator<String> it = classes.keySet().iterator(); it.hasNext(); k++) { it.next(); if (k % sn != si) it.remove(); } }
        soot.G.reset();
        soot.options.Options o = soot.options.Options.v();
        o.set_output_format(soot.options.Options.output_format_jimple);
        o.set_allow_phantom_refs(true);
        o.set_keep_line_number(true);
        o.set_soot_classpath(cp);
        o.setPhaseOption("jb.dae", "enabled:false");
        o.setPhaseOption("jb.uce", "enabled:false");
        // as MobiVM types big methods (ci/droid/TypeLimit.java): with Soot's older type assigner
        if (System.getenv("SOOTCHECK_OLDER") != null) o.setPhaseOption("jb.tr", "use-older-type-assigner:true");
        soot.Scene.v().loadBasicClasses();   // java.lang.Object, Throwable and the runtime exceptions the throw analysis needs
        int methods = 0; List<String> bad = new ArrayList<String>(), slow = new ArrayList<String>();
        StringBuilder detail = new StringBuilder();
        long t0 = System.currentTimeMillis();
        // names a method that is still being read after a minute (the log then says which one a stall is in)
        Thread watch = new Thread() { public void run() {
            String told = null;
            while (true) {
                try { Thread.sleep(15000); } catch (InterruptedException e) { return; }
                String c = current; long at = currentAt;
                if (c != null && !c.equals(told) && System.currentTimeMillis() - at > 60000) { System.err.println("sootcheck: still reading " + c + " after " + (System.currentTimeMillis() - at) / 1000 + " s"); told = c; }
            }
        }};
        watch.setDaemon(true); watch.start();
        for (Map.Entry<String, byte[]> c : classes.entrySet()) {
            if (System.currentTimeMillis() - t0 > limit) { cut = true; break; }
            done++;
            soot.SootClass sc;
            try { sc = soot.Scene.v().loadClassAndSupport(c.getKey()); }
            catch (Throwable t) { bad.add(c.getKey() + " (class): " + t); continue; }
            for (soot.SootMethod m : new ArrayList<soot.SootMethod>(sc.getMethods())) {
                if (!m.isConcrete()) continue;
                methods++;
                long m0 = System.currentTimeMillis(); current = c.getKey() + " " + m.getName(); currentAt = m0;
                try { m.retrieveActiveBody(); m.releaseActiveBody(); }
                catch (Throwable t) {
                    String what = c.getKey() + m.getSignature().replaceAll("^<[^:]*: ", " ").replaceAll(">$", "");
                    bad.add(what + ": " + t);
                    if (bad.size() <= 6) detail.append("\n### ").append(what).append("\n\n").append(t).append(stack(t)).append("\n\n```\n").append(dump(c.getValue(), m.getName())).append("```\n");
                }
                // a method that takes long here takes as long in MobiVM's compiler (the same Soot steps): name it
                long took = System.currentTimeMillis() - m0;
                if (took > 10000) { slow.add(c.getKey() + m.getSignature().replaceAll("^<[^:]*: ", " ").replaceAll(">$", "") + ": " + took / 1000 + " s"); System.err.println("sootcheck: slow " + slow.get(slow.size() - 1)); }
            }
        }
        int used = 0;
        try {   // methods TypeLimit handed to the older type step (only when MobiVM's compiler carries it)
            Class<?> g = Class.forName("soot.jimple.toolkits.typing.LabTypeGuard");
            used = g.getField("used").getInt(null);
        } catch (Throwable t) {}
        long secs = (System.currentTimeMillis() - t0) / 1000;
        if (sn > 1) {   // a part: what merge needs, one item a line
            try (PrintWriter w = new PrintWriter(new OutputStreamWriter(new FileOutputStream(out), "UTF-8"))) {
                w.println("S " + done + " " + classes.size() + " " + total + " " + methods + " " + secs + " " + (cut ? 1 : 0) + " " + used + " " + (all ? 1 : 0));
                for (String b : bad) w.println("B " + b.replace('\n', ' '));
                for (String x : slow) w.println("L " + x);
                if (detail.length() > 0) w.println("D " + Base64.getEncoder().encodeToString(detail.toString().getBytes("UTF-8")));
            }
            System.out.println("sootcheck part " + shard + ": " + classes.size() + " classes, " + methods + " methods read in " + secs + " s, " + bad.size() + " MobiVM can't read");
            return;
        }
        report(out, cut, done, classes.size(), all, methods, secs, bad, slow, used, detail);
    }

    static void report(String out, boolean cut, int done, int count, boolean all, int methods, long secs, List<String> bad, List<String> slow, int used, CharSequence detail) throws IOException {
        StringBuilder r = new StringBuilder("# MobiVM read check (Soot)\n\n");
        r.append(cut ? done + " of " : "").append(count).append(all ? " classes" : " classes with invokedynamic").append(", ").append(methods).append(" methods read in ")
         .append(secs).append(" s: ").append(bad.size()).append(" MobiVM can't read").append(cut ? " (stopped at the time limit)" : "").append("\n\n");
        for (String b : bad.subList(0, Math.min(bad.size(), 60))) r.append("- ").append(b).append("\n");
        if (!slow.isEmpty()) { r.append("\n## Slow to read (over 10 s each; as slow in the iPhone build)\n\n"); for (String x : slow) r.append("- ").append(x).append("\n"); }
        if (used > 0) r.append("\n").append(used).append(" big method(s) typed by Soot's older type step (the newer one ran over its time limit)\n");
        r.append(detail);
        try (Writer w = new FileWriter(out)) { w.write(r.toString()); }
        System.out.println("sootcheck: " + (cut ? done + " of " + count + " classes (time limit), " : count + " classes, ") + methods + " methods read, " + bad.size() + " MobiVM can't read" + (bad.isEmpty() ? "" : " (first: " + bad.get(0) + ")"));
    }

    /** SootCheck merge out.md part...: one report from the parts (a part that is missing or cut short counts as cut) */
    static void merge(String[] a) throws IOException {
        int done = 0, count = 0, total = 0, methods = 0, used = 0, parts = 0; long secs = 0; boolean cut = false, all = true;
        List<String> bad = new ArrayList<String>(), slow = new ArrayList<String>(); StringBuilder detail = new StringBuilder();
        for (int i = 2; i < a.length; i++) {
            File f = new File(a[i]); boolean seen = false;
            if (f.isFile()) for (String l : java.nio.file.Files.readAllLines(f.toPath(), java.nio.charset.StandardCharsets.UTF_8)) {
                if (l.startsWith("S ")) {
                    String[] v = l.split(" "); seen = true; parts++;
                    done += Integer.parseInt(v[1]); count += Integer.parseInt(v[2]); total = Integer.parseInt(v[3]); methods += Integer.parseInt(v[4]);
                    secs = Math.max(secs, Long.parseLong(v[5])); cut |= v[6].equals("1"); used += Integer.parseInt(v[7]); all = v[8].equals("1");
                } else if (l.startsWith("B ")) bad.add(l.substring(2));
                else if (l.startsWith("L ")) slow.add(l.substring(2));
                else if (l.startsWith("D ") && detail.length() < 200000) detail.append(new String(Base64.getDecoder().decode(l.substring(2)), "UTF-8"));
            }
            if (!seen) cut = true;   // that JVM stopped before it wrote its part (out of memory, killed)
        }
        if (parts == 0) { System.out.println("sootcheck: no parts to merge"); return; }
        if (count < total) cut = true;
        Collections.sort(bad);
        report(a[1], cut, done, cut ? total : count, all, methods, secs, bad, slow, used, detail);
    }

    static boolean hasIndy(byte[] b) {
        ClassReader cr = new ClassReader(b);
        for (int i = 1; i < cr.getItemCount(); i++) {
            int off = cr.getItem(i);
            if (off > 0 && b[off - 1] == 18) return true;   // CONSTANT_InvokeDynamic
        }
        return false;
    }

    static String stack(Throwable t) {
        StringBuilder s = new StringBuilder();
        StackTraceElement[] st = t.getStackTrace();
        for (int i = 0; i < Math.min(5, st.length); i++) s.append("\n    at ").append(st[i]);
        return s.toString();
    }

    static String dump(byte[] b, String name) {
        ClassNode cn = new ClassNode(); new ClassReader(b).accept(cn, 0);
        StringWriter sw = new StringWriter();
        for (MethodNode m : cn.methods) {
            if (!m.name.equals(name)) continue;
            Textifier tx = new Textifier(); TraceMethodVisitor v = new TraceMethodVisitor(tx);
            m.accept(v);
            sw.write(m.name + m.desc + "\n");
            StringWriter one = new StringWriter(); tx.print(new PrintWriter(one));
            String[] lines = one.toString().split("\n");
            for (int i = 0; i < Math.min(lines.length, 160); i++) sw.write(lines[i] + "\n");
            if (lines.length > 160) sw.write("    ... " + (lines.length - 160) + " more lines\n");
        }
        return sw.toString();
    }

    static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream(); byte[] buf = new byte[8192]; int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close(); return bo.toByteArray();
    }
}
