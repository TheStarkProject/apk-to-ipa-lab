package android.os;

/**
 * A vibration as Android describes it, kept whole so iPhone can play it alike (lab.droid.Haptics): a predefined click
 * or tick, a one-shot of a length and strength, a waveform of off/on timings and strengths, or a composition of primitives.
 */
public abstract class VibrationEffect implements Parcelable {
    public static final int DEFAULT_AMPLITUDE = -1, EFFECT_CLICK = 0, EFFECT_DOUBLE_CLICK = 1, EFFECT_TICK = 2, EFFECT_THUD = 3, EFFECT_POP = 4, EFFECT_HEAVY_CLICK = 5, EFFECT_TEXTURE_TICK = 21;
    /** total length in ms (for the plain Backend.vibrate fallback) */
    long lab$ms;
    /** Haptics.KIND_* for predefined effects and primitives, or -1 for timed ones */
    public int lab$kind = -1;
    /** alternating off, on, off, on ... ms, and a strength 0-255 for each (-1: the default) */
    public long[] lab$timings; public int[] lab$amps; public int lab$repeat = -1;
    /** a composition: primitive kinds, their scales 0-1 and delays in ms */
    public int[] lab$prims; public float[] lab$scales; public int[] lab$delays;
    static VibrationEffect of(long ms) { VibrationEffect e = new VibrationEffect() {}; e.lab$ms = ms; return e; }
    public long lab$ms() { return lab$ms; }
    public static VibrationEffect createOneShot(long ms, int amplitude) {
        if (ms <= 0) throw new IllegalArgumentException("timing must be positive");
        VibrationEffect e = of(ms); e.lab$timings = new long[] { 0, ms }; e.lab$amps = new int[] { 0, amplitude }; return e;
    }
    public static VibrationEffect createWaveform(long[] timings, int repeat) { return createWaveform(timings, null, repeat); }
    public static VibrationEffect createWaveform(long[] timings, int[] amps, int repeat) {
        long t = 0; for (int i = 0; i < timings.length; i++) if (amps != null ? amps[i] != 0 : (i & 1) == 1) t += timings[i];
        VibrationEffect e = of(t); e.lab$timings = timings.clone(); e.lab$repeat = repeat;
        if (amps == null) { e.lab$amps = new int[timings.length]; for (int i = 1; i < timings.length; i += 2) e.lab$amps[i] = DEFAULT_AMPLITUDE; }
        else e.lab$amps = amps.clone();
        return e;
    }
    public static VibrationEffect createPredefined(int id) { VibrationEffect e = of(id == EFFECT_HEAVY_CLICK || id == EFFECT_THUD ? 40 : 15); e.lab$kind = lab.droid.Haptics.fromEffect(id); return e; }
    public static Composition startComposition() { return new Composition(); }
    public int describeContents() { return 0; }
    public void writeToParcel(Parcel p, int f) { p.lab$put(this); }
    public static final class Composition {
        public static final int PRIMITIVE_NOOP = 0, PRIMITIVE_CLICK = 1, PRIMITIVE_THUD = 2, PRIMITIVE_SPIN = 3, PRIMITIVE_QUICK_RISE = 4, PRIMITIVE_SLOW_RISE = 5, PRIMITIVE_QUICK_FALL = 6, PRIMITIVE_TICK = 7, PRIMITIVE_LOW_TICK = 8;
        private final java.util.List<int[]> mPrims = new java.util.ArrayList<int[]>(); private final java.util.List<Float> mScales = new java.util.ArrayList<Float>();
        public Composition addPrimitive(int id) { return addPrimitive(id, 1f, 0); }
        public Composition addPrimitive(int id, float s) { return addPrimitive(id, s, 0); }
        public Composition addPrimitive(int id, float s, int delay) { mPrims.add(new int[] { id, delay }); mScales.add(s); return this; }
        public VibrationEffect compose() {
            if (mPrims.isEmpty()) throw new IllegalStateException("Composition must have at least one element to compose.");
            VibrationEffect e = of(20L * mPrims.size()); int n = mPrims.size();
            e.lab$prims = new int[n]; e.lab$scales = new float[n]; e.lab$delays = new int[n];
            for (int i = 0; i < n; i++) { e.lab$prims[i] = lab.droid.Haptics.fromPrimitive(mPrims.get(i)[0]); e.lab$delays[i] = mPrims.get(i)[1]; e.lab$scales[i] = mScales.get(i); e.lab$ms += mPrims.get(i)[1]; }
            return e;
        }
    }
}
