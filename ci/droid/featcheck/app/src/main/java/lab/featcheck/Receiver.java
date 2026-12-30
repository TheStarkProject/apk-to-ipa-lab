package lab.featcheck;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import androidx.core.app.RemoteInput;

public class Receiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        if ("lab.featcheck.DONE".equals(a)) MainActivity.report("notification button", true, "Mark done ran");
        else if ("lab.featcheck.REPLY".equals(a)) { Bundle r = RemoteInput.getResultsFromIntent(i); CharSequence t = r == null ? null : r.getCharSequence("reply_text"); MainActivity.report("notification reply", t != null, "typed: " + t); }
        else if ("lab.featcheck.ALARM".equals(a)) MainActivity.report("alarm", true, "rang");
        else if ("lab.featcheck.SENT".equals(a)) MainActivity.report("sms send", true, "the person sent it");
    }
}
