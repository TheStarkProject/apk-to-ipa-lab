package lab.droid;

import android.system.ErrnoException;
import java.io.FileDescriptor;

/**
 * The raw descriptor calls android.system.Os and the VPN need (pipe, poll, read, write, close, socketpair, fcntl): the
 * iPhone part sets impl from MobiVM's own libcore (lab.droid.ios.IosPosix, real system calls). The Linux bench has none:
 * they fail with ENOSYS there, as before.
 */
public final class Posix {
    public interface Impl {
        FileDescriptor[] pipe() throws ErrnoException;
        void close(FileDescriptor fd) throws ErrnoException;
        int read(FileDescriptor fd, byte[] b, int off, int n) throws ErrnoException;
        int read(FileDescriptor fd, java.nio.ByteBuffer b) throws ErrnoException;
        int write(FileDescriptor fd, byte[] b, int off, int n) throws ErrnoException;
        int write(FileDescriptor fd, java.nio.ByteBuffer b) throws ErrnoException;
        void socketpair(int domain, int type, int protocol, FileDescriptor a, FileDescriptor b) throws ErrnoException;
        FileDescriptor dup(FileDescriptor fd) throws ErrnoException;
        int fcntl(FileDescriptor fd, int cmd, int arg) throws ErrnoException;
        int poll(android.system.StructPollfd[] fds, int timeoutMs) throws ErrnoException;
        /** a java.net.Socket's or DatagramSocket's own descriptor (libcore's getFileDescriptor$) */
        FileDescriptor socketFd(Object socket);
    }
    public static volatile Impl impl;
    public static Impl get(String what) throws ErrnoException {
        Impl i = impl;
        if (i == null) throw new ErrnoException(what, android.system.OsConstants.ENOSYS);
        return i;
    }

    /** a FileDescriptor for a descriptor number (its field "descriptor" in Android's libcore and MobiVM, "fd" in OpenJDK) */
    public static FileDescriptor fd(int n) {
        FileDescriptor d = new FileDescriptor();
        for (String f : new String[] { "descriptor", "fd" }) try { java.lang.reflect.Field x = FileDescriptor.class.getDeclaredField(f); x.setAccessible(true); x.setInt(d, n); return d; } catch (Throwable t) { }
        return d;
    }
    public static int number(FileDescriptor d) {
        if (d == null) return -1;
        for (String n : new String[] { "descriptor", "fd" }) try { java.lang.reflect.Field f = FileDescriptor.class.getDeclaredField(n); f.setAccessible(true); return f.getInt(d); } catch (Throwable t) { }
        return -1;
    }
}
