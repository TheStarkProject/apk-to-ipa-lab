package android.icu.number;

public class Notation {
    final String kind;
    Notation(String kind) { this.kind = kind; }
    public static ScientificNotation scientific() { return new ScientificNotation("scientific"); }
    public static ScientificNotation engineering() { return new ScientificNotation("engineering"); }
    public static CompactNotation compactShort() { return new CompactNotation("compact-short"); }
    public static CompactNotation compactLong() { return new CompactNotation("compact-long"); }
    public static SimpleNotation simple() { return new SimpleNotation(); }
}
