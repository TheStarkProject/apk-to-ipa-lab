package lab.featcheck;

import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** A Quick Settings tile: a Control Center control on iPhone (iOS 18); a tap opens the app and runs onClick. */
public class Tile1 extends TileService {
    @Override public void onStartListening() {
        Tile t = getQsTile();
        if (t.getState() == Tile.STATE_UNAVAILABLE) t.setState(Tile.STATE_INACTIVE);
        t.updateTile();
        MainActivity.info("tile listening", "label " + t.getLabel() + ", state " + t.getState());
    }
    @Override public void onClick() {
        Tile t = getQsTile();
        t.setState(t.getState() == Tile.STATE_ACTIVE ? Tile.STATE_INACTIVE : Tile.STATE_ACTIVE);
        t.setSubtitle(t.getState() == Tile.STATE_ACTIVE ? "On" : "Off");
        t.updateTile();
        MainActivity.report("tile click", true, "now " + (t.getState() == Tile.STATE_ACTIVE ? "on" : "off"));
    }
}
