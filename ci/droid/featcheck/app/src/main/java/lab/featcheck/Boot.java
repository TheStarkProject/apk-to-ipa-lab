package lab.featcheck;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class Boot extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) { MainActivity.info("boot completed", "told to schedule again"); }
}
