package dalvik.system;

/**
 * dalvik.system.VMRuntime's members from Android 9 on that MobiVM's (Android 4.4's) lacks: ../../../RtAdd.java puts
 * them into VMRuntime itself, where native code looks them up by name. Apps that lift Android's hidden-API checks
 * (Material Files' libhiddenapi, Dec 29) call setHiddenApiExemptions from JNI_OnLoad; the iPhone has no such checks,
 * so there is nothing to lift.
 */
public final class LabVMRuntime {
    private LabVMRuntime() {}
    public static void setHiddenApiExemptions(VMRuntime r, String[] signaturePrefixes) {}
    public static void setTargetSdkVersion(VMRuntime r, int v) {}
    public static boolean is64Bit(VMRuntime r) { return true; }
    public static String vmInstructionSet(VMRuntime r) { return "arm64"; }
}
