# Android-lite: OrganicMaps

android.jar: /usr/local/lib/android/sdk/platforms/android-38.0-beta1/android.jar
assets: 180 files in the APK, 0 under names that start with a dot
own APK kept for native code: 97M
dex2jar: patched NewTransformer.java into dex-ir-2.4.39.jar
dex2jar: 2 dex files -> 4317 classes
ctorfix: 581 pass-through constructors added where R8 builds an object with an ancestor's constructor (the class's own constructor stays unrun)
ctorfix: 684 shared return tails copied onto their paths in 387 methods
ctorfix: 1 methods with mixed-up value kinds repaired, 0 with too small a max stack, 213 new arrays given a slot of their own
ctorfix: 581 constructors put back in 538 classes
java library: 33 newer members added to dalvik/system/VMRuntime, java/net/NetworkInterface, java/util/Locale, libcore/io/BlockGuardOs, sun/misc/Unsafe
MobiVM boxing fix: ios/arm64/librobovm-core.a: 6 instructions changed (numbers near Integer.MAX_VALUE box without a crash)
MobiVM boxing fix: ios/arm64-simulator/librobovm-core.a: 6 instructions changed (numbers near Integer.MAX_VALUE box without a crash)
MobiVM boxing fix: ios/x86_64-simulator/librobovm-core.a: 2 instructions changed
MobiVM argument fix: ios/arm64/librobovm-core.a: 30 instructions changed (booleans, bytes, chars and shorts take their own size on the stack)
MobiVM argument fix: ios/arm64-simulator/librobovm-core.a: 30 instructions changed (booleans, bytes, chars and shorts take their own size on the stack)
app classes: 4441 (dropped 0 that the runtime provides)
native methods given Java bodies: 0; library loads routed: 1; native methods with no stand-in: 457
compat: 13 missing methods rewritten, 0 without helper, 0 classes absent from the rt
java resources: 86 files from the APK added to app.jar
coverage: 99.8% (48627 of 48735 framework uses), 24 missing classes, 52 missing members
## Not covered yet: Android classes in the app's code (uses; some may sit on paths it never takes)
- android.net.MailTo (6)
- android.location.GnssStatus (4)
- android.location.GpsStatus (4)
- android.view.ScrollFeedbackProvider (3)
- android.accessibilityservice.AccessibilityServiceInfo (2)
- android.app.ApplicationExitInfo (2)
- android.app.Presentation (2)
- android.graphics.drawable.AnimatedStateListDrawable (2)
- android.graphics.drawable.DrawableContainer$DrawableContainerState (2)
- android.graphics.text.PositionedGlyphs (2)
- android.location.GnssStatus$Callback (2)
- android.net.ssl.EchConfigList (2)
- android.net.ssl.EchConfigMismatchException (2)
- android.view.RoundedCorner (2)
- android.app.AppComponentFactory (1)
- android.drm.DrmManagerClient (1)
- android.graphics.drawable.ColorStateListDrawable (1)
- android.graphics.text.TextRunShaper (1)
- android.location.GpsSatellite (1)
- android.media.MediaDrm (1)
- android.os.ParcelFormatException (1)
- android.view.SoundEffectConstants (1)

## Google Play services on iPhone

Google's own server checks (sign-in tokens, Play Integrity, purchase signatures) are never faked: they fail, and the developer checks with Apple instead.

| Feature | On iPhone | Developer setup |
|---|---|---|
| Fused location | works: Core Location | nothing (the location prompt sentence is added) |
| Google Sign-In | works as Sign in with Apple: the account's ID token is Apple's | Sign in with Apple capability; your server checks the token with Apple (audience = bundle id), not Google |

### Entitlements to turn on when signing

The IPA is unsigned. In your Apple developer account turn these capabilities on for the bundle id, and sign with this entitlements file:

- `com.apple.developer.applesignin`: Sign in with Apple

```xml
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
  <key>com.apple.developer.applesignin</key><array><string>Default</string></array>
</dict></plist>
```
verify: 0 of 27769 app methods have code the JVM cannot map
lx: translated and assembled on Linux (36M for both iPhone and Simulator)
autostub: 37 classes generated (44 overrides inherited from the runtime), 53 members added, 0 filled in
JDK classes used at run time that the iPhone runtime lacks: 0

## Linux test run (headless Android-lite)
exit 0
SUMMARY: FAIL (app errors logged)

## Steps
- `wait 3000` -> ok
- `shot 01-launch` -> saved 01-launch.png
- `dump 01-launch` -> saved 01-launch.tree.txt
- `wait 3000` -> ok
- `shot 02-later` -> saved 02-later.png

## Missing Android features hit

## App errors (first line of each)
- droid-crash: Application.onCreate: java.lang.UnsatisfiedLinkError: no organicmaps in java.library.path: /usr/java/packages/lib:/usr/lib64:/lib64:/lib:/usr/lib
- droid-crash: start app.organicmaps.SplashActivity: java.lang.NullPointerException: Cannot invoke "app.organicmaps.sdk.display.DisplayManager.isCarDisplayUsed()" because the return value of "app.organicmaps.MwmApplication.getDisplayManager()" is null

## Smoothness
- idle layouts: 0 in 1 s (0 views measured)
- idle main thread: longest task 0 ms, 0 over 16 ms
- full relayout: 0.3 ms, 13 views measured
- one-view relayout: 0.27 ms, 9 views measured

## Notes (system actions)

## Log (last 200 lines)
```
droid: start app.organicmaps density 3.0 screen 1170x2289
D/WM-WrkMgrInitializer: Initializing WorkManager with default configuration.
D/WM-PackageManagerHelper: androidx.work.impl.background.systemjob.SystemJobService enabled
D/WM-Schedulers: Created SystemJobScheduler and enabled SystemJobService
D/WM-ForceStopRunnable: The default process name was not specified.
D/WM-ForceStopRunnable: Performing cleanup operations.
droid-gms: Play services stand-in ready (location, push, sign-in, billing on Apple's services)
I/LogsManager: Logging started
I/MwmApplication: (main) Initializing application
droid-crash: Application.onCreate: java.lang.UnsatisfiedLinkError: no organicmaps in java.library.path: /usr/java/packages/lib:/usr/lib64:/lib64:/lib:/usr/lib
	at java.base/java.lang.ClassLoader.loadLibrary(ClassLoader.java:2434)
	at java.base/java.lang.Runtime.loadLibrary0(Runtime.java:818)
	at java.base/java.lang.System.loadLibrary(System.java:2006)
	at lab.natives.Natives.loadLibrary(Natives.java:33)
	at app.organicmaps.sdk.OrganicMaps.<clinit>(Unknown Source)
	at app.organicmaps.MwmApplication.onCreate(Unknown Source)
	at lab.droid.Droid$8.run(Droid.java:224)
	at lab.droid.Droid.guard(Droid.java:513)
	at lab.droid.Droid.boot(Droid.java:224)
	at lab.droid.Droid.start(Droid.java:58)
	at lab.droid.headless.Main.main(Main.java:70)

D/AppCompatDelegate: Checking for metadata for AppLocalesMetadataHolderService : Service not found
D/ViewUtils: Could not find method makeOptionalFitsSystemWindows. Oh well...
D/WM-PackageManagerHelper: Skipping component enablement for androidx.work.impl.background.systemalarm.RescheduleReceiver
droid-crash: start app.organicmaps.SplashActivity: java.lang.NullPointerException: Cannot invoke "app.organicmaps.sdk.display.DisplayManager.isCarDisplayUsed()" because the return value of "app.organicmaps.MwmApplication.getDisplayManager()" is null
	at app.organicmaps.SplashActivity.onResume(Unknown Source)
	at android.app.Activity.performResume(Activity.java:131)
	at android.app.Activity.performCreate(Activity.java:114)
	at lab.droid.Droid$13.run(Droid.java:354)
	at lab.droid.Droid.guard(Droid.java:513)
	at lab.droid.Droid.create(Droid.java:337)
	at lab.droid.Droid$12.run(Droid.java:295)
	at lab.droid.headless.HeadlessBackend.run0(HeadlessBackend.java:140)
	at lab.droid.headless.HeadlessBackend.run(HeadlessBackend.java:127)

## Not covered yet: Android parts the app called while running (calls)
- none: everything it called on the test run is covered

## Errors the runtime caught (the app kept going)
- start app.organicmaps.SplashActivity: java.lang.NullPointerException: Cannot invoke "app.organicmaps.sdk.display.DisplayManager.isCarDisplayUsed()" because the return value of "app.organicmaps.MwmAppl (3)
- Application.onCreate: java.lang.UnsatisfiedLinkError: no organicmaps in java.library.path: /usr/java/packages/lib:/usr/lib64:/lib64:/lib:/usr/lib (3)
missing parts: 0 Android parts called but not translated; 6 errors caught; 1 native libraries; 99.8% of Android uses covered
