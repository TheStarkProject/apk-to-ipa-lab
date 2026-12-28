import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;

/**
 * One checksum for the shape of a set of classes: each class's superclass and interfaces, its instance fields in
 * order, and the methods others can call (not private, not static). MobiVM's compiled-class cache keeps an app's
 * class compiled against the runtime's classes as they were then: when a runtime class later gains a field or a method,
 * the cached app class still reads fields and calls methods at the old places. Horse Poker (Unreal 5, Dec 28) read a
 * String where its Map field had been and stopped with "String does not implement Map" at start-up, until the cache
 * was emptied. A change of shape here empties the cache (ci/droid/build.sh); a change inside a method body does not,
 * since other classes don't depend on it.
 *
 *   java -cp ASM:. LayoutPrint DIR|JAR ...    (prints the checksum)
 */
public class LayoutPrint {
    public static void main(String[] a) throws Exception {
        TreeMap<String, String> shapes = new TreeMap<String, String>();
        for (String p : a) {
            File f = new File(p);
            if (f.isDirectory()) {
                try (java.util.stream.Stream<Path> s = Files.walk(f.toPath())) {
                    for (Path c : (Iterable<Path>) s.filter(x -> x.toString().endsWith(".class"))::iterator) add(shapes, Files.readAllBytes(c));
                }
            } else if (f.isFile()) {
                try (ZipFile z = new ZipFile(f)) {
                    for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements(); ) {
                        ZipEntry en = e.nextElement();
                        if (en.getName().endsWith(".class")) try (InputStream in = z.getInputStream(en)) { add(shapes, in.readAllBytes()); }
                    }
                }
            }
        }
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        for (Map.Entry<String, String> e : shapes.entrySet()) { md.update(e.getKey().getBytes("UTF-8")); md.update(e.getValue().getBytes("UTF-8")); md.update((byte) '\n'); }
        StringBuilder h = new StringBuilder(); for (byte b : md.digest()) h.append(String.format("%02x", b));
        System.out.println(h.substring(0, 24) + " " + shapes.size());
    }

    static void add(Map<String, String> shapes, byte[] b) {
        final StringBuilder s = new StringBuilder(); final String[] name = new String[1];
        new ClassReader(b).accept(new ClassVisitor(Opcodes.ASM9) {
            public void visit(int v, int acc, String n, String sig, String sup, String[] itf) {
                name[0] = n; s.append(acc & (Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT | Opcodes.ACC_FINAL)).append(' ').append(sup).append(' ').append(itf == null ? "" : String.join(",", itf)).append(" |");
            }
            public FieldVisitor visitField(int acc, String n, String d, String sig, Object v) {
                if ((acc & Opcodes.ACC_STATIC) == 0) s.append(' ').append(n).append(':').append(d);
                return null;
            }
            public MethodVisitor visitMethod(int acc, String n, String d, String sig, String[] ex) {
                if ((acc & (Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC)) == 0) s.append(" m").append(acc & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_FINAL)).append(' ').append(n).append(d);
                return null;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        shapes.put(name[0], s.toString());
    }
}
