package android.hardware.biometrics;

import lab.droid.Features;

/** Whether Face ID / Touch ID (and the passcode) can unlock, as iPhone reports it (LocalAuthentication). */
public class BiometricManager {
    public static final int BIOMETRIC_SUCCESS = 0, BIOMETRIC_ERROR_HW_UNAVAILABLE = 1, BIOMETRIC_ERROR_NONE_ENROLLED = 11,
            BIOMETRIC_ERROR_NO_HARDWARE = 12, BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED = 15, BIOMETRIC_ERROR_NOT_ENABLED_FOR_APPS = 21;
    public interface Authenticators { int BIOMETRIC_STRONG = 0x000F, BIOMETRIC_WEAK = 0x00FF, DEVICE_CREDENTIAL = 1 << 15; }
    public static class Strings {
        private final int mAuth; Strings(int a) { mAuth = a; }
        public CharSequence getButtonLabel() { return (mAuth & Authenticators.DEVICE_CREDENTIAL) != 0 ? "Use passcode" : "Use Face ID"; }
        public CharSequence getPromptMessage() { return "Use Face ID to continue"; }
        public CharSequence getSettingName() { return "Face ID & Passcode"; }
    }
    public int canAuthenticate() { return canAuthenticate(Authenticators.BIOMETRIC_WEAK); }
    public int canAuthenticate(int authenticators) {
        boolean cred = (authenticators & Authenticators.DEVICE_CREDENTIAL) != 0, bio = (authenticators & Authenticators.BIOMETRIC_WEAK) != 0;
        if (cred && !bio) return Features.platform.passcode() ? BIOMETRIC_SUCCESS : BIOMETRIC_ERROR_NONE_ENROLLED;
        int r = Features.platform.biometrics(cred);
        return r == 14 ? BIOMETRIC_ERROR_NONE_ENROLLED : r;
    }
    public Strings getStrings(int authenticators) { return new Strings(authenticators); }
    public long getLastAuthenticationTime(int authenticators) { return -1; }
}
