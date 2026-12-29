import java.util.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/**
 * LSPosed's HiddenApiBypass under a shrunk name. The library reads Android's runtime (ART) memory through Unsafe to
 * lift Android's hidden-API rules; iPhone has neither ART nor those rules. Under its own name the runtime replaces it
 * (runtime/src/org/lsposed/hiddenapibypass, whose calls answer without doing anything); after R8 has renamed it (Aurora
 * Store's nk3, Dec 21) nothing matched, its static setup failed on dalvik.system.VMRuntime and ART's field offsets, and
 * the rest of the app's Application.onCreate never ran. A class whose static fields are the library's own (artMethodSize,
 * artMethodBias, methodsOffset, artOffset: R8 keeps them as they are read by name) gets the stand-in's behaviour: no
 * static setup, and each static method answers at once (true for the exemption calls, an empty list, or nothing).
 * Classes in the library's package under a shrunk name get the same. Run once on every class by CtorFix.
 */
public final class BypassFix {
    static final Set<String> MARK = new HashSet<String>(Arrays.asList("artMethodSize", "artMethodBias", "methodsOffset", "artOffset", "artFieldSize", "artFieldBias"));
    static final List<String> classes = new ArrayList<String>();

    static byte[] fix(byte[] b) {
        final int[] hits = { 0 };
        new ClassReader(b).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override public FieldVisitor visitField(int acc, String n, String d, String s, Object v) {
                if ((acc & Opcodes.ACC_STATIC) != 0 && MARK.contains(n)) hits[0]++;
                return null;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        // or any class R8 renamed inside the library's own package (Taskbar's org.lsposed.hiddenapibypass.k, Dec 29)
        String name = new ClassReader(b).getClassName();
        boolean ownPkg = name.startsWith("org/lsposed/hiddenapibypass/") && !name.equals("org/lsposed/hiddenapibypass/HiddenApiBypass");
        if (hits[0] < 4 && !ownPkg) return b;
        ClassNode cn = new ClassNode();
        new ClassReader(b).accept(cn, ClassReader.SKIP_FRAMES);
        for (MethodNode m : cn.methods) {
            if ((m.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) != 0) continue;
            boolean clinit = m.name.equals("<clinit>");
            if (!clinit && (m.access & Opcodes.ACC_STATIC) == 0) continue;
            InsnList l = new InsnList();
            Type r = Type.getReturnType(m.desc);
            int stack = 2;
            if (clinit) {
                // its collections still start empty: app code reads them directly (SecondScreen adds to
                // org.lsposed.hiddenapibypass.i.f, a HashSet of exempted names, Dec 29)
                for (FieldNode f : cn.fields) {
                    if ((f.access & Opcodes.ACC_STATIC) == 0) continue;
                    String impl = f.desc.equals("Ljava/util/Set;") || f.desc.equals("Ljava/util/HashSet;") ? "java/util/HashSet"
                        : f.desc.equals("Ljava/util/List;") || f.desc.equals("Ljava/util/ArrayList;") || f.desc.equals("Ljava/util/Collection;") ? "java/util/ArrayList"
                        : f.desc.equals("Ljava/util/Map;") || f.desc.equals("Ljava/util/HashMap;") ? "java/util/HashMap" : null;
                    if (impl == null) continue;
                    l.add(new TypeInsnNode(Opcodes.NEW, impl)); l.add(new InsnNode(Opcodes.DUP));
                    l.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, impl, "<init>", "()V", false));
                    l.add(new FieldInsnNode(Opcodes.PUTSTATIC, cn.name, f.name, f.desc));
                }
            }
            switch (clinit ? Type.VOID : r.getSort()) {
                case Type.VOID: l.add(new InsnNode(Opcodes.RETURN)); break;
                case Type.BOOLEAN: l.add(new InsnNode(Opcodes.ICONST_1)); l.add(new InsnNode(Opcodes.IRETURN)); break;
                case Type.LONG: l.add(new InsnNode(Opcodes.LCONST_0)); l.add(new InsnNode(Opcodes.LRETURN)); break;
                case Type.FLOAT: l.add(new InsnNode(Opcodes.FCONST_0)); l.add(new InsnNode(Opcodes.FRETURN)); break;
                case Type.DOUBLE: l.add(new InsnNode(Opcodes.DCONST_0)); l.add(new InsnNode(Opcodes.DRETURN)); break;
                case Type.OBJECT: {
                    String t = r.getInternalName();
                    if (t.equals("java/util/List") || t.equals("java/util/Collection") || t.equals("java/lang/Iterable") || t.equals("java/util/ArrayList")) {
                        l.add(new TypeInsnNode(Opcodes.NEW, "java/util/ArrayList")); l.add(new InsnNode(Opcodes.DUP));
                        l.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/util/ArrayList", "<init>", "()V", false));
                    } else l.add(new InsnNode(Opcodes.ACONST_NULL));
                    l.add(new InsnNode(Opcodes.ARETURN)); break;
                }
                case Type.ARRAY: l.add(new InsnNode(Opcodes.ACONST_NULL)); l.add(new InsnNode(Opcodes.ARETURN)); break;
                default: l.add(new InsnNode(Opcodes.ICONST_0)); l.add(new InsnNode(Opcodes.IRETURN));
            }
            m.instructions = l; m.tryCatchBlocks = new ArrayList<TryCatchBlockNode>(); m.localVariables = null;
            m.visibleLocalVariableAnnotations = null; m.invisibleLocalVariableAnnotations = null;
            m.maxStack = stack; m.maxLocals = Type.getArgumentsAndReturnSizes(m.desc) >> 2;
        }
        classes.add(cn.name);
        ClassWriter cw = new ClassWriter(0);
        cn.accept(cw);
        return cw.toByteArray();
    }
}
