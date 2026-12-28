package android.text.method;

public abstract class MetaKeyKeyListener {
    public static final int META_SHIFT_ON = 1, META_ALT_ON = 2, META_SYM_ON = 4, META_CAP_LOCKED = 0x100, META_ALT_LOCKED = 0x200, META_SYM_LOCKED = 0x400;
    public static void resetMetaState(android.text.Spannable text) {}
    public static int getMetaState(CharSequence text) { return 0; }
    public static int getMetaState(CharSequence text, int meta) { return 0; }
    public static long resetLockedMeta(long state) { return state; }
}
