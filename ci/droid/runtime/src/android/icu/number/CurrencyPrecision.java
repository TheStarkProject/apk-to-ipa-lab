package android.icu.number;

public class CurrencyPrecision extends Precision {
    CurrencyPrecision() {}
    public Precision withCurrency(android.icu.util.Currency c) { return Precision.minMaxFraction(c.getDefaultFractionDigits(), c.getDefaultFractionDigits()); }
}
