package android.view;

/** The kinds of View.performHapticFeedback (lab.droid.Haptics plays each as iPhone's matching tap). */
public class HapticFeedbackConstants {
    public static final int NO_HAPTICS = -1, LONG_PRESS = 0, VIRTUAL_KEY = 1, KEYBOARD_TAP = 3, KEYBOARD_PRESS = 3, CLOCK_TICK = 4, CONTEXT_CLICK = 6,
        KEYBOARD_RELEASE = 7, VIRTUAL_KEY_RELEASE = 8, TEXT_HANDLE_MOVE = 9, GESTURE_START = 12, GESTURE_END = 13, CONFIRM = 16, REJECT = 17,
        TOGGLE_ON = 21, TOGGLE_OFF = 22, GESTURE_THRESHOLD_ACTIVATE = 23, GESTURE_THRESHOLD_DEACTIVATE = 24, DRAG_START = 25, SEGMENT_TICK = 26,
        SEGMENT_FREQUENT_TICK = 27, FLAG_IGNORE_VIEW_SETTING = 1, FLAG_IGNORE_GLOBAL_SETTING = 2;
    private HapticFeedbackConstants() {}
}
