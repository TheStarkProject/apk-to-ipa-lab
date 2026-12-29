package lab.lifecheck;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

/** Leak bisect: one line of text, closed 300 ms after it opens by the view's own timer (as PageActivity, without the list). */
public class PagePlain extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        TextView t = new TextView(this); t.setText("Plain round " + getIntent().getIntExtra("round", 0));
        setContentView(t);
        t.postDelayed(new Runnable() { public void run() { finish(); } }, 300);
    }
}
