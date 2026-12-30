// libLabVpn.dylib: an Android VPN app's VpnService on an iPhone VPN (ci/droid/appex.py builds it on a Mac; the runtime's
// lab.droid.ios.IosVpn binds it). One library, in two places:
//  - the app (Frameworks/): adds the VPN to iOS (NETunnelProviderManager), starts and stops it, sends the app's
//    startService intents to it and asks it for the broadcasts its service sent;
//  - the VPN extension (PlugIns/VPN.appex, a packet tunnel that runs a copy of the app's program): LabTunnel is the
//    provider iOS makes; the app's VpnService.Builder.establish() gets a socket pair whose other end is moved to and
//    from iOS's packet flow here, so the app reads and writes plain IP packets as on Android's tun device.
// In the iPhone Simulator, which can't run VPNs, the service runs in the app and a test flow stands in for iOS's
// (it sends DNS queries and pings through the app's tunnel and times the answers).
import Foundation
import NetworkExtension
import Darwin

public typealias LabVpnHook = @convention(c) (Int32, UnsafePointer<CChar>?) -> Void
var labVpnHook: LabVpnHook? = nil
@_cdecl("lab_vpn_set_hook") public func labVpnSetHook(_ h: LabVpnHook?) { labVpnHook = h }
func tell(_ e: Int32, _ s: String) { s.withCString { labVpnHook?(e, $0) } }
func vlog(_ s: String) { NSLog("droid-vpn: %@", s) }

@_cdecl("lab_vpn_simulator") public func labVpnSimulator() -> Int32 {
#if targetEnvironment(simulator)
    return 1
#else
    return 0
#endif
}

/// the phone's own DNS servers (Android's LinkProperties.getDnsServers: DNS-blocking VPNs forward to them), from
/// libresolv's res_9_getservers (Swift has no module for resolv.h, so it is looked up by name), comma-separated in out
@_cdecl("lab_vpn_dns") public func labVpnDns(_ out: UnsafeMutablePointer<CChar>, _ size: Int32) -> Int32 {
    typealias Init = @convention(c) (UnsafeMutableRawPointer) -> Int32
    typealias Get = @convention(c) (UnsafeMutableRawPointer, UnsafeMutableRawPointer, Int32) -> Int32
    typealias Done = @convention(c) (UnsafeMutableRawPointer) -> Void
    var list: [String] = []
    if let h = dlopen("/usr/lib/libresolv.9.dylib", RTLD_NOW), let ni = dlsym(h, "res_9_ninit"), let gs = dlsym(h, "res_9_getservers"), let nd = dlsym(h, "res_9_ndestroy") {
        let state = UnsafeMutableRawPointer.allocate(byteCount: 8192, alignment: 16)   // (struct __res_state is about 550 bytes)
        state.initializeMemory(as: UInt8.self, repeating: 0, count: 8192)
        let addrs = UnsafeMutableRawPointer.allocate(byteCount: 128 * 16, alignment: 16)   // union res_9_sockaddr_union: 128 bytes each
        defer { state.deallocate(); addrs.deallocate() }
        if unsafeBitCast(ni, to: Init.self)(state) == 0 {
            let n = Int(unsafeBitCast(gs, to: Get.self)(state, addrs, 16))
            for i in 0..<max(0, n) {
                let sa = addrs.advanced(by: i * 128).assumingMemoryBound(to: sockaddr.self)
                var host = [CChar](repeating: 0, count: 256)
                if getnameinfo(sa, socklen_t(sa.pointee.sa_len), &host, socklen_t(host.count), nil, 0, NI_NUMERICHOST) == 0 { list.append(String(cString: host)) }
            }
            unsafeBitCast(nd, to: Done.self)(state)
        }
    }
    let b = Array(list.joined(separator: ",").utf8.prefix(Int(size) - 1))
    for (i, c) in b.enumerated() { out[i] = CChar(bitPattern: c) }
    out[b.count] = 0
    return Int32(list.count)
}

/// this process's memory as iOS counts it against an extension's limit (phys_footprint), in bytes; -1 if unknown
@_cdecl("lab_vpn_footprint") public func labVpnFootprint() -> Int64 {
    var info = task_vm_info_data_t()
    var count = mach_msg_type_number_t(MemoryLayout<task_vm_info_data_t>.size / MemoryLayout<integer_t>.size)
    let r = withUnsafeMutablePointer(to: &info) { $0.withMemoryRebound(to: integer_t.self, capacity: Int(count)) { task_info(mach_task_self_, task_flavor_t(TASK_VM_INFO), $0, &count) } }
    return r == KERN_SUCCESS ? Int64(info.phys_footprint) : -1
}

let paidHint = "An iPhone VPN only switches on when the app is signed with a paid Apple developer account that has the Network Extensions capability. Free Apple IDs (SideStore, AltStore) can't give it."
func describe(_ e: Error) -> String {
    let n = e as NSError
    return "\(n.localizedDescription) (\(n.domain) \(n.code))"
}

// ===================== the app's side =====================

/// the bundle id of the app's VPN extension (a sideloading app may have changed it, so it is read, not worked out)
func extensionId() -> String? {
    Bundle(url: Bundle.main.bundleURL.appendingPathComponent("PlugIns/VPN.appex"))?.bundleIdentifier
}
var vpnManager: NETunnelProviderManager? = nil
var lastStatus: NEVPNStatus = .invalid
var observing = false
var pollTimer: Timer? = nil

func loadManager(_ done: @escaping (NETunnelProviderManager?, String?) -> Void) {
    guard let ext = extensionId() else { done(nil, "the app has no VPN extension"); return }
    NETunnelProviderManager.loadAllFromPreferences { ms, err in
        if let err = err { done(nil, describe(err)); return }
        done(ms?.first { ($0.protocolConfiguration as? NETunnelProviderProtocol)?.providerBundleIdentifier == ext }, nil)
    }
}
func watch(_ m: NETunnelProviderManager) {
    vpnManager = m
    if !observing {
        observing = true
        NotificationCenter.default.addObserver(forName: .NEVPNStatusDidChange, object: nil, queue: .main) { _ in statusChanged() }
    }
    statusChanged()
}
func statusChanged() {
    if !Thread.isMainThread { DispatchQueue.main.async { statusChanged() }; return }
    guard let c = vpnManager?.connection else { return }
    if c.status != lastStatus { lastStatus = c.status; tell(11, "\(c.status.rawValue)") }
    // while the VPN is on, the app asks it once a second for the broadcasts its service sent
    if c.status == .connected {
        if pollTimer == nil { pollTimer = Timer.scheduledTimer(withTimeInterval: 1, repeats: true) { _ in message("poll") } }
    } else { pollTimer?.invalidate(); pollTimer = nil }
}
func message(_ s: String) {
    guard let session = vpnManager?.connection as? NETunnelProviderSession, session.status == .connected || session.status == .reasserting else { return }
    do {
        try session.sendProviderMessage(Data(s.utf8)) { reply in
            if let r = reply, !r.isEmpty { tell(14, String(decoding: r, as: UTF8.self)) }
        }
    } catch { vlog("message not sent: \(describe(error))") }
}

/// at the app's start: is its VPN added already (VpnService.prepare then needs no question), and how is it
@_cdecl("lab_vpn_load") public func labVpnLoad() {
    DispatchQueue.main.async {
        loadManager { m, err in
            if let m = m { watch(m); tell(10, m.isEnabled ? "prepared" : "added") } else { tell(10, "none" + (err.map { ": " + $0 } ?? "")) }
        }
    }
}
/// VpnService.prepare's question: iOS asks the person "Add VPN Configurations?"
@_cdecl("lab_vpn_prepare") public func labVpnPrepare(_ name: UnsafePointer<CChar>) {
    let label = String(cString: name)
    DispatchQueue.main.async {
        loadManager { found, err in
            guard let ext = extensionId() else { tell(12, "fail:the app has no VPN extension"); return }
            let m = found ?? NETunnelProviderManager()
            let p = (m.protocolConfiguration as? NETunnelProviderProtocol) ?? NETunnelProviderProtocol()
            p.providerBundleIdentifier = ext
            if p.serverAddress == nil || p.serverAddress!.isEmpty { p.serverAddress = label }
            m.protocolConfiguration = p
            m.localizedDescription = label
            m.isEnabled = true
            m.saveToPreferences { e in
                if let e = e { tell(12, "fail:The VPN wasn't added: \(describe(e)). \(paidHint)"); return }
                m.loadFromPreferences { e2 in   // (Apple: load a configuration again after saving it, before starting it)
                    if let e2 = e2 { tell(12, "fail:\(describe(e2))"); return }
                    watch(m); tell(12, "ok")
                }
            }
        }
    }
}
/// the app's startService for its VPN service: start the VPN with the intent, or hand the intent to the running one
@_cdecl("lab_vpn_start") public func labVpnStart(_ intent: UnsafePointer<CChar>) {
    let s = String(cString: intent)
    DispatchQueue.main.async {
        func go(_ m: NETunnelProviderManager) {
            let c = m.connection
            if c.status == .connected || c.status == .connecting || c.status == .reasserting { message(s); return }
            func start() {
                do { try c.startVPNTunnel(options: ["lab.intent": s as NSString]) }
                catch { tell(13, "fail:The VPN didn't start: \(describe(error)). \(paidHint)") }
            }
            if m.isEnabled { start(); return }
            m.isEnabled = true   // another VPN was chosen since: this one again, as the app asked
            m.saveToPreferences { e in if let e = e { tell(13, "fail:\(describe(e))") } else { m.loadFromPreferences { _ in start() } } }
        }
        if let m = vpnManager { go(m); return }
        loadManager { m, err in
            if let m = m { watch(m); go(m) } else { tell(13, "fail:the VPN isn't added yet (VpnService.prepare first)" + (err.map { ": " + $0 } ?? "")) }
        }
    }
}
@_cdecl("lab_vpn_stop") public func labVpnStop() { DispatchQueue.main.async { vpnManager?.connection.stopVPNTunnel() } }

// ===================== the extension's side =====================

/// where packets go: iOS's packet flow, or the Simulator's test flow
protocol LabFlow: AnyObject {
    func read(_ h: @escaping ([Data], [NSNumber]) -> Void)
    func write(_ p: [Data], _ protos: [NSNumber])
}
final class RealFlow: LabFlow {
    let f: NEPacketTunnelFlow
    init(_ f: NEPacketTunnelFlow) { self.f = f }
    func read(_ h: @escaping ([Data], [NSNumber]) -> Void) { f.readPackets(completionHandler: h) }
    func write(_ p: [Data], _ protos: [NSNumber]) { _ = f.writePackets(p, withProtocols: protos) }
}

/// one establish(): a socket pair, the app's end given to it, ours moved to and from the flow
final class Pair {
    let mine: Int32, theirs: Int32
    var open = true
    init?() {
        var fds: [Int32] = [0, 0]
        guard socketpair(AF_UNIX, SOCK_DGRAM, 0, &fds) == 0 else { return nil }
        mine = fds[0]; theirs = fds[1]
        // a datagram socket pair's largest packet is its send buffer (2 KB by default here): room for any IP packet,
        // and a queue of them
        for fd in fds {
            var snd: Int32 = 256 * 1024, rcv: Int32 = 2 * 1024 * 1024
            setsockopt(fd, SOL_SOCKET, SO_SNDBUF, &snd, socklen_t(MemoryLayout<Int32>.size))
            if setsockopt(fd, SOL_SOCKET, SO_RCVBUF, &rcv, socklen_t(MemoryLayout<Int32>.size)) != 0 {
                rcv = 512 * 1024; setsockopt(fd, SOL_SOCKET, SO_RCVBUF, &rcv, socklen_t(MemoryLayout<Int32>.size))
            }
        }
    }
    func close() { if open { open = false; Darwin.close(mine) } }
}

final class Tunnel {
    static let shared = Tunnel()
    weak var provider: NEPacketTunnelProvider?
    var flow: LabFlow?
    var startDone: ((Error?) -> Void)?
    var pair: Pair?
    var reading = false, stopping = false
    var replies: [Int: (Data?) -> Void] = [:]
    var nextId = 0
    let lock = NSLock()
    var inPackets = 0, outPackets = 0, inBytes = 0, outBytes = 0, dropped = 0
    var toldDrop = false   // the first drop is logged, with why
    var started = Date()

    func finishStart(_ e: Error?) {
        lock.lock(); let d = startDone; startDone = nil; lock.unlock()
        if let d = d { vlog(e == nil ? "tunnel up" : "tunnel not up: \(describe(e!))"); d(e) }
    }

    /// Builder.establish(): iOS's network settings, then a new socket pair; the app's end is returned
    func establish(_ json: String) -> Int32 {
        guard let flow = flow else { vlog("establish: no packet flow"); return -1 }
        let j = (try? JSONSerialization.jsonObject(with: Data(json.utf8))) as? [String: Any] ?? [:]
        if let p = provider {
            var err: Error? = nil
            let done = DispatchSemaphore(value: 0)
            var finished = false
            p.setTunnelNetworkSettings(Tunnel.settings(j)) { e in err = e; finished = true; done.signal() }
            // the app may call establish() on the main thread: then the run loop keeps going while iOS answers
            if Thread.isMainThread { let until = Date().addingTimeInterval(15); while !finished && Date() < until { RunLoop.current.run(mode: .default, before: Date().addingTimeInterval(0.02)) } }
            else { _ = done.wait(timeout: .now() + 15) }
            if !finished { vlog("establish: iOS didn't answer the network settings in 15 s"); return -1 }
            if let err = err { vlog("establish: network settings refused: \(describe(err))"); finishStart(err); return -1 }
        }
        guard let np = Pair() else { vlog("establish: no socket pair (errno \(errno))"); return -1 }
        lock.lock(); let old = pair; pair = np; lock.unlock()
        old?.close()   // the app's earlier descriptor reads its end, as Android's old tun does once replaced
        pump(np)
        if !reading { reading = true; readLoop() }
        finishStart(nil)
        (flow as? TestFlow)?.run(j)   // the Simulator: the test starts once the tunnel is made
        return np.theirs
    }

    static func settings(_ j: [String: Any]) -> NEPacketTunnelNetworkSettings {
        let s = NEPacketTunnelNetworkSettings(tunnelRemoteAddress: "127.0.0.1")
        let list = { (k: String) -> [String] in (j[k] as? [String]) ?? [] }
        func split(_ a: String) -> (String, Int) { let p = a.split(separator: "/"); return (String(p[0]), p.count > 1 ? Int(p[1]) ?? 32 : 32) }
        func mask(_ n: Int) -> String { let m: UInt32 = n == 0 ? 0 : ~UInt32(0) << UInt32(32 - n); return "\(m >> 24 & 255).\(m >> 16 & 255).\(m >> 8 & 255).\(m & 255)" }
        var a4: [String] = [], m4: [String] = [], a6: [String] = [], p6: [NSNumber] = []
        var r4: [NEIPv4Route] = [], r6: [NEIPv6Route] = [], x4: [NEIPv4Route] = [], x6: [NEIPv6Route] = []
        for a in list("addresses") {
            let (ip, n) = split(a)
            if ip.contains(":") { a6.append(ip); p6.append(NSNumber(value: n)); if n < 128 { r6.append(NEIPv6Route(destinationAddress: ip, networkPrefixLength: NSNumber(value: n))) } }
            else { a4.append(ip); m4.append(mask(n)); if n < 32 { r4.append(NEIPv4Route(destinationAddress: ip, subnetMask: mask(n))) } }   // Android routes the address's own subnet
        }
        for (k, isX) in [("routes", false), ("excluded", true)] {
            for a in list(k) {
                let (ip, n) = split(a)
                if ip.contains(":") {
                    let r = n == 0 ? NEIPv6Route.default() : NEIPv6Route(destinationAddress: ip, networkPrefixLength: NSNumber(value: n))
                    if isX { x6.append(r) } else { r6.append(r) }
                } else {
                    let r = n == 0 ? NEIPv4Route.default() : NEIPv4Route(destinationAddress: ip, subnetMask: mask(n))
                    if isX { x4.append(r) } else { r4.append(r) }
                }
            }
        }
        if !a4.isEmpty { let v = NEIPv4Settings(addresses: a4, subnetMasks: m4); v.includedRoutes = r4; v.excludedRoutes = x4; s.ipv4Settings = v }
        if !a6.isEmpty { let v = NEIPv6Settings(addresses: a6, networkPrefixLengths: p6); v.includedRoutes = r6; v.excludedRoutes = x6; s.ipv6Settings = v }
        let dns = list("dns")
        if !dns.isEmpty {
            let d = NEDNSSettings(servers: dns)
            let sd = list("searchDomains"); if !sd.isEmpty { d.searchDomains = sd }
            d.matchDomains = [""]   // as on Android: the VPN's DNS servers answer every name, also when it routes only them
            s.dnsSettings = d
        }
        if let mtu = j["mtu"] as? Int, mtu > 0 { s.mtu = NSNumber(value: mtu) }
        if let h = j["proxyHost"] as? String, !h.isEmpty, let port = j["proxyPort"] as? Int, port > 0 {
            let p = NEProxySettings()
            p.httpEnabled = true; p.httpServer = NEProxyServer(address: h, port: port)
            p.httpsEnabled = true; p.httpsServer = NEProxyServer(address: h, port: port)
            s.proxySettings = p
        }
        return s
    }

    /// the app's packets to iOS: one blocking read, then what else is waiting, written to the flow together
    func pump(_ p: Pair) {
        let t = Thread { [weak self] in
            let size = 65536
            let buf = UnsafeMutableRawPointer.allocate(byteCount: size, alignment: 16)
            defer { buf.deallocate() }
            while p.open {
                var n = recv(p.mine, buf, size, 0)
                if n < 0 && errno == EINTR { continue }
                if n <= 0 { break }
                var pkts: [Data] = [], protos: [NSNumber] = []
                var bytes = 0
                repeat {
                    let d = Data(bytes: buf, count: n)
                    pkts.append(d); bytes += n
                    protos.append(NSNumber(value: (buf.load(as: UInt8.self) >> 4) == 6 ? AF_INET6 : AF_INET))
                    if pkts.count >= 64 { break }
                    n = recv(p.mine, buf, size, MSG_DONTWAIT)
                } while n > 0
                guard let s = self, let f = s.flow else { break }
                f.write(pkts, protos)
                s.lock.lock(); s.outPackets += pkts.count; s.outBytes += bytes; s.lock.unlock()
            }
            // the app closed its descriptor: unless it made a new one (establish again), the VPN goes off as on Android
            guard let s = self else { return }
            DispatchQueue.global().asyncAfter(deadline: .now() + 3) {
                s.lock.lock(); let current = s.pair === p; s.lock.unlock()
                if current && !s.stopping { vlog("the app closed its tunnel: the VPN goes off"); s.cancel() }
            }
        }
        t.name = "lab-vpn-out"; t.qualityOfService = .userInitiated
        t.start()
    }
    /// iOS's packets to the app (dropped when the app doesn't keep up, as a tun device's queue does)
    func readLoop() {
        flow?.read { [weak self] pkts, _ in
            guard let s = self, !s.stopping else { return }
            s.lock.lock(); let p = s.pair; s.lock.unlock()
            var ok = 0, bytes = 0, drop = 0
            if let p = p, p.open {
                for d in pkts {
                    let r = d.withUnsafeBytes { send(p.mine, $0.baseAddress, d.count, MSG_DONTWAIT) }
                    if r < 0 { drop += 1; if !s.toldDrop { s.toldDrop = true; vlog("dropping packets for the app (errno \(errno))") } } else { ok += 1; bytes += d.count }
                }
            } else { drop = pkts.count }
            s.lock.lock(); s.inPackets += ok; s.inBytes += bytes; s.dropped += drop; s.lock.unlock()
            s.readLoop()
        }
    }
    func cancel() {
        stopping = true
        finishStart(NSError(domain: "lab.droid.vpn", code: 1, userInfo: [NSLocalizedDescriptionKey: "the app's VPN service stopped"]))
        stats()
        pair?.close()
        provider?.cancelTunnelWithError(nil)
    }
    func stats() {
        let s = Date().timeIntervalSince(started)
        vlog(String(format: "moved %ld packets in (%ld KB), %ld out (%ld KB), %ld dropped, in %.0f s", inPackets, inBytes / 1024, outPackets, outBytes / 1024, dropped, s))
    }
}

@objc(LabTunnel) public class LabTunnel: NEPacketTunnelProvider {
    public override func startTunnel(options: [String: NSObject]?, completionHandler: @escaping (Error?) -> Void) {
        let t = Tunnel.shared
        t.provider = self; t.flow = RealFlow(packetFlow); t.stopping = false; t.started = Date()
        t.lock.lock(); t.startDone = completionHandler; t.lock.unlock()
        vlog("iOS starts the tunnel")
        tell(20, (options?["lab.intent"] as? String) ?? "")
        // a service that never makes its tunnel: iOS is told, rather than left waiting
        DispatchQueue.global().asyncAfter(deadline: .now() + 45) {
            t.finishStart(NSError(domain: "lab.droid.vpn", code: 2, userInfo: [NSLocalizedDescriptionKey: "the app's VPN service didn't make its tunnel in 45 s"]))
        }
    }
    public override func stopTunnel(with reason: NEProviderStopReason, completionHandler: @escaping () -> Void) {
        let t = Tunnel.shared
        t.stopping = true
        vlog("iOS stops the tunnel (reason \(reason.rawValue))")
        tell(21, "\(reason.rawValue)")
        t.stats()
        t.lock.lock(); let p = t.pair; t.pair = nil; t.lock.unlock()
        p?.close()
        completionHandler()
    }
    public override func handleAppMessage(_ messageData: Data, completionHandler: ((Data?) -> Void)?) {
        let t = Tunnel.shared
        t.lock.lock(); t.nextId += 1; let id = t.nextId; if let c = completionHandler { t.replies[id] = c }; t.lock.unlock()
        tell(22, "\(id)\n" + String(decoding: messageData, as: UTF8.self))
        DispatchQueue.global().asyncAfter(deadline: .now() + 3) { labVpnAnswer(id, nil) }
    }
}

/// Java's answer to an app message (the broadcasts waiting for the app)
@_cdecl("lab_vpn_reply") public func labVpnReply(_ id: Int32, _ text: UnsafePointer<CChar>?) { labVpnAnswer(Int(id), text.map { String(cString: $0) }) }
func labVpnAnswer(_ id: Int, _ s: String?) {
    let t = Tunnel.shared
    t.lock.lock(); let c = t.replies.removeValue(forKey: id); t.lock.unlock()
    c?(s.map { Data($0.utf8) })
}
@_cdecl("lab_tunnel_establish") public func labTunnelEstablish(_ json: UnsafePointer<CChar>) -> Int32 { Tunnel.shared.establish(String(cString: json)) }
/// the app's VPN service stopped: the VPN goes off
@_cdecl("lab_tunnel_stopped") public func labTunnelStopped() {
    let t = Tunnel.shared
    if t.stopping { return }
    vlog("the app's VPN service stopped: the VPN goes off")
    t.cancel()
}
@_cdecl("lab_vpn_close") public func labVpnClose(_ fd: Int32) { Darwin.close(fd) }

// ===================== the Simulator's stand-in for iOS =====================

/// Simulator: the service runs in the app; its tunnel's packets go to this test flow, which plays the phone's side
@_cdecl("lab_vpn_test_flow") public func labVpnTestFlow() {
    let t = Tunnel.shared
    if t.flow == nil { t.flow = TestFlow(); t.started = Date() }
}
final class TestFlow: LabFlow {
    var waiting: (([Data], [NSNumber]) -> Void)?
    var queue: [Data] = []
    let q = DispatchQueue(label: "lab-vpn-test")
    var src = [UInt8](repeating: 0, count: 4), dst = [UInt8](repeating: 0, count: 4)
    var sent: [UInt16: Date] = [:]
    var answers: [UInt16: (Date, Int, Int)] = [:]   // id -> when, rcode, answer count
    var pings = 0, pingBytes = 0
    var ran = false

    func read(_ h: @escaping ([Data], [NSNumber]) -> Void) {
        q.async {
            if self.queue.isEmpty { self.waiting = h; return }
            let p = self.queue; self.queue = []
            DispatchQueue.global().async { h(p, p.map { _ in NSNumber(value: AF_INET) }) }
        }
    }
    func inject(_ p: [Data]) {
        q.async {
            if let w = self.waiting { self.waiting = nil; DispatchQueue.global().async { w(p, p.map { _ in NSNumber(value: AF_INET) }) } }
            else { self.queue += p }
        }
    }
    func write(_ p: [Data], _ protos: [NSNumber]) {
        let now = Date()
        q.async {
            for d in p {
                let b = [UInt8](d)
                guard b.count >= 28, b[0] >> 4 == 4 else { continue }
                let hl = Int(b[0] & 15) * 4
                if b[9] == 17, b.count >= hl + 8 + 12, b[hl] == 0, b[hl + 1] == 53 {   // UDP from port 53: a DNS answer
                    let dns = hl + 8
                    let id = UInt16(b[dns]) << 8 | UInt16(b[dns + 1])
                    let rcode = Int(b[dns + 3] & 15), an = Int(b[dns + 6]) << 8 | Int(b[dns + 7])
                    if self.answers[id] == nil { self.answers[id] = (now, rcode, an) }
                } else if b[9] == 1, b.count > hl, b[hl] == 0 {   // ICMP echo reply
                    self.pings += 1; self.pingBytes += b.count
                }
            }
        }
    }

    /// after the app's first establish: the test, on its own queue
    func run(_ settings: [String: Any]) {
        if ran { return }; ran = true
        let addrs = ((settings["addresses"] as? [String]) ?? []).map { String($0.split(separator: "/")[0]) }.filter { !$0.contains(":") }
        let dns = ((settings["dns"] as? [String]) ?? []).filter { !$0.contains(":") }
        guard let a = addrs.first, let ad = ip4(a) else { vlog("test: no IPv4 address in the tunnel's settings, nothing sent"); return }
        src = ad
        DispatchQueue.global().asyncAfter(deadline: .now() + 2) { [self] in
            if let d = dns.first, let dd = ip4(d) {
                dst = dd
                ask(1, "example.com"); ask(2, "doubleclick.net")
                wait(8) { self.answers[1] != nil && self.answers[2] != nil }
                for (id, name) in [(UInt16(1), "example.com"), (UInt16(2), "doubleclick.net")] {
                    let (a, s0) = q.sync { (self.answers[id], self.sent[id]) }
                    if let a = a, let s0 = s0 { vlog(String(format: "test: DNS %@ answered in %.0f ms (rcode %ld, %ld answers)", name, a.0.timeIntervalSince(s0) * 1000, a.1, a.2)) }
                    else { vlog("test: DNS \(name): no answer in 8 s") }
                }
                // many at once: how many a second go through the app's tunnel and back
                let t0 = Date()
                for i in 0..<200 { ask(UInt16(100 + i), "example.com") }
                wait(15) { (100..<300).allSatisfy { self.answers[UInt16($0)] != nil } }
                let times = q.sync { (100..<300).compactMap { self.answers[UInt16($0)]?.0 } }
                let last = times.max() ?? Date()
                vlog(String(format: "test: %ld of 200 DNS queries at once answered in %.0f ms", times.count, last.timeIntervalSince(t0) * 1000))
            } else { vlog("test: the tunnel has no IPv4 DNS server, no DNS sent") }
            // pings to the VPN's DNS server (or its own address's neighbour): a VPN that answers them shows the tunnel's speed
            let target = dst != [0, 0, 0, 0] ? dst : [src[0], src[1], src[2], src[3] &+ 1]
            let t1 = Date()
            var batch: [Data] = []
            for i in 0..<2000 { batch.append(echo(target, UInt16(i), 1400)); if batch.count == 50 { inject(batch); batch = []; Thread.sleep(forTimeInterval: 0.002) } }
            wait(10) { self.pings >= 2000 }
            let secs = Date().timeIntervalSince(t1)
            q.sync { vlog(String(format: "test: %ld of 2000 pings (1400 bytes) answered in %.0f ms: %.1f MB/s through the app's tunnel", pings, secs * 1000, Double(pingBytes) / 1048576 / max(secs, 0.001))) }
            Tunnel.shared.stats()
            vlog("test: done")
        }
    }
    func wait(_ secs: Double, _ cond: @escaping () -> Bool) {
        let until = Date().addingTimeInterval(secs)
        while Date() < until { if q.sync(execute: cond) { return }; Thread.sleep(forTimeInterval: 0.02) }
    }
    func ask(_ id: UInt16, _ name: String) {
        var dns: [UInt8] = [UInt8(id >> 8), UInt8(id & 255), 1, 0, 0, 1, 0, 0, 0, 0, 0, 0]
        for l in name.split(separator: ".") { dns.append(UInt8(l.utf8.count)); dns += Array(l.utf8) }
        dns += [0, 0, 1, 0, 1]
        let n = 8 + dns.count
        var udp: [UInt8] = [0xC3, 0x50, 0, 53]   // from port 50000 to 53
        udp.append(UInt8(n >> 8)); udp.append(UInt8(n & 255))
        udp += [0, 0]
        udp += dns
        // the UDP checksum over the pseudo-header, as iOS's packets carry it (personalDNSfilter refuses a packet without)
        var pseudo: [UInt8] = src + dst
        pseudo += [0, 17, UInt8(n >> 8), UInt8(n & 255)]
        var c = sum(pseudo + udp)
        if c == 0 { c = 0xFFFF }
        udp[6] = UInt8(c >> 8); udp[7] = UInt8(c & 255)
        q.sync { sent[id] = Date() }
        inject([ip(17, dst, udp)])
    }
    func echo(_ to: [UInt8], _ seq: UInt16, _ size: Int) -> Data {
        var icmp: [UInt8] = [8, 0, 0, 0, 0x4C, 0x41]
        icmp.append(UInt8(seq >> 8)); icmp.append(UInt8(seq & 255))
        icmp += [UInt8](repeating: 0x61, count: max(0, size - 28))
        let c = sum(icmp); icmp[2] = UInt8(c >> 8); icmp[3] = UInt8(c & 255)
        return ip(1, to, icmp)
    }
    func ip(_ proto: UInt8, _ to: [UInt8], _ payload: [UInt8]) -> Data {
        let len = 20 + payload.count
        var h: [UInt8] = [0x45, 0]
        h.append(UInt8(len >> 8)); h.append(UInt8(len & 255))
        h += [0, 0, 0x40, 0, 64]
        h.append(proto); h += [0, 0]
        h += src; h += to
        let c = sum(h); h[10] = UInt8(c >> 8); h[11] = UInt8(c & 255)
        return Data(h + payload)
    }
    func sum(_ b: [UInt8]) -> UInt16 {
        var s: UInt32 = 0
        var i = 0
        while i + 1 < b.count { s += UInt32(b[i]) << 8 | UInt32(b[i + 1]); i += 2 }
        if i < b.count { s += UInt32(b[i]) << 8 }
        while s >> 16 != 0 { s = (s & 0xFFFF) + (s >> 16) }
        return ~UInt16(s)
    }
    func ip4(_ s: String) -> [UInt8]? { let p = s.split(separator: ".").compactMap { UInt8($0) }; return p.count == 4 ? p : nil }
}
