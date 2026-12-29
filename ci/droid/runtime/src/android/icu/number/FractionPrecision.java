package android.icu.number;

public abstract class FractionPrecision extends Precision {
    FractionPrecision() {}
    public Precision withSignificantDigits(int min, int max, NumberFormatter.RoundingPriority r) { Precision p = withMaxDigits(max); p.minS = min; return p; }
    public Precision withMinDigits(int n) { Impl i = new Impl(); i.minF = minF; i.maxF = maxF; i.minS = n; i.maxS = 999; return i; }
    public Precision withMaxDigits(int n) { Impl i = new Impl(); i.minF = minF; i.maxF = maxF; i.minS = 1; i.maxS = n; return i; }
}
