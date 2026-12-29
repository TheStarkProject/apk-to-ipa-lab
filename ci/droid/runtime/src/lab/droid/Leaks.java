package lab.droid;

import java.lang.ref.*;
import java.util.*;

/**
 * Lab runs only (LAB_LEAKS set, as the Simulator's long runs do): how many screens, views and pictures are still in
 * memory, every minute after a full collection, as "droid-mem:" lines. A finished screen that stays is a leak: on a
 * phone the app grows until iOS closes it. Costs nothing when LAB_LEAKS isn't set.
 */
public final class Leaks {
    private Leaks() {}
    public static final boolean ON = System.getenv("LAB_LEAKS") != null;
    private static final ReferenceQueue<Object> Q = new ReferenceQueue<Object>();
    private static final Map<Reference<Object>, String> LIVE = new HashMap<Reference<Object>, String>();
    private static final Map<String, int[]> COUNT = new TreeMap<String, int[]>();   // kind -> {made, alive}
    private static final List<WeakReference<Object>> FINISHED = new ArrayList<WeakReference<Object>>();
    private static int finishedTotal;
    private static boolean started;
    /** the iPhone backend's look at a closed screen still in memory: what still holds its views (lab runs only) */
    public interface Probe { String probe(Object activity); }
    public static volatile Probe probe;
    /** one more object of this kind to count */
    public static void track(Object o, String kind) {
        if (!ON || o == null) return;
        synchronized (LIVE) {
            drain();
            LIVE.put(new WeakReference<Object>(o, Q), kind);
            int[] c = COUNT.get(kind); if (c == null) COUNT.put(kind, c = new int[2]); c[0]++; c[1]++;
            if (!started) { started = true; startLogger(); }
        }
    }
    /** a screen that finished: it should leave memory soon */
    public static void finished(Object activity) {
        if (!ON) return;
        synchronized (LIVE) { FINISHED.add(new WeakReference<Object>(activity)); finishedTotal++; }
    }
    private static boolean pathed;
    /** classes whose static fields are where the search starts (MobiVM's own table of UIKit-held Java objects among them) */
    static final String[] ROOTS = { "org.robovm.objc.ObjCObject$ObjectOwnershipHelper", "org.robovm.objc.ObjCObject", "org.robovm.objc.ObjCObject$AssociatedObjectHelper",
        "org.robovm.objc.ObjCRuntime", "org.robovm.objc.ObjCClass", "org.robovm.objc.ObjCBlock", "org.robovm.rt.bro.Struct", "org.robovm.objc.block.Blocks",
        "lab.droid.Droid", "lab.droid.Frames", "lab.droid.ios.INode", "lab.droid.ios.IosBackend", "lab.droid.ios.Main", "lab.droid.ios.Controller",
        "lab.droid.ios.IosExtras", "lab.droid.ios.CgCanvas", "lab.droid.ios.IosPerf", "lab.droid.ios.Vsync", "lab.droid.ios.IosVsync", "android.view.View", "android.view.ViewGroup",
        "android.os.Looper", "android.os.Handler", "android.app.Activity", "android.app.Dialog", "android.view.LayoutInflater", "android.widget.AbsListView",
        "android.view.ViewTreeObserver", "android.animation.ValueAnimator", "android.view.Choreographer", "lab.droid.Painter", "lab.droid.Broadcasts",
        "org.robovm.rt.VM", "org.robovm.objc.ObjCBlock", "org.robovm.apple.dispatch.DispatchQueue", "org.robovm.apple.foundation.NSObject", "lab.droid.Leaks",
        "android.os.MessageQueue", "android.view.Window", "android.widget.ListView", "android.widget.ArrayAdapter", "android.text.Layout", "android.widget.TextView",
        "org.robovm.objc.RunnableAsObjCBlockMarshaler", "org.robovm.objc.block.VoidBlock$Marshaler", "org.robovm.objc.block.VoidBooleanBlock$Marshaler",
        "org.robovm.objc.ObjCBlock$Wrapper", "android.view.View$AttachInfo", "lab.droid.ios.IWeb", "lab.droid.ios.IosAv", "lab.droid.ios.Notifications" };
    /**
     * Lab runs only: the chain of fields from a static field (or a thread) to target, found by a walk over the object graph
     * by reflection, weak references left out. Slow (seconds), once per run.
     */
    static String pathTo(Object target) {
        java.util.IdentityHashMap<Object, Object[]> from = new java.util.IdentityHashMap<Object, Object[]>();
        java.util.ArrayDeque<Object> q = new java.util.ArrayDeque<Object>();
        java.util.Set<String> bad = new java.util.TreeSet<String>();   // fields the walk couldn't read
        StringBuilder miss = new StringBuilder(); int read = 0;   // roots that couldn't be read make "not reached" meaningless
        for (String cn : ROOTS) {
            try {
                Class<?> c = Class.forName(cn);
                for (java.lang.reflect.Field f : c.getDeclaredFields()) {
                    if (!java.lang.reflect.Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
                    try { f.setAccessible(true); Object v = f.get(null); read++; if (v != null && !from.containsKey(v)) { from.put(v, new Object[] { null, cn + "." + f.getName() }); q.add(v); } }
                    catch (Throwable t) { miss.append(' ').append(cn.replaceAll(".*\\.", "")).append('.').append(f.getName()).append('=').append(t.getClass().getSimpleName()); }
                }
            } catch (Throwable t) { miss.append(' ').append(cn.replaceAll(".*\\.", "")).append('=').append(t.getClass().getSimpleName()); }
        }
        for (Thread th : Thread.getAllStackTraces().keySet()) if (th != Thread.currentThread() && !from.containsKey(th)) { from.put(th, new Object[] { null, "thread " + th.getName() }); q.add(th); }
        java.util.Map<Class<?>, java.lang.reflect.Field[]> fields = new java.util.HashMap<Class<?>, java.lang.reflect.Field[]>();
        int seen = 0;
        while (!q.isEmpty() && seen < 3000000) {
            Object o = q.poll(); seen++;
            if (o == target) {
                StringBuilder b = new StringBuilder();
                for (Object x = o; x != null; ) { Object[] e = from.get(x); b.insert(0, " -> " + (e[1]) + " (" + x.getClass().getName() + ")"); x = e[0]; }
                return b.substring(4) + " [" + seen + " objects looked at]";
            }
            Class<?> c = o.getClass();
            if (o instanceof Class || o instanceof String) continue;
            // a weak reference's own target is left out, but not what its subclass holds strongly (WeakHashMap's values)
            if (c.isArray()) {
                if (c.getComponentType().isPrimitive()) continue;
                Object[] a = (Object[]) o;
                for (int i = 0; i < a.length; i++) { Object v = a[i]; if (v != null && !from.containsKey(v)) { from.put(v, new Object[] { o, "[" + i + "]" }); q.add(v); } }
                continue;
            }
            java.lang.reflect.Field[] fs = fields.get(c);
            if (fs == null) {
                java.util.List<java.lang.reflect.Field> l = new java.util.ArrayList<java.lang.reflect.Field>();
                for (Class<?> k = c; k != null && k != Object.class && k != java.lang.ref.Reference.class; k = k.getSuperclass())
                    for (java.lang.reflect.Field f : k.getDeclaredFields()) {
                        if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
                        try { f.setAccessible(true); l.add(f); } catch (Throwable t) { if (bad.size() < 12) bad.add(k.getName() + "." + f.getName()); }
                    }
                fields.put(c, fs = l.toArray(new java.lang.reflect.Field[0]));
            }
            for (java.lang.reflect.Field f : fs) {
                try { Object v = f.get(o); if (v != null && !from.containsKey(v)) { from.put(v, new Object[] { o, f.getName() }); q.add(v); } } catch (Throwable t) { if (bad.size() < 12) bad.add(c.getName() + "." + f.getName()); }
            }
        }
        return "not reached from the static fields and threads looked at [" + seen + " objects; " + read + " static fields read; not read:" + (miss.length() == 0 ? " none" : miss) + "; fields the walk couldn't read: " + (bad.isEmpty() ? "none" : bad) + "]";
    }
    private static void drain() {
        for (Reference<?> r; (r = Q.poll()) != null; ) { String k = LIVE.remove(r); if (k != null) COUNT.get(k)[1]--; }
    }
    // objects a finalizer must run for keep all they reach until it has; if finalizers stall, nothing they reach goes
    static volatile int finalized, sentinels;
    static final class Sentinel { @Override protected void finalize() { finalized++; } }
    /** MobiVM's weak references, tried once: is an object freed once nothing but a dropped reference to it is left?
     *  a: a WeakHashMap entry whose value holds its key, removed; b: a weak reference subclass holding its referent,
     *  dropped; c: the same, cleared first; d: a plain weak reference */
    static String weakCheck() {
        final int N = 200;
        WeakReference<?>[][] probes = new WeakReference<?>[4][N];
        java.util.Map<Object, Object> m = new java.util.WeakHashMap<Object, Object>();
        for (int i = 0; i < N; i++) {
            Object a = new Object(); m.put(a, new Object[] { a }); m.remove(a); probes[0][i] = new WeakReference<Object>(a);
            Object b = new Object(); new Holding(b); probes[1][i] = new WeakReference<Object>(b);
            Object c = new Object(); new Holding(c).clear(); probes[2][i] = new WeakReference<Object>(c);
            Object d = new Object(); new WeakReference<Object>(d); probes[3][i] = new WeakReference<Object>(d);
        }
        for (int i = 0; i < 4; i++) { System.gc(); try { Thread.sleep(200); } catch (InterruptedException e) { } }
        StringBuilder r = new StringBuilder();
        String[] names = { "removed weak-map entry", "dropped holding reference", "cleared holding reference", "plain weak reference" };
        for (int k = 0; k < 4; k++) { int alive = 0; for (WeakReference<?> w : probes[k]) if (w.get() != null) alive++; r.append(k == 0 ? "" : ", ").append(names[k]).append(' ').append(alive).append(" of ").append(N).append(" still alive"); }
        return r.toString();
    }
    static final class Holding extends WeakReference<Object> { final Object strong; Holding(Object o) { super(o); strong = o; } }
    private static void startLogger() {
        Thread t = new Thread(new Runnable() { public void run() {
            try { Droid.log("droid-mem: weak check: " + weakCheck()); } catch (Throwable e) { Droid.log("droid-mem: weak check failed: " + e); }
            while (true) {
                try { Thread.sleep(60000); } catch (InterruptedException e) { return; }
                for (int i = 0; i < 3; i++) { System.gc(); try { Thread.sleep(300); } catch (InterruptedException e) { return; } }
                new Sentinel(); sentinels++;
                StringBuilder b = new StringBuilder("droid-mem: finalizers ran for " + finalized + " of " + sentinels + " sentinels;");
                synchronized (LIVE) {
                    drain();
                    for (Map.Entry<String, int[]> e : COUNT.entrySet()) b.append(' ').append(e.getKey()).append(' ').append(e.getValue()[1]).append(" alive of ").append(e.getValue()[0]).append(';');
                    int held = 0; Map<String, Integer> which = new TreeMap<String, Integer>();
                    for (Iterator<WeakReference<Object>> it = FINISHED.iterator(); it.hasNext(); ) {
                        Object a = it.next().get(); if (a == null) { it.remove(); continue; }
                        held++; String n = a.getClass().getSimpleName(); Integer c = which.get(n); which.put(n, c == null ? 1 : c + 1);
                    }
                    b.append(" finished screens still in memory ").append(held).append(" of ").append(finishedTotal).append(which.isEmpty() ? "" : " " + which).append(';');
                    Object oldest = null;
                    for (WeakReference<Object> r : FINISHED) { oldest = r.get(); if (oldest != null) break; }
                    final Object o = oldest; final Probe pr = probe; final String[] got = { null };
                    if (o != null && pr != null) {
                        final java.util.concurrent.CountDownLatch l = new java.util.concurrent.CountDownLatch(1);
                        Droid.be.post(new Runnable() { public void run() { try { got[0] = pr.probe(o); } catch (Throwable t) { got[0] = "probe failed: " + t; } l.countDown(); } }, 0);
                        try { l.await(5, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException e) { return; }
                        b.append(" oldest held: ").append(got[0]).append(';');
                    }
                    if (o != null && held >= 5 && !pathed) { pathed = true; final WeakReference<Object> t = new WeakReference<Object>(o); new Thread(new Runnable() { public void run() { Droid.log("droid-mem: what holds the oldest closed screen: " + pathTo(t.get())); } }, "lab-leak-path").start(); }
                }
                Runtime rt = Runtime.getRuntime();
                b.append(" Java heap ").append((rt.totalMemory() - rt.freeMemory()) >> 20).append(" MB in use of ").append(rt.totalMemory() >> 20);
                Droid.log(b.toString());
            }
        } }, "lab-leaks");
        t.setDaemon(true); t.start();
    }
}
