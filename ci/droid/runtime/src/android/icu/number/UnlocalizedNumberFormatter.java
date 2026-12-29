package android.icu.number;

public class UnlocalizedNumberFormatter extends NumberFormatterSettings<UnlocalizedNumberFormatter> {
    UnlocalizedNumberFormatter(NumberFormatter.Spec s) { super(s); }
    @Override UnlocalizedNumberFormatter make(NumberFormatter.Spec s) { return new UnlocalizedNumberFormatter(s); }
    public LocalizedNumberFormatter locale(java.util.Locale l) { NumberFormatter.Spec s = spec.copy(); s.locale = l; return new LocalizedNumberFormatter(s); }
    public LocalizedNumberFormatter locale(android.icu.util.ULocale l) { return locale(l == null ? java.util.Locale.getDefault() : l.toLocale()); }
}
