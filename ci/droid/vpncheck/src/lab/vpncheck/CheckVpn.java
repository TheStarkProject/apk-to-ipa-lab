package lab.vpncheck;

import android.content.Intent;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructPollfd;
import android.util.Log;
import java.io.FileDescriptor;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * A small VPN like the DNS blockers: its tunnel takes the DNS server 10.111.0.53. DNS queries to it are sent on to the
 * upstream server through a protected socket and the answers written back; pings to it are answered at once (the
 * tunnel's speed). The read loop waits with Os.poll on the tunnel and a pipe that wakes it to stop, as DNS66 does.
 */
public class CheckVpn extends VpnService {
    static final String CONNECT = "lab.vpncheck.CONNECT", DISCONNECT = "lab.vpncheck.DISCONNECT", TAG = "VpnCheck";
    private ParcelFileDescriptor tun;
    private FileDescriptor[] wake;
    private Thread loop;
    private final ExecutorService pool = Executors.newFixedThreadPool(16);
    private String upstream = "1.1.1.1";

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String a = intent == null ? CONNECT : intent.getAction();
        if (DISCONNECT.equals(a)) { stopSelf(); return START_NOT_STICKY; }
        if (intent != null && intent.getStringExtra("upstream") != null) upstream = intent.getStringExtra("upstream");
        if (loop == null) start();
        return START_STICKY;
    }

    private void tell(String state) { Log.i(TAG, "state " + state); sendBroadcast(new Intent(MainActivity.STATUS).putExtra("state", state)); }

    private void start() {
        Builder b = new Builder();
        b.setSession("VPN Check");
        b.addAddress("10.111.0.2", 32);
        b.addRoute("10.111.0.53", 32);
        b.addDnsServer("10.111.0.53");
        b.setMtu(1500);
        b.setBlocking(true);
        tun = b.establish();
        if (tun == null) { tell("failed"); stopSelf(); return; }
        try { wake = Os.pipe(); } catch (Exception e) { Log.w(TAG, "no pipe: " + e); }
        loop = new Thread(this::run, "vpncheck-loop");
        loop.start();
        tell("connected");
    }

    private void run() {
        FileInputStream in = new FileInputStream(tun.getFileDescriptor());
        final FileOutputStream out = new FileOutputStream(tun.getFileDescriptor());
        byte[] buf = new byte[32767];
        long packets = 0;
        try {
            while (true) {
                if (wake != null) {
                    StructPollfd t = new StructPollfd(); t.fd = tun.getFileDescriptor(); t.events = (short) OsConstants.POLLIN;
                    StructPollfd w = new StructPollfd(); w.fd = wake[0]; w.events = (short) OsConstants.POLLIN;
                    Os.poll(new StructPollfd[] { t, w }, -1);
                    if (w.revents != 0) break;
                    if ((t.revents & OsConstants.POLLIN) == 0) continue;
                }
                int n = in.read(buf);
                if (n <= 0) break;
                packets++;
                final byte[] p = java.util.Arrays.copyOf(buf, n);
                if ((p[0] >> 4) != 4 || n < 28) continue;
                int hl = (p[0] & 15) * 4, proto = p[9] & 255;
                if (proto == 1 && (p[hl] & 255) == 8) { write(out, echoReply(p, hl)); continue; }
                if (proto == 17 && ((p[hl + 2] & 255) << 8 | (p[hl + 3] & 255)) == 53) pool.execute(() -> dns(out, p, hl));
            }
        } catch (Exception e) { Log.w(TAG, "loop ended: " + e); }
        Log.i(TAG, "loop read " + packets + " packets");
    }

    private void dns(FileOutputStream out, byte[] p, int hl) {
        try (DatagramSocket s = new DatagramSocket()) {
            protect(s);
            s.setSoTimeout(4000);
            int len = p.length - hl - 8;
            s.send(new DatagramPacket(p, hl + 8, len, InetAddress.getByName(upstream), 53));
            byte[] r = new byte[4096];
            DatagramPacket a = new DatagramPacket(r, r.length);
            s.receive(a);
            write(out, udpReply(p, hl, r, a.getLength()));
        } catch (Exception e) { Log.w(TAG, "dns: " + e); }
    }

    private static synchronized void write(FileOutputStream out, byte[] p) { try { out.write(p); } catch (Exception e) { Log.w(TAG, "write: " + e); } }

    /** the answer as a packet from the DNS address back to the query's sender */
    static byte[] udpReply(byte[] q, int hl, byte[] data, int n) {
        byte[] r = new byte[20 + 8 + n];
        r[0] = 0x45; int tl = r.length; r[2] = (byte) (tl >> 8); r[3] = (byte) tl; r[6] = 0x40; r[8] = 64; r[9] = 17;
        System.arraycopy(q, 16, r, 12, 4); System.arraycopy(q, 12, r, 16, 4);   // from the DNS address, to the sender
        sum(r, 0, 20, 10);
        r[20] = q[hl + 2]; r[21] = q[hl + 3]; r[22] = q[hl]; r[23] = q[hl + 1];   // ports swapped
        r[24] = (byte) ((8 + n) >> 8); r[25] = (byte) (8 + n);
        System.arraycopy(data, 0, r, 28, n);
        return r;
    }
    static byte[] echoReply(byte[] q, int hl) {
        byte[] r = q.clone();
        System.arraycopy(q, 16, r, 12, 4); System.arraycopy(q, 12, r, 16, 4);
        r[10] = 0; r[11] = 0; sum(r, 0, hl, 10);
        r[hl] = 0; r[hl + 2] = 0; r[hl + 3] = 0; sum(r, hl, r.length - hl, hl + 2);
        return r;
    }
    static void sum(byte[] b, int off, int len, int at) {
        long s = 0;
        for (int i = 0; i + 1 < len; i += 2) s += ((b[off + i] & 255) << 8) | (b[off + i + 1] & 255);
        if ((len & 1) != 0) s += (b[off + len - 1] & 255) << 8;
        while ((s >> 16) != 0) s = (s & 0xFFFF) + (s >> 16);
        int c = (int) (~s & 0xFFFF); b[at] = (byte) (c >> 8); b[at + 1] = (byte) c;
    }

    @Override public void onRevoke() { Log.i(TAG, "revoked"); super.onRevoke(); }

    @Override public void onDestroy() {
        try { if (wake != null) Os.write(wake[1], new byte[] { 1 }, 0, 1); } catch (Exception e) { Log.w(TAG, "wake: " + e); }
        try { if (tun != null) tun.close(); } catch (Exception e) { }
        pool.shutdownNow();
        tell("off");
        super.onDestroy();
    }
}
