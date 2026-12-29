package lab.featcheck;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Telephony;
import android.telephony.SmsMessage;

/** An SMS spam blocker as Android ones are written: read the PDUs, abort the broadcast for spam. On iPhone this is the
 *  app's Message Filter extension, which Messages asks about texts from unknown senders. */
public class Spam extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        StringBuilder body = new StringBuilder(); String from = null;
        for (SmsMessage m : Telephony.Sms.Intents.getMessagesFromIntent(i)) { if (m == null) continue; from = m.getOriginatingAddress(); body.append(m.getMessageBody()); }
        if (body.toString().contains("WIN")) { abortBroadcast(); MainActivity.report("spam filter junk", true, "blocked " + from + ": " + body); }
        else MainActivity.report("spam filter clean", "Bank".equals(from) && body.toString().endsWith("can hold"),   // a name as sender, a text in two parts
            "let through " + from + ": " + body.length() + " characters");
    }
}
