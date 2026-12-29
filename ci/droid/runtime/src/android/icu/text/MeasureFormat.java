package android.icu.text;

import android.icu.util.Measure;
import android.icu.util.MeasureUnit;
import android.icu.util.ULocale;
import java.util.Locale;

/** ICU's unit formatting (Android 7+), with English unit names (android.icu.util.MeasureUnit). */
public class MeasureFormat extends java.text.Format {
    public enum FormatWidth { WIDE, SHORT, NARROW, NUMERIC }
    private final ULocale locale; private final FormatWidth width; private final NumberFormat nf;
    MeasureFormat(ULocale l, FormatWidth w, NumberFormat nf) { locale = l; width = w == null ? FormatWidth.SHORT : w; this.nf = nf != null ? nf : NumberFormat.getInstance(l.toLocale()); }
    public static MeasureFormat getInstance(ULocale l, FormatWidth w) { return new MeasureFormat(l, w, null); }
    public static MeasureFormat getInstance(Locale l, FormatWidth w) { return new MeasureFormat(ULocale.forLocale(l), w, null); }
    public static MeasureFormat getInstance(ULocale l, FormatWidth w, NumberFormat f) { return new MeasureFormat(l, w, f); }
    public static MeasureFormat getInstance(Locale l, FormatWidth w, NumberFormat f) { return new MeasureFormat(ULocale.forLocale(l), w, f); }
    public static MeasureFormat getCurrencyFormat(ULocale l) { return new MeasureFormat(l, FormatWidth.WIDE, NumberFormat.getCurrencyInstance(l.toLocale())); }
    public static MeasureFormat getCurrencyFormat(Locale l) { return getCurrencyFormat(ULocale.forLocale(l)); }
    public static MeasureFormat getCurrencyFormat() { return getCurrencyFormat(ULocale.getDefault()); }
    private int w() { return width == FormatWidth.NARROW ? 0 : width == FormatWidth.WIDE ? 2 : 1; }
    private String one(Measure m, MeasureUnit per) {
        android.icu.number.LocalizedNumberFormatter f = android.icu.number.NumberFormatter.withLocale(locale).unit(m.getUnit()).perUnit(per)
            .unitWidth(width == FormatWidth.NARROW ? android.icu.number.NumberFormatter.UnitWidth.NARROW : width == FormatWidth.WIDE ? android.icu.number.NumberFormatter.UnitWidth.FULL_NAME : android.icu.number.NumberFormatter.UnitWidth.SHORT)
            .precision(android.icu.number.Precision.minMaxFraction(nf.getMinimumFractionDigits(), nf.getMaximumFractionDigits()));
        return f.format(m.getNumber()).toString();
    }
    @Override public StringBuffer format(Object o, StringBuffer b, java.text.FieldPosition p) {
        if (o instanceof Measure[]) return b.append(formatMeasures((Measure[]) o));
        if (o instanceof Measure) return b.append(one((Measure) o, null));
        throw new IllegalArgumentException("not a Measure: " + o);
    }
    public final String formatMeasures(Measure... ms) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < ms.length; i++) { if (i > 0) b.append(width == FormatWidth.WIDE ? (i == ms.length - 1 ? (ms.length > 2 ? ", and " : " and ") : ", ") : width == FormatWidth.NARROW ? " " : ", "); b.append(one(ms[i], null)); }
        return b.toString();
    }
    public StringBuilder formatMeasures(StringBuilder b, java.text.FieldPosition p, Measure... ms) { return b.append(formatMeasures(ms)); }
    public StringBuilder formatMeasurePerUnit(Measure m, MeasureUnit per, StringBuilder b, java.text.FieldPosition p) { return b.append(one(m, per)); }
    public String getUnitDisplayName(MeasureUnit u) { return u.label(w(), 2); }
    public FormatWidth getWidth() { return width; }
    public final ULocale getLocale() { return locale; }
    public NumberFormat getNumberFormat() { return nf; }
    @Override public Measure parseObject(String s, java.text.ParsePosition p) { return null; }
    @Override public final boolean equals(Object o) { return o instanceof MeasureFormat && ((MeasureFormat) o).width == width && ((MeasureFormat) o).locale.equals(locale); }
    @Override public final int hashCode() { return width.hashCode() * 31 + locale.hashCode(); }
}
