package android.os;

import java.util.Locale;

public final class LocaleList implements Parcelable {
    public static final android.os.Parcelable.Creator<LocaleList> CREATOR = new android.os.Parcel.lab$Ref<LocaleList>(LocaleList.class);
    private final Locale[] mList;
    public LocaleList(Locale... list) { mList = list; }
    /** the phone's languages in the person's order (lab.droid.Droid.locales), the default locale first */
    public static LocaleList getDefault() {
        java.util.List<Locale> l = lab.droid.Droid.locales;
        if (l == null || l.isEmpty() || !l.get(0).equals(Locale.getDefault())) return new LocaleList(Locale.getDefault());
        return new LocaleList(l.toArray(new Locale[0]));
    }
    public static LocaleList getAdjustedDefault() { return getDefault(); }
    public static LocaleList getEmptyLocaleList() { return new LocaleList(); }
    public static LocaleList forLanguageTags(String tags) { if (tags == null || tags.isEmpty()) return getEmptyLocaleList(); String[] p = tags.split(","); Locale[] l = new Locale[p.length]; for (int i = 0; i < p.length; i++) { String[] x = p[i].split("[-_]"); l[i] = x.length > 1 ? new Locale(x[0], x[1]) : new Locale(x[0]); } return new LocaleList(l); }
    public static void setDefault(LocaleList l) {}
    public Locale get(int i) { return i >= 0 && i < mList.length ? mList[i] : null; }
    public int size() { return mList.length; }
    public boolean isEmpty() { return mList.length == 0; }
    public int indexOf(Locale l) { for (int i = 0; i < mList.length; i++) if (mList[i].equals(l)) return i; return -1; }
    public String toLanguageTags() { StringBuilder b = new StringBuilder(); for (Locale l : mList) { if (b.length() > 0) b.append(','); b.append(l.getLanguage()); if (l.getCountry().length() > 0) b.append('-').append(l.getCountry()); } return b.toString(); }
    public Locale getFirstMatch(String[] tags) { return mList.length > 0 ? mList[0] : null; }
    public int describeContents() { return 0; }
    public void writeToParcel(Parcel p, int f) { p.lab$put(this); }
}
