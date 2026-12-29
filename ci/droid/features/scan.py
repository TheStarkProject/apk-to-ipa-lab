#!/usr/bin/env python3
"""Which Android features an app uses, from its manifest (decoded by apktool) and the class names in its dex files.
  scan.py <decoded apktool dir> <apk> <name>   -> one JSON line {name, features: [...]} on stdout
The feature list is what ci/droid/features/rank.py counts across the wide survey's apps, to build the iPhone
mappings most-used first. A feature counts when the app declares it (manifest) or its code names the class."""
import json, re, sys, zipfile, os

d, apk, name = sys.argv[1:4]
man = open(os.path.join(d, "AndroidManifest.xml"), encoding="utf-8", errors="replace").read()
xml = ""
for root, _, files in os.walk(os.path.join(d, "res")):
    if "/xml" in root:
        for f in files:
            try: xml += open(os.path.join(root, f), encoding="utf-8", errors="replace").read()
            except OSError: pass
dex = b""
with zipfile.ZipFile(apk) as z:
    for n in z.namelist():
        if re.fullmatch(r"classes\d*\.dex", n): dex += z.read(n)

def perm(p): return ('android.permission.' + p + '"') in man
def act(a): return ('"' + a + '"') in man
def cls(*names): return any(("L" + n + ";").encode() in dex or ("L" + n + "$").encode() in dex for n in names)
def pkg(*names): return any(("L" + n + "/").encode() in dex for n in names)

F = {
  "quick_settings_tile": act("android.service.quicksettings.action.QS_TILE"),
  "app_shortcuts_static": 'android.app.shortcuts' in man,
  "app_shortcuts_dynamic": cls("android/content/pm/ShortcutManager", "androidx/core/content/pm/ShortcutManagerCompat"),
  "pin_shortcut": b"requestPinShortcut" in dex,
  "autofill_service": "android.permission.BIND_AUTOFILL_SERVICE" in man,
  "credential_provider": "android.permission.BIND_CREDENTIAL_PROVIDER_SERVICE" in man,
  "credential_manager_client": pkg("androidx/credentials"),
  "documents_provider": act("android.content.action.DOCUMENTS_PROVIDER"),
  "workmanager": pkg("androidx/work"),
  "jobscheduler": cls("android/app/job/JobScheduler"),
  "alarm_exact": perm("SCHEDULE_EXACT_ALARM") or perm("USE_EXACT_ALARM"),
  "alarm_manager": cls("android/app/AlarmManager"),
  "alarm_clock_app": "android.intent.action.SET_ALARM" in man or b"setAlarmClock" in dex,
  "foreground_service": perm("FOREGROUND_SERVICE"),
  "boot_completed": "android.intent.action.BOOT_COMPLETED" in man,
  "notifications_post": perm("POST_NOTIFICATIONS") or cls("android/app/NotificationManager", "androidx/core/app/NotificationManagerCompat"),
  "notification_channels": cls("android/app/NotificationChannel"),
  "notification_actions": cls("android/app/Notification$Action", "androidx/core/app/NotificationCompat$Action"),
  "notification_reply": cls("android/app/RemoteInput", "androidx/core/app/RemoteInput"),
  "notification_progress_ongoing": b"setOngoing" in dex and b"setProgress" in dex,
  "notification_listener": "BIND_NOTIFICATION_LISTENER_SERVICE" in man,
  "health_connect": pkg("androidx/health/connect"),
  "google_fit": pkg("com/google/android/gms/fitness"),
  "activity_recognition": perm("ACTIVITY_RECOGNITION"),
  "step_counter": b"TYPE_STEP_COUNTER" in dex or "android.sensor.step_counter" in man,
  "android_auto": "com.google.android.gms.car.application" in man or pkg("androidx/car/app"),
  "media_browser_service": act("android.media.browse.MediaBrowserService") or act("androidx.media3.session.MediaSessionService"),
  "wear_companion": pkg("com/google/android/gms/wearable"),
  "picture_in_picture": "supportsPictureInPicture=\"true\"" in man,
  "nfc": perm("NFC"),
  "nfc_hce": "android.nfc.cardemulation.action.HOST_APDU_SERVICE" in man,
  "bluetooth_le": perm("BLUETOOTH_SCAN") or perm("BLUETOOTH_CONNECT") or cls("android/bluetooth/le/BluetoothLeScanner"),
  "bluetooth_classic": perm("BLUETOOTH") and not cls("android/bluetooth/le/BluetoothLeScanner"),
  "biometric": perm("USE_BIOMETRIC") or perm("USE_FINGERPRINT") or pkg("androidx/biometric"),
  "device_credential_lock": cls("android/app/KeyguardManager") and b"createConfirmDeviceCredentialIntent" in dex,
  "contacts_read": perm("READ_CONTACTS"),
  "contacts_write": perm("WRITE_CONTACTS"),
  "contacts_pick": b"vnd.android.cursor.dir/contact" in dex or b"vnd.android.cursor.dir/phone_v2" in dex or b"ContactsContract$Contacts" in dex and b"ACTION_PICK" in dex,
  "calendar_rw": perm("READ_CALENDAR") or perm("WRITE_CALENDAR"),
  "calendar_insert_intent": b"vnd.android.cursor.item/event" in dex or b"CalendarContract$Events" in dex,
  "print": cls("android/print/PrintManager", "androidx/print/PrintHelper") or pkg("android/print"),
  "speech_recognizer": cls("android/speech/SpeechRecognizer") or b"android.speech.action.RECOGNIZE_SPEECH" in dex,
  "tts": cls("android/speech/tts/TextToSpeech"),
  "tts_engine": act("android.intent.action.TTS_SERVICE"),
  "record_audio": perm("RECORD_AUDIO"),
  "camera_torch": b"setTorchMode" in dex or b"FLASH_MODE_TORCH" in dex,
  "haptics": b"performHapticFeedback" in dex or cls("android/os/VibrationEffect"),
  "screen_brightness": b"screenBrightness" in dex,
  "geofence": pkg("com/google/android/gms/location") and b"Geofence" in dex or b"addProximityAlert" in dex,
  "download_manager": cls("android/app/DownloadManager"),
  "clipboard": cls("android/content/ClipboardManager"),
  "open_file_types": bool(re.search(r'android\.intent\.action\.VIEW".{0,600}?android:mimeType="(?!text/html)', man, re.S)),
  "send_target": act("android.intent.action.SEND") or act("android.intent.action.SEND_MULTIPLE"),
  "app_widget": act("android.appwidget.action.APPWIDGET_UPDATE"),
  "ime_keyboard": "android.permission.BIND_INPUT_METHOD" in man,
  "accessibility_service": "android.permission.BIND_ACCESSIBILITY_SERVICE" in man,
  "vpn_service": "android.permission.BIND_VPN_SERVICE" in man,
  "live_wallpaper": "android.permission.BIND_WALLPAPER" in man,
  "wallpaper_set": perm("SET_WALLPAPER"),
  "device_admin": "android.permission.BIND_DEVICE_ADMIN" in man,
  "account_authenticator": act("android.accounts.AccountAuthenticator"),
  "sync_adapter": act("android.content.SyncAdapter"),
  "dream_screensaver": "android.permission.BIND_DREAM_SERVICE" in man,
  "call_screening_dialer": "BIND_SCREENING_SERVICE" in man or "BIND_INCALL_SERVICE" in man,
  "sms_default": "android.provider.Telephony.SMS_DELIVER" in man,
  "sms_send": perm("SEND_SMS") or cls("android/telephony/SmsManager") or b"smsto:" in dex or b"sms:" in dex,
  "sms_read": perm("READ_SMS") or perm("RECEIVE_SMS"),
  "sms_spam_filter": perm("RECEIVE_SMS") and (b"spam" in dex or b"Spam" in dex),
  "telephony_state": perm("READ_PHONE_STATE"),
  "usb_host": "android.hardware.usb.host" in man or cls("android/hardware/usb/UsbManager"),
  "per_app_language": "android:localeConfig" in man or cls("android/app/LocaleManager") or b"setApplicationLocales" in dex,
  "keystore": b"AndroidKeyStore" in dex,
  "backup_agent": "android:backupAgent" in man,
  "drag_and_drop": b"startDragAndDrop" in dex,
  "media_projection_screen_record": cls("android/media/projection/MediaProjectionManager"),
  "uwb": pkg("androidx/core/uwb", "android/uwb"),
  "wifi_p2p_or_nsd": cls("android/net/nsd/NsdManager", "android/net/wifi/p2p/WifiP2pManager"),
  "wifi_scan_state": perm("ACCESS_WIFI_STATE") and perm("CHANGE_WIFI_STATE"),
  "game_controller": b"SOURCE_GAMEPAD" in dex or b"KEYCODE_BUTTON_A" in dex,
  "in_app_update_review": pkg("com/google/android/play/core/review", "com/google/android/play/core/appupdate", "com/google/android/play/core/review"),
  "app_ops_usage_stats": perm("PACKAGE_USAGE_STATS"),
  "overlay_window": perm("SYSTEM_ALERT_WINDOW"),
  "launcher_home": "android.intent.category.HOME" in man,
  "assist_app": "android.intent.action.ASSIST" in man,
  "text_processing": "android.intent.action.PROCESS_TEXT" in man,
  "chooser_target_direct_share": "android.service.chooser" in man or b"ShortcutInfoCompat$Builder" in dex and b"setLongLived" in dex,
  "location_background": perm("ACCESS_BACKGROUND_LOCATION"),
  "barcode_scanner_mlkit": pkg("com/google/mlkit/vision/barcode", "com/google/zxing"),
  "mlkit_text_or_face": pkg("com/google/mlkit/vision/text", "com/google/mlkit/vision/face"),
  "fused_location": pkg("com/google/android/gms/location"),
  "sensors": cls("android/hardware/SensorManager"),
}
print(json.dumps({"name": name, "features": sorted(k for k, v in F.items() if v)}))
