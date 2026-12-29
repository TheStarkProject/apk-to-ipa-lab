package lab.lifecheck;

import android.app.Activity;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.ListView;

/** Leak bisect: 200 rows, closed as soon as it shows (no timer). */
public class PageList extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        String[] rows = new String[200];
        for (int i = 0; i < rows.length; i++) rows[i] = "List row " + i;
        ListView lv = new ListView(this); lv.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, rows));
        setContentView(lv);
    }
    @Override protected void onResume() { super.onResume(); finish(); }
}
