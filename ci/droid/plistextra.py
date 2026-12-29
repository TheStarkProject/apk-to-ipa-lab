#!/usr/bin/env python3
"""Extra Info.plist keys for an Android-lite app, from its res.json (manifest part):
     python3 ci/droid/plistextra.py <bundle>/res.json [AndroidManifest.xml]  ->  plist XML fragment on stdout (keys and values only)
- privacy prompts iPhone needs before the runtime may use location, camera, photos or the microphone
  (Android asks with runtime permissions; iPhone shows these sentences in its own prompt)
- the app's custom link schemes (intent filters with <data android:scheme="myapp">) so other apps and Safari can open it
- file types it opens (ACTION_VIEW / ACTION_SEND filters with a mimeType) so "Open in" / the share sheet offer it
- its Documents folder in the Files app (where ACTION_CREATE_DOCUMENT saves land)
- background modes in one list: push (remote-notification) for Firebase Cloud Messaging, audio for media players,
  fetch + the BGTaskScheduler wake (lab.droid.refresh) for apps with alarms, jobs or WorkManager
- the Bonjour service types its code uses (NSBonjourServices) and the local network sentence
- the languages it is translated into (CFBundleLocalizations)
"""
import json, re, sys
from xml.sax.saxutils import escape

def main():
    res = json.load(open(sys.argv[1], encoding="utf-8"))
    man = res.get("manifest", {})
    label = man.get("label") or man.get("package") or "This app"
    if label.startswith("@"):
        nm = label.split("/")[-1]; label = (res.get("values", {}).get("string", {}) or {}).get(nm) or man.get("package") or "This app"
    label = str(label).strip('"')
    perms = set(man.get("permissions") or [])
    out = []
    def key(k, v):
        if isinstance(v, bool): out.append(f"<key>{k}</key><{'true' if v else 'false'}/>")
        else: out.append(f"<key>{k}</key><string>{escape(str(v))}</string>")
    # Privacy sentences. Always present: a converted app can reach these features through code the manifest doesn't
    # declare (Play services location, a camera intent), and iPhone closes an app that asks without the sentence.
    key("NSLocationWhenInUseUsageDescription", f"{label} uses your location for the features that need it, as it does on Android.")
    if perms & {"android.permission.ACCESS_BACKGROUND_LOCATION"}:
        key("NSLocationAlwaysAndWhenInUseUsageDescription", f"{label} uses your location in the background, as it does on Android.")
    key("NSCameraUsageDescription", f"{label} uses the camera to take photos and videos you choose.")
    key("NSPhotoLibraryUsageDescription", f"{label} opens photos and videos you pick.")
    key("NSPhotoLibraryAddUsageDescription", f"{label} saves photos and videos to your library.")
    key("NSMicrophoneUsageDescription", f"{label} records audio for the features that need it.")
    key("NSContactsUsageDescription", f"{label} reads contacts you choose.")
    key("NSMotionUsageDescription", f"{label} reads air pressure and your step count for the features that need them, as it does on Android.")
    key("NSFaceIDUsageDescription", f"{label} uses Face ID to unlock, as it uses your fingerprint or face on Android.")
    key("NSSpeechRecognitionUsageDescription", f"{label} turns what you say into text for the features that need it.")
    # Bonjour (NsdManager, lab.droid.Nsd): iPhone browses and announces only the service types named here, so they come
    # from the app's own code ("_ipp._tcp" and the like in its dex files)
    key("NSLocalNetworkUsageDescription", f"{label} looks for and talks to devices on your local network, as it does on Android.")
    types = set()
    if len(sys.argv) > 2:
        import glob, os
        for dx in glob.glob(os.path.join(os.path.dirname(sys.argv[2]), "*.dex")):
            with open(dx, "rb") as f:
                types |= {m.decode() for m in re.findall(rb"(?<![A-Za-z0-9_.-])(_[a-z0-9][a-z0-9-]{0,14}\._(?:tcp|udp))(?![A-Za-z0-9])", f.read())}
    if types:
        out.append("<key>NSBonjourServices</key><array>" + "".join(f"<string>{escape(t)}</string>" for t in sorted(types)[:64]) + "</array>")
    if perms & {"android.permission.BLUETOOTH", "android.permission.BLUETOOTH_SCAN", "android.permission.BLUETOOTH_CONNECT", "android.permission.BLUETOOTH_ADVERTISE"}:
        key("NSBluetoothAlwaysUsageDescription", f"{label} connects to Bluetooth devices, as it does on Android.")
    if perms & {"android.permission.SCHEDULE_EXACT_ALARM", "android.permission.USE_EXACT_ALARM"}:
        key("NSAlarmKitUsageDescription", f"{label} sets alarms that ring at the time you choose, as it does on Android.")
    if perms & {"android.permission.READ_CALENDAR", "android.permission.WRITE_CALENDAR"}:
        key("NSCalendarsFullAccessUsageDescription", f"{label} reads and adds events in your calendars, as it does on Android.")
    key("NSCalendarsWriteOnlyAccessUsageDescription", f"{label} adds events you choose to your calendar.")
    # one list of background modes (two UIBackgroundModes keys would break the plist)
    comps = man.get("components") or {}
    acts = {a for c in comps.values() for a in (c.get("actions") or [])}
    raw = ""
    if len(sys.argv) > 2:
        try: raw = open(sys.argv[2], encoding="utf-8", errors="replace").read()
        except OSError: pass
    modes = []
    # a media player (foreground media playback, a media browser or session service) keeps playing with the screen off
    if re.search(r"FOREGROUND_SERVICE_MEDIA_PLAYBACK|mediaPlayback|android\.media\.browse\.MediaBrowserService|androidx\.media3\.session\.Media(Session|Library)Service|supportsPictureInPicture=.true.", raw):   # (picture in picture needs it too)
        modes.append("audio")
    # Firebase Cloud Messaging (APNs on iPhone): data-only pushes wake the app in the background
    if acts & {"com.google.firebase.MESSAGING_EVENT", "com.google.android.c2dm.intent.RECEIVE"}:
        modes.append("remote-notification")
    # alarms, jobs and WorkManager run on iPhone's background wakes (lab.droid.Background, lab.droid.ios.IosBackground)
    jobs = any("BIND_JOB_SERVICE" in str(c.get("permission") or "") for c in comps.values()) or any("androidx.work" in k for k in comps) \
        or perms & {"android.permission.RECEIVE_BOOT_COMPLETED", "android.permission.SCHEDULE_EXACT_ALARM", "android.permission.USE_EXACT_ALARM"} \
        or "android.intent.action.BOOT_COMPLETED" in acts or "android.permission.BIND_JOB_SERVICE" in raw
    if jobs:
        modes.append("fetch")
        out.append("<key>BGTaskSchedulerPermittedIdentifiers</key><array><string>lab.droid.refresh</string></array>")
    if modes:
        out.append("<key>UIBackgroundModes</key><array>" + "".join(f"<string>{m}</string>" for m in modes) + "</array>")
    # ProMotion: let animations and render threads run at the screen's 120 Hz, as Android apps do on 120 Hz phones
    key("CADisableMinimumFrameDurationOnPhone", True)
    # Files app: the app's Documents folder (CREATE_DOCUMENT saves), opened in place
    key("UIFileSharingEnabled", True); key("LSSupportsOpeningDocumentsInPlace", True)
    # custom link schemes
    skip = {"http", "https", "file", "content", "android-app", "intent", "package"}
    schemes = []
    for l in man.get("links") or []:
        for d in l.get("data") or []:
            s = (d.get("scheme") or "").strip()
            if s and s.lower() not in skip and not s.startswith("@") and s not in schemes: schemes.append(s)
    if schemes:
        out.append("<key>CFBundleURLTypes</key><array><dict><key>CFBundleURLName</key><string>"
                   + escape(man.get("package", "app")) + ".links</string><key>CFBundleURLSchemes</key><array>"
                   + "".join(f"<string>{escape(s)}</string>" for s in schemes) + "</array></dict></array>")
    # file types it opens
    uti = {"image/*": "public.image", "video/*": "public.movie", "audio/*": "public.audio", "text/plain": "public.plain-text",
           "text/*": "public.text", "application/pdf": "com.adobe.pdf", "text/html": "public.html", "application/zip": "public.zip-archive",
           "application/json": "public.json", "text/csv": "public.comma-separated-values-text", "*/*": "public.data",
           "application/octet-stream": "public.data", "image/jpeg": "public.jpeg", "image/png": "public.png", "text/xml": "public.xml",
           "application/xml": "public.xml", "audio/mpeg": "public.mp3", "video/mp4": "public.mpeg-4", "application/epub+zip": "org.idpf.epub-container"}
    types = []
    for l in man.get("links") or []:
        if not set(l.get("actions") or []) & {"android.intent.action.VIEW", "android.intent.action.SEND", "android.intent.action.SEND_MULTIPLE"}: continue
        for d in l.get("data") or []:
            m = (d.get("mimeType") or "").strip()
            u = uti.get(m) or uti.get(m.split("/")[0] + "/*") if m else None
            if u and u not in types: types.append(u)
    if types:
        out.append("<key>CFBundleDocumentTypes</key><array><dict><key>CFBundleTypeName</key><string>Files</string>"
                   "<key>LSHandlerRank</key><string>Alternate</string><key>CFBundleTypeRole</key><string>Viewer</string>"
                   "<key>LSItemContentTypes</key><array>" + "".join(f"<string>{u}</string>" for u in types) + "</array></dict></array>")
    # the languages the app is translated into (res.py: lang/TAG.json files): iOS then lists them as the app's own, and
    # Settings > the app > Language can set one for this app alone; the runtime picks the texts from the phone's choice
    langs = [l for l in (man.get("languages") or []) if l and l != "en"]
    if langs:
        out.append("<key>CFBundleLocalizations</key><array>" + "".join(f"<string>{escape(l)}</string>" for l in ["en"] + langs) + "</array>")
    print("\n".join(out))

if __name__ == "__main__":
    main()
