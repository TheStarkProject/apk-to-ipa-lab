package android.text.method;

import android.text.InputType;

/** React Native's text input asks QwertyKeyListener.getInstanceForFullKeyboard() in a static field (AwakeOnLAN, Dec 28). */
public class TextKeyListener extends BaseKeyListener {
    public enum Capitalize { NONE, SENTENCES, WORDS, CHARACTERS }
    private final Capitalize mCap; private final boolean mAuto;
    public TextKeyListener(Capitalize cap, boolean autotext) { mCap = cap; mAuto = autotext; }
    public static TextKeyListener getInstance() { return new TextKeyListener(Capitalize.NONE, false); }
    public static TextKeyListener getInstance(boolean autotext, Capitalize cap) { return new TextKeyListener(cap, autotext); }
    public static boolean shouldCap(Capitalize cap, CharSequence cs, int off) { return false; }
    public static void clear(android.text.Editable e) {}
    public int getInputType() {
        int t = InputType.TYPE_CLASS_TEXT;
        if (mCap == Capitalize.SENTENCES) t |= InputType.TYPE_TEXT_FLAG_CAP_SENTENCES;
        else if (mCap == Capitalize.WORDS) t |= InputType.TYPE_TEXT_FLAG_CAP_WORDS;
        else if (mCap == Capitalize.CHARACTERS) t |= InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS;
        if (mAuto) t |= InputType.TYPE_TEXT_FLAG_AUTO_CORRECT;
        return t;
    }
}
