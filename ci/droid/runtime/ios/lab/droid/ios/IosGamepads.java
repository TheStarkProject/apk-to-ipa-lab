package lab.droid.ios;

import android.view.KeyEvent;
import android.view.MotionEvent;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import lab.droid.Droid;
import lab.droid.Gamepads;
import org.robovm.apple.foundation.NSNotification;
import org.robovm.apple.foundation.NSNotificationCenter;
import org.robovm.apple.foundation.NSObject;
import org.robovm.apple.foundation.NSOperationQueue;
import org.robovm.apple.gamecontroller.*;
import org.robovm.objc.block.VoidBlock1;
import org.robovm.objc.block.VoidBlock2;

/** Apple's GameController (Xbox, PlayStation, MFi and Switch Pro controllers) to lab.droid.Gamepads. */
final class IosGamepads {
    private IosGamepads() {}
    private static final Map<Long, Integer> sIds = new HashMap<Long, Integer>();
    private static final Map<Integer, Set<Integer>> sHeld = new HashMap<Integer, Set<Integer>>();
    private static int sNext = 10;   // after the touch screen (2) and the keyboard (-1)

    static void install() {
        try {
            NSNotificationCenter c = NSNotificationCenter.getDefaultCenter();
            c.addObserver(GCController.DidConnectNotification(), null, NSOperationQueue.getMainQueue(), new VoidBlock1<NSNotification>() {
                public void invoke(NSNotification n) { NSObject o = n.getObject(); if (o instanceof GCController) add((GCController) o); } });
            c.addObserver(GCController.DidDisconnectNotification(), null, NSOperationQueue.getMainQueue(), new VoidBlock1<NSNotification>() {
                public void invoke(NSNotification n) { NSObject o = n.getObject(); if (o instanceof GCController) remove((GCController) o); } });
            if (GCController.getControllers() != null) for (GCController g : GCController.getControllers()) add(g);
        } catch (Throwable t) { Droid.log("droid: game controllers unavailable: " + t); }
    }
    private static void add(GCController g) {
        final GCExtendedGamepad p = g.getExtendedGamepad();
        if (p == null) return;   // a Siri Remote or a micro gamepad: not a full controller
        final int id;
        synchronized (sIds) { if (sIds.containsKey(g.getHandle())) return; id = sNext++; sIds.put(g.getHandle(), id); sHeld.put(id, new HashSet<Integer>()); }
        int number = sIds.size();
        GCControllerPlayerIndex[] idx = { GCControllerPlayerIndex._1, GCControllerPlayerIndex._2, GCControllerPlayerIndex._3, GCControllerPlayerIndex._4 };
        try { if (number <= 4) g.setPlayerIndex(idx[number - 1]); } catch (Throwable t) { }
        boolean analog = p.getLeftTrigger() != null && p.getLeftTrigger().isAnalog();
        Gamepads.connected(id, g.getVendorName(), number, analog);
        p.setValueChangedHandler(new VoidBlock2<GCExtendedGamepad, GCControllerElement>() {
            public void invoke(GCExtendedGamepad gp, GCControllerElement e) { changed(id, gp); } });
    }
    private static void remove(GCController g) {
        Integer id; synchronized (sIds) { id = sIds.remove(g.getHandle()); if (id != null) sHeld.remove(id); }
        if (id != null) Gamepads.disconnected(id);
    }
    private static void changed(int id, GCExtendedGamepad p) {
        Set<Integer> held; synchronized (sIds) { held = sHeld.get(id); }
        if (held == null) return;
        Object[][] buttons = {
            { p.getButtonA(), KeyEvent.KEYCODE_BUTTON_A }, { p.getButtonB(), KeyEvent.KEYCODE_BUTTON_B }, { p.getButtonX(), KeyEvent.KEYCODE_BUTTON_X },
            { p.getButtonY(), KeyEvent.KEYCODE_BUTTON_Y }, { p.getLeftShoulder(), KeyEvent.KEYCODE_BUTTON_L1 }, { p.getRightShoulder(), KeyEvent.KEYCODE_BUTTON_R1 },
            { p.getLeftTrigger(), KeyEvent.KEYCODE_BUTTON_L2 }, { p.getRightTrigger(), KeyEvent.KEYCODE_BUTTON_R2 },
            { opt(p, 0), KeyEvent.KEYCODE_BUTTON_THUMBL }, { opt(p, 1), KeyEvent.KEYCODE_BUTTON_THUMBR },
            { opt(p, 2), KeyEvent.KEYCODE_BUTTON_START }, { opt(p, 3), KeyEvent.KEYCODE_BUTTON_SELECT }, { opt(p, 4), KeyEvent.KEYCODE_BUTTON_MODE } };
        for (Object[] b : buttons) {
            GCControllerButtonInput in = (GCControllerButtonInput) b[0]; int code = (Integer) b[1];
            if (in == null) continue;
            boolean now = in.isPressed();
            if (now != held.contains(code)) { if (now) held.add(code); else held.remove(code); Gamepads.button(id, code, now); }
        }
        float[] a = new float[48];
        a[MotionEvent.AXIS_X] = x(p.getLeftThumbstick()); a[MotionEvent.AXIS_Y] = -y(p.getLeftThumbstick());   // Android's y grows downwards
        a[MotionEvent.AXIS_Z] = x(p.getRightThumbstick()); a[MotionEvent.AXIS_RZ] = -y(p.getRightThumbstick());
        float lt = p.getLeftTrigger() == null ? 0 : p.getLeftTrigger().getValue(), rt = p.getRightTrigger() == null ? 0 : p.getRightTrigger().getValue();
        a[MotionEvent.AXIS_LTRIGGER] = a[MotionEvent.AXIS_BRAKE] = lt; a[MotionEvent.AXIS_RTRIGGER] = a[MotionEvent.AXIS_GAS] = rt;
        GCControllerDirectionPad d = p.getDpad();
        if (d != null) { a[MotionEvent.AXIS_HAT_X] = d.getLeft().isPressed() ? -1 : d.getRight().isPressed() ? 1 : 0; a[MotionEvent.AXIS_HAT_Y] = d.getUp().isPressed() ? -1 : d.getDown().isPressed() ? 1 : 0; }
        Gamepads.axes(id, a);
    }
    private static float x(GCControllerDirectionPad s) { return s == null ? 0 : s.getXAxis().getValue(); }
    private static float y(GCControllerDirectionPad s) { return s == null ? 0 : s.getYAxis().getValue(); }
    /** the buttons iOS 12.1-14 added: missing on older systems */
    private static GCControllerButtonInput opt(GCExtendedGamepad p, int which) {
        try {
            switch (which) { case 0: return p.getLeftThumbstickButton(); case 1: return p.getRightThumbstickButton(); case 2: return p.getButtonMenu(); case 3: return p.getButtonOptions(); default: return p.getButtonHome(); }
        } catch (Throwable t) { return null; }
    }
}
