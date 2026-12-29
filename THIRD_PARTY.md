# Third-party code

The lab's own code is under the MIT licence in [LICENSE](LICENSE). The files below came from other projects
and keep their own licences. They are not covered by the MIT licence.

## Included in this repo

| File | From | Licence | Notes |
|---|---|---|---|
| `ci/droid/runtime/fonts/Roboto-Regular.ttf`, `Roboto-Medium.ttf`, `Roboto-Bold.ttf` | Roboto 2.138, Google | Apache 2.0 | Bundled into translated apps as their default font. |
| `ci/droid/d2j/NewTransformer.java` | dex2jar (ThexXTURBOXx/dex2jar) | Apache 2.0 | Patched copy; the lab's change is marked "apk-to-ipa lab" in the file. Compiled into dex2jar at build time. |
| `ci/natives/lx/angle/LICENSE-ANGLE.txt` | ANGLE (Google, github.com/google/angle) | BSD 3-Clause | ANGLE's licence text, copied into each app that gets ANGLE (below). |
| `ci/droid/runtime/jdkstubs/org/json/*.java` | Android Open Source Project (`libcore/json`) | Apache 2.0 | Copyright headers kept. Used only by the Linux test build (the iPhone build gets `org.json` from MobiVM's runtime library). |
| `ci/natives/lx/probe/stb_image.h` | stb (nothings/stb) v2.34 | Public domain or MIT, your choice | Used only by a test probe. |
| `ci/notices/licenses/` | Apache 2.0 text; ThreeTen backport, Godot, LÖVE, Ren'Py, React Native and Butterscotch licence files | Each file's own | Licence texts the converter copies into the apps it builds (see below). |
| `ci/gamemaker/ios/ios_runner.c` | Modelled on Butterscotch's `src/android/main.c` (ButterscotchRunner/Butterscotch) | AGPL-3.0 (upstream) | Because it is based on AGPL code, treat this file as AGPL-3.0, not MIT. See the note below. |

The Google ads engine calls in `ci/droid/runtime/adsengine` were written by the lab from Google's published Android ads
library (the call numbers it answers); microG's open source ads code (Apache 2.0) was read as a reference only, and
none of its text is copied in.

`ci/droid/runtime/jdkstubs/org/xmlpull/` holds stubs with the same members as the XmlPull v1 API, written for the
Linux test build only. The Android runtime under `ci/droid/runtime/src` is the lab's own code that follows
Android's public API names; no Android Open Source Project source text was found in it (the `org.json` copies above
are the one exception, and they stay outside the iPhone build).

## Downloaded at build time (not in this repo)

The workflows fetch these when they run. Each keeps its own licence, so check the project before you
redistribute anything built with it.

- Apktool (iBotPeaches/Apktool): Apache 2.0
- dex2jar (ThexXTURBOXx/dex2jar): Apache 2.0
- APKEditor (REAndroid/APKEditor): Apache 2.0
- bundletool (google/bundletool): Apache 2.0
- MobiVM / RoboVM: its runtime library, VM, Cocoa Touch and Objective-C bindings (which go into apps) are Apache 2.0,
  with NOTICE files; its compiler (which only runs at build time) is GPL 2.0
- ThreeTen backport (ThreeTen/threetenbp): BSD 3-Clause, put into apps that use `java.time`
- MoltenVK (KhronosGroup/MoltenVK): Apache 2.0, put into apps that draw with Vulkan
- Butterscotch GameMaker runner (ButterscotchRunner/Butterscotch): AGPL-3.0
- ANGLE (Google's OpenGL ES on Metal), as Godot's prebuilt static iPhone build (godotengine/godot-angle-static, MIT;
  ANGLE itself BSD 3-Clause, with zlib (zlib licence) and xxHash (BSD 2-Clause) inside): linked into
  `Frameworks/libLabGL.dylib` of apps that draw with OpenGL ES; its licence goes into the app beside it. For the
  Simulator the lab builds the same sources itself with `ci/natives/lx/angle/sim.patch` (workflow `angle-ios`)
- stb_image and stb_image_write (nothings/stb): public domain or MIT, your choice
- Google Mobile Ads SDK and User Messaging Platform for iOS (Google): only for apps that use Google's ads. Google's
  own terms apply (developers.google.com/admob/terms and the AdMob policies), and its open source parts (OpenSSL,
  nanopb, TCMalloc, Open Measurement, CCTZ) keep their licences, which the build copies beside the SDK
- Engine and tool routes (Godot, LÖVE, cocos2d-x, Ren'Py, AssetRipper, GDRE Tools, UEViewer, CUE4Parse and others
  named in `.github/workflows`): see each project

## What this means for converted apps

An IPA the lab builds contains the app you converted plus parts of the tools above (for example the Roboto fonts
and the Android-lite runtime, or the Butterscotch runner for GameMaker games). The original app keeps its own
licence and copyright; the lab's MIT licence does not cover it. IPAs from the GameMaker route include Butterscotch,
so the runner in them falls under AGPL-3.0, and their notice points to its exact source.

Every IPA from the Android, libGDX and engine (Godot, LÖVE, GameMaker, Ren'Py, React Native) routes carries a
`licenses/` folder (in the app, or in its bundle for Android apps) with `THIRD-PARTY-NOTICES.txt` and the licence
texts of the parts above that went into it, written by `ci/notices/notices.py`. Apache 2.0, BSD, MIT and zlib ask
for that when copies are passed on.

Converting an app does not give you the right to share it. If your copy of this repo is public, the APKs you send
to it and the IPAs it builds are public downloads too: only send apps you are allowed to share, or keep your copy
private.
