package lab.lifecheck;

import android.app.Activity;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.ListView;

/** Leak bisect: 200 rows, closed 300 ms after it opens by a Handler (as PageActivity, without the view's own timer). */
public class PageList extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        String[] rows = new String[200];
        for (int i = 0; i < rows.length; i++) rows[i] = "List row " + i;
        ListView lv = new ListView(this); lv.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, rows));
        setContentView(lv);
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(new Runnable() { public void run() { finish(); } }, 300);
    }
}
