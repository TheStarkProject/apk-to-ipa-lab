package android.icu.number;

public abstract class NumberFormatterSettings<T extends NumberFormatterSettings<?>> {
    final NumberFormatter.Spec spec;
    NumberFormatterSettings(NumberFormatter.Spec spec) { this.spec = spec; }
    abstract T make(NumberFormatter.Spec s);
    private NumberFormatter.Spec c() { return spec.copy(); }
    public T notation(Notation n) { NumberFormatter.Spec s = c(); s.notation = n; return make(s); }
    public T unit(android.icu.util.MeasureUnit u) { NumberFormatter.Spec s = c(); s.unit = u; return make(s); }
    public T perUnit(android.icu.util.MeasureUnit u) { NumberFormatter.Spec s = c(); s.perUnit = u; return make(s); }
    public T precision(Precision p) { NumberFormatter.Spec s = c(); s.precision = p; return make(s); }
    public T roundingMode(java.math.RoundingMode m) { NumberFormatter.Spec s = c(); if (m != null) s.rounding = m; return make(s); }
    public T grouping(NumberFormatter.GroupingStrategy g) { NumberFormatter.Spec s = c(); if (g != null) s.grouping = g; return make(s); }
    public T integerWidth(IntegerWidth w) { NumberFormatter.Spec s = c(); if (w != null) s.minInt = w.min; return make(s); }
    public T symbols(android.icu.text.DecimalFormatSymbols d) { return make(c()); }
    public T unitWidth(NumberFormatter.UnitWidth w) { NumberFormatter.Spec s = c(); if (w != null) s.width = w; return make(s); }
    public T sign(NumberFormatter.SignDisplay d) { NumberFormatter.Spec s = c(); if (d != null) s.sign = d; return make(s); }
    public T decimal(NumberFormatter.DecimalSeparatorDisplay d) { NumberFormatter.Spec s = c(); if (d != null) s.decimal = d; return make(s); }
    public T usage(String u) { NumberFormatter.Spec s = c(); s.usage = u; return make(s); }   // kept, no unit conversion by region
    @Override public int hashCode() { return spec.hashCode(); }
    @Override public boolean equals(Object o) { return o instanceof NumberFormatterSettings && o.getClass() == getClass() && ((NumberFormatterSettings<?>) o).spec.equals(spec); }
}
