package android.service.quicksettings;

import android.app.Dialog;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.IBinder;

/**
 * A Quick Settings tile. On iPhone it is a Control Center control (iOS 18): tapping it opens the app, which runs
 * onClick here, and the tile's label and on/off state show in Control Center (lab.droid.Tiles).
 */
public class TileService extends Service {
    public static final String ACTION_QS_TILE = "android.service.quicksettings.action.QS_TILE", ACTION_QS_TILE_PREFERENCES = "android.service.quicksettings.action.QS_TILE_PREFERENCES",
        META_DATA_ACTIVE_TILE = "android.service.quicksettings.ACTIVE_TILE", META_DATA_TOGGLEABLE_TILE = "android.service.quicksettings.TOGGLEABLE_TILE",
        EXTRA_STATE = "state";
    Tile lab$tile;
    public void onTileAdded() {}
    public void onTileRemoved() {}
    public void onStartListening() {}
    public void onStopListening() {}
    public void onClick() {}
    public final Tile getQsTile() { if (lab$tile == null) lab$tile = lab.droid.Tiles.tileFor(getClass().getName()); return lab$tile; }
    public final boolean isLocked() { return false; }
    public final boolean isSecure() { return false; }
    public final void unlockAndRun(Runnable r) { if (r != null) r.run(); }
    public final void showDialog(Dialog d) { if (d != null) d.show(); }
    public final void startActivityAndCollapse(Intent i) { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(i); }
    public final void startActivityAndCollapse(PendingIntent p) { try { p.send(); } catch (Exception e) { lab.droid.Droid.report("tile", e); } }
    public final void setStatusIcon(android.graphics.drawable.Icon i, String d) {}
    public static final void requestListeningState(Context c, ComponentName cn) { lab.droid.Tiles.refreshLater(cn == null ? null : cn.getClassName()); }
    @Override public IBinder onBind(Intent i) { return null; }
}
