package android.os;

import java.io.*;

public class ParcelFileDescriptor implements Parcelable, Closeable {
    public static final android.os.Parcelable.Creator<ParcelFileDescriptor> CREATOR = new android.os.Parcel.lab$Ref<ParcelFileDescriptor>(ParcelFileDescriptor.class);
    public static final int MODE_READ_ONLY = 0x10000000, MODE_WRITE_ONLY = 0x20000000, MODE_READ_WRITE = 0x30000000, MODE_CREATE = 0x08000000, MODE_TRUNCATE = 0x04000000, MODE_APPEND = 0x02000000;
    private final File mFile;
    public ParcelFileDescriptor(File f) { mFile = f; }
    public ParcelFileDescriptor(ParcelFileDescriptor w) { mFile = w.mFile; mSock = w.mSock; mSockFd = w.mSockFd; }
    public ParcelFileDescriptor dup() {
        if (mSock < 0) return new ParcelFileDescriptor(this);
        try { return sock(lab.droid.Posix.get("dup").dup(mSockFd)); } catch (android.system.ErrnoException e) { return new ParcelFileDescriptor(this); }
    }
    // a descriptor that is no file: a socket or pipe (the VPN's packet descriptor, createPipe, adoptFd)
    private int mSock = -1;
    private FileDescriptor mSockFd;
    private boolean mDetached;
    private ParcelFileDescriptor(int fd) { mFile = new File("/dev/fd/" + fd); mSock = fd; mSockFd = lab.droid.Posix.fd(fd); }
    private static ParcelFileDescriptor sock(FileDescriptor d) { ParcelFileDescriptor p = new ParcelFileDescriptor(lab.droid.Posix.number(d)); p.mSockFd = d; return p; }
    /** the VPN's packet descriptor (lab.droid.Vpn) */
    public static ParcelFileDescriptor lab$socket(int fd, boolean blocking) {
        ParcelFileDescriptor p = new ParcelFileDescriptor(fd);
        if (!blocking) try { android.system.Os.fcntlInt(p.mSockFd, android.system.OsConstants.F_SETFL, android.system.OsConstants.O_NONBLOCK); } catch (Throwable t) { lab.droid.Droid.log("droid-vpn: non-blocking not set: " + t); }
        return p;
    }
    public static ParcelFileDescriptor adoptFd(int fd) { return new ParcelFileDescriptor(fd); }
    public static ParcelFileDescriptor fromFd(int fd) throws IOException {
        try { return sock(lab.droid.Posix.get("dup").dup(lab.droid.Posix.fd(fd))); } catch (android.system.ErrnoException e) { throw new IOException(e.getMessage(), e); }
    }
    /** a copy of a socket's descriptor, as Android's (DNS blockers poll their forwarding sockets with it: AdAway's DnsQuery) */
    public static ParcelFileDescriptor fromSocket(java.net.Socket s) { return dupOf(s); }
    public static ParcelFileDescriptor fromDatagramSocket(java.net.DatagramSocket s) { return dupOf(s); }
    private static ParcelFileDescriptor dupOf(Object socket) {
        FileDescriptor d = null;   // (libcore's getFileDescriptor$, by name: the headless bench's JDK has none)
        try { d = (FileDescriptor) socket.getClass().getMethod("getFileDescriptor$").invoke(socket); } catch (Throwable t) { lab.droid.Droid.log("droid: no descriptor for " + socket + ": " + t); }
        if (d == null || !d.valid()) return null;
        try { return sock(lab.droid.Posix.get("dup").dup(d)); } catch (android.system.ErrnoException e) { return null; }
    }
    public static ParcelFileDescriptor[] createPipe() throws IOException {
        try { FileDescriptor[] p = lab.droid.Posix.get("pipe").pipe(); return new ParcelFileDescriptor[] { sock(p[0]), sock(p[1]) }; }
        catch (android.system.ErrnoException e) { throw new IOException(e.getMessage(), e); }
    }
    public static ParcelFileDescriptor[] createReliablePipe() throws IOException { return createPipe(); }
    public static ParcelFileDescriptor[] createSocketPair() throws IOException { return pair(android.system.OsConstants.SOCK_STREAM); }
    public static ParcelFileDescriptor[] createSocketPair(int type) throws IOException { return pair(type); }
    public static ParcelFileDescriptor[] createReliableSocketPair() throws IOException { return pair(android.system.OsConstants.SOCK_STREAM); }
    private static ParcelFileDescriptor[] pair(int type) throws IOException {
        FileDescriptor a = new FileDescriptor(), b = new FileDescriptor();
        try { lab.droid.Posix.get("socketpair").socketpair(android.system.OsConstants.AF_UNIX, type, 0, a, b); } catch (android.system.ErrnoException e) { throw new IOException(e.getMessage(), e); }
        return new ParcelFileDescriptor[] { sock(a), sock(b) };
    }
    /** a descriptor the app opened itself: back to the file it was opened on, where the runtime noted it */
    public static ParcelFileDescriptor dup(FileDescriptor fd) throws IOException { File f = lab.droid.FdFiles.of(fd); if (f == null) throw new IOException("dup: unknown descriptor"); return new ParcelFileDescriptor(f); }
    public static ParcelFileDescriptor open(File f, int mode) throws FileNotFoundException {
        if ((mode & MODE_CREATE) == 0 && !f.exists()) throw new FileNotFoundException(f.getPath());
        if ((mode & (MODE_CREATE | MODE_TRUNCATE)) != 0 && (!f.exists() || (mode & MODE_TRUNCATE) != 0)) {   // as Android does: the file exists (empty) once opened for writing
            File d = f.getParentFile(); if (d != null) d.mkdirs();
            try { new FileOutputStream(f, (mode & MODE_TRUNCATE) == 0).close(); } catch (IOException e) { throw new FileNotFoundException(f.getPath() + ": " + e.getMessage()); }
        }
        return new ParcelFileDescriptor(f);
    }
    public static int parseMode(String mode) {
        if (mode == null || mode.equals("r")) return MODE_READ_ONLY;
        int m = mode.contains("r") && mode.contains("w") ? MODE_READ_WRITE : mode.contains("w") ? MODE_WRITE_ONLY : MODE_READ_ONLY;
        if (mode.contains("w")) m |= MODE_CREATE;
        if (mode.contains("t") || mode.equals("w")) m |= MODE_TRUNCATE;
        if (mode.contains("a")) m |= MODE_APPEND;
        return m;
    }
    /** one descriptor for the object's life, as Android's: a fresh RandomAccessFile each call was closed by the garbage
     *  collector while the app still wrote through it (PrintHelper's PDF: "write failed: EBADF" on iPhone, Dec 29) */
    public synchronized FileDescriptor getFileDescriptor() { if (mSock >= 0) return mSockFd; return getFd() < 0 && mOpen == null ? null : fd(); }
    private FileDescriptor fd() { try { return mOpen.getFD(); } catch (IOException e) { return null; } }
    public long getStatSize() { return mSock >= 0 ? -1 : mFile.length(); }
    private RandomAccessFile mOpen;   // a real descriptor, once the app asks for its number (native code: DataStore's shared counter)
    public synchronized int getFd() {
        if (mSock >= 0) { if (mDetached) throw new IllegalStateException("Already closed"); return mSock; }
        if (mOpen == null) {
            try { mOpen = new RandomAccessFile(mFile, "rw"); } catch (IOException e) { try { mOpen = new RandomAccessFile(mFile, "r"); } catch (IOException e2) { return -1; } }
            try { lab.droid.FdFiles.note(mOpen.getFD(), mFile); } catch (IOException e) {}
        }
        try { return number(mOpen.getFD()); } catch (IOException e) { return -1; }
    }
    /** a FileDescriptor's number: its field "descriptor" (Android's libcore, MobiVM), "fd" (OpenJDK, the Linux bench) */
    static int number(FileDescriptor d) {
        for (String n : new String[] { "descriptor", "fd" }) try { java.lang.reflect.Field f = FileDescriptor.class.getDeclaredField(n); f.setAccessible(true); return f.getInt(d); } catch (Throwable t) {}
        return -1;
    }
    public synchronized int detachFd() { int n = getFd(); mOpen = null; mDetached = true; return n; }   // the app owns it now
    public synchronized void close() {
        if (mOpen != null) { try { mOpen.close(); } catch (IOException e) {} mOpen = null; }
        if (mSock >= 0 && !mDetached) { mDetached = true; try { lab.droid.Posix.get("close").close(mSockFd); } catch (Throwable t) { } }
    }
    public File lab$file() { return mFile; }
    public int describeContents() { return 0; }
    public void writeToParcel(Parcel p, int f) { p.lab$put(this); }
    // (a socket or pipe opens as /dev/fd/N, a copy of its descriptor)
    // shortcut: /dev/fd needs the system's fd file system, which iOS has as macOS does; if it ever lacks it, wrap mSockFd instead
    public static class AutoCloseInputStream extends FileInputStream {
        private final ParcelFileDescriptor p;
        public AutoCloseInputStream(ParcelFileDescriptor p) throws FileNotFoundException { super(p.mFile); this.p = p; }
        @Override public void close() throws IOException { super.close(); if (p.mSock >= 0) p.close(); }
    }
    public static class AutoCloseOutputStream extends FileOutputStream {
        private final ParcelFileDescriptor p;
        public AutoCloseOutputStream(ParcelFileDescriptor p) throws FileNotFoundException { super(p.mFile); this.p = p; }
        @Override public void close() throws IOException { super.close(); if (p.mSock >= 0) p.close(); }
    }
}
