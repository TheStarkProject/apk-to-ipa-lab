package lab.droid;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.*;

/**
 * The DOS code pages that Android has (through ICU) and the iPhone's Java library lacks: IBM437 and IBM850. SMB libraries
 * name one of them as the old servers' "OEM" encoding (jcifs in Material Files: "The default OEM encoding Cp850 does not
 * appear to be supported", Dec 29). Charset.forName finds them in its own cache, filled when the runtime starts.
 */
public final class OemCharsets {
    private static final String T437 = "\u00c7\u00fc\u00e9\u00e2\u00e4\u00e0\u00e5\u00e7\u00ea\u00eb\u00e8\u00ef\u00ee\u00ec\u00c4\u00c5\u00c9\u00e6\u00c6\u00f4\u00f6\u00f2\u00fb\u00f9\u00ff\u00d6\u00dc\u00a2\u00a3\u00a5\u20a7\u0192\u00e1\u00ed\u00f3\u00fa\u00f1\u00d1\u00aa\u00ba\u00bf\u2310\u00ac\u00bd\u00bc\u00a1\u00ab\u00bb\u2591\u2592\u2593\u2502\u2524\u2561\u2562\u2556\u2555\u2563\u2551\u2557\u255d\u255c\u255b\u2510\u2514\u2534\u252c\u251c\u2500\u253c\u255e\u255f\u255a\u2554\u2569\u2566\u2560\u2550\u256c\u2567\u2568\u2564\u2565\u2559\u2558\u2552\u2553\u256b\u256a\u2518\u250c\u2588\u2584\u258c\u2590\u2580\u03b1\u00df\u0393\u03c0\u03a3\u03c3\u00b5\u03c4\u03a6\u0398\u03a9\u03b4\u221e\u03c6\u03b5\u2229\u2261\u00b1\u2265\u2264\u2320\u2321\u00f7\u2248\u00b0\u2219\u00b7\u221a\u207f\u00b2\u25a0\u00a0";
    private static final String T850 = "\u00c7\u00fc\u00e9\u00e2\u00e4\u00e0\u00e5\u00e7\u00ea\u00eb\u00e8\u00ef\u00ee\u00ec\u00c4\u00c5\u00c9\u00e6\u00c6\u00f4\u00f6\u00f2\u00fb\u00f9\u00ff\u00d6\u00dc\u00f8\u00a3\u00d8\u00d7\u0192\u00e1\u00ed\u00f3\u00fa\u00f1\u00d1\u00aa\u00ba\u00bf\u00ae\u00ac\u00bd\u00bc\u00a1\u00ab\u00bb\u2591\u2592\u2593\u2502\u2524\u00c1\u00c2\u00c0\u00a9\u2563\u2551\u2557\u255d\u00a2\u00a5\u2510\u2514\u2534\u252c\u251c\u2500\u253c\u00e3\u00c3\u255a\u2554\u2569\u2566\u2560\u2550\u256c\u00a4\u00f0\u00d0\u00ca\u00cb\u00c8\u0131\u00cd\u00ce\u00cf\u2518\u250c\u2588\u2584\u00a6\u00cc\u2580\u00d3\u00df\u00d4\u00d2\u00f5\u00d5\u00b5\u00fe\u00de\u00da\u00db\u00d9\u00fd\u00dd\u00af\u00b4\u00ad\u00b1\u2017\u00be\u00b6\u00a7\u00f7\u00b8\u00b0\u00a8\u00b7\u00b9\u00b3\u00b2\u25a0\u00a0";
    static final Charset IBM437 = new SingleByte("IBM437", new String[] { "cp437", "Cp437", "ibm437", "437", "csPC8CodePage437", "windows-437" }, T437);
    static final Charset IBM850 = new SingleByte("IBM850", new String[] { "cp850", "Cp850", "ibm850", "850", "csPC850Multilingual" }, T850);

    /** puts both into Charset's own cache under each of their names (cheap: two maps entries per name) */
    @SuppressWarnings("unchecked") static void install() {
        try {
            java.lang.reflect.Field f = Charset.class.getDeclaredField("CACHED_CHARSETS"); f.setAccessible(true);
            java.util.Map<String, Charset> m = (java.util.Map<String, Charset>) f.get(null);
            synchronized (m) { for (Charset c : new Charset[] { IBM437, IBM850 }) { m.put(c.name(), c); for (String a : c.aliases()) m.put(a, c); } }
        } catch (Throwable t) { /* the bench's JDK has them already */ }
    }

    static final class SingleByte extends Charset {
        final char[] hi; final java.util.Map<Character, Byte> back = new java.util.HashMap<Character, Byte>();
        SingleByte(String name, String[] aliases, String table) {
            super(name, aliases); hi = table.toCharArray();
            for (int i = 0; i < hi.length; i++) back.put(hi[i], (byte) (128 + i));
        }
        @Override public boolean contains(Charset cs) { return cs == this || "US-ASCII".equals(cs.name()); }
        @Override public CharsetDecoder newDecoder() {
            return new CharsetDecoder(this, 1f, 1f) {
                @Override protected CoderResult decodeLoop(ByteBuffer in, CharBuffer out) {
                    while (in.hasRemaining()) {
                        if (!out.hasRemaining()) return CoderResult.OVERFLOW;
                        int b = in.get() & 0xff; out.put(b < 128 ? (char) b : hi[b - 128]);
                    }
                    return CoderResult.UNDERFLOW;
                }
            };
        }
        @Override public CharsetEncoder newEncoder() {
            return new CharsetEncoder(this, 1f, 1f) {
                @Override protected CoderResult encodeLoop(CharBuffer in, ByteBuffer out) {
                    while (in.hasRemaining()) {
                        char c = in.get(); Byte b = c < 128 ? Byte.valueOf((byte) c) : back.get(c);
                        if (b == null) { in.position(in.position() - 1); return CoderResult.unmappableForLength(1); }
                        if (!out.hasRemaining()) { in.position(in.position() - 1); return CoderResult.OVERFLOW; }
                        out.put(b);
                    }
                    return CoderResult.UNDERFLOW;
                }
                @Override public boolean canEncode(char c) { return c < 128 || back.containsKey(c); }
            };
        }
    }
}
