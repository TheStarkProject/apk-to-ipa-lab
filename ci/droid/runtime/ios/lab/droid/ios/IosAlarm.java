package lab.droid.ios;

import java.io.File;
import lab.droid.Droid;
import org.robovm.apple.foundation.NSBundle;
import org.robovm.rt.bro.Bro;
import org.robovm.rt.bro.annotation.Bridge;
import org.robovm.rt.bro.annotation.Library;
import org.robovm.rt.bro.ptr.BytePtr;

/** AlarmManager.setAlarmClock as an iPhone alarm (AlarmKit, iOS 26) through Frameworks/libLabAlarm.dylib (ci/droid/appex.py). */
@Library("LabAlarm")
final class IosAlarm {
    private IosAlarm() {}
    private static boolean bound, tried;
    private static synchronized boolean bind() {
        if (tried) return bound; tried = true;
        File fw = new File(NSBundle.getMainBundle().getBundlePath(), "Frameworks");
        if (!new File(fw, "libLabAlarm.dylib").isFile()) return false;
        try { Bro.addSearchPath(fw.getPath()); Bro.bind(IosAlarm.class); bound = true; } catch (Throwable t) { Droid.log("droid: iPhone alarms unavailable: " + t); }
        return bound;
    }
    @Bridge(symbol = "lab_alarm_set", optional = true) private static native int lab_alarm_set(double epoch, BytePtr title);
    static boolean set(long wallMs, String title) {
        if (!bind()) return false;
        try { return lab_alarm_set(wallMs <= 0 ? 0 : wallMs / 1000.0, BytePtr.toBytePtrZ(title == null ? "Alarm" : title, java.nio.charset.Charset.forName("UTF-8"))) == 1; }
        catch (Throwable t) { Droid.log("droid: iPhone alarm: " + t); return false; }
    }
}
