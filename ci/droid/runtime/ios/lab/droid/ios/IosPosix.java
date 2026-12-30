package lab.droid.ios;

import android.system.ErrnoException;
import java.io.FileDescriptor;
import libcore.io.Libcore;

/**
 * lab.droid.Posix on MobiVM's libcore (real system calls). Android apps pass Linux's numbers (android.system.OsConstants
 * holds Linux values): O_NONBLOCK and the errors that differ are turned into the iPhone's and back here.
 */
final class IosPosix implements lab.droid.Posix.Impl {
    static void install() { if (lab.droid.Posix.impl == null) lab.droid.Posix.impl = new IosPosix(); }

    private static final int LINUX_O_NONBLOCK = 2048, DARWIN_O_NONBLOCK = 4, F_GETFL = 3, F_SETFL = 4;
    /** Darwin's errno as Linux's (the ones a packet loop meets) */
    static int linux(int e) {
        switch (e) {
            case 35: return 11;    // EAGAIN
            case 36: return 115;   // EINPROGRESS
            case 40: return 90;    // EMSGSIZE
            case 54: return 104;   // ECONNRESET
            case 55: return 105;   // ENOBUFS
            case 57: return 107;   // ENOTCONN
            case 60: return 110;   // ETIMEDOUT
            case 61: return 111;   // ECONNREFUSED
            case 32: return 32;    // EPIPE
            default: return e;
        }
    }
    private static ErrnoException err(String what, libcore.io.ErrnoException e) { return new ErrnoException(what, linux(e.errno), e); }

    public FileDescriptor[] pipe() throws ErrnoException { try { return Libcore.os.pipe(); } catch (libcore.io.ErrnoException e) { throw err("pipe", e); } }
    public void close(FileDescriptor fd) throws ErrnoException { try { Libcore.os.close(fd); } catch (libcore.io.ErrnoException e) { throw err("close", e); } }
    public int read(FileDescriptor fd, byte[] b, int off, int n) throws ErrnoException { try { return Libcore.os.read(fd, b, off, n); } catch (libcore.io.ErrnoException e) { throw err("read", e); } }
    public int read(FileDescriptor fd, java.nio.ByteBuffer b) throws ErrnoException { try { return Libcore.os.read(fd, b); } catch (libcore.io.ErrnoException e) { throw err("read", e); } }
    public int write(FileDescriptor fd, byte[] b, int off, int n) throws ErrnoException { try { return Libcore.os.write(fd, b, off, n); } catch (libcore.io.ErrnoException e) { throw err("write", e); } }
    public int write(FileDescriptor fd, java.nio.ByteBuffer b) throws ErrnoException { try { return Libcore.os.write(fd, b); } catch (libcore.io.ErrnoException e) { throw err("write", e); } }
    public void socketpair(int domain, int type, int protocol, FileDescriptor a, FileDescriptor b) throws ErrnoException {
        try { Libcore.os.socketpair(domain, type, protocol, a, b); } catch (libcore.io.ErrnoException e) { throw err("socketpair", e); }
    }
    public FileDescriptor dup(FileDescriptor fd) throws ErrnoException { try { return Libcore.os.dup(fd); } catch (libcore.io.ErrnoException e) { throw err("dup", e); } }
    public int fcntl(FileDescriptor fd, int cmd, int arg) throws ErrnoException {
        try {
            if (cmd == F_SETFL) return Libcore.os.fcntlLong(fd, cmd, (arg & ~LINUX_O_NONBLOCK) | ((arg & LINUX_O_NONBLOCK) != 0 ? DARWIN_O_NONBLOCK : 0));
            if (cmd == F_GETFL) { int f = Libcore.os.fcntlVoid(fd, cmd); return (f & ~DARWIN_O_NONBLOCK) | ((f & DARWIN_O_NONBLOCK) != 0 ? LINUX_O_NONBLOCK : 0); }
            return Libcore.os.fcntlLong(fd, cmd, arg);
        } catch (libcore.io.ErrnoException e) { throw err("fcntl", e); }
    }
    // called by name here, so MobiVM's tree shaker keeps them (by reflection they were gone: NoSuchMethodException, Dec 30)
    public FileDescriptor socketFd(Object s) {
        if (s instanceof java.net.DatagramSocket) return ((java.net.DatagramSocket) s).getFileDescriptor$();
        if (s instanceof java.net.Socket) return ((java.net.Socket) s).getFileDescriptor$();
        return null;
    }
    public int poll(android.system.StructPollfd[] fds, int timeoutMs) throws ErrnoException {
        libcore.io.StructPollfd[] p = new libcore.io.StructPollfd[fds.length];
        for (int i = 0; i < fds.length; i++) { p[i] = new libcore.io.StructPollfd(); p[i].fd = fds[i].fd; p[i].events = fds[i].events; }   // (POLLIN... are the same numbers)
        int n;
        try { n = Libcore.os.poll(p, timeoutMs); } catch (libcore.io.ErrnoException e) { throw err("poll", e); }
        for (int i = 0; i < fds.length; i++) fds[i].revents = p[i].revents;
        return n;
    }
}
