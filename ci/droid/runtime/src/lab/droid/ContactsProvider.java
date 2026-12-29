package lab.droid;

import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import java.util.*;

/**
 * content://com.android.contacts over iPhone's Contacts. The platform gives each contact's details as rows
 * {contactId, displayName, mimetype, data1, data2, data3, photoPath} (row()), the same split Android keeps in its data
 * table: phone numbers (phone_v2: number, type, label), e-mail addresses (email_v2), postal addresses, the name,
 * organization, note, website and birthday. Queries run on Android's views of that table: contacts, raw_contacts,
 * data, phones, emails, postals and phone_lookup, with Android's own column names, so an app's projection and
 * selection work unchanged. Without access to Contacts only the contacts the person picked (ACTION_PICK) are there,
 * as on Android, where a picked contact is readable without the contacts permission.
 */
public final class ContactsProvider extends RowsProvider {
    public static final String AUTHORITY = "com.android.contacts";
    private static ContactsProvider sInstance;
    public static synchronized ContactsProvider get() { if (sInstance == null) sInstance = new ContactsProvider(); return sInstance; }

    public static final String PHONE = "vnd.android.cursor.item/phone_v2", EMAIL = "vnd.android.cursor.item/email_v2", POSTAL = "vnd.android.cursor.item/postal-address_v2",
        NAME = "vnd.android.cursor.item/name", ORG = "vnd.android.cursor.item/organization", NOTE = "vnd.android.cursor.item/note",
        WEBSITE = "vnd.android.cursor.item/website", EVENT = "vnd.android.cursor.item/contact_event", PHOTO = "vnd.android.cursor.item/photo";
    /** one detail of a contact, as the platform reports it */
    public static String[] row(String contactId, String displayName, String mimetype, String data1, String data2, String data3, String photo) {
        return new String[] { contactId, displayName, mimetype, data1, data2, data3, photo };
    }
    private static final String[] DATA = { "_id", "contact_id", "raw_contact_id", "name_raw_contact_id", "lookup", "display_name", "display_name_primary", "display_name_alt",
        "display_name_source", "sort_key", "sort_key_alt", "mimetype", "data1", "data2", "data3", "data4", "data5", "data6", "data7", "data8", "data9", "data10", "data11",
        "data12", "data13", "data14", "data15", "is_primary", "is_super_primary", "photo_id", "photo_uri", "photo_thumb_uri", "has_phone_number", "in_visible_group",
        "in_default_directory", "starred", "times_contacted", "last_time_contacted", "contact_last_updated_timestamp", "account_type", "account_name", "account_type_and_data_set",
        "deleted", "data_version", "pinned", "phonebook_label", "phonebook_label_alt", "send_to_voicemail", "custom_ringtone", "contact_presence", "contact_status" };
    private final List<String[]> picked = new ArrayList<String[]>();
    private long filledAt; private boolean full;

    /** the person picked a contact: its rows stay readable (and the id to return for want: contact, phone or email) */
    public synchronized Uri picked(List<String[]> rows, String want) {
        String cid = rows.get(0)[0];
        for (Iterator<String[]> it = picked.iterator(); it.hasNext(); ) if (it.next()[0].equals(cid)) it.remove();
        picked.addAll(rows); filledAt = 0;
        long id = id(cid);
        if (want != null && (want.contains("phone") || want.contains("email") || want.contains("postal"))) {
            String mt = want.contains("phone") ? PHONE : want.contains("email") ? EMAIL : POSTAL; int k = 0;   // the first of that kind
            for (String[] r : rows) { if (mt.equals(r[2])) return Uri.parse("content://" + AUTHORITY + "/data/" + dataId(cid, k)); }
        }
        return Uri.parse("content://" + AUTHORITY + "/contacts/lookup/" + Uri.encode(cid) + "/" + id);
    }
    private static long dataId(String cid, int k) { return id(cid + "#" + k); }

    private synchronized void refresh() {
        if (System.currentTimeMillis() - filledAt < 5000) return;
        List<String[]> all = null;
        try { all = Features.platform.contacts(); } catch (Throwable t) { Droid.log("droid: contacts: " + t); }
        full = all != null;
        List<String[]> rows = new ArrayList<String[]>(full ? all : Collections.<String[]>emptyList());
        Set<String> have = new HashSet<String>(); for (String[] r : rows) have.add(r[0]);
        for (String[] r : picked) if (!have.contains(r[0])) rows.add(r);
        Map<String, Integer> nth = new HashMap<String, Integer>(); Set<String> withPhone = new HashSet<String>(); Map<String, String> photo = new HashMap<String, String>();
        for (String[] r : rows) { if (PHONE.equals(r[2])) withPhone.add(r[0]); if (r[6] != null) photo.put(r[0], r[6]); }
        List<Object[]> out = new ArrayList<Object[]>();
        for (String[] r : rows) {
            Integer k = nth.get(r[0] + r[2]); k = k == null ? 0 : k + 1; nth.put(r[0] + r[2], k);
            long cid = id(r[0]); String ph = photo.get(r[0]); String phUri = ph == null ? null : Uri.fromFile(new java.io.File(ph)).toString();
            Object[] o = new Object[DATA.length];
            o[0] = dataId(r[0], k); o[1] = cid; o[2] = cid; o[3] = cid; o[4] = r[0]; o[5] = r[1]; o[6] = r[1]; o[7] = r[1]; o[8] = 40L; o[9] = r[1]; o[10] = r[1];
            o[11] = r[2]; o[12] = r[3]; o[13] = r[4]; o[14] = r[5];
            if (PHONE.equals(r[2]) && r[3] != null) o[15] = r[3].replaceAll("[^0-9+]", "");   // data4: the normalized number
            o[27] = k == 0 ? 1L : 0L; o[28] = k == 0 ? 1L : 0L; o[29] = ph == null ? null : cid; o[30] = phUri; o[31] = phUri;
            o[32] = withPhone.contains(r[0]) ? 1L : 0L; o[33] = 1L; o[34] = 1L; o[35] = 0L; o[36] = 0L; o[37] = 0L; o[38] = System.currentTimeMillis();
            o[39] = "com.apple.contacts"; o[40] = "iPhone"; o[41] = "com.apple.contacts"; o[42] = 0L; o[43] = 1L; o[44] = 0L;
            o[45] = r[1] == null || r[1].isEmpty() ? "#" : r[1].substring(0, 1).toUpperCase(Locale.ROOT); o[46] = o[45]; o[47] = 0L;
            out.add(o);
        }
        fill("data", DATA, out);
        String c = "contact_id AS _id, lookup, display_name, display_name_primary, display_name_alt, display_name_source, sort_key, sort_key_alt, photo_id, photo_uri, photo_thumb_uri, "
            + "has_phone_number, in_visible_group, in_default_directory, starred, times_contacted, last_time_contacted, contact_last_updated_timestamp, pinned, phonebook_label, phonebook_label_alt, "
            + "send_to_voicemail, custom_ringtone, contact_presence, contact_status, name_raw_contact_id";
        String[] cc = c.replace("contact_id AS _id", "_id").split(",\\s*");
        view("contacts", "SELECT " + c + " FROM data GROUP BY contact_id", cc);
        String[] rc = { "_id", "contact_id", "display_name", "display_name_primary", "display_name_alt", "sort_key", "account_type", "account_name", "deleted", "starred", "version" };
        view("raw_contacts", "SELECT contact_id AS _id, contact_id, display_name, display_name_primary, display_name_alt, sort_key, account_type, account_name, deleted, starred, 1 AS version FROM data GROUP BY contact_id", rc);
        view("phones", "SELECT * FROM data WHERE mimetype = '" + PHONE + "'", DATA);
        view("emails", "SELECT * FROM data WHERE mimetype = '" + EMAIL + "'", DATA);
        view("postals", "SELECT * FROM data WHERE mimetype = '" + POSTAL + "'", DATA);
        filledAt = System.currentTimeMillis();
    }

    @Override public synchronized Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
        refresh();
        List<String> p = uri.getPathSegments(); String limit = uri.getQueryParameter("limit");
        String s0 = p.size() > 0 ? p.get(0) : "", s1 = p.size() > 1 ? p.get(1) : null, s2 = p.size() > 2 ? p.get(2) : null, last = p.isEmpty() ? "" : p.get(p.size() - 1);
        if (s0.equals("contacts")) {
            if (s1 == null) return select("contacts", projection, null, selection, args, sort, limit);
            if (s1.equals("lookup")) {
                String w = "lookup = " + q(s2);
                if (p.size() > 3 && num(p.get(3))) w = "(" + w + " OR _id = " + p.get(3) + ")";
                if ("data".equals(last) || "entities".equals(last)) return select("data", projection, w.replace("_id =", "contact_id ="), selection, args, sort, limit);
                return select("contacts", projection, w, selection, args, sort, limit);
            }
            if (s1.equals("filter") || s1.equals("strequent")) return select("contacts", projection, s2 == null ? null : "display_name LIKE " + q("%" + s2 + "%"), selection, args, sort, limit);
            if (num(s1)) {
                if ("data".equals(s2) || "entities".equals(s2)) return select("data", projection, "contact_id = " + s1, selection, args, sort, limit);
                if ("photo".equals(s2)) return select("data", projection, "contact_id = " + s1 + " AND photo_uri IS NOT NULL", selection, args, sort, "1");
                return select("contacts", projection, "_id = " + s1, selection, args, sort, limit);
            }
        }
        if (s0.equals("raw_contacts")) {
            if (s1 != null && num(s1)) return "data".equals(s2) || "entity".equals(s2) ? select("data", projection, "raw_contact_id = " + s1, selection, args, sort, limit) : select("raw_contacts", projection, "_id = " + s1, selection, args, sort, limit);
            return select("raw_contacts", projection, null, selection, args, sort, limit);
        }
        if (s0.equals("data")) {
            String v = "phones".equals(s1) ? "phones" : "emails".equals(s1) ? "emails" : "postals".equals(s1) ? "postals" : "data";
            if (s1 != null && num(s1)) return select("data", projection, "_id = " + s1, selection, args, sort, limit);
            if (s2 != null && num(s2)) return select(v, projection, "_id = " + s2, selection, args, sort, limit);
            if ("filter".equals(s2) && p.size() > 3) {
                String f = p.get(3);
                return select(v, projection, v.equals("phones") ? "(data1 LIKE " + q("%" + f + "%") + " OR display_name LIKE " + q("%" + f + "%") + ")" : "(data1 LIKE " + q("%" + f + "%") + " OR display_name LIKE " + q("%" + f + "%") + ")", selection, args, sort, limit);
            }
            if ("lookup".equals(s2) && p.size() > 3) return select(v, projection, "data1 = " + q(p.get(3)), selection, args, sort, limit);
            return select(v, projection, null, selection, args, sort, limit);
        }
        if (s0.equals("phone_lookup") && s1 != null) {
            String digits = s1.replaceAll("[^0-9]", ""); String tail = digits.length() > 7 ? digits.substring(digits.length() - 7) : digits;
            return select("phones", projection == null ? new String[] { "contact_id AS _id", "display_name", "lookup", "data1 AS number", "data2 AS type", "data3 AS label", "photo_uri", "photo_thumb_uri" } : alias(projection),
                "data4 LIKE " + q("%" + tail), selection, args, sort, limit);
        }
        if (s0.equals("profile") || s0.equals("groups") || s0.equals("directories") || s0.equals("settings") || s0.equals("provider_status") || s0.equals("deleted_contacts"))
            return new MatrixCursor(projection == null ? new String[] { "_id" } : projection);
        Droid.missing("contacts query " + uri);
        return new MatrixCursor(projection == null ? new String[] { "_id" } : projection);
    }
    /** phone_lookup's own column names over the phones view */
    private static String[] alias(String[] p) {
        String[] r = new String[p.length];
        for (int i = 0; i < p.length; i++) {
            String c = p[i].trim();
            r[i] = c.equals("_id") ? "contact_id AS _id" : c.equals("number") ? "data1 AS number" : c.equals("type") ? "data2 AS type" : c.equals("label") ? "data3 AS label"
                : c.equals("normalized_number") ? "data4 AS normalized_number" : c;
        }
        return r;
    }
    private static boolean num(String s) { if (s == null || s.isEmpty()) return false; for (int i = 0; i < s.length(); i++) if (!Character.isDigit(s.charAt(i))) return false; return true; }
    private static String q(String s) { return "'" + (s == null ? "" : s.replace("'", "''")) + "'"; }
    @Override public String getType(Uri uri) {
        String u = uri.toString();
        if (u.contains("/data/phones")) return u.matches(".*/\\d+$") ? PHONE : "vnd.android.cursor.dir/phone_v2";
        if (u.contains("/data/emails")) return u.matches(".*/\\d+$") ? EMAIL : "vnd.android.cursor.dir/email_v2";
        if (u.contains("/contacts")) return u.matches(".*/\\d+$") ? "vnd.android.cursor.item/contact" : "vnd.android.cursor.dir/contact";
        return null;
    }
    /** whether the app could read every contact (the person allowed Contacts) at the last query */
    public synchronized boolean full() { return full; }
}
