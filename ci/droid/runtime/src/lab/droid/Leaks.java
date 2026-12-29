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
    private static void drain() {
        for (Reference<?> r; (r = Q.poll()) != null; ) { String k = LIVE.remove(r); if (k != null) COUNT.get(k)[1]--; }
    }
    private static void startLogger() {
        Thread t = new Thread(new Runnable() { public void run() {
            while (true) {
                try { Thread.sleep(60000); } catch (InterruptedException e) { return; }
                for (int i = 0; i < 3; i++) { System.gc(); try { Thread.sleep(300); } catch (InterruptedException e) { return; } }
                StringBuilder b = new StringBuilder("droid-mem:");
                synchronized (LIVE) {
                    drain();
                    for (Map.Entry<String, int[]> e : COUNT.entrySet()) b.append(' ').append(e.getKey()).append(' ').append(e.getValue()[1]).append(" alive of ").append(e.getValue()[0]).append(';');
                    int held = 0; Map<String, Integer> which = new TreeMap<String, Integer>();
                    for (Iterator<WeakReference<Object>> it = FINISHED.iterator(); it.hasNext(); ) {
                        Object a = it.next().get(); if (a == null) { it.remove(); continue; }
                        held++; String n = a.getClass().getSimpleName(); Integer c = which.get(n); which.put(n, c == null ? 1 : c + 1);
                    }
                    b.append(" finished screens still in memory ").append(held).append(" of ").append(finishedTotal).append(which.isEmpty() ? "" : " " + which).append(';');
                }
                Runtime rt = Runtime.getRuntime();
                b.append(" Java heap ").append((rt.totalMemory() - rt.freeMemory()) >> 20).append(" MB in use of ").append(rt.totalMemory() >> 20);
                Droid.log(b.toString());
            }
        } }, "lab-leaks");
        t.setDaemon(true); t.start();
    }
}
