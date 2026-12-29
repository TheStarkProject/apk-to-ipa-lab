package lab.lifecheck;

import android.app.Activity;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.ListView;

/** A screen of 200 rows that closes itself a moment after it opens (the long run opens one every second). */
public class PageActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        String[] rows = new String[200];
        int r = getIntent().getIntExtra("round", 0);
        for (int i = 0; i < rows.length; i++) rows[i] = "Round " + r + ", row " + i;
        ListView lv = new ListView(this); lv.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, rows));
        setContentView(lv);
        lv.postDelayed(new Runnable() { public void run() { finish(); } }, 300);
    }
}
