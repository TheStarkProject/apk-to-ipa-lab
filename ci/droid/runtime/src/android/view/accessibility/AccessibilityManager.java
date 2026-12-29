package android.view.accessibility;

import java.util.concurrent.CopyOnWriteArrayList;

/** On the iPhone "enabled" means a screen reader is on (VoiceOver: lab.droid.Droid.screenReader); apps that build their
 *  accessibility tree only then (Flutter) start when it turns on, as on Android with TalkBack. */
public final class AccessibilityManager {
    public interface AccessibilityStateChangeListener { void onAccessibilityStateChanged(boolean enabled); }
    public interface TouchExplorationStateChangeListener { void onTouchExplorationStateChanged(boolean enabled); }
    private static final CopyOnWriteArrayList<AccessibilityStateChangeListener> STATE = new CopyOnWriteArrayList<AccessibilityStateChangeListener>();
    private static final CopyOnWriteArrayList<TouchExplorationStateChangeListener> TOUCH = new CopyOnWriteArrayList<TouchExplorationStateChangeListener>();
    private static final CopyOnWriteArrayList<AccessibilityServicesStateChangeListener> SERVICES = new CopyOnWriteArrayList<AccessibilityServicesStateChangeListener>();
    private static final AccessibilityManager ONE = new AccessibilityManager();
    public static AccessibilityManager lab$get() { return ONE; }
    /** the screen reader turned on or off (main thread): every listener hears it */
    public static void lab$changed(boolean on) {
        for (AccessibilityStateChangeListener l : STATE) try { l.onAccessibilityStateChanged(on); } catch (Throwable t) { lab.droid.Droid.report("accessibility listener", t); }
        for (TouchExplorationStateChangeListener l : TOUCH) try { l.onTouchExplorationStateChanged(on); } catch (Throwable t) { lab.droid.Droid.report("accessibility listener", t); }
        for (AccessibilityServicesStateChangeListener l : SERVICES) try { l.onAccessibilityServicesStateChanged(ONE); } catch (Throwable t) { lab.droid.Droid.report("accessibility listener", t); }
    }
    public boolean isEnabled() { return lab.droid.Droid.screenReader; }
    public boolean isTouchExplorationEnabled() { return lab.droid.Droid.screenReader; }
    public java.util.List<Object> getEnabledAccessibilityServiceList(int t) { return new java.util.ArrayList<Object>(); }
    public java.util.List<Object> getInstalledAccessibilityServiceList() { return new java.util.ArrayList<Object>(); }
    public boolean addAccessibilityStateChangeListener(AccessibilityStateChangeListener l) { return l != null && STATE.addIfAbsent(l); }
    public boolean removeAccessibilityStateChangeListener(AccessibilityStateChangeListener l) { return STATE.remove(l); }
    public void addAccessibilityStateChangeListener(AccessibilityStateChangeListener l, android.os.Handler h) { addAccessibilityStateChangeListener(l); }
    public boolean addTouchExplorationStateChangeListener(TouchExplorationStateChangeListener l) { return l != null && TOUCH.addIfAbsent(l); }
    public boolean removeTouchExplorationStateChangeListener(TouchExplorationStateChangeListener l) { return TOUCH.remove(l); }
    public void addTouchExplorationStateChangeListener(TouchExplorationStateChangeListener l, android.os.Handler h) { addTouchExplorationStateChangeListener(l); }
    public void sendAccessibilityEvent(AccessibilityEvent e) { lab.droid.Droid.a11yContentChanged(); }
    public void interrupt() {}
    public int getRecommendedTimeoutMillis(int ms, int flags) { return ms; }
    public interface AccessibilityServicesStateChangeListener { void onAccessibilityServicesStateChanged(AccessibilityManager m); }
    public void addAccessibilityServicesStateChangeListener(java.util.concurrent.Executor e, AccessibilityServicesStateChangeListener l) { if (l != null) SERVICES.addIfAbsent(l); }
    public void addAccessibilityServicesStateChangeListener(AccessibilityServicesStateChangeListener l) { if (l != null) SERVICES.addIfAbsent(l); }
    public boolean removeAccessibilityServicesStateChangeListener(AccessibilityServicesStateChangeListener l) { return SERVICES.remove(l); }
}
