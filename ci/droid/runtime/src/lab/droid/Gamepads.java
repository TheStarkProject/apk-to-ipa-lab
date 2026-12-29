package lab.droid;

import android.app.Activity;
import android.hardware.input.InputManager;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Game controllers (Xbox, PlayStation, MFi, Switch Pro), from Apple's GameController on iPhone (lab.droid.ios.IosGamepads),
 * as Android shows them: an InputDevice with SOURCE_GAMEPAD | SOURCE_JOYSTICK, InputManager listeners told when one
 * comes or goes, buttons as KEYCODE_BUTTON_* key events and the sticks, triggers and d-pad hat as SOURCE_JOYSTICK motion
 * events (AXIS_X/Y left stick, AXIS_Z/RZ right stick, AXIS_LTRIGGER/RTRIGGER and GAS/BRAKE, AXIS_HAT_X/Y), all to the
 * top activity as Android's input system sends them. Like Android, an unhandled B is Back and an unhandled A is the
 * d-pad centre, so ordinary screens work with a controller too.
 */
public final class Gamepads {
    private Gamepads() {}
    private static final Map<Integer, float[]> sAxes = new HashMap<Integer, float[]>();
    private static final Map<Long, Long> sDown = new HashMap<Long, Long>();

    public static void connected(final int id, final String name, int number, boolean analogTriggers) {
        String n = name == null ? "Game controller" : name, l = n.toLowerCase();
        int vendor = l.contains("xbox") ? 0x045e : l.contains("dualsense") || l.contains("dualshock") || l.contains("playstation") ? 0x054c : l.contains("pro controller") || l.contains("joy-con") ? 0x057e : 0;
        int product = l.contains("xbox") ? 0x0b13 : l.contains("dualsense") ? 0x0ce6 : l.contains("dualshock") ? 0x09cc : l.contains("pro controller") ? 0x2009 : 0;
        InputDevice.lab$addPad(id, n, number, vendor, product, analogTriggers);
        Droid.log("droid: game controller " + id + " connected: " + n + " (player " + number + ")");
        Droid.runOnMain(new Runnable() { public void run() { InputManager.lab$changed(id, 0); } });
    }
    public static void disconnected(final int id) {
        InputDevice.lab$removePad(id);
        synchronized (sAxes) { sAxes.remove(id); }
        Droid.log("droid: game controller " + id + " gone");
        Droid.runOnMain(new Runnable() { public void run() { InputManager.lab$changed(id, 1); } });
    }
    /** a button pressed or let go: code is its KEYCODE_BUTTON_* (or KEYCODE_DPAD_* for the d-pad) */
    public static void button(final int id, final int code, final boolean down) {
        Droid.runOnMain(new Runnable() { public void run() {
            long now = android.os.SystemClock.uptimeMillis(), key = (long) id << 32 | code;
            Long t0; synchronized (sDown) { t0 = down ? sDown.put(key, now) : sDown.remove(key); }
            if (down && t0 != null) return;   // still held: GameController reports each change of pressure
            int src = code >= KeyEvent.KEYCODE_DPAD_UP && code <= KeyEvent.KEYCODE_DPAD_CENTER ? InputDevice.SOURCE_DPAD : InputDevice.SOURCE_GAMEPAD;
            KeyEvent e = new KeyEvent(t0 != null ? t0 : now, now, down ? KeyEvent.ACTION_DOWN : KeyEvent.ACTION_UP, code, 0, 0, id, 0, 0, src);
            if (key(e)) return;
            int fallback = code == KeyEvent.KEYCODE_BUTTON_B ? KeyEvent.KEYCODE_BACK : code == KeyEvent.KEYCODE_BUTTON_A ? KeyEvent.KEYCODE_DPAD_CENTER : 0;
            if (fallback == KeyEvent.KEYCODE_BACK) { if (!down) Droid.back(); }
            else if (fallback != 0) key(new KeyEvent(e.getDownTime(), now, e.getAction(), fallback, 0, 0, id, 0, 0, src));
        }});
    }
    /** the axes now, indexed by MotionEvent.AXIS_*: sent when anything changed */
    public static void axes(final int id, float[] values) {
        final float[] v = Arrays.copyOf(values, 48);
        final float[] was;
        synchronized (sAxes) { float[] last = sAxes.get(id); if (last != null && Arrays.equals(last, v)) return; sAxes.put(id, v); was = last == null ? new float[48] : last; }
        Droid.runOnMain(new Runnable() { public void run() {
            final Activity a = Droid.top(); if (a == null) return;
            final MotionEvent e = MotionEvent.lab$joystick(id, android.os.SystemClock.uptimeMillis(), v);
            final boolean[] took = new boolean[1];
            Droid.guard("game controller", new Runnable() { public void run() { took[0] = a.dispatchGenericMotionEvent(e); } });
            // as Android: hat motion nobody took becomes d-pad keys (menus move with the d-pad)
            if (!took[0]) { hat(id, was[MotionEvent.AXIS_HAT_X], v[MotionEvent.AXIS_HAT_X], KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT);
                hat(id, was[MotionEvent.AXIS_HAT_Y], v[MotionEvent.AXIS_HAT_Y], KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN); }
        }});
    }
    private static void hat(int id, float from, float to, int neg, int pos) {
        int a = Math.round(from), b = Math.round(to);
        if (a == b) return;
        if (a != 0) button(id, a < 0 ? neg : pos, false);
        if (b != 0) button(id, b < 0 ? neg : pos, true);
    }
    private static boolean key(final KeyEvent e) {
        final Activity a = Droid.top(); if (a == null) return false;
        final boolean[] r = new boolean[1];
        Droid.guard("game controller key " + e.getKeyCode(), new Runnable() { public void run() { r[0] = a.dispatchKeyEvent(e); } });
        return r[0];
    }
}
