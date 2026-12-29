package lab.droid.ios;

import lab.droid.Droid;
import lab.droid.Haptics;
import org.robovm.apple.corehaptic.*;
import org.robovm.apple.foundation.*;
import org.robovm.apple.uikit.*;

/**
 * lab.droid.Haptics on iPhone: UIFeedbackGenerator taps for Android's haptic feedback and predefined effects, and a
 * Core Haptics pattern for timed vibrations (each "on" part of a waveform a continuous event of its length and
 * strength; a repeating waveform loops until cancel()). Phones without Core Haptics get the system vibration.
 * Generators are made once and kept prepared, so a tap costs nothing on the main thread.
 */
final class IosHaptics implements Haptics.Platform {
    private UISelectionFeedbackGenerator tick; private UIImpactFeedbackGenerator light, medium, heavy, rigid, soft; private UINotificationFeedbackGenerator note;
    private CHHapticEngine engine; private CHHapticAdvancedPatternPlayer player; private boolean noEngine;

    static void install() { Haptics.platform = new IosHaptics(); }

    private void main(Runnable r) { if (NSThread.isCurrentThreadMainThread()) r.run(); else NSOperationQueue.getMainQueue().addOperation(r); }
    public void tap(final int kind, final float scale) { main(new Runnable() { public void run() { tap1(kind, scale); } }); }
    private void tap1(int kind, float scale) {
        try {
            double s = Math.max(0.1, Math.min(1, scale));
            switch (kind) {
                case Haptics.KIND_TICK: if (tick == null) tick = new UISelectionFeedbackGenerator(); tick.selectionChanged(); tick.prepare(); break;
                case Haptics.KIND_LIGHT: if (light == null) light = new UIImpactFeedbackGenerator(UIImpactFeedbackStyle.Light); light.impactOccurred(s); light.prepare(); break;
                case Haptics.KIND_HEAVY: if (heavy == null) heavy = new UIImpactFeedbackGenerator(UIImpactFeedbackStyle.Heavy); heavy.impactOccurred(s); heavy.prepare(); break;
                case Haptics.KIND_RIGID: if (rigid == null) rigid = new UIImpactFeedbackGenerator(UIImpactFeedbackStyle.Rigid); rigid.impactOccurred(s); rigid.prepare(); break;
                case Haptics.KIND_SOFT: if (soft == null) soft = new UIImpactFeedbackGenerator(UIImpactFeedbackStyle.Soft); soft.impactOccurred(s); soft.prepare(); break;
                case Haptics.KIND_SUCCESS: case Haptics.KIND_ERROR: case Haptics.KIND_WARNING:
                    if (note == null) note = new UINotificationFeedbackGenerator();
                    note.notificationOccurred(kind == Haptics.KIND_SUCCESS ? UINotificationFeedbackType.Success : kind == Haptics.KIND_ERROR ? UINotificationFeedbackType.Error : UINotificationFeedbackType.Warning);
                    note.prepare(); break;
                case Haptics.KIND_DOUBLE: tap1(Haptics.KIND_LIGHT, scale);
                    org.robovm.apple.dispatch.DispatchQueue.getMainQueue().after(100, java.util.concurrent.TimeUnit.MILLISECONDS, new Runnable() { public void run() { tap1(Haptics.KIND_LIGHT, 1); } }); break;
                default: if (medium == null) medium = new UIImpactFeedbackGenerator(UIImpactFeedbackStyle.Medium); medium.impactOccurred(s); medium.prepare();
            }
        } catch (Throwable t) { Droid.log("droid: haptic tap: " + t); }
    }
    public void taps(final int[] kinds, final float[] scales, final int[] atMs) {
        for (int i = 0; i < kinds.length; i++) {
            if (kinds[i] < 0) continue;
            final int k = kinds[i]; final float sc = scales[i];
            org.robovm.apple.dispatch.DispatchQueue.getMainQueue().after(atMs[i], java.util.concurrent.TimeUnit.MILLISECONDS, new Runnable() { public void run() { tap1(k, sc); } });
        }
    }
    private boolean engine() {
        if (engine != null) return true;
        if (noEngine) return false;
        try {
            if (!CHHapticEngine.capabilitiesForHardware().supportsHaptics()) { noEngine = true; return false; }
            engine = new CHHapticEngine();
            engine.setPlaysHapticsOnly(true);
            engine.setAutoShutdownEnabled(true);
            engine.setResetHandler(new Runnable() { public void run() { try { engine.startAndReturnError(null); } catch (Throwable t) {} } });
            engine.startAndReturnError(null);
            return true;
        } catch (Throwable t) { noEngine = true; Droid.log("droid: Core Haptics unavailable: " + t); return false; }
    }
    public void play(final long[] timings, final float[] strengths, final int repeat) { main(new Runnable() { public void run() { play1(timings, strengths, repeat); } }); }
    private void play1(long[] timings, float[] strengths, int repeat) {
        stop1();
        if (!engine()) { long on = 0; for (int i = 0; i < timings.length; i++) if (strengths[i] > 0) on += timings[i]; if (on > 0) org.robovm.apple.audiotoolbox.AudioServices.playSystemSound(4095); return; }
        try {
            NSMutableArray<CHHapticEvent> ev = new NSMutableArray<CHHapticEvent>();
            double t = 0, loopStart = 0;
            for (int i = 0; i < timings.length; i++) {
                double d = timings[i] / 1000.0;
                if (i == repeat) loopStart = t;
                if (strengths[i] > 0 && d > 0) {
                    NSArray<CHHapticEventParameter> p = new NSArray<CHHapticEventParameter>(
                        new CHHapticEventParameter(CHHapticEventParameterID.HapticIntensity, strengths[i]), new CHHapticEventParameter(CHHapticEventParameterID.HapticSharpness, 0.5f));
                    // very short buzzes feel like Android's when played as a sharp tap rather than a ramp
                    ev.add(d < 0.03 ? new CHHapticEvent(CHHapticEventType.HapticTransient, p, t) : new CHHapticEvent(CHHapticEventType.HapticContinuous, p, t, d));
                }
                t += d;
            }
            if (ev.isEmpty()) return;
            player = engine.createAdvancedPlayer(new CHHapticPattern(ev, new NSArray<CHHapticParameterCurve>()));
            if (repeat >= 0 && repeat < timings.length) { player.setLoopEnabled(true); player.setLoopEnd(t); }   // shortcut: loops the whole pattern, not from index repeat (most apps repeat from 0)
            player.start(0, null);
        } catch (Throwable x) { Droid.log("droid: vibration pattern: " + x); }
    }
    public void stop() { main(new Runnable() { public void run() { stop1(); } }); }
    private void stop1() { if (player != null) { try { player.stop(0, null); } catch (Throwable t) {} player = null; } }
}
