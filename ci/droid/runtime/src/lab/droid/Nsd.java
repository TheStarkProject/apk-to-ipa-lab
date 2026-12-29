package lab.droid;

import java.net.InetAddress;
import java.util.Map;

/**
 * Local network services (Android's NsdManager, mDNS / DNS-SD) through the phone's own Bonjour (lab.droid.ios.IosNsd).
 * iPhone browses only the service types the app's Info.plist names (NSBonjourServices, filled in from the app's code by
 * ci/droid/plistextra.py) and asks once for local network access.
 */
public final class Nsd {
    private Nsd() {}
    public interface Found { void found(String name, String type); void lost(String name, String type); void failed(int code); }
    public interface Resolved { void resolved(String host, InetAddress[] addresses, int port, Map<String, byte[]> txt); void failed(int code); }
    public interface Published { void published(String name); void failed(int code); }
    public interface Platform {
        Object browse(String type, Found f);
        void stopBrowse(Object handle);
        void resolve(String name, String type, Resolved r);
        Object publish(String name, String type, int port, Map<String, byte[]> txt, Published p);
        void unpublish(Object handle);
    }
    public static Platform platform;
    /** Android writes "_http._tcp" (perhaps with ".local." or a dot); Bonjour wants "_http._tcp." in "local." */
    public static String type(String t) {
        String s = t.trim();
        if (s.endsWith(".local.")) s = s.substring(0, s.length() - 6); else if (s.endsWith(".local")) s = s.substring(0, s.length() - 5);
        return s.endsWith(".") ? s : s + ".";
    }
}
