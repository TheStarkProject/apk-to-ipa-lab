package lab.droid.headless;

import java.io.File;
import java.util.*;
import lab.droid.ContactsProvider;
import lab.droid.Droid;
import lab.droid.Features;
import lab.droid.Haptics;

/**
 * The bench's stand-ins for iPhone's features (lab.droid.Features): a phone with Face ID set up that always
 * recognizes the person, a Messages sheet the person sends, two contacts (one picked), one calendar with one event,
 * speech that hears "hello from the bench", a printer that takes any PDF. Each logs "headless: feature ..." so a run's
 * log shows the app reached iPhone's feature, and the bench's checks can expect those lines.
 */
final class HeadlessFeatures extends Features.Platform {
    static void install() {
        Features.platform = new HeadlessFeatures();
        lab.droid.Nsd.platform = new BenchNsd();
        lab.droid.Ble.platform = new BenchBle();
        Haptics.platform = new Haptics.Platform() {
            public void tap(int kind, float scale) { Droid.log("headless: feature haptic tap " + kind); }
            public void play(long[] t, float[] s, int repeat) { Droid.log("headless: feature vibration " + Arrays.toString(t) + (repeat >= 0 ? " repeating" : "")); }
            public void taps(int[] kinds, float[] scales, int[] at) { Droid.log("headless: feature haptic taps " + Arrays.toString(kinds)); }
            public void stop() { Droid.log("headless: feature vibration stopped"); }
        };
        lab.droid.Background.platform = new lab.droid.Background.Platform() { public void wakeAt(long ms) { if (ms > 0) Droid.log("headless: feature background wake asked for " + new Date(ms)); } };
    }
    private static void log(String s) { Droid.log("headless: feature " + s); }
    private static void later(final Runnable r) { Droid.be.post(r, 300); }

    @Override public int biometrics(boolean allowPasscode) { return 0; }
    @Override public boolean passcode() { return true; }
    @Override public void unlock(String reason, String cancel, boolean pass, final Features.Done<Object[]> done) {
        log("unlock asked: " + reason + (pass ? " (passcode allowed)" : ""));
        later(new Runnable() { public void run() { done.done(new Object[] { 0, null, 2 }); } });
    }
    @Override public void composeSms(String[] to, String body, final Features.Done<Integer> done) {
        log("text compose sheet to " + Arrays.toString(to) + ": " + body);
        later(new Runnable() { public void run() { done.done(1); } });
    }
    static List<String[]> ada() {
        List<String[]> r = new ArrayList<String[]>();
        r.add(ContactsProvider.row("bench-ada", "Ada Lovelace", ContactsProvider.NAME, "Ada Lovelace", "Ada", "Lovelace", null));
        r.add(ContactsProvider.row("bench-ada", "Ada Lovelace", ContactsProvider.PHONE, "+44 20 7946 0123", "2", null, null));
        r.add(ContactsProvider.row("bench-ada", "Ada Lovelace", ContactsProvider.EMAIL, "ada@example.org", "1", null, null));
        return r;
    }
    @Override public void pickContact(String want, final Features.Done<List<String[]>> done) {
        log("contact picker (" + want + ")");
        later(new Runnable() { public void run() { done.done(ada()); } });
    }
    @Override public List<String[]> contacts() {
        List<String[]> r = ada();
        r.add(ContactsProvider.row("bench-alan", "Alan Turing", ContactsProvider.NAME, "Alan Turing", "Alan", "Turing", null));
        r.add(ContactsProvider.row("bench-alan", "Alan Turing", ContactsProvider.PHONE, "+44 161 496 0000", "3", null, null));
        return r;
    }
    private final List<String[]> events = new ArrayList<String[]>();
    {
        long t = (System.currentTimeMillis() / 86400000 + 1) * 86400000 + 9 * 3600000;
        events.add(new String[] { "bench-ev1", "bench-cal", "Dentist", String.valueOf(t), String.valueOf(t + 3600000), "0", "High Street", "Bring the card" });
    }
    @Override public void addEvent(String title, long b, long e, boolean all, String loc, String notes, final Features.Done<Boolean> done) {
        log("event editor: " + title + " at " + new Date(b));
        synchronized (events) { events.add(new String[] { "bench-ev" + (events.size() + 1), "bench-cal", title, String.valueOf(b), String.valueOf(e), all ? "1" : "0", loc, notes }); }
        later(new Runnable() { public void run() { done.done(true); } });
    }
    @Override public List<String[]> calendars() { return Collections.singletonList(new String[] { "bench-cal", "Home", String.valueOf(0xFF1E88E5L), "1", "iPhone" }); }
    @Override public List<String[]> events(long from, long to) {
        List<String[]> r = new ArrayList<String[]>();
        synchronized (events) { for (String[] e : events) if (Long.parseLong(e[3]) < to && Long.parseLong(e[4]) > from) r.add(e); }
        return r;
    }
    @Override public String insertEvent(String cal, String title, long b, long e, boolean all, String loc, String notes) {
        log("calendar insert: " + title);
        String id; synchronized (events) { id = "bench-ev" + (events.size() + 1); events.add(new String[] { id, "bench-cal", title, String.valueOf(b), String.valueOf(e), all ? "1" : "0", loc, notes }); }
        return id;
    }
    @Override public boolean deleteEvent(String id) { synchronized (events) { for (Iterator<String[]> it = events.iterator(); it.hasNext(); ) if (it.next()[0].equals(id)) { it.remove(); return true; } } return false; }
    @Override public boolean speechAvailable() { return true; }
    @Override public void listen(String lang, final boolean partial, boolean offline, final Features.SpeechSink sink) {
        log("speech listening" + (lang == null ? "" : " in " + lang));
        Droid.be.post(new Runnable() { public void run() { sink.ready(); sink.speaking(); sink.level(6f); if (partial) sink.partial("hello from"); } }, 200);
        Droid.be.post(new Runnable() { public void run() { sink.ended(); sink.results(new String[] { "hello from the bench", "hello from the bank" }, new float[] { 0.92f, 0.4f }); } }, 700);
    }
    @Override public void dictate(String lang, String prompt, final Features.Done<String[]> done) {
        log("dictation sheet: " + prompt);
        Droid.be.post(new Runnable() { public void run() { done.done(new String[] { "hello from the bench" }); } }, 600);
    }
    @Override public void brightness(float level) { log("brightness " + (level < 0 ? "back to the person's" : String.valueOf(level))); }
    /** a bench Bluetooth with one heart rate strap: heart rate (notifies 72, 73...), body sensor location (chest), battery 87% */
    static final class BenchBle implements lab.droid.Ble.Platform {
        static final String ID = "8F3C2A10-0000-4000-8000-00BENCHSTRAP".replace("BENCHSTRAP", "0000000001");
        lab.droid.Ble.Link link; int beat = 72;
        public int access() { return 1; }
        public void requestAccess(lab.droid.Features.Done<Boolean> d) { d.done(true); }
        public boolean on() { return true; }
        public void scan(final lab.droid.Ble.Scan s) { log("bluetooth scan");
            byte[] adv = { 2, 0x01, 0x06, 9, 0x09, 'B', 'e', 'n', 'c', 'h', ' ', 'H', 'R', 3, 0x03, 0x0D, 0x18, 5, (byte) 0xFF, 0x59, 0x00, 1, 2 };
            Droid.be.post(new Runnable() { public void run() { s.found(ID, "Bench HR", -58, adv, true); } }, 100); }
        public void stopScan() { log("bluetooth scan stopped"); }
        public void connect(String id, final lab.droid.Ble.Link l) { link = l; log("bluetooth connect " + id); Droid.be.post(new Runnable() { public void run() { l.state(true, 0); } }, 100); }
        public void disconnect(String id) { log("bluetooth disconnect"); final lab.droid.Ble.Link l = link; if (l != null) Droid.be.post(new Runnable() { public void run() { l.state(false, 0); } }, 50); }
        public void discover(String id) {
            java.util.List<lab.droid.Ble.Svc> out = new java.util.ArrayList<lab.droid.Ble.Svc>();
            lab.droid.Ble.Svc hr = new lab.droid.Ble.Svc(); hr.uuid = "180D";
            lab.droid.Ble.Chr m = new lab.droid.Ble.Chr(); m.handle = 1; m.uuid = "2A37"; m.props = 0x10; hr.chars.add(m);
            lab.droid.Ble.Chr loc = new lab.droid.Ble.Chr(); loc.handle = 2; loc.uuid = "2A38"; loc.props = 0x02; hr.chars.add(loc);
            lab.droid.Ble.Svc bat = new lab.droid.Ble.Svc(); bat.uuid = "180F";
            lab.droid.Ble.Chr lv = new lab.droid.Ble.Chr(); lv.handle = 3; lv.uuid = "2A19"; lv.props = 0x12; bat.chars.add(lv);
            out.add(hr); out.add(bat); link.services(out, 0); }
        public void read(String id, int h) { link.read(h, h == 2 ? new byte[] { 1 } : new byte[] { 87 }, 0); }
        public void write(String id, int h, byte[] v, boolean resp) { if (resp) link.wrote(h, 0); }
        public void notify(String id, final int h, boolean on) { log("bluetooth notify " + h + " " + on); link.notifying(h, on, 0);
            if (on) for (int k = 0; k < 3; k++) Droid.be.post(new Runnable() { public void run() { if (link != null) link.changed(h, new byte[] { 0, (byte) beat++ }); } }, 300 + 300 * k); }
        public void readDesc(String id, int h) { link.descRead(h, new byte[0], 0); }
        public void rssi(String id) { link.rssi(-58, 0); }
        public int mtu(String id) { return 185; }
        public String name(String id) { return "Bench HR"; }
    }
    /** a bench network with one service of each type the app looks for: "Bench <type>" at 127.0.0.1:8631 */
    static final class BenchNsd implements lab.droid.Nsd.Platform {
        public Object browse(String type, lab.droid.Nsd.Found f) { log("bonjour search " + type); f.found("Bench " + type.split("\\.")[0].substring(1), type); return type; }
        public void stopBrowse(Object h) { log("bonjour search stopped"); }
        public void resolve(String name, String type, lab.droid.Nsd.Resolved r) {
            try { java.util.Map<String, byte[]> t = new java.util.HashMap<String, byte[]>(); t.put("note", "bench".getBytes()); r.resolved("bench.local.", new java.net.InetAddress[] { java.net.InetAddress.getByName("127.0.0.1") }, 8631, t); }
            catch (Exception e) { r.failed(0); }
        }
        public Object publish(String name, String type, int port, java.util.Map<String, byte[]> txt, lab.droid.Nsd.Published p) { log("bonjour announce " + name + " " + type + " port " + port); p.published(name); return name; }
        public void unpublish(Object h) { log("bonjour announce stopped"); }
    }
    @Override public void print(String job, File f, final Features.Done<Boolean> done) {
        boolean pdf = false;
        try { java.io.FileInputStream in = new java.io.FileInputStream(f); byte[] h = new byte[5]; pdf = in.read(h) == 5 && new String(h, "US-ASCII").equals("%PDF-"); in.close(); } catch (Exception e) {}
        log("print sheet: " + job + ", " + f.length() + " bytes" + (pdf ? " of PDF" : ", NOT a PDF"));
        later(new Runnable() { public void run() { done.done(true); } });
    }
    @Override public boolean alarmClock(long ms, String title) { log("alarm clock " + (ms == 0 ? "cleared" : new Date(ms).toString())); return true; }
}
