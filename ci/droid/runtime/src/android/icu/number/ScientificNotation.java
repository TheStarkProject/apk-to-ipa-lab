package android.icu.number;

public class ScientificNotation extends Notation {
    ScientificNotation(String k) { super(k); }
    public ScientificNotation withMinExponentDigits(int n) { return this; }
    public ScientificNotation withExponentSignDisplay(NumberFormatter.SignDisplay s) { return this; }
}
