#!/usr/bin/env python3
"""The app's iPhone extensions, made from its Android components (build.sh, after MobiVM's builds).

  appex.py kinds    RES_JSON                    -> what the app offers: keyboard (an input method service), widgets, share, vpn
  appex.py plistfix RES_JSON INFO_PLIST BID     -> the app's own Info.plist: its app group, and the link its widgets open
  appex.py inject   RES_JSON TARGET BID ENT     -> add the extensions to an .app folder (Simulator) or an .ipa file

An Android keyboard becomes an iPhone keyboard extension (PlugIns/Keyboard.appex). The extension carries a copy of the
app's own program and MobiVM's lib/ folder; lab.droid.ios.Main sees that it runs inside an .appex and starts Apple's
extension main, which makes LabKeyboard (lab.droid.ios.KeyboardVC). The Android files (droid/) stay in the app.

Android home screen widgets become one iPhone widget each (PlugIns/Widgets.appex, WidgetKit, written in Swift here and
built with Xcode's swiftc, so only on a Mac). The app draws its widgets as pictures into the app group
(lab.droid.Widgets); the extension shows them, with links to the places to tap. Frameworks/libLabWidgets.dylib lets the
app ask WidgetKit to show a new picture at once.

An Android VPN app (a VpnService) gets an iPhone VPN: PlugIns/VPN.appex, a Network Extension packet tunnel that runs a
copy of the app's program (lab.droid.ios.IosVpn starts its VPN service there), with libLabVpn.dylib (ci/droid/vpn.swift)
beside it and in the app's Frameworks/. iOS only lets such a tunnel run when the IPA is signed with a paid Apple developer
account whose profiles have the Network Extensions capability (packet-tunnel-provider); free Apple IDs can't.

ENT is an entitlements file to sign with (the app group, and the Network Extension one for a VPN), written here; the caller
signs where codesign is real.
"""
import json, os, plistlib, re, shutil, subprocess, sys, tempfile, zipfile


def manifest(res_json):
    return json.load(open(res_json, encoding="utf-8")).get("manifest", {})


def kinds(m):
    out = []
    comps = m.get("components") or {}
    if any(c.get("kind") == "service" and "android.view.InputMethod" in (c.get("actions") or []) and c.get("enabled") != "false"
           for c in comps.values()):
        out.append("keyboard")
    if widget_providers(m) or qs_tiles(m) or live_activities(m):
        out.append("widgets")   # one WidgetKit extension: home screen widgets, Control Center controls, and Live Activities with them
    if share_targets(m):
        out.append("share")
    if sms_filter(m):
        out.append("smsfilter")
    if alarm_clock(m):
        out.append("alarm")
    if vpn_service(m):
        out.append("vpn")
    return out


def alarm_clock(m):
    """an alarm clock (exact alarms, setAlarmClock): iPhone's own alarms ring for it, also with the app closed (AlarmKit)"""
    return bool({"android.permission.SCHEDULE_EXACT_ALARM", "android.permission.USE_EXACT_ALARM"} & set(m.get("permissions") or []))


ALARM_SWIFT = r'''
import Foundation
#if canImport(AlarmKit)
import AlarmKit
import SwiftUI
@available(iOS 26.0, *)
struct LabAlarmMeta: AlarmMetadata {}
let labAlarmID = UUID(uuidString: "1A8D0C7E-0000-4000-8000-00000000A1A2")!
#endif
// lab.droid.ios.IosAlarm: AlarmManager.setAlarmClock as one iPhone alarm (iOS 26), which rings with the phone on silent
// and the app closed; 0 clears it. Answers 1 when iPhone will ring (or is asking the person), 0 when it can't.
@_cdecl("lab_alarm_set")
public func labAlarmSet(_ epoch: Double, _ title: UnsafePointer<CChar>) -> Int32 {
#if canImport(AlarmKit)
    guard #available(iOS 26.0, *) else { return 0 }
    let t = String(cString: title)
    let m = AlarmManager.shared
    if m.authorizationState == .denied { return 0 }
    Task {
        do {
            if m.authorizationState == .notDetermined { _ = try await m.requestAuthorization() }
            guard m.authorizationState == .authorized else { return }
            try? m.cancel(id: labAlarmID)
            if epoch <= 0 { return }
            let alert = AlarmPresentation.Alert(title: LocalizedStringResource(stringLiteral: t), stopButton: AlarmButton(text: "Stop", textColor: .white, systemImageName: "stop.circle"))
            let attrs = AlarmAttributes<LabAlarmMeta>(presentation: AlarmPresentation(alert: alert), tintColor: .orange)
            let cfg = AlarmManager.AlarmConfiguration<LabAlarmMeta>.alarm(schedule: .fixed(Date(timeIntervalSince1970: epoch)), attributes: attrs)
            _ = try await m.schedule(id: labAlarmID, configuration: cfg)
        } catch { print("droid: iPhone alarm: \(error)") }
    }
    return 1
#else
    return 0
#endif
}
'''


def sms_filter(m):
    """an SMS spam blocker: a receiver for incoming texts (SMS_RECEIVED with a raised priority, as blockers set to hear
    texts first, or SMS_DELIVER), so not every app that only reads a sign-in code gets a Message Filter extension"""
    if "android.permission.RECEIVE_SMS" not in (m.get("permissions") or []):
        return False
    for c in (m.get("components") or {}).values():
        if c.get("kind") != "receiver":
            continue
        for f in c.get("filters") or []:
            a = f.get("actions") or []
            if "android.provider.Telephony.SMS_DELIVER" in a:
                return True
            if "android.provider.Telephony.SMS_RECEIVED" in a and int(f.get("priority") or 0) > 0:
                return True
    return False


def vpn_service(m):
    """the app's VpnService (needs BIND_VPN_SERVICE, or takes android.net.VpnService), as lab.droid.Vpn finds it"""
    for cls, c in (m.get("components") or {}).items():
        if c.get("kind") == "service" and c.get("enabled") != "false" and (
                c.get("permission") == "android.permission.BIND_VPN_SERVICE" or "android.net.VpnService" in (c.get("actions") or [])):
            return cls
    return None


def share_targets(m):
    """the app's activities that take ACTION_SEND / SEND_MULTIPLE, with their mime types"""
    out = []
    for l in m.get("links") or []:
        a = l.get("actions") or []
        if "android.intent.action.SEND" in a or "android.intent.action.SEND_MULTIPLE" in a:
            out.append((l.get("activity"), "android.intent.action.SEND_MULTIPLE" in a,
                        [d.get("mimeType") for d in l.get("data") or [] if d.get("mimeType")] or ["*/*"]))
    return out


def activation_rule(m):
    """which shares the iPhone share sheet offers the app for (NSExtensionActivationRule), from its filters' mime types"""
    rule = {}
    for _, many, mimes in share_targets(m):
        n = 20 if many else 1
        for t in mimes:
            top = t.split("/")[0]
            if top in ("text", "*"):
                rule["NSExtensionActivationSupportsText"] = True
                rule["NSExtensionActivationSupportsWebURLWithMaxCount"] = 1
            if top in ("image", "*"):
                rule["NSExtensionActivationSupportsImageWithMaxCount"] = max(n, rule.get("NSExtensionActivationSupportsImageWithMaxCount", 0))
            if top in ("video", "*"):
                rule["NSExtensionActivationSupportsMovieWithMaxCount"] = max(n, rule.get("NSExtensionActivationSupportsMovieWithMaxCount", 0))
            if top in ("application", "audio", "*") or t in ("text/*",):
                rule["NSExtensionActivationSupportsFileWithMaxCount"] = max(n, rule.get("NSExtensionActivationSupportsFileWithMaxCount", 0))
    return rule


def qs_tiles(m):
    """the app's Quick Settings tiles (TileService), in the order lab.droid.Tiles numbers them"""
    return [(cls, c.get("label")) for cls, c in (m.get("components") or {}).items()
            if c.get("kind") == "service" and "android.service.quicksettings.action.QS_TILE" in (c.get("actions") or [])
            and c.get("enabled") != "false"]


def live_activities(m):
    """ongoing notifications as Live Activities: apps that run foreground services (downloads, syncs, timers, uploads).
    Only alongside a widget extension the app gets anyway (widgets, tiles), or with LAB_LIVE=1: each extension costs a
    free Apple account one more of its few App IDs, so an app doesn't get one for Live Activities alone by default."""
    if "android.permission.FOREGROUND_SERVICE" not in (m.get("permissions") or []):
        return False
    return bool(widget_providers(m) or qs_tiles(m)) or os.environ.get("LAB_LIVE") == "1"


def widget_providers(m):
    """the app's widget providers, in the order lab.droid.Widgets numbers them"""
    out = []
    for cls, c in (m.get("components") or {}).items():
        if c.get("kind") == "receiver" and "android.appwidget.action.APPWIDGET_UPDATE" in (c.get("actions") or []) \
                and isinstance((c.get("metaData") or {}).get("android.appwidget.provider"), dict):
            out.append((cls, c.get("label")))
    return out


def key_of(cls):
    return re.sub(r"[^A-Za-z0-9]", "_", cls)


def group(bid):
    return "group." + bid


def plistfix(m, path, bid):
    """the app's Info.plist (before MobiVM's build): the app group, and its own link scheme for widget taps"""
    k = [x for x in kinds(m) if x != "alarm"]   # (iPhone alarms need no app group)
    if not k:
        return
    with open(path, "rb") as f:
        p = plistlib.load(f)
    p["LabAppGroup"] = group(bid)
    if "widgets" in k:
        p["LabAppScheme"] = bid
        if live_activities(m):
            p["NSSupportsLiveActivities"] = True
        types = p.setdefault("CFBundleURLTypes", [])
        if not any(bid in (t.get("CFBundleURLSchemes") or []) for t in types):
            types.append({"CFBundleURLName": bid + ".widgets", "CFBundleURLSchemes": [bid]})
    with open(path, "wb") as f:
        plistlib.dump(p, f)


# the keys an extension's Info.plist takes over from the app's (platform, SDK, versions)
COPY = ("CFBundleDevelopmentRegion", "CFBundleShortVersionString", "CFBundleVersion", "CFBundleSupportedPlatforms",
        "DTPlatformName", "DTPlatformVersion", "DTSDKName", "DTSDKBuild", "DTCompiler", "DTPlatformBuild", "DTXcode", "DTXcodeBuild",
        "MinimumOSVersion", "UIDeviceFamily", "UIAppFonts", "LabFlatViews", "NSAppTransportSecurity")


def keyboard_plist(app, bid, label):
    p = {k: app[k] for k in COPY if k in app}
    p.update({
        "CFBundleDisplayName": label,
        "CFBundleName": label,
        "CFBundleExecutable": app["CFBundleExecutable"],
        "CFBundleIdentifier": bid + ".keyboard",
        "CFBundleInfoDictionaryVersion": "6.0",
        "CFBundlePackageType": "XPC!",
        "LabAppGroup": group(bid),
        "NSExtension": {
            "NSExtensionPointIdentifier": "com.apple.keyboard-service",
            "NSExtensionPrincipalClass": "LabKeyboard",
            "NSExtensionAttributes": {
                "IsASCIICapable": False,
                "PrefersRightToLeft": False,
                "PrimaryLanguage": "en-US",
                # the app's own settings (theme, layout) live in the app group, which a keyboard reaches only with Full Access
                "RequestsOpenAccess": True,
            },
        },
    })
    return p


def resolve(res, s, depth=0):
    if not s or depth > 5:
        return s
    mm = re.match(r"@(?:\+)?string/(.+)", s)
    return resolve(res, res.get("values", {}).get("string", {}).get(mm.group(1), s), depth + 1) if mm else s


def swift_str(s):
    return '"' + str(s).replace("\\", "\\\\").replace('"', '\\"').replace("\n", " ") + '"'


WIDGET_SWIFT = r'''
import WidgetKit
import SwiftUI

// The app's Android widgets, as pictures the app draws into the app group (lab.droid.Widgets, droid-widgets/).
let labInfo = Bundle.main.infoDictionary ?? [:]
let labGroup: String? = (labInfo["ALTAppGroups"] as? [String])?.first ?? (labInfo["LabAppGroup"] as? String)
let labScheme: String = (labInfo["LabAppScheme"] as? String) ?? "lab"
func labFolder() -> URL? {
    guard let g = labGroup, let u = FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: g) else { return nil }
    return u.appendingPathComponent("droid-widgets", isDirectory: true)
}
func labFamily(_ f: WidgetFamily) -> String {
    switch f { case .systemSmall: return "small"; case .systemMedium: return "medium"; default: return "large" }
}
struct LabPlace: Identifiable { let id: Int; let rect: CGRect }
struct LabEntry: TimelineEntry { let date: Date; let image: UIImage?; let places: [LabPlace]; let widgetId: Int; let label: String }

func labLoad(_ key: String, _ label: String, _ c: TimelineProviderContext) -> LabEntry {
    var img: UIImage? = nil; var places: [LabPlace] = []; var wid = 0
    if let dir = labFolder() {
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        // the size this phone shows the widget at: the app draws at it next time
        let sizesURL = dir.appendingPathComponent("sizes.json")
        var sizes = ((try? JSONSerialization.jsonObject(with: Data(contentsOf: sizesURL))) as? [String: [Double]]) ?? [:]
        let mine = [Double(c.displaySize.width), Double(c.displaySize.height)]
        if mine[0] > 0 && sizes[labFamily(c.family)] != mine {
            sizes[labFamily(c.family)] = mine
            if let d = try? JSONSerialization.data(withJSONObject: sizes) { try? d.write(to: sizesURL, options: .atomic) }
        }
        let base = key + "-" + labFamily(c.family)
        img = UIImage(contentsOfFile: dir.appendingPathComponent(base + ".png").path)
        if let d = try? Data(contentsOf: dir.appendingPathComponent(base + ".json")),
           let j = (try? JSONSerialization.jsonObject(with: d)) as? [String: Any] {
            wid = (j["id"] as? Int) ?? 0
            for p in (j["places"] as? [[String: Any]]) ?? [] {
                if let n = p["n"] as? Int, let x = p["x"] as? Double, let y = p["y"] as? Double, let w = p["w"] as? Double, let h = p["h"] as? Double {
                    places.append(LabPlace(id: n, rect: CGRect(x: x, y: y, width: w, height: h)))
                }
            }
        }
    }
    return LabEntry(date: Date(), image: img, places: places, widgetId: wid, label: label)
}

struct LabInner: View {
    let entry: LabEntry
    let family: WidgetFamily
    func link(_ n: Int) -> URL { URL(string: "\(labScheme)://lab-widget?id=\(entry.widgetId)&n=\(n)")! }
    var body: some View {
        GeometryReader { g in
            ZStack(alignment: .topLeading) {
                if let i = entry.image {
                    Image(uiImage: i).resizable().frame(width: g.size.width, height: g.size.height)
                } else {
                    VStack(spacing: 6) {
                        Text(entry.label).font(.headline)
                        Text("Open the app once to show this widget").font(.caption).multilineTextAlignment(.center)
                    }.padding(8).frame(width: g.size.width, height: g.size.height)
                }
                if family != .systemSmall && entry.widgetId > 0 {
                    ForEach(entry.places) { p in
                        Link(destination: link(p.id)) { Color.clear.contentShape(Rectangle()) }
                            .frame(width: p.rect.width * g.size.width, height: p.rect.height * g.size.height)
                            .position(x: p.rect.midX * g.size.width, y: p.rect.midY * g.size.height)
                    }
                }
            }
        }
        .widgetURL(entry.widgetId > 0 ? link(-1) : URL(string: "\(labScheme)://")!)
    }
}

// iOS 17 puts widgets on a background and insets them: the app's picture fills the widget as on Android
@available(iOSApplicationExtension 17.0, *)
struct LabFill: ViewModifier {
    @Environment(\.widgetContentMargins) var m
    func body(content: Content) -> some View {
        content.padding(EdgeInsets(top: -m.top, leading: -m.leading, bottom: -m.bottom, trailing: -m.trailing))
            .containerBackground(for: .widget) { Color.clear }
    }
}
struct LabView: View {
    let entry: LabEntry
    @Environment(\.widgetFamily) var family
    @ViewBuilder var body: some View {
        if #available(iOSApplicationExtension 17.0, *) { LabInner(entry: entry, family: family).modifier(LabFill()) }
        else { LabInner(entry: entry, family: family) }
    }
}
'''

WIDGET_ONE = r'''
struct LabProvider%(i)d: TimelineProvider {
    func placeholder(in c: Context) -> LabEntry { labLoad(%(key)s, %(label)s, c) }
    func getSnapshot(in c: Context, completion: @escaping (LabEntry) -> ()) { completion(labLoad(%(key)s, %(label)s, c)) }
    func getTimeline(in c: Context, completion: @escaping (Timeline<LabEntry>) -> ()) {
        completion(Timeline(entries: [labLoad(%(key)s, %(label)s, c)], policy: .after(Date().addingTimeInterval(15 * 60))))
    }
}
struct LabWidget%(i)d: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: %(key)s, provider: LabProvider%(i)d()) { e in LabView(entry: e) }
            .configurationDisplayName(%(label)s)
            .description(%(desc)s)
            .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
    }
}
'''

TILE_SWIFT = r'''
import AppIntents
// The app's Quick Settings tiles as Control Center controls (iOS 18): the app writes each tile's label and state to
// tiles.json (lab.droid.Tiles); a tap opens the app at lab-tile?n=N, which runs the tile's onClick.
@available(iOS 18.0, *)
struct LabTileValue { let label: String; let on: Bool; let off: Bool }
@available(iOS 18.0, *)
func labTile(_ n: Int, _ fallback: String) -> LabTileValue {
    if let dir = labFolder(), let d = try? Data(contentsOf: dir.appendingPathComponent("tiles.json")),
       let a = (try? JSONSerialization.jsonObject(with: d)) as? [[String: Any]], n < a.count {
        let l = (a[n]["label"] as? String) ?? ""
        let st = (a[n]["state"] as? Int) ?? 1   // Tile.STATE_UNAVAILABLE 0, INACTIVE 1, ACTIVE 2
        return LabTileValue(label: l.isEmpty ? fallback : l, on: st == 2, off: st == 0)
    }
    return LabTileValue(label: fallback, on: false, off: false)
}
'''

TILE_ONE = r'''
@available(iOS 18.0, *)
struct LabTileProvider%(i)d: ControlValueProvider {
    var previewValue: LabTileValue { LabTileValue(label: %(label)s, on: false, off: false) }
    func currentValue() async throws -> LabTileValue { labTile(%(i)d, %(label)s) }
}
@available(iOS 18.0, *)
struct LabTile%(i)d: ControlWidget {
    var body: some ControlWidgetConfiguration {
        StaticControlConfiguration(kind: %(kind)s, provider: LabTileProvider%(i)d()) { v in
            ControlWidgetButton(action: OpenURLIntent(URL(string: "\(labScheme)://lab-tile?n=%(i)d")!)) {
                Label(v.label, systemImage: v.on ? "circle.inset.filled" : (v.off ? "circle.slash" : "circle"))
            }
            .tint(v.on ? Color.accentColor : Color.gray)
        }
        .displayName(%(label)s)
        .description(%(desc)s)
    }
}
'''

LIVE_ATTRS = r'''
@available(iOS 16.1, *)
struct LabActivityAttributes: ActivityAttributes {
    public struct ContentState: Codable, Hashable { var title: String; var text: String; var sub: String; var progress: Double }
    var id: Int
    var app: String
}
'''

LIVE_SWIFT = r'''
import ActivityKit
// The app's ongoing notifications (lab.droid.NotifyHub.ongoing) as Live Activities on the Lock Screen and in the
// Dynamic Island; the app starts and updates them through libLabWidgets.dylib (lab.droid.ios.IosLive).
''' + LIVE_ATTRS + r'''
@available(iOS 16.1, *)
func labLiveURL(_ id: Int) -> URL { URL(string: "\(labScheme)://lab-notification?id=\(id)")! }
@available(iOS 16.1, *)
struct LabLiveView: View {
    let s: LabActivityAttributes.ContentState
    let app: String
    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack {
                Text(app).font(.caption).foregroundColor(.secondary)
                Spacer()
                if !s.sub.isEmpty { Text(s.sub).font(.caption).foregroundColor(.secondary).lineLimit(1) }
            }
            Text(s.title).font(.headline).lineLimit(1)
            if !s.text.isEmpty { Text(s.text).font(.subheadline).lineLimit(2) }
            if s.progress >= 0 { ProgressView(value: min(max(s.progress, 0), 1)) }
        }
        .padding()
    }
}
@available(iOS 16.1, *)
struct LabLive: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: LabActivityAttributes.self) { c in
            LabLiveView(s: c.state, app: c.attributes.app).widgetURL(labLiveURL(c.attributes.id))
        } dynamicIsland: { c in
            DynamicIsland {
                DynamicIslandExpandedRegion(.leading) { Text(c.attributes.app).font(.caption).lineLimit(1) }
                DynamicIslandExpandedRegion(.trailing) {
                    if c.state.progress >= 0 { Text("\(Int(min(max(c.state.progress, 0), 1) * 100))%").font(.caption) }
                }
                DynamicIslandExpandedRegion(.bottom) {
                    VStack(alignment: .leading, spacing: 4) {
                        Text(c.state.title).font(.headline).lineLimit(1)
                        if !c.state.text.isEmpty { Text(c.state.text).font(.caption).lineLimit(1) }
                        if c.state.progress >= 0 { ProgressView(value: min(max(c.state.progress, 0), 1)) }
                    }
                }
            } compactLeading: {
                Text(String(c.attributes.app.prefix(1))).font(.caption).bold()
            } compactTrailing: {
                if c.state.progress >= 0 { Text("\(Int(min(max(c.state.progress, 0), 1) * 100))%").font(.caption2) }
                else { Image(systemName: "ellipsis") }
            } minimal: {
                Text(String(c.attributes.app.prefix(1))).font(.caption).bold()
            }
            .widgetURL(labLiveURL(c.attributes.id))
        }
    }
}
'''

RELOAD_SWIFT = r'''
import WidgetKit
// lab.droid.ios.IosWidgets calls this when the app has drawn a widget afresh
@_cdecl("lab_widgets_reload")
public func labWidgetsReload() {
    if #available(iOS 14.0, *) { WidgetCenter.shared.reloadAllTimelines() }
    if #available(iOS 18.0, *) { ControlCenter.shared.reloadAllControls() }
}
'''

# the app's side of Live Activities (lab.droid.ios.IosLive): 1 when one shows, 0 when this phone can't (the app then
# shows an ordinary notification)
RELOAD_LIVE = r'''
import ActivityKit
import Foundation
''' + LIVE_ATTRS + r'''
struct LabLiveJSON: Decodable { let title: String; let text: String; let sub: String; let progress: Double; let app: String }
let labLiveLock = NSLock()
var labLiveActs: [Int32: Any] = [:]
@_cdecl("lab_live_update")
public func labLiveUpdate(_ id: Int32, _ json: UnsafePointer<CChar>) -> Int32 {
    guard #available(iOS 16.2, *) else { return 0 }
    guard ActivityAuthorizationInfo().areActivitiesEnabled,
          let j = try? JSONDecoder().decode(LabLiveJSON.self, from: Data(String(cString: json).utf8)) else { return 0 }
    let content = ActivityContent(state: LabActivityAttributes.ContentState(title: j.title, text: j.text, sub: j.sub, progress: j.progress), staleDate: nil)
    labLiveLock.lock(); defer { labLiveLock.unlock() }
    if let a = labLiveActs[id] as? Activity<LabActivityAttributes>, a.activityState == .active {
        Task { await a.update(content) }
        return 1
    }
    do {
        labLiveActs[id] = try Activity<LabActivityAttributes>.request(attributes: LabActivityAttributes(id: Int(id), app: j.app), content: content, pushType: nil)
        return 1
    } catch { return 0 }   // (a Live Activity can only start while the app is on screen)
}
@_cdecl("lab_live_end")
public func labLiveEnd(_ id: Int32) {
    guard #available(iOS 16.2, *) else { return }
    labLiveLock.lock()
    let all = Activity<LabActivityAttributes>.activities
    let mine = id < 0 ? all : all.filter { $0.attributes.id == Int(id) }
    if id < 0 { labLiveActs.removeAll() } else { labLiveActs[id] = nil }
    labLiveLock.unlock()
    for a in mine { Task { await a.end(nil, dismissalPolicy: .immediate) } }
}
'''


EXT_SWIFT = r'''
import UIKit
import IdentityLookup
// The view controllers iOS makes for the app's keyboard and share sheet entry (NSExtensionPrincipalClass). They are
// ordinary UIKit classes, so UIKit sets them up as it expects; each event goes on to the app's Java side
// (lab.droid.ios.Ext.hook), after UIKit's own handling.
public typealias LabHook = @convention(c) (Int32, UnsafeMutableRawPointer?) -> Void
var labHook: LabHook? = nil
@_cdecl("lab_ext_set_hook") public func labExtSetHook(_ h: LabHook?) { labHook = h }
func labCall(_ e: Int32, _ o: AnyObject) { labHook?(e, Unmanaged.passUnretained(o).toOpaque()) }

@objc(LabKeyboard) class LabKeyboard: UIInputViewController {
    override func viewDidLoad() { super.viewDidLoad(); labCall(0, self) }
    override func viewDidLayoutSubviews() { super.viewDidLayoutSubviews(); labCall(1, self) }
    override func viewWillAppear(_ a: Bool) { super.viewWillAppear(a); labCall(2, self) }
    override func viewDidDisappear(_ a: Bool) { super.viewDidDisappear(a); labCall(3, self) }
    override func textDidChange(_ t: UITextInput?) { super.textDidChange(t); labCall(4, self) }
    override func selectionDidChange(_ t: UITextInput?) { super.selectionDidChange(t); labCall(5, self) }
    override func didReceiveMemoryWarning() { super.didReceiveMemoryWarning(); labCall(6, self) }
}
// The app's SMS spam filter (lab.droid.SmsFilter): Messages asks about each text from an unknown sender; the app's
// receivers decide, on a queue of their own, within the few seconds Messages waits.
public typealias LabFilterHook = @convention(c) (UnsafePointer<CChar>?, UnsafePointer<CChar>?) -> Int32
var labFilterHook: LabFilterHook? = nil
@_cdecl("lab_ext_set_filter") public func labExtSetFilter(_ h: LabFilterHook?) { labFilterHook = h }
@objc(LabFilter) class LabFilter: ILMessageFilterExtension, ILMessageFilterQueryHandling {
    func handle(_ q: ILMessageFilterQueryRequest, context: ILMessageFilterExtensionContext, completion: @escaping (ILMessageFilterQueryResponse) -> Void) {
        DispatchQueue.global(qos: .userInitiated).async {
            let v = (q.sender ?? "").withCString { s in (q.messageBody ?? "").withCString { b in labFilterHook?(s, b) ?? 0 } }
            let r = ILMessageFilterQueryResponse()
            r.action = v == 1 ? .junk : .none
            completion(r)
        }
    }
}
@objc(LabShare) class LabShare: UIViewController {
    override func viewDidLoad() { super.viewDidLoad(); labCall(0, self) }
    override func viewDidLayoutSubviews() { super.viewDidLayoutSubviews(); labCall(1, self) }
    override func viewWillAppear(_ a: Bool) { super.viewWillAppear(a); labCall(2, self) }
    override func viewDidDisappear(_ a: Bool) { super.viewDidDisappear(a); labCall(3, self) }
    override func didReceiveMemoryWarning() { super.didReceiveMemoryWarning(); labCall(6, self) }
}
'''


def ext_dylib(sim, out):
    """libLabExt.dylib, the Swift view controllers of the keyboard and share extensions"""
    tmp = tempfile.mkdtemp(prefix="labext-")
    try:
        src = os.path.join(tmp, "ext.swift"); open(src, "w").write(EXT_SWIFT)
        return swiftc(sim, "-emit-library", "-application-extension", "-module-name", "LabExt", "-Xlinker", "-install_name",
                      "-Xlinker", "@rpath/libLabExt.dylib", "-o", out, src)
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def widget_source(res, m, app_label):
    parts = [WIDGET_SWIFT]
    names = []
    for i, (cls, lab) in enumerate(widget_providers(m)):
        label = resolve(res, lab) or app_label
        if label.startswith("@"):
            label = app_label
        parts.append(WIDGET_ONE % {"i": i, "key": swift_str(key_of(cls)), "label": swift_str(label),
                                    "desc": swift_str(f"{app_label}: {label}" if label != app_label else app_label)})
        names.append(f"LabWidget{i}()")
    if live_activities(m):
        parts.append(LIVE_SWIFT)
        names.append("if #available(iOS 16.1, *) { LabLive() }")
    tiles = qs_tiles(m)
    if tiles:
        parts.append(TILE_SWIFT)
        for i, (cls, lab) in enumerate(tiles):
            label = resolve(res, lab) or app_label
            if label.startswith("@"):
                label = app_label
            parts.append(TILE_ONE % {"i": i, "kind": swift_str("tile_" + key_of(cls)), "label": swift_str(label),
                                      "desc": swift_str(f"{app_label}: {label}" if label != app_label else app_label)})
        names.append("if #available(iOS 18.0, *) { " + "; ".join(f"LabTile{i}()" for i in range(len(tiles))) + " }")
    body = "\n        ".join(names)
    parts.append("@main\nstruct LabWidgets: WidgetBundle {\n    @WidgetBundleBuilder\n    var body: some Widget {\n        " + body + "\n    }\n}\n")
    return "".join(parts)


WEAK = ("ActivityKit", "AppIntents")


def swiftc(sim, *args, ent=None):
    sdk = "iphonesimulator" if sim else "iphoneos"
    if sim:
        # (APPEX_SIM_ARCH: a Linux-built Simulator app is for Apple-chip Macs, arm64, whichever Mac adds the extensions)
        arch = os.environ.get("APPEX_SIM_ARCH") or ("arm64" if os.uname().machine == "arm64" else "x86_64")
        target = f"{arch}-apple-ios14.0-simulator"
    else:
        target = "arm64-apple-ios14.0"
    cmd = ["xcrun", "-sdk", sdk, "swiftc", "-target", target, "-O", *args]
    for fw in WEAK:   # newer than iOS 14: weak, so the widgets still load on phones without them
        cmd += ["-Xlinker", "-weak_framework", "-Xlinker", fw]
    if sim and ent:   # the Simulator reads entitlements (the app group) from the program itself, not from its signature
        cmd += ["-Xlinker", "-sectcreate", "-Xlinker", "__TEXT", "-Xlinker", "__entitlements", "-Xlinker", ent]
    r = subprocess.run(cmd, capture_output=True, text=True)
    if r.returncode != 0:
        print("appex: swiftc failed: " + (r.stderr or r.stdout)[-1500:])
    return r.returncode == 0


def filter_plist(app, bid, label):
    p = {k: app[k] for k in COPY if k in app}
    p.update({
        "CFBundleDisplayName": label, "CFBundleName": label, "CFBundleExecutable": app["CFBundleExecutable"],
        "CFBundleIdentifier": bid + ".smsfilter", "CFBundleInfoDictionaryVersion": "6.0", "CFBundlePackageType": "XPC!",
        "LabAppGroup": group(bid),
        "NSExtension": {"NSExtensionPointIdentifier": "com.apple.identitylookup.message-filter", "NSExtensionPrincipalClass": "LabFilter"},
    })
    return p


def share_plist(app, bid, label, rule):
    p = {k: app[k] for k in COPY if k in app}
    p.update({
        "CFBundleDisplayName": label, "CFBundleName": label, "CFBundleExecutable": app["CFBundleExecutable"],
        "CFBundleIdentifier": bid + ".share", "CFBundleInfoDictionaryVersion": "6.0", "CFBundlePackageType": "XPC!",
        "LabAppGroup": group(bid),
        "NSExtension": {
            "NSExtensionPointIdentifier": "com.apple.share-services",
            "NSExtensionPrincipalClass": "LabShare",
            "NSExtensionAttributes": {"NSExtensionActivationRule": rule or {"NSExtensionActivationSupportsText": True}},
        },
    })
    return p


def entitlements(bid, vpn=False):
    e = {"com.apple.security.application-groups": [group(bid)]}
    if vpn:   # (granted only in a paid developer account's profiles; a free Apple ID's signing leaves it out)
        e["com.apple.developer.networking.networkextension"] = ["packet-tunnel-provider"]
    return e


VPN_SWIFT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "vpn.swift")


def vpn_dylib(sim, out):
    """libLabVpn.dylib: the app's side of its iPhone VPN and the extension's packet tunnel (ci/droid/vpn.swift)"""
    return swiftc(sim, "-emit-library", "-application-extension", "-module-name", "LabVpn", "-Xlinker", "-install_name",
                  "-Xlinker", "@rpath/libLabVpn.dylib", "-o", out, VPN_SWIFT)


def vpn_plist(app, bid, label):
    p = {k: app[k] for k in COPY if k in app}
    p.update({
        "CFBundleDisplayName": label, "CFBundleName": label, "CFBundleExecutable": app["CFBundleExecutable"],
        "CFBundleIdentifier": bid + ".vpn", "CFBundleInfoDictionaryVersion": "6.0", "CFBundlePackageType": "XPC!",
        "LabAppGroup": group(bid),
        "NSExtension": {
            "NSExtensionPointIdentifier": "com.apple.networkextension.packet-tunnel",
            "NSExtensionPrincipalClass": "LabTunnel",
        },
    })
    return p


def add_to_app(app_dir, m, bid, res=None, sim=False):
    """add the extensions to an .app folder; returns their folders"""
    info_path = os.path.join(app_dir, "Info.plist")
    with open(info_path, "rb") as f:
        info = plistlib.load(f)
    exe = info["CFBundleExecutable"]
    label = info.get("CFBundleDisplayName") or info.get("CFBundleName") or exe
    made = []
    for k in kinds(m):
        if k == "widgets":
            made += add_widgets(app_dir, info, m, bid, res or {}, label, sim)
        if k in ("keyboard", "share", "smsfilter", "vpn") and not shutil.which("xcrun"):
            print(f"appex: the {k} extension needs Xcode's Swift compiler (a Mac): this build has none, so it stays inside the app")
            continue
        if k == "keyboard":
            e = java_appex(app_dir, info, "Keyboard", keyboard_plist(info, bid, label), sim)
            if e:
                made.append(e); print(f"appex: keyboard extension {bid}.keyboard added ({mb(e)} MB, a copy of the app's program)")
        if k == "alarm" and shutil.which("xcrun"):
            fw = os.path.join(app_dir, "Frameworks"); os.makedirs(fw, exist_ok=True)
            tmp = tempfile.mkdtemp(prefix="alarm-")
            try:
                src = os.path.join(tmp, "alarm.swift"); open(src, "w").write(ALARM_SWIFT)
                if swiftc(sim, "-emit-library", "-module-name", "LabAlarm", "-Xlinker", "-weak_framework", "-Xlinker", "AlarmKit",
                          "-Xlinker", "-install_name", "-Xlinker", "@rpath/libLabAlarm.dylib", "-o", os.path.join(fw, "libLabAlarm.dylib"), src):
                    print("appex: iPhone alarms (AlarmKit, iOS 26) for setAlarmClock added")
            finally:
                shutil.rmtree(tmp, ignore_errors=True)
        if k == "smsfilter":
            e = java_appex(app_dir, info, "SmsFilter", filter_plist(info, bid, label), sim)
            if e:
                made.append(e); print(f"appex: SMS spam filter {bid}.smsfilter added ({mb(e)} MB; Settings > Apps > Messages > Unknown & Spam turns it on)")
        if k == "share":
            sl = label
            for act, _, _ in share_targets(m):
                c = (m.get("components") or {}).get(act) or {}
                v = resolve(res or {}, c.get("label"))
                if v and not v.startswith("@"):
                    sl = v; break
            e = java_appex(app_dir, info, "Share", share_plist(info, bid, sl, activation_rule(m)), sim)
            if e:
                made.append(e); print(f"appex: share sheet entry {bid}.share \"{sl}\" added ({mb(e)} MB, a copy of the app's program)")
        if k == "vpn":
            fw = os.path.join(app_dir, "Frameworks"); os.makedirs(fw, exist_ok=True)
            if not vpn_dylib(sim, os.path.join(fw, "libLabVpn.dylib")):
                print("appex: the VPN library didn't build: the app's VPN can't be switched on"); continue
            e = java_appex(app_dir, info, "VPN", vpn_plist(info, bid, label), sim, lib="vpn")
            if e:
                made.append(e); print(f"appex: VPN extension {bid}.vpn added for {vpn_service(m)} ({mb(e)} MB, a copy of the app's program); "
                                      "it switches on only with a paid Apple developer account's signing (Network Extensions)")
    return made


def mb(d):
    return sum(os.path.getsize(os.path.join(a, x)) for a, _, fs in os.walk(d) for x in fs) // 1048576


def java_appex(app_dir, info, name, plist, sim, lib="ext"):
    """an extension that runs the app's own program (lab.droid.ios.Ext starts it as the extension)"""
    exe = info["CFBundleExecutable"]
    ext = os.path.join(app_dir, "PlugIns", name + ".appex")
    if os.path.exists(ext):
        shutil.rmtree(ext)
    os.makedirs(ext)
    if lib == "vpn":
        made = os.path.join(app_dir, "Frameworks", "libLabVpn.dylib")
        if os.path.isfile(made):
            shutil.copy2(made, os.path.join(ext, "libLabVpn.dylib"))
        elif not vpn_dylib(sim, os.path.join(ext, "libLabVpn.dylib")):
            shutil.rmtree(ext, ignore_errors=True)
            return None
    elif not ext_dylib(sim, os.path.join(ext, "libLabExt.dylib")):
        shutil.rmtree(ext, ignore_errors=True)
        return None
    shutil.copy2(os.path.join(app_dir, exe), os.path.join(ext, exe))
    if os.path.isdir(os.path.join(app_dir, "lib")):   # MobiVM's class path (its resources) sits beside the program
        shutil.copytree(os.path.join(app_dir, "lib"), os.path.join(ext, "lib"))
    for font in info.get("UIAppFonts") or []:
        if os.path.isfile(os.path.join(app_dir, font)):
            shutil.copy2(os.path.join(app_dir, font), os.path.join(ext, font))
    with open(os.path.join(ext, "Info.plist"), "wb") as f:
        plistlib.dump(plist, f)
    return ext


def add_widgets(app_dir, info, m, bid, res, label, sim):
    if not shutil.which("xcrun"):
        print("appex: widgets need Xcode's Swift compiler (a Mac): this build has none, so the app's widgets stay inside the app")
        return []
    tmp = tempfile.mkdtemp(prefix="widgets-")
    try:
        src = os.path.join(tmp, "widgets.swift")
        open(src, "w").write(widget_source(res, m, label))
        ext = os.path.join(app_dir, "PlugIns", "Widgets.appex")
        if os.path.exists(ext):
            shutil.rmtree(ext)
        os.makedirs(ext)
        ent = os.path.join(tmp, "ent.plist")
        with open(ent, "wb") as f:
            plistlib.dump(entitlements(bid), f)
        if not swiftc(sim, "-parse-as-library", "-application-extension", "-module-name", "LabWidgets", "-o", os.path.join(ext, "LabWidgets"), src, ent=ent):
            shutil.rmtree(ext, ignore_errors=True); return []
        p = {k: info[k] for k in COPY if k in info and k != "UIAppFonts"}
        p.update({"CFBundleDisplayName": label, "CFBundleName": label, "CFBundleExecutable": "LabWidgets",
                  "CFBundleIdentifier": bid + ".widgets", "CFBundleInfoDictionaryVersion": "6.0", "CFBundlePackageType": "XPC!",
                  "LabAppGroup": group(bid), "LabAppScheme": bid,
                  "NSExtension": {"NSExtensionPointIdentifier": "com.apple.widgetkit-extension"}})
        with open(os.path.join(ext, "Info.plist"), "wb") as f:
            plistlib.dump(p, f)
        # the app's way to tell WidgetKit at once that a picture is new
        fw = os.path.join(app_dir, "Frameworks"); os.makedirs(fw, exist_ok=True)
        rsrc = os.path.join(tmp, "reload.swift"); open(rsrc, "w").write(RELOAD_SWIFT)
        srcs = [rsrc]
        if live_activities(m):
            lsrc = os.path.join(tmp, "live.swift"); open(lsrc, "w").write(RELOAD_LIVE); srcs.append(lsrc)
        if not swiftc(sim, "-emit-library", "-module-name", "LabWidgetsReload", "-Xlinker", "-install_name", "-Xlinker", "@rpath/libLabWidgets.dylib",
                      "-o", os.path.join(fw, "libLabWidgets.dylib"), *srcs):
            print("appex: the reload library didn't build; iPhone widgets then refresh every 15 minutes")
        n, t = len(widget_providers(m)), len(qs_tiles(m))
        print(f"appex: widget extension {bid}.widgets added ({n} widget{'s' if n != 1 else ''}, small, medium and large; "
              f"{t} Control Center control{'s' if t != 1 else ''}; Live Activities {'on' if live_activities(m) else 'off'})")
        return [ext]
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def inject(res_json, target, bid, ent_path):
    res = json.load(open(res_json, encoding="utf-8"))
    m = res.get("manifest", {})
    if not kinds(m):
        print("appex: no keyboard, widget, tile, ongoing work, share target, SMS filter or VPN in this app")
        return 0
    with open(ent_path, "wb") as f:
        plistlib.dump(entitlements(bid, "vpn" in kinds(m)), f)
    if os.path.isdir(target):
        add_to_app(target, m, bid, res, sim=True)
        return 0
    # an .ipa: unpack, add, pack again (the program inside is the big part; it is stored compressed as MobiVM did)
    tmp = tempfile.mkdtemp(prefix="appex-")
    try:
        with zipfile.ZipFile(target) as z:
            z.extractall(tmp)
            modes = {i.filename: (i.external_attr >> 16) for i in z.infolist()}
        apps = [d for d in os.listdir(os.path.join(tmp, "Payload")) if d.endswith(".app")]
        if not apps:
            print("appex: no app inside the IPA"); return 1
        app_dir = os.path.join(tmp, "Payload", apps[0])
        for p, mode in modes.items():   # zipfile drops the executable bit on extract
            if mode & 0o111:
                fp = os.path.join(tmp, p)
                if os.path.isfile(fp):
                    os.chmod(fp, 0o755)
        add_to_app(app_dir, m, bid, res, sim=False)
        sign = os.environ.get("APPEX_SIGN")   # a script that signs (codesign on a Mac): called with the .app folder
        if sign:
            os.system(f'"{sign}" "{app_dir}" "{ent_path}"')
        out = target + ".new"
        with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
            for d, dirs, fs in os.walk(tmp):
                dirs.sort()
                rel = os.path.relpath(d, tmp)
                if rel != ".":
                    zi = zipfile.ZipInfo(rel + "/"); zi.external_attr = (0o40755 << 16) | 0x10; z.writestr(zi, "")
                for x in sorted(fs):
                    fp = os.path.join(d, x); arc = os.path.relpath(fp, tmp)
                    zi = zipfile.ZipInfo.from_file(fp, arc); zi.compress_type = zipfile.ZIP_DEFLATED
                    with open(fp, "rb") as f:
                        z.writestr(zi, f.read())
        os.replace(out, target)
    finally:
        shutil.rmtree(tmp, ignore_errors=True)
    return 0


if __name__ == "__main__":
    cmd = sys.argv[1]
    if cmd == "kinds":
        print(" ".join(kinds(manifest(sys.argv[2]))))
    elif cmd == "plistfix":
        plistfix(manifest(sys.argv[2]), sys.argv[3], sys.argv[4])
    elif cmd == "inject":
        sys.exit(inject(sys.argv[2], sys.argv[3], sys.argv[4], sys.argv[5]))
    else:
        sys.exit("usage: appex.py kinds|plistfix|inject ...")
