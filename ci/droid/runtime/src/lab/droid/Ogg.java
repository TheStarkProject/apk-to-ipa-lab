package lab.droid;

import java.io.*;

/** Ogg Vorbis sound for MediaPlayer and SoundPool. iPhone's players (AVPlayer) can't read it, and many games keep their
 *  effects and music in .ogg files (Antimine, Dec 29). Each file is decoded once, by j-ogg's Vorbis decoder
 *  (de.jarnbjo), into a WAV file in the temporary folder, on a thread of its own, and the player plays that. */
public final class Ogg {
    private Ogg() {}

    /** the player for this file: a WAV decoded from it when it is Ogg Vorbis, else the platform's own */
    public static Audio.Player player(Audio a, String path) {
        if (path == null || path.startsWith("http")) return a.openPlayer(path);
        File f = new File(path);
        if (!isVorbis(f)) return a.openPlayer(path);
        File w = wavFor(f);
        return w.isFile() ? a.openPlayer(w.getPath()) : new Later(a, f, w);
    }

    static boolean isVorbis(File f) {
        byte[] h = new byte[64]; int n;
        try (InputStream in = new FileInputStream(f)) { n = in.read(h); } catch (IOException e) { return false; }
        if (n < 36 || h[0] != 'O' || h[1] != 'g' || h[2] != 'g' || h[3] != 'S') return false;
        int at = 27 + (h[26] & 0xff);   // the first page's packet: after its segment table
        return at + 7 <= n && h[at] == 1 && new String(h, at + 1, 6, java.nio.charset.StandardCharsets.ISO_8859_1).equals("vorbis");
    }

    static File wavFor(File f) {
        File d = new File(System.getProperty("java.io.tmpdir", "/tmp"), "lab-ogg");
        String key = f.getAbsolutePath() + "|" + f.length() + "|" + f.lastModified();
        return new File(d, Long.toHexString(key.hashCode() & 0xffffffffL) + "-" + f.length() + ".wav");
    }

    private static final Object LOCK = new Object();   // one file decoded at a time (SoundPool loads many at once)

    /** decode src to a 16-bit WAV at wav (written beside it, then renamed, so a half-written file is never played) */
    static void decode(File src, File wav) throws IOException {
        synchronized (LOCK) {
            if (wav.isFile()) return;
            wav.getParentFile().mkdirs();
            File tmp = new File(wav.getPath() + ".part");
            long t0 = System.nanoTime();
            int rate, ch; long bytes = 0;
            try (RandomAccessFile in = new RandomAccessFile(src, "r"); RandomAccessFile out = new RandomAccessFile(tmp, "rw")) {
                out.setLength(0);
                de.jarnbjo.ogg.FileStream fs = new de.jarnbjo.ogg.FileStream(in);
                de.jarnbjo.ogg.LogicalOggStream ls = (de.jarnbjo.ogg.LogicalOggStream) fs.getLogicalStreams().iterator().next();
                de.jarnbjo.vorbis.VorbisStream vs = new de.jarnbjo.vorbis.VorbisStream(ls);
                rate = vs.getIdentificationHeader().getSampleRate(); ch = vs.getIdentificationHeader().getChannels();
                out.write(new byte[44]);
                byte[] b = new byte[1 << 16];
                for (int empty = 0; empty < 64; ) {
                    int n;
                    try { n = vs.readPcm(b, 0, b.length & ~3); } catch (de.jarnbjo.ogg.EndOfOggStreamException e) { break; }
                    if (n <= 0) { empty++; continue; }
                    empty = 0;
                    for (int i = 0; i + 1 < n; i += 2) { byte x = b[i]; b[i] = b[i + 1]; b[i + 1] = x; }   // the decoder's big-endian to WAV's little-endian
                    out.write(b, 0, n & ~1); bytes += n & ~1;
                }
                out.seek(0); out.write(header(rate, ch, bytes));
            } catch (IOException | RuntimeException e) { tmp.delete(); throw e instanceof IOException ? (IOException) e : new IOException(e); }
            if (!tmp.renameTo(wav)) { tmp.delete(); throw new IOException("can't write " + wav); }
            Droid.log(String.format(java.util.Locale.ROOT, "audio: Ogg Vorbis %s decoded in %d ms (%d Hz, %d channels, %.1f s of sound)",
                src.getName(), (System.nanoTime() - t0) / 1000000, rate, ch, bytes / 2.0 / ch / rate));
        }
    }

    static byte[] header(int rate, int ch, long data) {
        java.nio.ByteBuffer h = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        h.put("RIFF".getBytes(java.nio.charset.StandardCharsets.ISO_8859_1)).putInt((int) (36 + data)).put("WAVEfmt ".getBytes(java.nio.charset.StandardCharsets.ISO_8859_1));
        h.putInt(16).putShort((short) 1).putShort((short) ch).putInt(rate).putInt(rate * ch * 2).putShort((short) (ch * 2)).putShort((short) 16);
        h.put("data".getBytes(java.nio.charset.StandardCharsets.ISO_8859_1)).putInt((int) data);
        return h.array();
    }

    /** a player for an Ogg file not decoded yet: decodes it on prepare (or play), then hands everything to the platform's
     *  player for the WAV, with the settings made meanwhile */
    static final class Later implements Audio.Player {
        final Audio a; final File src, wav; Audio.Player p;
        boolean started, wantPlay, looping, released; float vol = 1, speed = 1; int seekMs = -1, fx = -1;
        Runnable end; Av.Sink sink; Runnable ready; Audio.Failure failed;
        Later(Audio a, File src, File wav) { this.a = a; this.src = src; this.wav = wav; }

        private synchronized void start() {
            if (started) return;
            started = true;
            Thread t = new Thread(new Runnable() { public void run() {
                String why = null;
                try { decode(src, wav); } catch (Throwable e) { why = "Ogg Vorbis " + src.getName() + ": " + e; }
                final String w = why;
                Droid.be.post(new Runnable() { public void run() { opened(w); } }, 0);
            } }, "ogg-decode");
            t.setDaemon(true);
            t.start();
        }
        private void opened(String why) {
            Runnable r; Audio.Failure f;
            synchronized (this) {
                if (released) return;
                r = ready; f = failed;
                if (why == null) {
                    p = a.openPlayer(wav.getPath());
                    p.setVolume(vol); p.setLooping(looping); p.setSpeed(speed);
                    if (end != null) p.onEnd(end);
                    if (sink != null) p.setVideo(sink);
                    if (fx >= 0) p.setFxSession(fx);
                }
            }
            if (why != null) { Droid.log("audio: " + why); if (f != null) f.failed(why); return; }
            final boolean play; final int seek;
            synchronized (this) { play = wantPlay; seek = seekMs; }
            if (r != null || f != null) p.prepare(new Runnable() { public void run() { if (seek >= 0) p.seek(seek); if (ready != null) ready.run(); } }, failed);
            else if (seek >= 0) p.seek(seek);
            if (play) p.play();
        }

        public synchronized void prepare(Runnable ready, Audio.Failure failed) { this.ready = ready; this.failed = failed; if (p != null) p.prepare(ready, failed); else start(); }
        public synchronized void play() { if (p != null) p.play(); else { wantPlay = true; start(); } }
        public synchronized void pause() { if (p != null) p.pause(); else wantPlay = false; }
        public synchronized void seek(int ms) { if (p != null) p.seek(ms); else seekMs = ms; }
        public synchronized int position() { return p != null ? p.position() : Math.max(0, seekMs); }
        public synchronized int duration() { return p != null ? p.duration() : -1; }
        public synchronized boolean playing() { return p != null ? p.playing() : wantPlay; }
        public synchronized void setVolume(float v) { vol = v; if (p != null) p.setVolume(v); }
        public synchronized void setLooping(boolean on) { looping = on; if (p != null) p.setLooping(on); }
        public synchronized void setSpeed(float s) { speed = s; if (p != null) p.setSpeed(s); }
        public synchronized void onEnd(Runnable r) { end = r; if (p != null) p.onEnd(r); }
        public synchronized void setVideo(Av.Sink s) { sink = s; if (p != null) p.setVideo(s); }
        public synchronized void setFxSession(int session) { fx = session; if (p != null) p.setFxSession(session); }
        public synchronized int[] videoSize() { return p != null ? p.videoSize() : null; }
        public synchronized void release() { released = true; if (p != null) p.release(); }
    }
}
