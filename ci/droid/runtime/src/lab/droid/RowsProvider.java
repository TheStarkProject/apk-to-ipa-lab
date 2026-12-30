package lab.droid;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import java.util.*;

/**
 * A system provider over rows iPhone gives (contacts, calendar events): the rows go into an in-memory SQLite table
 * and the app's own projection, selection, sort and limit run on it, so any SQL an app passes works as on Android.
 * A column Android has and the table doesn't comes back NULL instead of failing.
 */
public abstract class RowsProvider extends ContentProvider {
    private SQLiteDatabase db;
    private final Map<String, Set<String>> cols = new HashMap<String, Set<String>>();
    protected synchronized SQLiteDatabase db() { if (db == null) db = SQLiteDatabase.create(null); return db; }
    /** (re)fill table name with rows (each as long as columns; Long, Double, String or null) */
    protected synchronized void fill(String name, String[] columns, List<Object[]> rows) {
        SQLiteDatabase d = db();
        d.execSQL("DROP TABLE IF EXISTS " + name);
        StringBuilder sb = new StringBuilder("CREATE TABLE ").append(name).append(" (");
        for (int i = 0; i < columns.length; i++) sb.append(i == 0 ? "" : ", ").append(columns[i]);
        d.execSQL(sb.append(")").toString());
        StringBuilder ins = new StringBuilder("INSERT INTO ").append(name).append(" VALUES (");
        for (int i = 0; i < columns.length; i++) ins.append(i == 0 ? "?" : ", ?");
        ins.append(")");
        d.beginTransaction();
        try { for (Object[] r : rows) d.execSQL(ins.toString(), r); d.setTransactionSuccessful(); } finally { d.endTransaction(); }
        cols.put(name, new HashSet<String>(Arrays.asList(columns)));
    }
    /** a view over a filled table: CREATE VIEW name AS select */
    protected synchronized void view(String name, String select, String[] columns) {
        db().execSQL("DROP VIEW IF EXISTS " + name);
        db().execSQL("CREATE VIEW " + name + " AS " + select);
        cols.put(name, new HashSet<String>(Arrays.asList(columns)));
    }
    private static final java.util.regex.Pattern IDENT = java.util.regex.Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");
    protected synchronized Cursor select(String table, String[] projection, String where, String selection, String[] args, String sort, String limit) {
        Set<String> have = cols.get(table);
        String[] proj = projection == null ? have.toArray(new String[0]) : projection;
        String[] out = new String[proj.length];
        StringBuilder sql = new StringBuilder("SELECT ");
        for (int i = 0; i < proj.length; i++) {
            String p = proj[i].trim(); int as = p.toLowerCase(Locale.ROOT).lastIndexOf(" as ");
            out[i] = as > 0 ? p.substring(as + 4).trim() : p;
            if (IDENT.matcher(p).matches() && !have.contains(p)) p = "NULL AS " + p;
            sql.append(i == 0 ? "" : ", ").append(p);
        }
        sql.append(" FROM ").append(table);
        String w = where;
        if (selection != null && !selection.trim().isEmpty()) w = w == null ? "(" + selection + ")" : w + " AND (" + selection + ")";
        if (w != null) sql.append(" WHERE ").append(w);
        if (sort != null && !sort.trim().isEmpty()) sql.append(" ORDER BY ").append(sort);
        if (limit != null) sql.append(" LIMIT ").append(limit);
        Cursor c;
        try { c = db().rawQuery(sql.toString(), args); }
        catch (RuntimeException e) { Droid.log("droid: " + table + " query failed: " + e.getMessage() + " in " + sql); return new MatrixCursor(out); }
        try {   // a copy: the table is refilled on the next query
            MatrixCursor m = new MatrixCursor(out, Math.max(1, c.getCount()));
            int n = Math.min(c.getColumnCount(), out.length);
            while (c.moveToNext()) {
                Object[] r = new Object[out.length];
                for (int i = 0; i < n; i++) {
                    switch (c.getType(i)) {
                        case Cursor.FIELD_TYPE_INTEGER: r[i] = c.getLong(i); break;
                        case Cursor.FIELD_TYPE_FLOAT: r[i] = c.getDouble(i); break;
                        case Cursor.FIELD_TYPE_NULL: r[i] = null; break;
                        default: r[i] = c.getString(i);
                    }
                }
                m.addRow(r);
            }
            return m;
        } finally { c.close(); }
    }
    /** a stable positive id for a string id from iPhone */
    public static long id(String s) { long h = 1125899906842597L; for (int i = 0; i < s.length(); i++) h = 31 * h + s.charAt(i); return (h & 0x7fffffffffffL) + 1; }

    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues v) { Droid.missing("insert into " + uri.getAuthority()); return null; }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { Droid.missing("update " + uri.getAuthority()); return 0; }
    @Override public int delete(Uri uri, String s, String[] a) { Droid.missing("delete from " + uri.getAuthority()); return 0; }
}
