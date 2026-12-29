package lab.droid;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import java.util.*;

/**
 * content://com.android.calendar over iPhone's calendars (EventKit): calendars, events and instances (each occurrence
 * between two times) with Android's column names, so calendar and to-do apps read the person's events as on Android.
 * Inserting an event adds it to the chosen calendar, deleting one removes it. Repeating events come as their
 * occurrences (instances), which is how Android apps show them anyway. Reminders and attendees read empty.
 */
public final class CalendarProvider extends RowsProvider {
    private static CalendarProvider sInstance;
    public static synchronized CalendarProvider get() { if (sInstance == null) sInstance = new CalendarProvider(); return sInstance; }
    private static final String[] CALS = { "_id", "name", "calendar_displayName", "calendar_color", "calendar_color_index", "calendar_access_level", "visible", "sync_events",
        "account_name", "account_type", "ownerAccount", "isPrimary", "calendar_timezone", "canModifyTimeZone", "canOrganizerRespond", "maxReminders", "allowedReminders",
        "allowedAvailability", "allowedAttendeeTypes", "deleted", "dirty", "_sync_id" };
    private static final String[] EV = { "_id", "event_id", "calendar_id", "title", "dtstart", "dtend", "begin", "end", "startDay", "endDay", "startMinute", "endMinute", "allDay",
        "eventLocation", "description", "eventTimezone", "eventEndTimezone", "duration", "rrule", "rdate", "exrule", "exdate", "deleted", "hasAlarm", "hasAttendeeData",
        "calendar_color", "calendar_displayName", "calendar_access_level", "account_name", "account_type", "ownerAccount", "visible", "eventColor", "displayColor",
        "organizer", "availability", "accessLevel", "selfAttendeeStatus", "eventStatus", "original_id", "original_sync_id", "originalInstanceTime", "lastDate",
        "guestsCanModify", "guestsCanInviteOthers", "guestsCanSeeGuests", "isOrganizer", "uid2445", "dirty", "_sync_id", "sync_data1" };
    private final Map<Long, String> native_ = new HashMap<Long, String>();
    private long lo = Long.MAX_VALUE, hi = Long.MIN_VALUE, filledAt;

    private synchronized boolean fillCalendars() {
        List<String[]> cs = Features.platform.calendars();
        if (cs == null) { fill("calendars", CALS, Collections.<Object[]>emptyList()); return false; }
        List<Object[]> rows = new ArrayList<Object[]>(); boolean first = true;
        for (String[] c : cs) {
            long id = id(c[0]); native_.put(id, c[0]);
            boolean w = "1".equals(c[3]);
            rows.add(new Object[] { id, c[1], c[1], Long.parseLong(c[2]), null, w ? 700L : 200L, 1L, 1L, c[4], "com.apple.calendar", c[4], first ? 1L : 0L,
                TimeZone.getDefault().getID(), 0L, 0L, 5L, "1", "0,1", "0,1,2", 0L, 0L, c[0] });
            first = false;
        }
        fill("calendars", CALS, rows);
        return true;
    }
    /** events in [from, to); events outside a window already read are read again */
    private synchronized void fillEvents(long from, long to) {
        if (from >= lo && to <= hi && System.currentTimeMillis() - filledAt < 5000) return;
        Map<String, String[]> cal = new HashMap<String, String[]>();
        List<String[]> cs = Features.platform.calendars();
        if (cs != null) for (String[] c : cs) cal.put(c[0], c);
        List<String[]> es = Features.platform.events(from, to);
        List<Object[]> rows = new ArrayList<Object[]>();
        if (es != null) for (String[] e : es) {
            long id = id(e[0]); native_.put(id, e[0]);
            String[] c = cal.get(e[1]); long b = Long.parseLong(e[3]), en = Long.parseLong(e[4]); boolean all = "1".equals(e[5]);
            Calendar k = Calendar.getInstance(); k.setTimeInMillis(b);
            int sm = k.get(Calendar.HOUR_OF_DAY) * 60 + k.get(Calendar.MINUTE); int sd = julian(b), ed = julian(Math.max(b, en - 1));
            k.setTimeInMillis(en); int em = k.get(Calendar.HOUR_OF_DAY) * 60 + k.get(Calendar.MINUTE);
            long color = c == null ? 0xFF1E88E5L : Long.parseLong(c[2]);
            rows.add(new Object[] { id, id, id(e[1]), e[2], b, en, b, en, (long) sd, (long) ed, (long) sm, (long) em, all ? 1L : 0L,
                e[6], e[7], all ? "UTC" : TimeZone.getDefault().getID(), null, null, null, null, null, null, 0L, 0L, 0L,
                color, c == null ? null : c[1], c != null && "1".equals(c[3]) ? 700L : 200L, c == null ? null : c[4], "com.apple.calendar", c == null ? null : c[4], 1L, null, color,
                c == null ? null : c[4], 0L, 0L, 1L, 1L, null, null, null, en, 0L, 0L, 1L, 1L, e[0], 0L, e[0], null });
        }
        fill("events", EV, rows);
        lo = from; hi = to; filledAt = System.currentTimeMillis();
    }
    private static int julian(long ms) { return (int) Math.floor((ms + TimeZone.getDefault().getOffset(ms)) / 86400000.0) + 2440588; }

    @Override public synchronized Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
        List<String> p = uri.getPathSegments(); String s0 = p.isEmpty() ? "" : p.get(0), s1 = p.size() > 1 ? p.get(1) : null;
        if (s0.equals("calendars")) { fillCalendars(); return select("calendars", projection, s1 != null && num(s1) ? "_id = " + s1 : null, selection, args, sort, null); }
        if (s0.equals("events")) {
            fillCalendars();
            long now = System.currentTimeMillis();
            fillEvents(now - 400L * 86400000, now + 800L * 86400000);   // an app listing "events" sees about two years around today
            return select("events", projection(projection, false), s1 != null && num(s1) ? "_id = " + s1 : null, selection, args, sort, null);
        }
        if (s0.equals("instances") && p.size() >= 4 && ("when".equals(s1) || "whenbyday".equals(s1))) {
            long from = Long.parseLong(p.get(2)), to = Long.parseLong(p.get(3));
            if ("whenbyday".equals(s1)) { from = (from - 2440588) * 86400000L; to = (to - 2440588 + 1) * 86400000L; }
            fillCalendars(); fillEvents(from, to);
            return select("events", projection(projection, true), "begin < " + to + " AND end > " + from, selection, args, sort, null);
        }
        if (s0.equals("reminders") || s0.equals("attendees") || s0.equals("extendedproperties") || s0.equals("colors") || s0.equals("calendar_alerts") || s0.equals("syncstate"))
            return new MatrixCursor(projection == null ? new String[] { "_id" } : projection);
        if (s0.equals("properties")) {   // CalendarCache: the time zone the calendar shows events in (the phone's own, set automatically)
            String[] cols = projection == null ? new String[] { "key", "value" } : projection;
            MatrixCursor m = new MatrixCursor(cols); String tz = java.util.TimeZone.getDefault().getID();
            String[][] rows = { { "timezoneType", "auto" }, { "timezoneInstances", tz }, { "timezoneInstancesPrevious", tz }, { "timezoneDatabaseVersion", "2026a" } };
            for (String[] r : rows) {
                if (selection != null && selection.contains("key") && args != null && args.length > 0 && !java.util.Arrays.asList(args).contains(r[0])) continue;
                Object[] o = new Object[cols.length]; for (int i = 0; i < cols.length; i++) o[i] = cols[i].equals("key") ? r[0] : cols[i].equals("value") ? r[1] : null;
                m.addRow(o);
            }
            return m;
        }
        Droid.missing("calendar query " + uri);
        return new MatrixCursor(projection == null ? new String[] { "_id" } : projection);
    }
    private static String[] projection(String[] p, boolean instances) {
        if (p == null) return null;
        String[] r = p.clone();
        // instances' own _id is the occurrence; Android apps read event_id for the event
        for (int i = 0; i < r.length; i++) if (!instances && r[i].trim().equals("event_id")) r[i] = "_id AS event_id";
        return r;
    }
    @Override public synchronized Uri insert(Uri uri, ContentValues v) {
        List<String> p = uri.getPathSegments();
        if (p.isEmpty() || !p.get(0).equals("events") || v == null) return super.insert(uri, v);
        Long cal = v.getAsLong("calendar_id"); Long b = v.getAsLong("dtstart"), e = v.getAsLong("dtend");
        if (b == null) return null;
        if (e == null) { String d = v.getAsString("duration"); e = b + durationMs(d); }
        Integer all = v.getAsInteger("allDay");
        String id = Features.platform.insertEvent(cal == null ? null : native_.get(cal), v.getAsString("title"), b, e, all != null && all == 1, v.getAsString("eventLocation"), v.getAsString("description"));
        if (id == null) return null;
        filledAt = 0; long n = id(id); native_.put(n, id);
        return Uri.parse("content://com.android.calendar/events/" + n);
    }
    @Override public synchronized int delete(Uri uri, String s, String[] a) {
        List<String> p = uri.getPathSegments();
        if (p.size() == 2 && p.get(0).equals("events") && num(p.get(1))) { String id = native_.get(Long.parseLong(p.get(1))); filledAt = 0; return id != null && Features.platform.deleteEvent(id) ? 1 : 0; }
        return super.delete(uri, s, a);
    }
    /** RFC 5545 durations as Android stores them (P1D, PT1H, P3600S) */
    static long durationMs(String d) {
        if (d == null) return 3600000L;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("P(?:(\\d+)W)?(?:(\\d+)D)?(?:T(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?)?|P(\\d+)S").matcher(d.trim());
        if (!m.matches()) return 3600000L;
        if (m.group(6) != null) return Long.parseLong(m.group(6)) * 1000;
        long t = 0; long[] mul = { 7L * 86400000, 86400000, 3600000, 60000, 1000 };
        for (int i = 0; i < 5; i++) if (m.group(i + 1) != null) t += Long.parseLong(m.group(i + 1)) * mul[i];
        return t;
    }
    private static boolean num(String s) { if (s == null || s.isEmpty()) return false; for (int i = 0; i < s.length(); i++) if (!Character.isDigit(s.charAt(i))) return false; return true; }
}
