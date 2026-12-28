package android.text.method;

import android.text.Editable;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;

public abstract class BaseKeyListener extends MetaKeyKeyListener implements KeyListener {
    public int getInputType() { return InputType.TYPE_CLASS_TEXT; }
    public boolean backspace(View view, Editable content, int keyCode, KeyEvent event) { return false; }
    public boolean forwardDelete(View view, Editable content, int keyCode, KeyEvent event) { return false; }
    public boolean onKeyDown(View view, Editable content, int keyCode, KeyEvent event) { return false; }
    public boolean onKeyUp(View view, Editable content, int keyCode, KeyEvent event) { return false; }
    public boolean onKeyOther(View view, Editable content, KeyEvent event) { return false; }
    public void clearMetaKeyState(View view, Editable content, int states) {}
}
