package android.icu.number;

public class IntegerWidth {
    final int min, max;
    IntegerWidth(int min, int max) { this.min = min; this.max = max; }
    public static IntegerWidth zeroFillTo(int n) { return new IntegerWidth(n, -1); }
    public IntegerWidth truncateAt(int n) { return new IntegerWidth(min, n); }
}
