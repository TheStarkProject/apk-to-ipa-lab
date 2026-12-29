package android.hardware.fingerprint;

import lab.droid.Features;

/** The old fingerprint API (apps for Android 6 to 8, androidx.biometric on those) as Face ID / Touch ID. */
public class FingerprintManager {
    public static final int FINGERPRINT_ERROR_HW_UNAVAILABLE = 1, FINGERPRINT_ERROR_UNABLE_TO_PROCESS = 2, FINGERPRINT_ERROR_TIMEOUT = 3, FINGERPRINT_ERROR_NO_SPACE = 4,
        FINGERPRINT_ERROR_CANCELED = 5, FINGERPRINT_ERROR_LOCKOUT = 7, FINGERPRINT_ERROR_VENDOR = 8, FINGERPRINT_ERROR_LOCKOUT_PERMANENT = 9, FINGERPRINT_ERROR_USER_CANCELED = 10,
        FINGERPRINT_ERROR_NO_FINGERPRINTS = 11, FINGERPRINT_ERROR_HW_NOT_PRESENT = 12;
    public boolean isHardwareDetected() { return Features.platform.biometrics(false) != 12; }
    public boolean hasEnrolledFingerprints() { return Features.platform.biometrics(false) == 0; }
    public static abstract class AuthenticationCallback {
        public void onAuthenticationError(int code, CharSequence msg) {}
        public void onAuthenticationHelp(int code, CharSequence msg) {}
        public void onAuthenticationSucceeded(AuthenticationResult r) {}
        public void onAuthenticationFailed() {}
    }
    public static class AuthenticationResult {
        private final CryptoObject mCrypto; public AuthenticationResult(CryptoObject c) { mCrypto = c; }
        public CryptoObject getCryptoObject() { return mCrypto; }
    }
    public static final class CryptoObject {
        private final Object o;
        public CryptoObject(java.security.Signature s) { o = s; }
        public CryptoObject(javax.crypto.Cipher c) { o = c; }
        public CryptoObject(javax.crypto.Mac m) { o = m; }
        public java.security.Signature getSignature() { return o instanceof java.security.Signature ? (java.security.Signature) o : null; }
        public javax.crypto.Cipher getCipher() { return o instanceof javax.crypto.Cipher ? (javax.crypto.Cipher) o : null; }
        public javax.crypto.Mac getMac() { return o instanceof javax.crypto.Mac ? (javax.crypto.Mac) o : null; }
    }
    /** Android's fingerprint reader listens without a sheet of its own; iPhone shows its Face ID / Touch ID sheet */
    public void authenticate(final CryptoObject crypto, android.os.CancellationSignal cancel, int flags, final AuthenticationCallback cb, final android.os.Handler h) {
        if (cb == null) throw new IllegalArgumentException("Must supply an authentication callback");
        if (cancel != null) cancel.setOnCancelListener(new android.os.CancellationSignal.OnCancelListener() { public void onCancel() { Features.platform.cancelUnlock(); } });
        Features.platform.unlock("Unlock " + Features.appLabel(), null, false, new Features.Done<Object[]>() { public void done(final Object[] r) {
            Runnable run = new Runnable() { public void run() {
                int code = (Integer) r[0];
                if (code == 0) cb.onAuthenticationSucceeded(new AuthenticationResult(crypto));
                else cb.onAuthenticationError(code == 13 ? FINGERPRINT_ERROR_USER_CANCELED : code, String.valueOf(r[1]));
            }};
            if (h != null) h.post(run); else lab.droid.Droid.runOnMain(run);
        }});
    }
}
