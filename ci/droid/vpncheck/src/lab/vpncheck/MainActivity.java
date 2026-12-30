package lab.vpncheck;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.VpnService;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** VPN Check: Connect asks for the VPN (VpnService.prepare) and starts CheckVpn; the service's broadcasts show its state. */
public class MainActivity extends Activity {
    static final String STATUS = "lab.vpncheck.STATUS";
    TextView status;
    final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { status.setText("VPN: " + i.getStringExtra("state")); }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(48, 48, 48, 48);
        status = new TextView(this); status.setTextSize(22); status.setText("VPN: off");
        Button connect = new Button(this); connect.setText("Connect");
        Button disconnect = new Button(this); disconnect.setText("Disconnect");
        l.addView(status); l.addView(connect); l.addView(disconnect);
        setContentView(l);
        connect.setOnClickListener(v -> {
            Intent ask = VpnService.prepare(this);
            if (ask != null) startActivityForResult(ask, 1); else onActivityResult(1, RESULT_OK, null);
        });
        disconnect.setOnClickListener(v -> startService(new Intent(this, CheckVpn.class).setAction(CheckVpn.DISCONNECT)));
        registerReceiver(receiver, new IntentFilter(STATUS));
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        if (request != 1) return;
        if (result != RESULT_OK) { status.setText("VPN: not allowed"); return; }
        status.setText("VPN: starting");
        startService(new Intent(this, CheckVpn.class).setAction(CheckVpn.CONNECT).putExtra("upstream", "1.1.1.1"));
    }

    @Override protected void onDestroy() { unregisterReceiver(receiver); super.onDestroy(); }
}
