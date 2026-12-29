package android.icu.util;

import java.util.*;

/** ICU's units (Android 7+), with English names and symbols for formatting (android.icu.number, MeasureFormat). */
public class MeasureUnit implements java.io.Serializable {
    public static final MeasureUnit ACRE = new MeasureUnit("area", "acre", "ac", "ac", "acre", "acres");
    public static final MeasureUnit ACRE_FOOT = new MeasureUnit("unit", "acre-foot", "acre foot", "acre foot", "acre foot", "acre foots");
    public static final MeasureUnit AMPERE = new MeasureUnit("electric", "ampere", "A", "A", "ampere", "amperes");
    public static final MeasureUnit ARC_MINUTE = new MeasureUnit("angle", "arc-minute", "arcmin", "′", "arcminute", "arcminutes");
    public static final MeasureUnit ARC_SECOND = new MeasureUnit("angle", "arc-second", "arcsec", "″", "arcsecond", "arcseconds");
    public static final MeasureUnit ASTRONOMICAL_UNIT = new MeasureUnit("unit", "astronomical-unit", "astronomical unit", "astronomical unit", "astronomical unit", "astronomical units");
    public static final MeasureUnit ATMOSPHERE = new MeasureUnit("pressure", "atmosphere", "atm", "atm", "atmosphere", "atmospheres");
    public static final MeasureUnit BIT = new MeasureUnit("digital", "bit", "bit", "bit", "bit", "bits");
    public static final MeasureUnit BUSHEL = new MeasureUnit("unit", "bushel", "bushel", "bushel", "bushel", "bushels");
    public static final MeasureUnit BYTE = new MeasureUnit("digital", "byte", "byte", "B", "byte", "bytes");
    public static final MeasureUnit CALORIE = new MeasureUnit("energy", "calorie", "cal", "cal", "calorie", "calories");
    public static final MeasureUnit CANDELA = new MeasureUnit("unit", "candela", "candela", "candela", "candela", "candelas");
    public static final MeasureUnit CARAT = new MeasureUnit("unit", "carat", "carat", "carat", "carat", "carats");
    public static final MeasureUnit CELSIUS = new MeasureUnit("temperature", "celsius", "°C", "°", "degree Celsius", "degrees Celsius");
    public static final MeasureUnit CENTILITER = new MeasureUnit("volume", "centiliter", "cL", "cL", "centiliter", "centiliters");
    public static final MeasureUnit CENTIMETER = new MeasureUnit("length", "centimeter", "cm", "cm", "centimeter", "centimeters");
    public static final MeasureUnit CENTURY = new MeasureUnit("duration", "century", "c", "c", "century", "centuries");
    public static final MeasureUnit CUBIC_CENTIMETER = new MeasureUnit("volume", "cubic-centimeter", "cm³", "cm³", "cubic centimeter", "cubic centimeters");
    public static final MeasureUnit CUBIC_FOOT = new MeasureUnit("unit", "cubic-foot", "cubic foot", "cubic foot", "cubic foot", "cubic foots");
    public static final MeasureUnit CUBIC_INCH = new MeasureUnit("unit", "cubic-inch", "cubic inch", "cubic inch", "cubic inch", "cubic inchs");
    public static final MeasureUnit CUBIC_KILOMETER = new MeasureUnit("unit", "cubic-kilometer", "cubic kilometer", "cubic kilometer", "cubic kilometer", "cubic kilometers");
    public static final MeasureUnit CUBIC_METER = new MeasureUnit("volume", "cubic-meter", "m³", "m³", "cubic meter", "cubic meters");
    public static final MeasureUnit CUBIC_MILE = new MeasureUnit("unit", "cubic-mile", "cubic mile", "cubic mile", "cubic mile", "cubic miles");
    public static final MeasureUnit CUBIC_YARD = new MeasureUnit("unit", "cubic-yard", "cubic yard", "cubic yard", "cubic yard", "cubic yards");
    public static final MeasureUnit CUP = new MeasureUnit("volume", "cup", "c", "c", "cup", "cups");
    public static final MeasureUnit CUP_METRIC = new MeasureUnit("unit", "cup-metric", "cup metric", "cup metric", "cup metric", "cup metrics");
    public static final TimeUnit DAY = new TimeUnit("duration", "day", "day", "d", "day", "days");
    public static final MeasureUnit DECADE = new MeasureUnit("duration", "decade", "dec", "dec", "decade", "decades");
    public static final MeasureUnit DECILITER = new MeasureUnit("volume", "deciliter", "dL", "dL", "deciliter", "deciliters");
    public static final MeasureUnit DECIMETER = new MeasureUnit("length", "decimeter", "dm", "dm", "decimeter", "decimeters");
    public static final MeasureUnit DEGREE = new MeasureUnit("angle", "degree", "deg", "°", "degree", "degrees");
    public static final MeasureUnit DOT = new MeasureUnit("unit", "dot", "dot", "dot", "dot", "dots");
    public static final MeasureUnit DOT_PER_CENTIMETER = new MeasureUnit("unit", "dot-per-centimeter", "dot per centimeter", "dot per centimeter", "dot per centimeter", "dot per centimeters");
    public static final MeasureUnit DOT_PER_INCH = new MeasureUnit("unit", "dot-per-inch", "dot per inch", "dot per inch", "dot per inch", "dot per inchs");
    public static final MeasureUnit EM = new MeasureUnit("unit", "em", "em", "em", "em", "ems");
    public static final MeasureUnit FAHRENHEIT = new MeasureUnit("temperature", "fahrenheit", "°F", "°", "degree Fahrenheit", "degrees Fahrenheit");
    public static final MeasureUnit FATHOM = new MeasureUnit("unit", "fathom", "fathom", "fathom", "fathom", "fathoms");
    public static final MeasureUnit FLUID_OUNCE = new MeasureUnit("volume", "fluid-ounce", "fl oz", "fl oz", "fluid ounce", "fluid ounces");
    public static final MeasureUnit FOODCALORIE = new MeasureUnit("energy", "foodcalorie", "Cal", "Cal", "Calorie", "Calories");
    public static final MeasureUnit FOOT = new MeasureUnit("length", "foot", "ft", "′", "foot", "feet");
    public static final MeasureUnit FURLONG = new MeasureUnit("unit", "furlong", "furlong", "furlong", "furlong", "furlongs");
    public static final MeasureUnit GALLON = new MeasureUnit("volume", "gallon", "gal", "gal", "gallon", "gallons");
    public static final MeasureUnit GALLON_IMPERIAL = new MeasureUnit("volume", "gallon-imperial", "gal Imp.", "gal Imp.", "Imp. gallon", "Imp. gallons");
    public static final MeasureUnit GENERIC_TEMPERATURE = new MeasureUnit("temperature", "generic", "°", "°", "degree", "degrees");
    public static final MeasureUnit GIGABIT = new MeasureUnit("digital", "gigabit", "Gb", "Gb", "gigabit", "gigabits");
    public static final MeasureUnit GIGABYTE = new MeasureUnit("digital", "gigabyte", "GB", "GB", "gigabyte", "gigabytes");
    public static final MeasureUnit GIGAHERTZ = new MeasureUnit("frequency", "gigahertz", "GHz", "GHz", "gigahertz", "gigahertz");
    public static final MeasureUnit GIGAWATT = new MeasureUnit("power", "gigawatt", "GW", "GW", "gigawatt", "gigawatts");
    public static final MeasureUnit GRAM = new MeasureUnit("mass", "gram", "g", "g", "gram", "grams");
    public static final MeasureUnit G_FORCE = new MeasureUnit("acceleration", "g-force", "G", "G", "g-force", "g-force");
    public static final MeasureUnit HECTARE = new MeasureUnit("area", "hectare", "ha", "ha", "hectare", "hectares");
    public static final MeasureUnit HECTOLITER = new MeasureUnit("volume", "hectoliter", "hL", "hL", "hectoliter", "hectoliters");
    public static final MeasureUnit HECTOPASCAL = new MeasureUnit("pressure", "hectopascal", "hPa", "hPa", "hectopascal", "hectopascals");
    public static final MeasureUnit HERTZ = new MeasureUnit("frequency", "hertz", "Hz", "Hz", "hertz", "hertz");
    public static final MeasureUnit HORSEPOWER = new MeasureUnit("power", "horsepower", "hp", "hp", "horsepower", "horsepower");
    public static final TimeUnit HOUR = new TimeUnit("duration", "hour", "hr", "h", "hour", "hours");
    public static final MeasureUnit INCH = new MeasureUnit("length", "inch", "in", "″", "inch", "inches");
    public static final MeasureUnit INCH_HG = new MeasureUnit("pressure", "inch-ofhg", "inHg", "″Hg", "inch of mercury", "inches of mercury");
    public static final MeasureUnit ITEM = new MeasureUnit("unit", "item", "item", "item", "item", "items");
    public static final MeasureUnit JOULE = new MeasureUnit("energy", "joule", "J", "J", "joule", "joules");
    public static final MeasureUnit KARAT = new MeasureUnit("unit", "karat", "karat", "karat", "karat", "karats");
    public static final MeasureUnit KELVIN = new MeasureUnit("temperature", "kelvin", "K", "K", "kelvin", "kelvins");
    public static final MeasureUnit KILOBIT = new MeasureUnit("digital", "kilobit", "kb", "kb", "kilobit", "kilobits");
    public static final MeasureUnit KILOBYTE = new MeasureUnit("digital", "kilobyte", "kB", "kB", "kilobyte", "kilobytes");
    public static final MeasureUnit KILOCALORIE = new MeasureUnit("energy", "kilocalorie", "kcal", "kcal", "kilocalorie", "kilocalories");
    public static final MeasureUnit KILOGRAM = new MeasureUnit("mass", "kilogram", "kg", "kg", "kilogram", "kilograms");
    public static final MeasureUnit KILOHERTZ = new MeasureUnit("frequency", "kilohertz", "kHz", "kHz", "kilohertz", "kilohertz");
    public static final MeasureUnit KILOJOULE = new MeasureUnit("energy", "kilojoule", "kJ", "kJ", "kilojoule", "kilojoules");
    public static final MeasureUnit KILOMETER = new MeasureUnit("length", "kilometer", "km", "km", "kilometer", "kilometers");
    public static final MeasureUnit KILOMETER_PER_HOUR = new MeasureUnit("speed", "kilometer-per-hour", "km/h", "km/h", "kilometer per hour", "kilometers per hour");
    public static final MeasureUnit KILOWATT = new MeasureUnit("power", "kilowatt", "kW", "kW", "kilowatt", "kilowatts");
    public static final MeasureUnit KILOWATT_HOUR = new MeasureUnit("energy", "kilowatt-hour", "kWh", "kWh", "kilowatt-hour", "kilowatt-hours");
    public static final MeasureUnit KILOWATT_HOUR_PER_100_KILOMETER = new MeasureUnit("unit", "kilowatt-hour-per-100-kilometer", "kilowatt hour per 100 kilometer", "kilowatt hour per 100 kilometer", "kilowatt hour per 100 kilometer", "kilowatt hour per 100 kilometers");
    public static final MeasureUnit KNOT = new MeasureUnit("speed", "knot", "kn", "kn", "knot", "knots");
    public static final MeasureUnit LIGHT_YEAR = new MeasureUnit("length", "light-year", "ly", "ly", "light year", "light years");
    public static final MeasureUnit LITER = new MeasureUnit("volume", "liter", "L", "L", "liter", "liters");
    public static final MeasureUnit LITER_PER_100KILOMETERS = new MeasureUnit("consumption", "liter-per-100-kilometer", "L/100km", "L/100km", "liter per 100 kilometers", "liters per 100 kilometers");
    public static final MeasureUnit LITER_PER_KILOMETER = new MeasureUnit("unit", "liter-per-kilometer", "liter per kilometer", "liter per kilometer", "liter per kilometer", "liter per kilometers");
    public static final MeasureUnit LUMEN = new MeasureUnit("unit", "lumen", "lumen", "lumen", "lumen", "lumens");
    public static final MeasureUnit LUX = new MeasureUnit("light", "lux", "lx", "lx", "lux", "lux");
    public static final MeasureUnit MEGABIT = new MeasureUnit("digital", "megabit", "Mb", "Mb", "megabit", "megabits");
    public static final MeasureUnit MEGABYTE = new MeasureUnit("digital", "megabyte", "MB", "MB", "megabyte", "megabytes");
    public static final MeasureUnit MEGAHERTZ = new MeasureUnit("frequency", "megahertz", "MHz", "MHz", "megahertz", "megahertz");
    public static final MeasureUnit MEGALITER = new MeasureUnit("volume", "megaliter", "ML", "ML", "megaliter", "megaliters");
    public static final MeasureUnit MEGAPIXEL = new MeasureUnit("unit", "megapixel", "megapixel", "megapixel", "megapixel", "megapixels");
    public static final MeasureUnit MEGAWATT = new MeasureUnit("power", "megawatt", "MW", "MW", "megawatt", "megawatts");
    public static final MeasureUnit METER = new MeasureUnit("length", "meter", "m", "m", "meter", "meters");
    public static final MeasureUnit METER_PER_SECOND = new MeasureUnit("speed", "meter-per-second", "m/s", "m/s", "meter per second", "meters per second");
    public static final MeasureUnit METER_PER_SECOND_SQUARED = new MeasureUnit("acceleration", "meter-per-square-second", "m/s²", "m/s²", "meter per second squared", "meters per second squared");
    public static final MeasureUnit METRIC_TON = new MeasureUnit("mass", "tonne", "t", "t", "metric ton", "metric tons");
    public static final MeasureUnit MICROGRAM = new MeasureUnit("mass", "microgram", "μg", "μg", "microgram", "micrograms");
    public static final MeasureUnit MICROMETER = new MeasureUnit("length", "micrometer", "μm", "μm", "micrometer", "micrometers");
    public static final MeasureUnit MICROSECOND = new MeasureUnit("duration", "microsecond", "μs", "μs", "microsecond", "microseconds");
    public static final MeasureUnit MILE = new MeasureUnit("length", "mile", "mi", "mi", "mile", "miles");
    public static final MeasureUnit MILE_PER_GALLON = new MeasureUnit("consumption", "mile-per-gallon", "mpg", "mpg", "mile per gallon", "miles per gallon");
    public static final MeasureUnit MILE_PER_GALLON_IMPERIAL = new MeasureUnit("unit", "mile-per-gallon-imperial", "mile per gallon imperial", "mile per gallon imperial", "mile per gallon imperial", "mile per gallon imperials");
    public static final MeasureUnit MILE_PER_HOUR = new MeasureUnit("speed", "mile-per-hour", "mph", "mph", "mile per hour", "miles per hour");
    public static final MeasureUnit MILE_SCANDINAVIAN = new MeasureUnit("unit", "mile-scandinavian", "mile scandinavian", "mile scandinavian", "mile scandinavian", "mile scandinavians");
    public static final MeasureUnit MILLIAMPERE = new MeasureUnit("electric", "milliampere", "mA", "mA", "milliampere", "milliamperes");
    public static final MeasureUnit MILLIBAR = new MeasureUnit("pressure", "millibar", "mbar", "mb", "millibar", "millibars");
    public static final MeasureUnit MILLIGRAM = new MeasureUnit("mass", "milligram", "mg", "mg", "milligram", "milligrams");
    public static final MeasureUnit MILLIGRAM_OFGLUCOSE_PER_DECILITER = new MeasureUnit("concentr", "milligram-ofglucose-per-deciliter", "mg/dL", "mg/dL", "milligram per deciliter", "milligrams per deciliter");
    public static final MeasureUnit MILLIGRAM_PER_DECILITER = new MeasureUnit("concentr", "milligram-ofglucose-per-deciliter", "mg/dL", "mg/dL", "milligram per deciliter", "milligrams per deciliter");
    public static final MeasureUnit MILLILITER = new MeasureUnit("volume", "milliliter", "mL", "mL", "milliliter", "milliliters");
    public static final MeasureUnit MILLIMETER = new MeasureUnit("length", "millimeter", "mm", "mm", "millimeter", "millimeters");
    public static final MeasureUnit MILLIMETER_OF_MERCURY = new MeasureUnit("pressure", "millimeter-ofhg", "mmHg", "mmHg", "millimeter of mercury", "millimeters of mercury");
    public static final MeasureUnit MILLIMOLE_PER_LITER = new MeasureUnit("concentr", "millimole-per-liter", "mmol/L", "mmol/L", "millimole per liter", "millimoles per liter");
    public static final MeasureUnit MILLISECOND = new MeasureUnit("duration", "millisecond", "ms", "ms", "millisecond", "milliseconds");
    public static final MeasureUnit MILLIWATT = new MeasureUnit("power", "milliwatt", "mW", "mW", "milliwatt", "milliwatts");
    public static final TimeUnit MINUTE = new TimeUnit("duration", "minute", "min", "m", "minute", "minutes");
    public static final TimeUnit MONTH = new TimeUnit("duration", "month", "mth", "m", "month", "months");
    public static final MeasureUnit NANOMETER = new MeasureUnit("length", "nanometer", "nm", "nm", "nanometer", "nanometers");
    public static final MeasureUnit NANOSECOND = new MeasureUnit("duration", "nanosecond", "ns", "ns", "nanosecond", "nanoseconds");
    public static final MeasureUnit NAUTICAL_MILE = new MeasureUnit("length", "nautical-mile", "nmi", "nmi", "nautical mile", "nautical miles");
    public static final MeasureUnit OHM = new MeasureUnit("electric", "ohm", "Ω", "Ω", "ohm", "ohms");
    public static final MeasureUnit OUNCE = new MeasureUnit("mass", "ounce", "oz", "oz", "ounce", "ounces");
    public static final MeasureUnit OUNCE_TROY = new MeasureUnit("unit", "ounce-troy", "ounce troy", "ounce troy", "ounce troy", "ounce troys");
    public static final MeasureUnit PARSEC = new MeasureUnit("unit", "parsec", "parsec", "parsec", "parsec", "parsecs");
    public static final MeasureUnit PART_PER_MILLION = new MeasureUnit("concentr", "part-per-million", "ppm", "ppm", "part per million", "parts per million");
    public static final MeasureUnit PERCENT = new MeasureUnit("concentr", "percent", "%", "%", "percent", "percent");
    public static final MeasureUnit PERMILLE = new MeasureUnit("concentr", "permille", "‰", "‰", "permille", "permille");
    public static final MeasureUnit PETABYTE = new MeasureUnit("digital", "petabyte", "PB", "PB", "petabyte", "petabytes");
    public static final MeasureUnit PICOMETER = new MeasureUnit("unit", "picometer", "picometer", "picometer", "picometer", "picometers");
    public static final MeasureUnit PINT = new MeasureUnit("volume", "pint", "pt", "pt", "pint", "pints");
    public static final MeasureUnit PINT_METRIC = new MeasureUnit("unit", "pint-metric", "pint metric", "pint metric", "pint metric", "pint metrics");
    public static final MeasureUnit PIXEL = new MeasureUnit("unit", "pixel", "pixel", "pixel", "pixel", "pixels");
    public static final MeasureUnit PIXEL_PER_CENTIMETER = new MeasureUnit("unit", "pixel-per-centimeter", "pixel per centimeter", "pixel per centimeter", "pixel per centimeter", "pixel per centimeters");
    public static final MeasureUnit PIXEL_PER_INCH = new MeasureUnit("unit", "pixel-per-inch", "pixel per inch", "pixel per inch", "pixel per inch", "pixel per inchs");
    public static final MeasureUnit POINT = new MeasureUnit("unit", "point", "point", "point", "point", "points");
    public static final MeasureUnit POUND = new MeasureUnit("mass", "pound", "lb", "lb", "pound", "pounds");
    public static final MeasureUnit POUND_PER_SQUARE_INCH = new MeasureUnit("pressure", "pound-force-per-square-inch", "psi", "psi", "pound-force per square inch", "pounds-force per square inch");
    public static final MeasureUnit QUART = new MeasureUnit("volume", "quart", "qt", "qt", "quart", "quarts");
    public static final MeasureUnit RADIAN = new MeasureUnit("angle", "radian", "rad", "rad", "radian", "radians");
    public static final MeasureUnit REVOLUTION_ANGLE = new MeasureUnit("unit", "revolution-angle", "revolution angle", "revolution angle", "revolution angle", "revolution angles");
    public static final TimeUnit SECOND = new TimeUnit("duration", "second", "sec", "s", "second", "seconds");
    public static final MeasureUnit SQUARE_CENTIMETER = new MeasureUnit("area", "square-centimeter", "cm²", "cm²", "square centimeter", "square centimeters");
    public static final MeasureUnit SQUARE_FOOT = new MeasureUnit("area", "square-foot", "ft²", "ft²", "square foot", "square feet");
    public static final MeasureUnit SQUARE_INCH = new MeasureUnit("unit", "square-inch", "square inch", "square inch", "square inch", "square inchs");
    public static final MeasureUnit SQUARE_KILOMETER = new MeasureUnit("area", "square-kilometer", "km²", "km²", "square kilometer", "square kilometers");
    public static final MeasureUnit SQUARE_METER = new MeasureUnit("area", "square-meter", "m²", "m²", "square meter", "square meters");
    public static final MeasureUnit SQUARE_MILE = new MeasureUnit("area", "square-mile", "mi²", "mi²", "square mile", "square miles");
    public static final MeasureUnit SQUARE_YARD = new MeasureUnit("unit", "square-yard", "square yard", "square yard", "square yard", "square yards");
    public static final MeasureUnit STONE = new MeasureUnit("mass", "stone", "st", "st", "stone", "stones");
    public static final MeasureUnit TABLESPOON = new MeasureUnit("volume", "tablespoon", "tbsp", "tbsp", "tablespoon", "tablespoons");
    public static final MeasureUnit TEASPOON = new MeasureUnit("volume", "teaspoon", "tsp", "tsp", "teaspoon", "teaspoons");
    public static final MeasureUnit TERABIT = new MeasureUnit("digital", "terabit", "Tb", "Tb", "terabit", "terabits");
    public static final MeasureUnit TERABYTE = new MeasureUnit("digital", "terabyte", "TB", "TB", "terabyte", "terabytes");
    public static final MeasureUnit TON = new MeasureUnit("mass", "ton", "tn", "tn", "ton", "tons");
    public static final MeasureUnit VOLT = new MeasureUnit("electric", "volt", "V", "V", "volt", "volts");
    public static final MeasureUnit WATT = new MeasureUnit("power", "watt", "W", "W", "watt", "watts");
    public static final TimeUnit WEEK = new TimeUnit("duration", "week", "wk", "w", "week", "weeks");
    public static final MeasureUnit YARD = new MeasureUnit("length", "yard", "yd", "yd", "yard", "yards");
    public static final TimeUnit YEAR = new TimeUnit("duration", "year", "yr", "y", "year", "years");
    private static Map<String, MeasureUnit> byId;
    final String type, subtype, shortName, narrowName, one, other;
    final MeasureUnit num, den;   // a compound "num-per-den", made by forIdentifier or a formatter's perUnit
    MeasureUnit() { this("unit", "", "", "", "", "", null, null); }
    MeasureUnit(String type, String subtype, String s, String n, String one, String other) { this(type, subtype, s, n, one, other, null, null); }
    MeasureUnit(String type, String subtype, String s, String n, String one, String other, MeasureUnit num, MeasureUnit den) {
        this.type = type; this.subtype = subtype; shortName = s; narrowName = n; this.one = one; this.other = other; this.num = num; this.den = den;
        synchronized (MeasureUnit.class) { if (byId == null) byId = new LinkedHashMap<String, MeasureUnit>(); if (num == null && !subtype.isEmpty() && !byId.containsKey(subtype)) byId.put(subtype, this); }
    }
    static MeasureUnit per(MeasureUnit a, MeasureUnit b) {
        if (b == null) return a;
        String id = a.subtype + "-per-" + b.subtype;
        synchronized (MeasureUnit.class) { MeasureUnit m = byId.get(id); if (m != null) return m; }
        return new MeasureUnit(a.type, id, a.shortName + "/" + b.shortName, a.narrowName + "/" + b.narrowName, a.one + " per " + b.one, a.other + " per " + b.one, a, b);
    }
    public static MeasureUnit forIdentifier(String id) {
        if (id == null || id.isEmpty()) return new MeasureUnit();
        synchronized (MeasureUnit.class) { MeasureUnit m = byId.get(id); if (m != null) return m; }
        int p = id.indexOf("-per-");
        if (p > 0) return per(forIdentifier(id.substring(0, p)), forIdentifier(id.substring(p + 5)));
        String w = id.replace('-', ' ');
        return new MeasureUnit("unit", id, w, w, w, w + "s");
    }
    public String getType() { return type; }
    public String getSubtype() { return subtype; }
    public String getIdentifier() { return subtype; }
    public MeasureUnit reciprocal() { return forIdentifier("one-per-" + subtype); }
    public MeasureUnit product(MeasureUnit o) { return forIdentifier(subtype + "-" + o.subtype); }
    public List<MeasureUnit> splitToSingleUnits() { return num != null ? Arrays.asList(num, den) : Collections.singletonList(this); }
    public int getDimensionality() { return 1; }
    public static Set<String> getAvailableTypes() { Set<String> s = new TreeSet<String>(); for (MeasureUnit m : getAvailable()) s.add(m.type); return s; }
    public static Set<MeasureUnit> getAvailable(String type) { Set<MeasureUnit> s = new LinkedHashSet<MeasureUnit>(); for (MeasureUnit m : getAvailable()) if (m.type.equals(type)) s.add(m); return s; }
    public static synchronized Set<MeasureUnit> getAvailable() { return new LinkedHashSet<MeasureUnit>(byId.values()); }
    /** The unit's name for a number, at a width: 0 narrow, 1 short, 2 full name. */
    public String label(int width, double n) { return width == 0 ? narrowName : width == 1 ? shortName : (Math.abs(n) == 1 ? one : other); }
    @Override public int hashCode() { return subtype.hashCode(); }
    @Override public boolean equals(Object o) { return o instanceof MeasureUnit && ((MeasureUnit) o).subtype.equals(subtype); }
    @Override public String toString() { return type + "-" + subtype; }
}
