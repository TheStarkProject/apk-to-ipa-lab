package android.icu.util;

public class TimeUnit extends MeasureUnit {
    TimeUnit(String type, String subtype, String s, String n, String one, String other) { super(type, subtype, s, n, one, other); }
    public static TimeUnit[] values() { return new TimeUnit[] { YEAR, MONTH, WEEK, DAY, HOUR, MINUTE, SECOND }; }
}
