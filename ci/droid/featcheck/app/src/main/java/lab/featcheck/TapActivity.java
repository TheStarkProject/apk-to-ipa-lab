package lab.featcheck;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

public class TapActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        TextView t = new TextView(this); t.setTextSize(20); t.setPadding(24, 120, 24, 24);
        String from = getIntent().getStringExtra("from");
        t.setText("notification".equals(from) ? "PASS notification tap: opened the screen it was for" : "Opened");
        if ("notification".equals(from)) MainActivity.report("notification tap", true, "opened TapActivity");
        setContentView(t);
    }
}
