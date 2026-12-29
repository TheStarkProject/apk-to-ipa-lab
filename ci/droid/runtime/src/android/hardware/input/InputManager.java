package android.hardware.input;

import android.os.Handler;
import java.util.LinkedHashMap;
import java.util.Map;

/** Input devices: the touch screen, the keyboard, and game controllers as they connect and go (lab.droid.Gamepads). */
public final class InputManager {
    public interface InputDeviceListener { void onInputDeviceAdded(int id); void onInputDeviceRemoved(int id); void onInputDeviceChanged(int id); }
    private static final Map<InputDeviceListener, Handler> sListeners = new LinkedHashMap<InputDeviceListener, Handler>();
    public int[] getInputDeviceIds() { return android.view.InputDevice.getDeviceIds(); }
    public android.view.InputDevice getInputDevice(int id) { return android.view.InputDevice.getDevice(id); }
    public void registerInputDeviceListener(InputDeviceListener l, Handler h) { synchronized (sListeners) { sListeners.put(l, h); } }
    public void unregisterInputDeviceListener(InputDeviceListener l) { synchronized (sListeners) { sListeners.remove(l); } }
    public float getMaximumObscuringOpacityForTouch() { return 0.8f; }
    /** (lab) a controller came (0), went (1) or changed (2) */
    public static void lab$changed(final int id, final int what) {
        Map<InputDeviceListener, Handler> ls; synchronized (sListeners) { ls = new LinkedHashMap<InputDeviceListener, Handler>(sListeners); }
        for (final Map.Entry<InputDeviceListener, Handler> e : ls.entrySet()) {
            Runnable r = new Runnable() { public void run() { lab.droid.Droid.guard("input device listener", new Runnable() { public void run() {
                if (what == 0) e.getKey().onInputDeviceAdded(id); else if (what == 1) e.getKey().onInputDeviceRemoved(id); else e.getKey().onInputDeviceChanged(id);
            }}); } };
            if (e.getValue() != null) e.getValue().post(r); else r.run();
        }
    }
}
