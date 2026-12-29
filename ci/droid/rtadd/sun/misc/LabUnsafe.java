package sun.misc;

/**
 * sun.misc.Unsafe's atomic members that Java 8 and Android have and MobiVM's (Android 4.4's) lacks: ../../../RtAdd.java
 * puts them into Unsafe itself. R8 turns Kotlin's atomics into direct Unsafe calls, so without these kotlinx.coroutines'
 * Default dispatcher and WorkManager stopped with NoSuchMethodError on the iPhone (Trail Sense, ReadMe, Dec 29). Each is
 * the usual read-and-compare-and-swap loop on the volatile members MobiVM does have; the fences go through a volatile field.
 */
public final class LabUnsafe {
    private LabUnsafe() {}
    private static volatile int sFence;

    public static int getAndAddInt(Unsafe u, Object o, long off, int delta) {
        int v; do { v = u.getIntVolatile(o, off); } while (!u.compareAndSwapInt(o, off, v, v + delta)); return v;
    }
    public static long getAndAddLong(Unsafe u, Object o, long off, long delta) {
        long v; do { v = u.getLongVolatile(o, off); } while (!u.compareAndSwapLong(o, off, v, v + delta)); return v;
    }
    public static int getAndSetInt(Unsafe u, Object o, long off, int nv) {
        int v; do { v = u.getIntVolatile(o, off); } while (!u.compareAndSwapInt(o, off, v, nv)); return v;
    }
    public static long getAndSetLong(Unsafe u, Object o, long off, long nv) {
        long v; do { v = u.getLongVolatile(o, off); } while (!u.compareAndSwapLong(o, off, v, nv)); return v;
    }
    public static Object getAndSetObject(Unsafe u, Object o, long off, Object nv) {
        Object v; do { v = u.getObjectVolatile(o, off); } while (!u.compareAndSwapObject(o, off, v, nv)); return v;
    }
    public static void loadFence(Unsafe u) { int x = sFence; }
    public static void storeFence(Unsafe u) { sFence = 0; }
    public static void fullFence(Unsafe u) { sFence = sFence + 1; }
}
