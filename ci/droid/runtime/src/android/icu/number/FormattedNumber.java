package android.icu.number;

public class FormattedNumber implements CharSequence {
    private final String s; private final java.math.BigDecimal v; private final android.icu.util.MeasureUnit u;
    FormattedNumber(String s, java.math.BigDecimal v, android.icu.util.MeasureUnit u) { this.s = s; this.v = v; this.u = u; }
    @Override public String toString() { return s; }
    public int length() { return s.length(); }
    public char charAt(int i) { return s.charAt(i); }
    public CharSequence subSequence(int a, int b) { return s.subSequence(a, b); }
    public <A extends Appendable> A appendTo(A a) { try { a.append(s); } catch (java.io.IOException e) { throw new RuntimeException(e); } return a; }
    public java.text.AttributedCharacterIterator toCharacterIterator() { return new java.text.AttributedString(s).getIterator(); }
    public java.math.BigDecimal toBigDecimal() { return v; }
    public android.icu.util.MeasureUnit getOutputUnit() { return u; }
}
