package android.icu.util;

public class Measure {
    private final Number n; private final MeasureUnit u;
    public Measure(Number n, MeasureUnit u) { if (n == null || u == null) throw new NullPointerException(); this.n = n; this.u = u; }
    public Number getNumber() { return n; }
    public MeasureUnit getUnit() { return u; }
    @Override public boolean equals(Object o) { return o instanceof Measure && ((Measure) o).n.equals(n) && ((Measure) o).u.equals(u); }
    @Override public int hashCode() { return 31 * n.hashCode() + u.hashCode(); }
    @Override public String toString() { return n + " " + u; }
}
