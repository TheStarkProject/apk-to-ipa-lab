package android.icu.number;

import java.math.BigDecimal;
import java.math.RoundingMode;

public abstract class Precision {
    int minF = -1, maxF = -1, minS = -1, maxS = -1; BigDecimal inc; boolean hideWholeZeros;
    Precision() {}
    static final class Impl extends FractionPrecision {}
    private static Impl p(int a, int b, int c, int d) { Impl i = new Impl(); i.minF = a; i.maxF = b; i.minS = c; i.maxS = d; return i; }
    public static Precision unlimited() { return p(0, 340, -1, -1); }
    public static FractionPrecision integer() { return p(0, 0, -1, -1); }
    public static FractionPrecision fixedFraction(int n) { return p(n, n, -1, -1); }
    public static FractionPrecision minFraction(int n) { return p(n, 340, -1, -1); }
    public static FractionPrecision maxFraction(int n) { return p(0, n, -1, -1); }
    public static FractionPrecision minMaxFraction(int a, int b) { return p(a, b, -1, -1); }
    public static Precision fixedSignificantDigits(int n) { return p(-1, -1, n, n); }
    public static Precision minSignificantDigits(int n) { return p(-1, -1, n, 999); }
    public static Precision maxSignificantDigits(int n) { return p(-1, -1, 1, n); }
    public static Precision minMaxSignificantDigits(int a, int b) { return p(-1, -1, a, b); }
    public static Precision increment(BigDecimal i) { Impl x = p(0, Math.max(0, i.scale()), -1, -1); x.inc = i; return x; }
    public static CurrencyPrecision currency(android.icu.util.Currency.CurrencyUsage u) { CurrencyPrecision c = new CurrencyPrecision(); c.minF = 2; c.maxF = 2; return c; }
    public Precision trailingZeroDisplay(NumberFormatter.TrailingZeroDisplay d) { Impl i = p(minF, maxF, minS, maxS); i.inc = inc; i.hideWholeZeros = d == NumberFormatter.TrailingZeroDisplay.HIDE_IF_WHOLE; return i; }
    BigDecimal round(BigDecimal v, RoundingMode m) {
        if (inc != null && inc.signum() != 0) return v.divide(inc, 0, m).multiply(inc);
        if (maxS > 0) { int lead = v.signum() == 0 ? 1 : v.precision() - v.scale(); v = v.setScale(Math.max(-30, maxS - lead), m); }
        if (maxF >= 0 && maxF < 340 && v.scale() > maxF) v = v.setScale(maxF, m);
        return v;
    }
    void apply(java.text.DecimalFormat f, BigDecimal v) {
        if (minS > 0) {
            int lead = v.signum() == 0 ? 1 : v.precision() - v.scale();   // digits before the point (0 or less below 1)
            f.setMaximumFractionDigits(Math.max(0, Math.max(v.scale(), minS - lead))); f.setMinimumFractionDigits(Math.max(0, Math.min(minS - lead, 340)));
        } else { f.setMaximumFractionDigits(maxF < 0 ? 6 : maxF); f.setMinimumFractionDigits(Math.max(0, minF)); }
        if (hideWholeZeros && v.stripTrailingZeros().scale() <= 0) f.setMinimumFractionDigits(0);
    }
    @Override public int hashCode() { return java.util.Arrays.hashCode(new Object[] { minF, maxF, minS, maxS, inc, hideWholeZeros }); }
    @Override public boolean equals(Object o) { return o instanceof Precision && o.hashCode() == hashCode(); }
}
