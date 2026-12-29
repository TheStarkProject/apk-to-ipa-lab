package android.icu.number;

public class LocalizedNumberFormatter extends NumberFormatterSettings<LocalizedNumberFormatter> {
    LocalizedNumberFormatter(NumberFormatter.Spec s) { super(s); }
    @Override LocalizedNumberFormatter make(NumberFormatter.Spec s) { return new LocalizedNumberFormatter(s); }
    public FormattedNumber format(long n) { return NumberFormatter.format(spec, Long.valueOf(n)); }
    public FormattedNumber format(double n) { return NumberFormatter.format(spec, Double.valueOf(n)); }
    public FormattedNumber format(Number n) { return NumberFormatter.format(spec, n); }
    public FormattedNumber format(android.icu.util.Measure m) { NumberFormatter.Spec s = spec.copy(); s.unit = m.getUnit(); return NumberFormatter.format(s, m.getNumber()); }
    public java.text.Format toFormat() {
        final LocalizedNumberFormatter self = this;
        return new java.text.Format() {
            @Override public StringBuffer format(Object o, StringBuffer b, java.text.FieldPosition p) { return b.append(o instanceof android.icu.util.Measure ? self.format((android.icu.util.Measure) o) : self.format((Number) o)); }
            @Override public Object parseObject(String t, java.text.ParsePosition p) { return java.text.NumberFormat.getInstance(spec.locale != null ? spec.locale : java.util.Locale.getDefault()).parseObject(t, p); }
        };
    }
}
