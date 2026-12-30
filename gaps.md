# Missing parts: Organic Maps

Stopped by: native code (organicmaps) that the Linux test run can't load. Fixable: yes on iPhone where the native-code translation covers that library.

app.organicmaps 2026.12.26-2-Google · converted 2026-12-30 14:44 UTC · [run](https://github.com/TheStarkProject/apk-to-ipa-lab/actions/runs/52772167569)

**0 Android parts called but not translated; 6 errors caught; 1 native libraries; 99.8% of Android uses covered**

These are the parts of the app the translator could not turn into working iPhone code. To get them covered, copy the block at the end and send it to Claude.

## Phone-wide jobs that became part of iPhone

- Home screen widgets: iPhone widgets (small, medium, large). They show what the app last drew, refreshed when the app draws again or every 15 minutes; a tap opens the app at what was tapped (a button that works quietly on Android, like 'add one', opens the app too). Moving parts (lists that scroll, flipping pages, clocks that tick) show as a still picture. Needs a Mac build (the widget part is Swift).
- Share target: an entry in the iPhone share sheet, which runs the app's sharing screen. Work it starts after the sheet closes (a long upload) may be stopped by iPhone. It carries its own copy of the app's program (about 45 MB more in the IPA).

## Errors the runtime caught

- Application.onCreate: java.lang.UnsatisfiedLinkError: no organicmaps in java.library.path: /usr/java/packages/lib:/usr/lib64:/lib64:/lib:/usr/lib (3x)
- start app.organicmaps.SplashActivity: java.lang.NullPointerException: Cannot invoke "app.organicmaps.sdk.display.DisplayManager.isCarDisplayUsed()" because the return value of "app.organicmaps.MwmApplication.getDisplayMa (3x)

## In the app's code but not reached on the test run

These are stand-ins too; they matter when a screen the test didn't open uses them.

- `android.location.GpsStatus.getSatellites()` from d20.<init>, d20.a
- `android.graphics.Paint.isElegantTextHeight()` from km0.hashCode, km0.toString
- `android.view.KeyEvent.getKeyData()` from ze0.g, ze0.h
- `android.view.ViewParent.requestSendAccessibilityEvent()` from ca.c, ca.f
- `android.widget.TextView.getTextClassifier()` from z5.getTextClassifier, androidx.appcompat.widget.AppCompatTextView.getTextClassifier
- `android.widget.TextView.setTextClassifier()` from z5.setTextClassifier, androidx.appcompat.widget.AppCompatTextView.setTextClassifier
- `android.accessibilityservice.AccessibilityServiceInfo.getSettingsActivityName()` from od0.c
- `android.app.Activity.onMultiWindowModeChanged()` from ej.onMultiWindowModeChanged
- `android.app.Activity.requestDragAndDropPermissions()` from g6.a
- `android.app.ApplicationExitInfo.getReason()` from xy.a
- `android.app.ApplicationExitInfo.getTimestamp()` from xy.a
- `android.app.Notification$Builder.setShortCriticalText()` from l0.f
- `android.app.Presentation.<init>` from app.organicmaps.sdk.car.renderer.CarPresentation.<init>
- `android.app.Service.dump()` from androidx.car.app.CarAppService.dump
- `android.app.job.JobInfo$Builder.setTraceTag()` from q01.a
- `android.content.Context.bindService()` from yj.b
- `android.content.res.Resources.parseBundleExtra()` from an0.d
- `android.drm.DrmManagerClient.release()` from ok0.m
- `android.graphics.Bitmap.createBitmap()` from p41.a
- `android.graphics.drawable.AnimatedStateListDrawable.addTransition()` from ce0.a
- `android.graphics.drawable.ColorStateListDrawable.getColorStateList()` from t7.c
- `android.graphics.drawable.Drawable.createFromXmlInner()` from pi.a
- `android.graphics.drawable.DrawableContainer$DrawableContainerState.getChild()` from ad1.f
- `android.graphics.drawable.DrawableContainer$DrawableContainerState.getChildCount()` from ad1.f
- `android.graphics.drawable.Icon.createWithAdaptiveBitmapContentUri()` from i0.a
- `android.graphics.drawable.Icon.getResPackage()` from l4.k
- `android.graphics.drawable.Icon.getUri()` from l4.t
- `android.graphics.drawable.Icon.setTintMode()` from x1.A
- `android.graphics.text.PositionedGlyphs.getFont()` from c51.d
- `android.graphics.text.PositionedGlyphs.glyphCount()` from c51.d
- `android.graphics.text.TextRunShaper.shapeTextRun()` from c51.d
- `android.location.GnssStatus.getSatelliteCount()` from t10.a
- `android.location.GnssStatus.usedInFix()` from t10.b
- `android.location.GpsSatellite.usedInFix()` from d20.b
- `android.location.GpsStatus.getTimeToFirstFix()` from ob0.onGpsStatusChanged
- `android.location.LocationManager.addGpsStatusListener()` from jb0.call
- `android.location.LocationManager.getGpsStatus()` from ob0.onGpsStatusChanged
- `android.location.LocationManager.registerGnssStatusCallback()` from i0.d
- `android.location.LocationManager.registerGnssStatusCallback()` from xa.o
- `android.location.LocationManager.removeGpsStatusListener()` from app.organicmaps.sdk.location.LocationHelper.unsubscribeFromGnssStatusUpdates
- ... and 42 more (all in gaps.json)

## Android classes the runtime lacks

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
- android.view.textclassifier.TextClassificationManager (1)
- android.view.textclassifier.TextClassifier (1)

## Google Play services

| Feature | On iPhone | Developer setup |
|---|---|---|
| Fused location | works: Core Location | nothing (the location prompt sentence is added) |
| Google Sign-In | works as Sign in with Apple: the account's ID token is Apple's | Sign in with Apple capability; your server checks the token with Apple (audience = bundle id), not Google |

## Native libraries

- `liborganicmaps.so`

```
liborganicmaps.so: code 15964 KB, data 339 KB, 26745 pointers, 3113 exports, ADRP re-aimed 19067, canary loads 0, thread pointer stubs 8818, unwind table fixes 108
  note: lookup tables of distances into the writable data (switches that pick a pointer): 2 re-aimed
  note: x18 (cleared by Apple's kernel): 2 instructions moved to stubs that keep it per thread
  note: Java functions called the Android way (stack arguments in 8-byte slots, small return values widened): 96
imports: 319 bound (204 shim), 0 missing
```

## Send this back

Copy everything in the box and send it to Claude to get these parts into the translator.

```text
APK2IPA missing-parts feedback v1
app: Organic Maps | package app.organicmaps | version 2026.12.26-2-Google | sdk 29-36
converter: eb1626cbfd | 2026-12-30 14:44 UTC | https://github.com/TheStarkProject/apk-to-ipa-lab/actions/runs/52772167569
summary: 0 Android parts called but not translated; 6 errors caught; 1 native libraries; 99.8% of Android uses covered
verdict: Stopped by: native code (organicmaps) that the Linux test run can't load. Fixable: yes on iPhone where the native-code translation covers that library.
errors:
  Application.onCreate: java.lang.UnsatisfiedLinkError: no organicmaps in java.library.path: /usr/java/packages/lib:/usr/lib64:/lib64:/lib:/usr/lib x3
  start app.organicmaps.SplashActivity: java.lang.NullPointerException: Cannot invoke "app.organicmaps.sdk.display.DisplayManager.isCarDisplayUsed()" because the return value of "app.organicmaps.MwmApplication.getDisplayMa x3
reached-not-called:
  android.location.GpsStatus.getSatellites()
  android.graphics.Paint.isElegantTextHeight()
  android.view.KeyEvent.getKeyData()
  android.view.ViewParent.requestSendAccessibilityEvent()
  android.widget.TextView.getTextClassifier()
  android.widget.TextView.setTextClassifier()
  android.accessibilityservice.AccessibilityServiceInfo.getSettingsActivityName()
  android.app.Activity.onMultiWindowModeChanged()
  android.app.Activity.requestDragAndDropPermissions()
  android.app.ApplicationExitInfo.getReason()
  android.app.ApplicationExitInfo.getTimestamp()
  android.app.Notification$Builder.setShortCriticalText()
  android.app.Presentation.<init>
  android.app.Service.dump()
  android.app.job.JobInfo$Builder.setTraceTag()
  android.content.Context.bindService()
  android.content.res.Resources.parseBundleExtra()
  android.drm.DrmManagerClient.release()
  android.graphics.Bitmap.createBitmap()
  android.graphics.drawable.AnimatedStateListDrawable.addTransition()
  android.graphics.drawable.ColorStateListDrawable.getColorStateList()
  android.graphics.drawable.Drawable.createFromXmlInner()
  android.graphics.drawable.DrawableContainer$DrawableContainerState.getChild()
  android.graphics.drawable.DrawableContainer$DrawableContainerState.getChildCount()
  android.graphics.drawable.Icon.createWithAdaptiveBitmapContentUri()
  android.graphics.drawable.Icon.getResPackage()
  android.graphics.drawable.Icon.getUri()
  android.graphics.drawable.Icon.setTintMode()
  android.graphics.text.PositionedGlyphs.getFont()
  android.graphics.text.PositionedGlyphs.glyphCount()
  android.graphics.text.TextRunShaper.shapeTextRun()
  android.location.GnssStatus.getSatelliteCount()
  android.location.GnssStatus.usedInFix()
  android.location.GpsSatellite.usedInFix()
  android.location.GpsStatus.getTimeToFirstFix()
  android.location.LocationManager.addGpsStatusListener()
  android.location.LocationManager.getGpsStatus()
  android.location.LocationManager.registerGnssStatusCallback()
  android.location.LocationManager.registerGnssStatusCallback()
  android.location.LocationManager.removeGpsStatusListener()
  ... and 42 more
missing-classes:
  android.net.MailTo (6)
  android.location.GnssStatus (4)
  android.location.GpsStatus (4)
  android.view.ScrollFeedbackProvider (3)
  android.accessibilityservice.AccessibilityServiceInfo (2)
  android.app.ApplicationExitInfo (2)
  android.app.Presentation (2)
  android.graphics.drawable.AnimatedStateListDrawable (2)
  android.graphics.drawable.DrawableContainer$DrawableContainerState (2)
  android.graphics.text.PositionedGlyphs (2)
  android.location.GnssStatus$Callback (2)
  android.net.ssl.EchConfigList (2)
  android.net.ssl.EchConfigMismatchException (2)
  android.view.RoundedCorner (2)
  android.app.AppComponentFactory (1)
  android.drm.DrmManagerClient (1)
  android.graphics.drawable.ColorStateListDrawable (1)
  android.graphics.text.TextRunShaper (1)
  android.location.GpsSatellite (1)
  android.media.MediaDrm (1)
  android.os.ParcelFormatException (1)
  android.view.SoundEffectConstants (1)
  android.view.textclassifier.TextClassificationManager (1)
  android.view.textclassifier.TextClassifier (1)
native:
  liborganicmaps.so
iphone-parts:
  Home screen widgets
  Share target
end
```
