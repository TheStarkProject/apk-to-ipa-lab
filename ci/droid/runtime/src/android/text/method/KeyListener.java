package android.text.method;

import android.text.Editable;
import android.view.KeyEvent;
import android.view.View;

/** Android's key handling for an editable text: this runtime types through the iPhone keyboard, so keys pass through. */
public interface KeyListener {
    int getInputType();
    default boolean onKeyDown(View view, Editable text, int keyCode, KeyEvent event) { return false; }
    default boolean onKeyUp(View view, Editable text, int keyCode, KeyEvent event) { return false; }
    default boolean onKeyOther(View view, Editable text, KeyEvent event) { return false; }
    default void clearMetaKeyState(View view, Editable content, int states) {}
}
