package android.icu.number;

import java.util.Locale;

/** ICU's fluent number formatting (Android 11+): precision, sign, grouping and units, in Java (no ICU data). */
public final class NumberFormatter {
    NumberFormatter() {}
    public static UnlocalizedNumberFormatter with() { return new UnlocalizedNumberFormatter(new Spec()); }
    public static LocalizedNumberFormatter withLocale(Locale l) { Spec s = new Spec(); s.locale = l; return new LocalizedNumberFormatter(s); }
    public static LocalizedNumberFormatter withLocale(android.icu.util.ULocale l) { return withLocale(l == null ? Locale.getDefault() : l.toLocale()); }
    public enum UnitWidth { NARROW, SHORT, FULL_NAME, ISO_CODE, FORMAL, VARIANT, HIDDEN }
    public enum SignDisplay { AUTO, ALWAYS, NEVER, ACCOUNTING, ACCOUNTING_ALWAYS, EXCEPT_ZERO, ACCOUNTING_EXCEPT_ZERO, NEGATIVE, ACCOUNTING_NEGATIVE }
    public enum GroupingStrategy { OFF, MIN2, AUTO, ON_ALIGNED, THOUSANDS }
    public enum DecimalSeparatorDisplay { AUTO, ALWAYS }
    public enum TrailingZeroDisplay { AUTO, HIDE_IF_WHOLE }
    public enum RoundingPriority { RELAXED, STRICT }

    /** Every setting of a formatter; formatters copy it on each change, as ICU's are immutable. */
    static final class Spec implements Cloneable {
        Locale locale; android.icu.util.MeasureUnit unit, perUnit; Precision precision; java.math.RoundingMode rounding = java.math.RoundingMode.HALF_EVEN;
        GroupingStrategy grouping = GroupingStrategy.AUTO; UnitWidth width = UnitWidth.SHORT; SignDisplay sign = SignDisplay.AUTO;
        DecimalSeparatorDisplay decimal = DecimalSeparatorDisplay.AUTO; Notation notation; int minInt = 1; String usage;
        Spec copy() { try { return (Spec) clone(); } catch (CloneNotSupportedException e) { throw new AssertionError(e); } }
        @Override public int hashCode() { return java.util.Arrays.hashCode(new Object[] { locale, unit, perUnit, precision, rounding, grouping, width, sign, decimal, notation, minInt, usage }); }
        @Override public boolean equals(Object o) { return o instanceof Spec && o.hashCode() == hashCode(); }
    }

    static FormattedNumber format(Spec s, Number n) {
        Locale l = s.locale != null ? s.locale : Locale.getDefault();
        java.math.BigDecimal v = n instanceof java.math.BigDecimal ? (java.math.BigDecimal) n
            : n instanceof java.math.BigInteger ? new java.math.BigDecimal((java.math.BigInteger) n)
            : (n instanceof Double || n instanceof Float) ? (Double.isNaN(n.doubleValue()) || Double.isInfinite(n.doubleValue()) ? null : new java.math.BigDecimal(n.toString()))
            : java.math.BigDecimal.valueOf(n.longValue());
        android.icu.util.MeasureUnit u = s.unit;
        boolean percent = u != null && "percent".equals(u.getSubtype()), permille = u != null && "permille".equals(u.getSubtype());
        String body, suffix = "";
        if (v != null && s.notation != null && s.notation.kind.startsWith("compact") && v.abs().compareTo(java.math.BigDecimal.valueOf(1000)) >= 0) {
            // ICU's English compact forms: 1.2K / 1.2 thousand; two significant digits unless a precision is set
            String[][] names = { { "K", " thousand" }, { "M", " million" }, { "B", " billion" }, { "T", " trillion" } };
            int k = 0; java.math.BigDecimal t = v;
            while (k < 3 && t.abs().compareTo(java.math.BigDecimal.valueOf(1000000)) >= 0) { t = t.movePointLeft(3); k++; }
            v = t.movePointLeft(3); suffix = names[k][s.notation.kind.endsWith("long") ? 1 : 0];
            if (s.precision == null) { int lead = v.precision() - v.scale(); v = v.setScale(Math.max(0, 2 - lead), s.rounding).stripTrailingZeros(); if (v.scale() < 0) v = v.setScale(0); }
        } else if (v != null && s.notation instanceof ScientificNotation && v.signum() != 0) {
            int e = v.precision() - v.scale() - 1; if (s.notation.kind.equals("engineering")) e = (e >= 0 ? e / 3 : (e - 2) / 3) * 3;
            v = v.movePointLeft(e); suffix = "E" + e;
        }
        if (v == null) body = Double.isNaN(n.doubleValue()) ? "NaN" : "∞";
        else {
            Precision p = s.precision != null ? s.precision : (u != null ? Precision.maxFraction(6) : Precision.maxFraction(6));
            v = p.round(v, s.rounding);
            java.text.DecimalFormat f = (java.text.DecimalFormat) java.text.NumberFormat.getNumberInstance(l);
            f.setRoundingMode(s.rounding);
            p.apply(f, v);
            f.setMinimumIntegerDigits(Math.max(1, s.minInt));
            f.setGroupingUsed(s.grouping != GroupingStrategy.OFF && !(s.grouping == GroupingStrategy.MIN2 && v.abs().compareTo(java.math.BigDecimal.valueOf(10000)) < 0));
            f.setDecimalSeparatorAlwaysShown(s.decimal == DecimalSeparatorDisplay.ALWAYS);
            f.setPositivePrefix(""); f.setNegativePrefix("");
            body = f.format(v.abs()) + suffix;
        }
        int sg = v == null ? (n.doubleValue() < 0 ? -1 : 1) : v.signum();
        String sign = "";
        switch (s.sign) {
            case ALWAYS: case ACCOUNTING_ALWAYS: sign = sg < 0 ? "-" : "+"; break;
            case EXCEPT_ZERO: case ACCOUNTING_EXCEPT_ZERO: sign = sg < 0 ? "-" : sg > 0 ? "+" : ""; break;
            case NEVER: break;
            default: sign = sg < 0 ? "-" : "";
        }
        boolean acct = s.sign.name().startsWith("ACCOUNTING") && sg < 0;
        String num = acct ? "(" + body + ")" : sign + body;
        String out = num;
        if (u != null && !"currency".equals(u.getType())) {
            android.icu.util.MeasureUnit shown = s.perUnit != null ? perOf(u, s.perUnit) : u;
            int w = s.width == UnitWidth.NARROW ? 0 : s.width == UnitWidth.FULL_NAME ? 2 : 1;
            double d = n.doubleValue();
            if (s.width == UnitWidth.HIDDEN) out = num;
            else if (percent || permille) out = w == 2 ? num + " " + shown.label(2, d) : num + shown.label(w, d);
            else if ("temperature".equals(u.getType()) && w < 2 && s.perUnit == null) out = num + shown.label(w, d);
            else if (w == 0 && (shown.label(0, d).startsWith("′") || shown.label(0, d).startsWith("″"))) out = num + shown.label(0, d);
            else out = num + " " + shown.label(w, d);
        } else if (u != null) {
            java.text.NumberFormat cf = java.text.NumberFormat.getCurrencyInstance(l);
            try { cf.setCurrency(java.util.Currency.getInstance(u.getSubtype())); } catch (RuntimeException e) {}
            String c = cf.getCurrency().getSymbol(l);
            out = (sg < 0 ? sign : sign.equals("+") ? "+" : "") + c + body;
            if (acct) out = "(" + c + body + ")";
        }
        return new FormattedNumber(out, v, s.perUnit != null && u != null ? perOf(u, s.perUnit) : u);
    }
    private static android.icu.util.MeasureUnit perOf(android.icu.util.MeasureUnit a, android.icu.util.MeasureUnit b) {
        return android.icu.util.MeasureUnit.forIdentifier(a.getSubtype() + "-per-" + b.getSubtype());
    }
}
