package lab.droid;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Telephony;
import android.telephony.SmsMessage;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * An Android SMS spam filter as an iPhone Message Filter extension (IdentityLookup). For each text from an unknown
 * sender, Messages asks the extension (lab.droid.ios.Ext.filter); here the text goes to the app's own SMS_RECEIVED (or
 * SMS_DELIVER) receivers as an ordered broadcast with real PDUs, as Android sends it. A receiver that calls
 * abortBroadcast (how Android spam blockers stop a text) makes it junk; anything else leaves it to Messages.
 * The app can't read the inbox or see texts from people in Contacts: iPhone never shows those to any app.
 */
public final class SmsFilter {
    private SmsFilter() {}
    public static final int NONE = 0, JUNK = 1;

    static String action() {
        if (Droid.res == null) return null;
        String found = null;
        for (Object o : Res.map(Droid.res.manifest.get("receivers")).values())
            if (o instanceof List) {
                if (((List<?>) o).contains(Telephony.Sms.Intents.SMS_RECEIVED_ACTION)) return Telephony.Sms.Intents.SMS_RECEIVED_ACTION;
                if (((List<?>) o).contains(Telephony.Sms.Intents.SMS_DELIVER_ACTION)) found = Telephony.Sms.Intents.SMS_DELIVER_ACTION;
            }
        return found;
    }
    /** the app's receivers hear the text; done gets JUNK or NONE once the last one has finished */
    public static void verdict(String from, String body, final Features.Done<Integer> done) {
        String a = action();
        if (a == null) { done.done(NONE); return; }
        Intent i = new Intent(a);
        i.setPackage(Droid.res.pkg);
        i.putExtra("pdus", SmsMessage.lab$deliver(from, body, System.currentTimeMillis()));
        i.putExtra("format", "3gpp"); i.putExtra("subscription", 0); i.putExtra("android.telephony.extra.SUBSCRIPTION_INDEX", 0);
        Broadcasts.send(Droid.app, i, true, new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent in) { done.done(getAbortBroadcast() ? JUNK : NONE); }
        }, null, -1, null, null);
    }
    /** from a thread other than the app's main one (Messages asks on its own): waits up to waitMs */
    public static int verdictNow(String from, String body, long waitMs) {
        final int[] v = { NONE }; final CountDownLatch l = new CountDownLatch(1);
        verdict(from, body, new Features.Done<Integer>() { public void done(Integer r) { v[0] = r; l.countDown(); } });
        try { if (!l.await(waitMs, TimeUnit.MILLISECONDS)) Droid.log("droid: spam filter: the app took over " + waitMs + " ms; Messages decides"); } catch (InterruptedException e) { }
        Droid.log("droid: spam filter: " + (v[0] == JUNK ? "junk" : "no verdict") + " for a text from " + from);
        return v[0];
    }
}
