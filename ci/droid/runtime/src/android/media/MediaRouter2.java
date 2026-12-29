package android.media;

import java.util.*;
import java.util.concurrent.Executor;

/** Android 11's media router: on iPhone the only route is the phone's own output (AirPlay is chosen by the system). */
public final class MediaRouter2 {
    private static MediaRouter2 one;
    private final RoutingController system = new RoutingController();
    MediaRouter2() {}
    public static synchronized MediaRouter2 getInstance(android.content.Context c) { if (one == null) one = new MediaRouter2(); return one; }
    public void registerRouteCallback(Executor e, RouteCallback cb, RouteDiscoveryPreference p) {}
    public void unregisterRouteCallback(RouteCallback cb) {}
    public boolean showSystemOutputSwitcher() { return false; }
    public void setRouteListingPreference(RouteListingPreference p) {}
    public List<MediaRoute2Info> getRoutes() { return Collections.singletonList(MediaRoute2Info.PHONE); }
    public void registerTransferCallback(Executor e, TransferCallback cb) {}
    public void unregisterTransferCallback(TransferCallback cb) {}
    public void registerControllerCallback(Executor e, ControllerCallback cb) {}
    public void unregisterControllerCallback(ControllerCallback cb) {}
    public void setOnGetControllerHintsListener(OnGetControllerHintsListener l) {}
    public void transferTo(MediaRoute2Info r) {}
    public void stop() {}
    public RoutingController getSystemController() { return system; }
    public RoutingController getController(String id) { return system.getId().equals(id) ? system : null; }
    public List<RoutingController> getControllers() { return Collections.singletonList(system); }

    public abstract static class RouteCallback {
        public RouteCallback() {}
        public void onRoutesAdded(List<MediaRoute2Info> r) {}
        public void onRoutesRemoved(List<MediaRoute2Info> r) {}
        public void onRoutesChanged(List<MediaRoute2Info> r) {}
        public void onRoutesUpdated(List<MediaRoute2Info> r) {}
    }
    public abstract static class TransferCallback {
        public TransferCallback() {}
        public void onTransfer(RoutingController a, RoutingController b) {}
        public void onTransferFailure(MediaRoute2Info r) {}
        public void onStop(RoutingController c) {}
    }
    public abstract static class ControllerCallback {
        public ControllerCallback() {}
        public void onControllerUpdated(RoutingController c) {}
    }
    public interface OnGetControllerHintsListener { android.os.Bundle onGetControllerHints(MediaRoute2Info r); }
    public class RoutingController {
        RoutingController() {}
        public String getId() { return "SYSTEM_SESSION"; }
        public android.os.Bundle getControlHints() { return null; }
        public List<MediaRoute2Info> getSelectedRoutes() { return Collections.singletonList(MediaRoute2Info.PHONE); }
        public List<MediaRoute2Info> getSelectableRoutes() { return Collections.emptyList(); }
        public List<MediaRoute2Info> getDeselectableRoutes() { return Collections.emptyList(); }
        public int getVolumeHandling() { return 0; }
        public int getVolumeMax() { return 15; }
        public int getVolume() { return 10; }
        public boolean isReleased() { return false; }
        public void selectRoute(MediaRoute2Info r) {}
        public void deselectRoute(MediaRoute2Info r) {}
        public void setVolume(int v) {}
        public void release() {}
        @Override public String toString() { return "RoutingController{system}"; }
    }
}
