package lab.droid;

import android.os.VibrationEffect;

/**
 * Android's vibrations and haptic feedback as iPhone's Taptic Engine plays them: View.performHapticFeedback and
 * predefined effects become the matching UIFeedbackGenerator tap (selection tick, light / medium / heavy impact,
 * success / error), and timed vibrations (one-shots, waveforms with strengths, compositions) become a Core Haptics
 * pattern of the same lengths and strengths. Without a platform part, Backend.vibrate plays one buzz.
 */
public final class Haptics {
    private Haptics() {}
    public static final int KIND_TICK = 0, KIND_LIGHT = 1, KIND_MEDIUM = 2, KIND_HEAVY = 3, KIND_SUCCESS = 4, KIND_ERROR = 5, KIND_DOUBLE = 6, KIND_RIGID = 7, KIND_SOFT = 8, KIND_WARNING = 9;
    public interface Platform {
        /** a system tap of one of the KIND_* kinds, scaled 0-1 */
        void tap(int kind, float scale);
        /** a pattern: alternating off/on ms, strength 0-1 of each on part, repeated from index repeat (-1: once) */
        void play(long[] timings, float[] strengths, int repeat);
        /** taps at times (ms from now) */
        void taps(int[] kinds, float[] scales, int[] atMs);
        void stop();
    }
    public static Platform platform;

    /** android.view.HapticFeedbackConstants to a kind; -1: none (NO_HAPTICS and the like) */
    public static int fromFeedback(int c) {
        switch (c) {
            case -1: return -1;                         // NO_HAPTICS
            case 0: return KIND_MEDIUM;                 // LONG_PRESS
            case 1: case 3: case 6: return KIND_LIGHT;  // VIRTUAL_KEY, KEYBOARD_TAP, CONTEXT_CLICK
            case 7: case 8: return KIND_SOFT;           // KEYBOARD_RELEASE, VIRTUAL_KEY_RELEASE
            case 4: case 5: case 9: case 26: case 27: return KIND_TICK;   // CLOCK_TICK, CALENDAR_DATE, TEXT_HANDLE_MOVE, SEGMENT_TICK, SEGMENT_FREQUENT_TICK
            case 12: case 13: return KIND_RIGID;        // GESTURE_START, GESTURE_END
            case 16: return KIND_SUCCESS;               // CONFIRM
            case 17: return KIND_ERROR;                 // REJECT
            case 21: case 23: return KIND_MEDIUM;       // TOGGLE_ON, GESTURE_THRESHOLD_ACTIVATE
            case 22: case 24: return KIND_SOFT;         // TOGGLE_OFF, GESTURE_THRESHOLD_DEACTIVATE
            case 25: return KIND_HEAVY;                 // DRAG_START
            default: return KIND_LIGHT;
        }
    }
    public static int fromEffect(int id) {
        switch (id) {
            case VibrationEffect.EFFECT_TICK: case VibrationEffect.EFFECT_TEXTURE_TICK: return KIND_TICK;
            case VibrationEffect.EFFECT_DOUBLE_CLICK: return KIND_DOUBLE;
            case VibrationEffect.EFFECT_HEAVY_CLICK: case VibrationEffect.EFFECT_THUD: return KIND_HEAVY;
            case VibrationEffect.EFFECT_POP: return KIND_RIGID;
            default: return KIND_LIGHT;
        }
    }
    public static int fromPrimitive(int p) {
        switch (p) {
            case 1: return KIND_LIGHT; case 2: return KIND_HEAVY; case 7: case 8: return KIND_TICK;
            case 3: case 4: case 5: return KIND_MEDIUM; case 6: return KIND_SOFT; default: return -1;
        }
    }

    public static boolean feedback(int constant) {
        int k = fromFeedback(constant);
        if (k < 0) return false;
        if (platform == null) { Droid.be.vibrate(10); return true; }
        platform.tap(k, 1f); return true;
    }
    public static void vibrate(VibrationEffect e) {
        if (e == null) return;
        if (platform == null) { Droid.be.vibrate(e.lab$ms()); return; }
        if (e.lab$kind >= 0) { platform.tap(e.lab$kind, 1f); return; }
        if (e.lab$prims != null) {
            int n = e.lab$prims.length, t = 0; int[] at = new int[n];
            for (int i = 0; i < n; i++) { t += e.lab$delays[i]; at[i] = t; t += 20; }
            platform.taps(e.lab$prims, e.lab$scales, at); return;
        }
        if (e.lab$timings == null) { platform.play(new long[] { 0, Math.max(1, e.lab$ms()) }, new float[] { 0, 1 }, -1); return; }
        float[] s = new float[e.lab$timings.length];
        for (int i = 0; i < s.length; i++) { int a = e.lab$amps[i]; s[i] = a == VibrationEffect.DEFAULT_AMPLITUDE ? 0.8f : Math.max(0, Math.min(255, a)) / 255f; }
        platform.play(e.lab$timings, s, e.lab$repeat);
    }
    public static void vibrate(long ms) { if (ms > 0) vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE)); }
    public static void vibrate(long[] pattern, int repeat) { if (pattern != null && pattern.length > 1) vibrate(VibrationEffect.createWaveform(pattern, repeat)); }
    public static void cancel() { if (platform != null) platform.stop(); }
}
