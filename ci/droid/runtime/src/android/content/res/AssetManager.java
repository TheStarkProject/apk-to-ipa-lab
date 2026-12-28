package android.content.res;

import java.io.*;
import lab.droid.Droid;

/** The APK's assets/ folder, copied into the iPhone app as assets/. */
public final class AssetManager implements AutoCloseable {
    public static final int ACCESS_UNKNOWN = 0, ACCESS_RANDOM = 1, ACCESS_STREAMING = 2, ACCESS_BUFFER = 3;
    private File root() { return new File(Droid.be.bundleDir(), "assets"); }
    private File file(String name) { while (name.startsWith("/")) name = name.substring(1); return new File(root(), name); }
    public InputStream open(String name) throws IOException {
        File f = file(name);
        if (name.equals("_cl_") && godotSimGl()) return godotArgs(f);
        if (!f.isFile()) throw new FileNotFoundException(name); return new BufferedInputStream(new FileInputStream(f)); }
    /** Godot 4 reads its command line from the asset _cl_ (a count, then each argument's length and UTF-8 bytes, little
     *  endian). In the iPhone Simulator, Metal is Apple GPU family 2, without cube-map arrays, and Godot's Vulkan renderers
     *  refuse to start there ("Couldn't initialize Vulkan device features", OpenHole and Bounce Echo, Dec 28), while real
     *  iPhones have them. There the game is started on Godot's Compatibility renderer (OpenGL ES 3) instead, as Godot's
     *  own --rendering-method switch does; a game that already uses it is unchanged. LAB_GODOT_GL=0 turns this off. */
    static boolean godotSimGl() { return System.getenv("SIMULATOR_UDID") != null && !"0".equals(System.getenv("LAB_GODOT_GL")); }
    static InputStream godotArgs(File f) throws IOException {
        java.util.List<byte[]> args = new java.util.ArrayList<byte[]>();
        if (f.isFile()) {
            DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(f)));
            try { int n = Integer.reverseBytes(in.readInt()); for (int i = 0; i < n && i < 4096; i++) { int l = Integer.reverseBytes(in.readInt()); if (l < 0 || l > 65536) break; byte[] b = new byte[l]; in.readFully(b); args.add(b); } }
            catch (EOFException e) { } finally { in.close(); }
        }
        for (String a : new String[] { "--rendering-method", "gl_compatibility", "--rendering-driver", "opengl3" }) args.add(a.getBytes("UTF-8"));
        ByteArrayOutputStream o = new ByteArrayOutputStream(); DataOutputStream d = new DataOutputStream(o);
        d.writeInt(Integer.reverseBytes(args.size())); for (byte[] b : args) { d.writeInt(Integer.reverseBytes(b.length)); d.write(b); }
        Droid.log("droid: Godot in the Simulator: started on its Compatibility renderer (the Simulator's Metal can't run Godot's Vulkan renderers)");
        return new ByteArrayInputStream(o.toByteArray());
    }
    public InputStream open(String name, int mode) throws IOException { return open(name); }
    public AssetFileDescriptor openFd(String name) throws IOException { File f = file(name); if (!f.isFile()) throw new FileNotFoundException(name); return new AssetFileDescriptor(f); }
    public String[] list(String path) throws IOException { String[] l = file(path).list(); if (l == null) return new String[0]; java.util.Arrays.sort(l); return l; }
    public XmlResourceParser openXmlResourceParser(String name) throws IOException { throw new FileNotFoundException(name); }
    public String[] getLocales() { return new String[] { "en" }; }
    public void close() {}
    /** for the runtime: the file behind an asset path */
    public File lab$file(String name) { return file(name); }
}
