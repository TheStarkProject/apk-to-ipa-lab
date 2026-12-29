package lab.lifecheck;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

/** Leak bisect: one line of text, closed as soon as it shows (no timer, no list). */
public class PagePlain extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        TextView t = new TextView(this); t.setText("Plain round " + getIntent().getIntExtra("round", 0));
        setContentView(t);
    }
    @Override protected void onResume() { super.onResume(); finish(); }
}
