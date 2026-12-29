package lab.droid.ios;

import java.io.File;
import java.util.*;
import lab.droid.ContactsProvider;
import lab.droid.Droid;
import lab.droid.Features;
import org.robovm.apple.avfoundation.*;
import org.robovm.apple.contacts.*;
import org.robovm.apple.contactsui.*;
import org.robovm.apple.coregraphics.CGColor;
import org.robovm.apple.eventkit.*;
import org.robovm.apple.eventkitui.*;
import org.robovm.apple.foundation.*;
import org.robovm.apple.localauthentication.*;
import org.robovm.apple.messageui.*;
import org.robovm.apple.speech.*;
import org.robovm.apple.uikit.*;
import org.robovm.objc.block.*;

/**
 * lab.droid.Features on iPhone: Face ID / Touch ID / passcode (LocalAuthentication), the Messages compose sheet, the
 * contact picker and Contacts, the event editor and calendars (EventKit), speech recognition (Speech), the screen's
 * brightness and the print sheet. Sheets show over the app's screen; their delegates are kept until they close.
 */
final class IosFeatures extends Features.Platform {
    private final IosExtras x;
    private final Set<Object> keep = Collections.synchronizedSet(new HashSet<Object>());
    private IosFeatures(IosExtras x) { this.x = x; }
    static void install(IosExtras x) { Features.platform = new IosFeatures(x); }

    private static void main(Runnable r) { if (NSThread.isCurrentThreadMainThread()) r.run(); else NSOperationQueue.getMainQueue().addOperation(r); }

    // ---- permission prompts ----
    @Override public int access(String what) {
        if ("contacts".equals(what)) {
            CNAuthorizationStatus s = CNContactStore.getAuthorizationStatusForEntityType(CNEntityType.Contacts);
            return s == CNAuthorizationStatus.NotDetermined ? 0 : s == CNAuthorizationStatus.Authorized || s.value() == 4 /* limited */ ? 1 : -1;
        }
        if ("calendar".equals(what)) {
            EKAuthorizationStatus s = EKEventStore.getAuthorizationStatusForEntityType(EKEntityType.Event);
            return s == EKAuthorizationStatus.NotDetermined ? 0 : s == EKAuthorizationStatus.FullAccess || s == EKAuthorizationStatus.Authorized ? 1 : -1;
        }
        return 1;
    }
    @Override public void requestAccess(String what, final Features.Done<Boolean> done) {
        VoidBlock2<Boolean, NSError> cb = new VoidBlock2<Boolean, NSError>() { public void invoke(final Boolean ok, NSError e) { main(new Runnable() { public void run() { done.done(ok); } }); } };
        if ("contacts".equals(what)) contacts.requestAccessForEntityType(CNEntityType.Contacts, cb);
        else if ("calendar".equals(what)) events().requestFullAccessToEvents(cb);
        else done.done(true);
    }

    // ---- unlocking ----
    private LAContext unlocking;
    @Override public int biometrics(boolean allowPasscode) {
        LAContext c = new LAContext();
        try { if (c.canEvaluatePolicy(allowPasscode ? LAPolicy.DeviceOwnerAuthentication : LAPolicy.DeviceOwnerAuthenticationWithBiometrics)) return 0; }
        catch (NSErrorException e) {
            long code = e.getError().getCode();
            if (code == -7) return 11;   // biometry not enrolled
            if (code == -5) return 14;   // no passcode
            if (code == -8) return 0;    // locked out: the sheet itself asks for the passcode
            return c.getBiometryType() == LABiometryType.None || c.getBiometryType() == LABiometryType.TypeNone ? 12 : 1;
        }
        return 12;
    }
    @Override public boolean passcode() {
        try { return new LAContext().canEvaluatePolicy(LAPolicy.DeviceOwnerAuthentication); } catch (NSErrorException e) { return false; }
    }
    @Override public void unlock(final String reason, final String cancelTitle, final boolean allowPasscode, final Features.Done<Object[]> done) {
        main(new Runnable() { public void run() {
            if (unlocking != null) unlocking.invalidate();
            final LAContext c = new LAContext(); unlocking = c;
            if (cancelTitle != null) c.setLocalizedCancelTitle(cancelTitle);
            if (!allowPasscode) c.setLocalizedFallbackTitle("");   // only the app's own cancel button, as on Android
            final LAPolicy policy = allowPasscode ? LAPolicy.DeviceOwnerAuthentication : LAPolicy.DeviceOwnerAuthenticationWithBiometrics;
            c.evaluatePolicy(policy, reason == null || reason.isEmpty() ? "Unlock" : reason, new VoidBlock2<Boolean, NSError>() { public void invoke(final Boolean ok, final NSError e) {
                main(new Runnable() { public void run() {
                    if (unlocking == c) unlocking = null;
                    if (ok) { done.done(new Object[] { 0, null, 2 }); return; }
                    long code = e == null ? -1 : e.getCode(); String msg = e == null ? "Not recognized" : e.getLocalizedDescription();
                    int a = code == -2 ? (cancelTitle != null ? 13 : 10) : code == -4 || code == -9 ? 5 : code == -8 ? 7 : code == -7 ? 11 : code == -6 ? 12 : code == -5 ? 14 : code == -3 ? 13 : 2;
                    done.done(new Object[] { a, msg, 0 });
                }});
            }});
        }});
    }
    @Override public void cancelUnlock() { main(new Runnable() { public void run() { if (unlocking != null) { unlocking.invalidate(); unlocking = null; } } }); }

    // ---- messages ----
    @Override public void composeSms(final String[] to, final String body, final Features.Done<Integer> done) {
        main(new Runnable() { public void run() {
            if (!MFMessageComposeViewController.canSendText()) { done.done(-1); return; }
            final MFMessageComposeViewController c = new MFMessageComposeViewController();
            if (to != null && to.length > 0) c.setRecipients(Arrays.asList(to));
            if (body != null) c.setBody(body);
            MFMessageComposeViewControllerDelegate d = new MFMessageComposeViewControllerDelegateAdapter() {
                @Override public void didFinish(MFMessageComposeViewController v, final MFMessageComposeResult r) {
                    keep.remove(this);
                    v.dismissViewController(true, null);
                    done.done(r == MFMessageComposeResult.Sent ? 1 : r == MFMessageComposeResult.Cancelled ? 0 : -1);
                }
            };
            keep.add(d); c.setMessageComposeDelegate(d);
            x.present(c);
        }});
    }

    // ---- contacts ----
    private final CNContactStore contacts = new CNContactStore();
    private static final List<CNContactPropertyKey> KEYS = Arrays.asList(CNContactPropertyKey.Identifier, CNContactPropertyKey.GivenName, CNContactPropertyKey.FamilyName,
        CNContactPropertyKey.MiddleName, CNContactPropertyKey.NamePrefix, CNContactPropertyKey.NameSuffix, CNContactPropertyKey.Nickname, CNContactPropertyKey.OrganizationName,
        CNContactPropertyKey.JobTitle, CNContactPropertyKey.PhoneNumbers, CNContactPropertyKey.EmailAddresses, CNContactPropertyKey.PostalAddresses, CNContactPropertyKey.UrlAddresses,
        CNContactPropertyKey.Birthday, CNContactPropertyKey.ThumbnailImageData);
    @Override public void pickContact(final String want, final Features.Done<List<String[]>> done) {
        main(new Runnable() { public void run() {
            CNContactPickerViewController p = new CNContactPickerViewController();
            // a phone number or e-mail picker: only contacts that have one can be chosen, as on Android
            if ("phone".equals(want)) p.setPredicateForEnablingContact(new NSPredicate("phoneNumbers.@count > 0", new NSArray<NSObject>()));
            else if ("email".equals(want)) p.setPredicateForEnablingContact(new NSPredicate("emailAddresses.@count > 0", new NSArray<NSObject>()));
            CNContactPickerDelegate d = new CNContactPickerDelegateAdapter() {
                @Override public void didCancel(CNContactPickerViewController v) { keep.remove(this); done.done(null); }
                @Override public void didSelectContact(CNContactPickerViewController v, CNContact c) { keep.remove(this); done.done(rows(c)); }
            };
            keep.add(d); p.setDelegate(d);
            x.present(p);
        }});
    }
    @Override public List<String[]> contacts() {
        if (access("contacts") <= 0) return null;
        List<String[]> out = new ArrayList<String[]>(); Set<String> seen = new HashSet<String>();
        try {
            NSArray<CNContainer> cs = contacts.getContainersMatchingPredicate(null);
            for (CNContainer k : cs) {
                for (CNContact c : contacts.getUnifiedContactsMatchingPredicate(CNContact.getPredicateForContactsInContainer(k.getIdentifier()), KEYS))
                    if (seen.add(c.getIdentifier())) out.addAll(rows(c));
            }
        } catch (Throwable t) { Droid.log("droid: contacts read: " + t); }
        return out;
    }
    private File photoDir;
    private List<String[]> rows(CNContact c) {
        String id = c.getIdentifier();
        // built here, not with CNContactFormatter: that needs keys we don't fetch and throws CNPropertyNotFetchedException,
        // which ends the app (Feat Check in the Simulator, Dec 29)
        String name = join(join(c.getNamePrefix(), c.getGivenName(), " "), join(join(c.getMiddleName(), c.getFamilyName(), " "), c.getNameSuffix(), " "), " ").trim();
        if (name == null || name.isEmpty()) name = c.getOrganizationName();
        if (name == null || name.isEmpty()) name = c.getEmailAddresses().size() > 0 ? String.valueOf(c.getEmailAddresses().get(0).getValue()) : c.getPhoneNumbers().size() > 0 ? c.getPhoneNumbers().get(0).getValue().getStringValue() : "";
        String photo = null;
        try {
            NSData img = c.getThumbnailImageData();
            if (img != null) {
                if (photoDir == null) { photoDir = new File(new File(x.be.dataDir(), "cache"), "contact-photos"); photoDir.mkdirs(); }
                File f = new File(photoDir, Long.toHexString(lab.droid.RowsProvider.id(id)) + ".jpg");
                if (!f.isFile()) img.write(f, true);
                photo = f.getPath();
            }
        } catch (Throwable t) { /* the picker's contact may not carry its picture */ }
        List<String[]> r = new ArrayList<String[]>();
        r.add(ContactsProvider.row(id, name, ContactsProvider.NAME, name, c.getGivenName(), c.getFamilyName(), photo));
        for (CNLabeledValue<CNPhoneNumber> p : c.getPhoneNumbers()) { String[] t = type(p.getLabel(), "phone"); r.add(ContactsProvider.row(id, name, ContactsProvider.PHONE, p.getValue().getStringValue(), t[0], t[1], photo)); }
        for (CNLabeledValue<String> e : c.getEmailAddresses()) { String[] t = type(e.getLabel(), "email"); r.add(ContactsProvider.row(id, name, ContactsProvider.EMAIL, String.valueOf(e.getValue()), t[0], t[1], photo)); }
        for (CNLabeledValue<CNPostalAddress> a : c.getPostalAddresses()) {
            CNPostalAddress v = a.getValue(); String[] t = type(a.getLabel(), "postal");
            String full = join(v.getStreet(), join(v.getCity(), join(v.getState(), join(v.getPostalCode(), v.getCountry(), " "), ", "), ", "), "\n");
            r.add(ContactsProvider.row(id, name, ContactsProvider.POSTAL, full, t[0], t[1], photo));
        }
        if (c.getOrganizationName() != null && !c.getOrganizationName().isEmpty()) r.add(ContactsProvider.row(id, name, ContactsProvider.ORG, c.getOrganizationName(), "1", null, photo));
        for (CNLabeledValue<String> u : c.getUrlAddresses()) r.add(ContactsProvider.row(id, name, ContactsProvider.WEBSITE, String.valueOf(u.getValue()), "7", null, photo));
        NSDateComponents b = c.getBirthday();
        if (b != null && b.getMonth() > 0 && b.getMonth() < 13) {
            String d = (b.getYear() > 0 && b.getYear() < 9999 ? String.format(Locale.ROOT, "%04d-", b.getYear()) : "--") + String.format(Locale.ROOT, "%02d-%02d", b.getMonth(), b.getDay());
            r.add(ContactsProvider.row(id, name, ContactsProvider.EVENT, d, "3", null, photo));   // TYPE_BIRTHDAY
        }
        return r;
    }
    private static String join(String a, String b, String sep) { if (a == null || a.isEmpty()) return b == null ? "" : b; if (b == null || b.isEmpty()) return a; return a + sep + b; }
    /** an iPhone label as Android's TYPE (and LABEL for a custom one) */
    private static String[] type(String label, String kind) {
        String l = label == null ? "" : label;
        if (l.contains("Mobile") || l.contains("iPhone")) return new String[] { "2", null };
        if (l.contains("Home")) return new String[] { kind.equals("phone") && l.contains("Fax") ? "5" : "1", null };
        if (l.contains("Work")) return new String[] { kind.equals("phone") ? (l.contains("Fax") ? "4" : "3") : "2", null };
        if (l.contains("Main")) return new String[] { "12", null };
        if (l.contains("Pager")) return new String[] { "6", null };
        if (l.contains("Other") || l.isEmpty()) return new String[] { kind.equals("phone") ? "7" : "3", null };
        return new String[] { "0", CNLabeledValue.getLocalizedLabel(l) };   // TYPE_CUSTOM with its label
    }

    // ---- calendar ----
    private EKEventStore store;
    private synchronized EKEventStore events() { if (store == null) store = new EKEventStore(); return store; }
    @Override public void addEvent(final String title, final long begin, final long end, final boolean allDay, final String location, final String notes, final Features.Done<Boolean> done) {
        main(new Runnable() { public void run() {
            EKEventStore s = events();
            EKEvent e = new EKEvent(s);
            if (title != null) e.setTitle(title);
            e.setStartDate(new NSDate(new java.util.Date(begin))); e.setEndDate(new NSDate(new java.util.Date(end))); e.setAllDay(allDay);
            if (location != null) e.setLocation(location);
            if (notes != null) e.setNotes(notes);
            EKEventEditViewController v = new EKEventEditViewController();
            v.setEventStore(s); v.setEvent(e);
            EKEventEditViewDelegate d = new EKEventEditViewDelegateAdapter() {
                @Override public void didComplete(EKEventEditViewController c, EKEventEditViewAction a) {
                    keep.remove(this); c.dismissViewController(true, null); done.done(a == EKEventEditViewAction.Saved);
                }
            };
            keep.add(d); v.setEditViewDelegate(d);
            x.present(v);
        }});
    }
    @Override public List<String[]> calendars() {
        if (access("calendar") <= 0) return null;
        List<String[]> out = new ArrayList<String[]>();
        for (EKCalendar c : events().getCalendars(EKEntityType.Event))
            out.add(new String[] { c.getCalendarIdentifier(), c.getTitle(), String.valueOf(argb(c.getCGColor())), c.allowsContentModifications() ? "1" : "0", c.getSource() == null ? "iPhone" : c.getSource().getTitle() });
        return out;
    }
    private static long argb(CGColor c) {
        try { double[] k = c.getComponentsD(); if (k.length >= 3) return 0xFF000000L | ((long) (k[0] * 255) << 16) | ((long) (k[1] * 255) << 8) | (long) (k[2] * 255); } catch (Throwable t) {}
        return 0xFF1E88E5L;
    }
    private static long ms(NSDate d) { return d == null ? 0 : (long) (d.getTimeIntervalSince1970() * 1000); }
    @Override public List<String[]> events(long from, long to) {
        if (access("calendar") <= 0) return null;
        List<String[]> out = new ArrayList<String[]>();
        EKEventStore s = events();
        // EventKit answers at most about four years at a time
        for (long a = from; a < to; a += 3L * 365 * 86400000) {
            long b = Math.min(to, a + 3L * 365 * 86400000);
            NSArray<EKEvent> es = s.getEvents(s.getPredicateForEvents(new NSDate(new java.util.Date(a)), new NSDate(new java.util.Date(b)), null));
            // each occurrence of a repeating event gets its own id (the event's id and its start)
            if (es != null) for (EKEvent e : es) out.add(new String[] { e.getEventIdentifier() + "@" + ms(e.getStartDate()), e.getCalendar().getCalendarIdentifier(), e.getTitle(),
                String.valueOf(ms(e.getStartDate())), String.valueOf(ms(e.getEndDate())), e.isAllDay() ? "1" : "0", e.getLocation(), e.getNotes() });
        }
        return out;
    }
    @Override public String insertEvent(String calendarId, String title, long begin, long end, boolean allDay, String location, String notes) {
        if (access("calendar") <= 0) return null;
        try {
            EKEventStore s = events(); EKEvent e = new EKEvent(s);
            EKCalendar cal = null; if (calendarId != null) for (EKCalendar c : s.getCalendars(EKEntityType.Event)) if (c.getCalendarIdentifier().equals(calendarId)) cal = c;
            e.setCalendar(cal != null ? cal : s.getDefaultCalendarForNewEvents());
            e.setTitle(title == null ? "" : title); e.setStartDate(new NSDate(new java.util.Date(begin))); e.setEndDate(new NSDate(new java.util.Date(end))); e.setAllDay(allDay);
            if (location != null) e.setLocation(location);
            if (notes != null) e.setNotes(notes);
            s.saveEvent(e, EKSpan.ThisEvent, true);
            return e.getEventIdentifier() + "@" + begin;
        } catch (Throwable t) { Droid.log("droid: calendar insert: " + t); return null; }
    }
    @Override public boolean deleteEvent(String id) {
        try {
            EKEventStore s = events(); int at = id.lastIndexOf('@');
            EKEvent e = s.getEvent(at > 0 ? id.substring(0, at) : id);
            return e != null && s.removeEvent(e, EKSpan.ThisEvent, true);
        } catch (Throwable t) { Droid.log("droid: calendar delete: " + t); return false; }
    }

    // ---- speech ----
    private AVAudioEngine engine; private SFSpeechRecognitionTask task; private SFSpeechAudioBufferRecognitionRequest req;
    @Override public boolean speechAvailable() { try { return new SFSpeechRecognizer().isAvailable(); } catch (Throwable t) { return false; } }
    @Override public void listen(final String language, final boolean partial, final boolean offline, final Features.SpeechSink sink) {
        SFSpeechRecognizer.requestAuthorization(new VoidBlock1<SFSpeechRecognizerAuthorizationStatus>() { public void invoke(final SFSpeechRecognizerAuthorizationStatus st) {
            main(new Runnable() { public void run() {
                if (st != SFSpeechRecognizerAuthorizationStatus.Authorized) { sink.error(9); return; }
                start(language, partial, offline, sink);
            }});
        }});
    }
    private void start(String language, boolean partial, boolean offline, final Features.SpeechSink sink) {
        stop1(true);
        try {
            SFSpeechRecognizer r = language == null ? new SFSpeechRecognizer() : new SFSpeechRecognizer(new NSLocale(language.replace('-', '_')));
            if (!r.isAvailable()) { sink.error(language == null ? 2 : 12); return; }
            AVAudioSession a = AVAudioSession.getSharedInstance();
            a.setCategory(AVAudioSessionCategory.PlayAndRecord, AVAudioSessionCategoryOptions.DefaultToSpeaker.set(AVAudioSessionCategoryOptions.AllowBluetooth));
            a.setActive(true);
            req = new SFSpeechAudioBufferRecognitionRequest();
            req.setShouldReportPartialResults(true);   // also gives the "speaking" signal
            if (offline && r.supportsOnDeviceRecognition()) req.setRequiresOnDeviceRecognition(true);
            final SFSpeechAudioBufferRecognitionRequest rq = req;
            engine = new AVAudioEngine();
            AVAudioInputNode in = engine.getInputNode();
            final boolean[] spoke = { false };
            in.installTapOnBus(0, 1024, in.getOutputFormatForBus(0), new VoidBlock2<AVAudioPCMBuffer, AVAudioTime>() { public void invoke(AVAudioPCMBuffer b, AVAudioTime t) { rq.appendAudioPCMBuffer(b); } });
            engine.prepare(); engine.start();
            sink.ready();
            final boolean wantPartial = partial;
            task = r.recognitionTask(rq, new VoidBlock2<SFSpeechRecognitionResult, NSError>() { public void invoke(final SFSpeechRecognitionResult res, final NSError e) {
                main(new Runnable() { public void run() {
                    if (res != null) {
                        if (!spoke[0]) { spoke[0] = true; sink.speaking(); }
                        if (!res.isFinal()) { if (wantPartial) sink.partial(res.getBestTranscription().getFormattedString()); return; }
                        NSArray<SFTranscription> ts = res.getTranscriptions(); String[] texts = new String[Math.max(1, ts.size())]; float[] conf = new float[texts.length];
                        for (int i = 0; i < ts.size(); i++) { texts[i] = ts.get(i).getFormattedString(); float sum = 0; int n = 0; for (SFTranscriptionSegment s : ts.get(i).getSegments()) { sum += s.getConfidence(); n++; } conf[i] = n == 0 ? 0 : sum / n; }
                        if (ts.size() == 0) texts[0] = res.getBestTranscription().getFormattedString();
                        stop1(false); sink.ended(); sink.results(texts, conf);
                    } else if (e != null) {
                        stop1(false);
                        long c = e.getCode();
                        sink.error(c == 1110 ? 7 : c == 203 || c == 1101 ? 6 : c == 1700 ? 9 : 5);   // no speech, timeout, not allowed, other
                    }
                }});
            }});
        } catch (Throwable t) { Droid.log("droid: speech: " + t); stop1(true); sink.error(3); }
    }
    @Override public void stopListening(final boolean cancel) {
        main(new Runnable() { public void run() {
            if (cancel) { stop1(true); return; }
            if (engine != null) { try { engine.stop(); engine.getInputNode().removeTapOnBus(0); } catch (Throwable t) {} engine = null; }
            if (req != null) req.endAudio();   // the final result follows
        }});
    }
    private void stop1(boolean cancel) {
        if (engine != null) { try { engine.stop(); engine.getInputNode().removeTapOnBus(0); } catch (Throwable t) {} engine = null; }
        if (req != null) { req.endAudio(); req = null; }
        if (task != null) { if (cancel) task.cancel(); task = null; }
    }
    /** RECOGNIZE_SPEECH: a small sheet showing what it hears, with Done and Cancel */
    @Override public void dictate(final String language, final String prompt, final Features.Done<String[]> done) {
        main(new Runnable() { public void run() {
            final UIAlertController a = new UIAlertController(prompt == null ? "Listening\u2026" : prompt, "Speak now", UIAlertControllerStyle.Alert);
            final String[][] heard = { null }; final boolean[] over = { false };
            final Runnable finish = new Runnable() { public void run() { if (over[0]) return; over[0] = true; a.dismissViewController(true, null); done.done(heard[0]); } };
            a.addAction(new UIAlertAction("Cancel", UIAlertActionStyle.Cancel, new VoidBlock1<UIAlertAction>() { public void invoke(UIAlertAction b) { stop1(true); if (!over[0]) { over[0] = true; done.done(null); } } }));
            a.addAction(new UIAlertAction("Done", UIAlertActionStyle.Default, new VoidBlock1<UIAlertAction>() { public void invoke(UIAlertAction b) {
                stopListening(false);
                // the final words come a moment later; what was heard so far counts if they don't
                org.robovm.apple.dispatch.DispatchQueue.getMainQueue().after(1500, java.util.concurrent.TimeUnit.MILLISECONDS, new Runnable() { public void run() { if (!over[0]) { over[0] = true; stop1(true); done.done(heard[0]); } } });
            } }));
            x.present(a);
            listen(language, true, false, new Features.SpeechSink() {
                public void ready() {}
                public void speaking() {}
                public void level(float db) {}
                public void ended() {}
                public void partial(String t) { a.setMessage(t); heard[0] = new String[] { t }; }
                public void results(String[] t, float[] c) { heard[0] = t; finish.run(); }
                public void error(int code) { if (code == 9) a.setMessage("Allow Speech Recognition for this app in Settings to use your voice here"); else finish.run(); }
            });
        }});
    }

    // ---- screen ----
    private float personBrightness = -1;
    @Override public void brightness(final float level) {
        main(new Runnable() { public void run() {
            UIScreen s = UIScreen.getMainScreen();
            if (level < 0) { if (personBrightness >= 0) { s.setBrightness(personBrightness); personBrightness = -1; } return; }
            if (personBrightness < 0) personBrightness = (float) s.getBrightness();
            s.setBrightness(level);
        }});
    }

    // ---- print ----
    @Override public void print(final String jobName, final File file, final Features.Done<Boolean> done) {
        main(new Runnable() { public void run() { x.whenFree(new Runnable() { public void run() {
            if (!UIPrintInteractionController.isPrintingAvailable()) { done.done(false); return; }
            UIPrintInteractionController pc = UIPrintInteractionController.getSharedPrintController();
            UIPrintInfo info = new UIPrintInfo(new NSDictionary<NSString, NSObject>()); info.setJobName(jobName == null ? "Document" : jobName); info.setOutputType(UIPrintInfoOutputType.General);
            pc.setPrintInfo(info); pc.setPrintingItem(new NSURL(file));
            pc.present(true, new VoidBlock3<UIPrintInteractionController, Boolean, NSError>() { public void invoke(UIPrintInteractionController c, final Boolean ok, NSError e) { main(new Runnable() { public void run() { done.done(ok); } }); } });
        }}); }});
    }
    @Override public boolean alarmClock(long wallMs, String title) { return IosAlarm.set(wallMs, title); }
}
