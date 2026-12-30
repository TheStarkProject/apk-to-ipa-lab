package android.hardware.biometrics;

import android.content.Context;
import android.content.DialogInterface;
import android.os.CancellationSignal;
import java.util.concurrent.Executor;
import lab.droid.Droid;
import lab.droid.Features;

/** Android's biometric prompt as iPhone's Face ID / Touch ID sheet (and the passcode, when device credentials are allowed). */
public class BiometricPrompt {
    public static final int BIOMETRIC_ERROR_HW_UNAVAILABLE = 1, BIOMETRIC_ERROR_UNABLE_TO_PROCESS = 2, BIOMETRIC_ERROR_TIMEOUT = 3, BIOMETRIC_ERROR_NO_SPACE = 4,
        BIOMETRIC_ERROR_CANCELED = 5, BIOMETRIC_ERROR_LOCKOUT = 7, BIOMETRIC_ERROR_VENDOR = 8, BIOMETRIC_ERROR_LOCKOUT_PERMANENT = 9, BIOMETRIC_ERROR_USER_CANCELED = 10,
        BIOMETRIC_ERROR_NO_BIOMETRICS = 11, BIOMETRIC_ERROR_HW_NOT_PRESENT = 12, BIOMETRIC_ERROR_NO_DEVICE_CREDENTIAL = 14, BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED = 15,
        BIOMETRIC_ACQUIRED_GOOD = 0, BIOMETRIC_ACQUIRED_PARTIAL = 1, BIOMETRIC_ACQUIRED_INSUFFICIENT = 2, BIOMETRIC_ACQUIRED_IMAGER_DIRTY = 3, BIOMETRIC_ACQUIRED_TOO_SLOW = 4,
        BIOMETRIC_ACQUIRED_TOO_FAST = 5, BIOMETRIC_ACQUIRED_VENDOR = 6, AUTHENTICATION_RESULT_TYPE_DEVICE_CREDENTIAL = 1, AUTHENTICATION_RESULT_TYPE_BIOMETRIC = 2;
    private final CharSequence mTitle, mSubtitle, mDescription, mNegative; private final Executor mNegExec; private final DialogInterface.OnClickListener mNegListener;
    private final boolean mCredential;
    private BiometricPrompt(Builder b) {
        mTitle = b.mTitle; mSubtitle = b.mSubtitle; mDescription = b.mDescription; mNegative = b.mNegative; mNegExec = b.mNegExec; mNegListener = b.mNegListener;
        mCredential = b.mCredential || (b.mAuthenticators & BiometricManager.Authenticators.DEVICE_CREDENTIAL) != 0;
    }
    public CharSequence getTitle() { return mTitle; }
    public CharSequence getSubtitle() { return mSubtitle; }
    public CharSequence getDescription() { return mDescription; }
    public CharSequence getNegativeButtonText() { return mNegative; }
    public boolean isConfirmationRequired() { return false; }
    public int getAllowedAuthenticators() { return mCredential ? BiometricManager.Authenticators.BIOMETRIC_WEAK | BiometricManager.Authenticators.DEVICE_CREDENTIAL : BiometricManager.Authenticators.BIOMETRIC_WEAK; }

    public void authenticate(CancellationSignal cancel, Executor ex, AuthenticationCallback cb) { authenticate(null, cancel, ex, cb); }
    public void authenticate(final CryptoObject crypto, CancellationSignal cancel, final Executor ex, final AuthenticationCallback cb) {
        if (cb == null || ex == null) throw new IllegalArgumentException("Must supply an executor and a callback");
        if (!mCredential && (mNegative == null || mNegListener == null)) throw new IllegalArgumentException("Negative text must be set and non-empty");
        if (cancel != null) cancel.setOnCancelListener(new CancellationSignal.OnCancelListener() { public void onCancel() { Features.platform.cancelUnlock(); } });
        String reason = String.valueOf(mSubtitle != null ? mSubtitle : mDescription != null ? mDescription : mTitle != null ? mTitle : "Unlock");
        // iPhone's sheet shows the app's name and this reason; the title comes first so it reads like Android's prompt
        if (mTitle != null && (mSubtitle != null || mDescription != null)) reason = mTitle + ". " + reason;
        Features.platform.unlock(reason, mNegative == null ? null : mNegative.toString(), mCredential, new Features.Done<Object[]>() { public void done(final Object[] r) {
            final int code = (Integer) r[0];
            ex.execute(new Runnable() { public void run() {
                if (code == 0) cb.onAuthenticationSucceeded(new AuthenticationResult(crypto, (Integer) r[2]));
                else if (code == 13 && mNegListener != null) (mNegExec != null ? mNegExec : ex).execute(new Runnable() { public void run() { mNegListener.onClick(null, DialogInterface.BUTTON_NEGATIVE); } });
                else cb.onAuthenticationError(code, String.valueOf(r[1]));
            }});
        }});
    }
    public static abstract class AuthenticationCallback {
        public void onAuthenticationError(int code, CharSequence msg) {}
        public void onAuthenticationHelp(int code, CharSequence msg) {}
        public void onAuthenticationSucceeded(AuthenticationResult r) {}
        public void onAuthenticationFailed() {}
    }
    public static class AuthenticationResult {
        private final CryptoObject mCrypto; private final int mType;
        public AuthenticationResult(CryptoObject c, int type) { mCrypto = c; mType = type; }
        public CryptoObject getCryptoObject() { return mCrypto; }
        public int getAuthenticationType() { return mType; }
    }
    public static final class CryptoObject {
        private final Object o;
        public CryptoObject(java.security.Signature s) { o = s; }
        public CryptoObject(javax.crypto.Cipher c) { o = c; }
        public CryptoObject(javax.crypto.Mac m) { o = m; }
        public CryptoObject(long operationHandle) { o = operationHandle; }
        public java.security.Signature getSignature() { return o instanceof java.security.Signature ? (java.security.Signature) o : null; }
        public javax.crypto.Cipher getCipher() { return o instanceof javax.crypto.Cipher ? (javax.crypto.Cipher) o : null; }
        public javax.crypto.Mac getMac() { return o instanceof javax.crypto.Mac ? (javax.crypto.Mac) o : null; }
        public long getOperationHandle() { return o instanceof Long ? (Long) o : 0; }
    }
    public static class Builder {
        CharSequence mTitle, mSubtitle, mDescription, mNegative; Executor mNegExec; DialogInterface.OnClickListener mNegListener; boolean mCredential; int mAuthenticators;
        public Builder(Context c) {}
        public Builder setTitle(CharSequence t) { mTitle = t; return this; }
        public Builder setSubtitle(CharSequence t) { mSubtitle = t; return this; }
        public Builder setDescription(CharSequence t) { mDescription = t; return this; }
        public Builder setContentView(Object view) { return this; }
        public Builder setLogoRes(int r) { return this; }
        public Builder setLogoBitmap(android.graphics.Bitmap b) { return this; }
        public Builder setLogoDescription(String d) { return this; }
        public Builder setNegativeButton(CharSequence text, Executor ex, DialogInterface.OnClickListener l) { mNegative = text; mNegExec = ex; mNegListener = l; return this; }
        public Builder setConfirmationRequired(boolean r) { return this; }
        @Deprecated public Builder setDeviceCredentialAllowed(boolean a) { mCredential = a; return this; }
        public Builder setAllowedAuthenticators(int a) { mAuthenticators = a; return this; }
        public Builder setAllowBackgroundAuthentication(boolean a) { return this; }
        public BiometricPrompt build() {
            if (mTitle == null) throw new IllegalArgumentException("Title must be set and non-empty");
            return new BiometricPrompt(this);
        }
    }
}
