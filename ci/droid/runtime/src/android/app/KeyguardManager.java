package android.app;

import lab.droid.Features;

/** The lock screen: whether a passcode is set, and confirming it (createConfirmDeviceCredentialIntent) with Face ID or the passcode. */
public class KeyguardManager {
    /** the action of the intent createConfirmDeviceCredentialIntent gives; lab.droid.links.Links answers it */
    public static final String LAB_CONFIRM = "lab.droid.CONFIRM_DEVICE_CREDENTIAL";
    public boolean isKeyguardLocked() { return false; }
    public boolean inKeyguardRestrictedInputMode() { return false; }
    public boolean isKeyguardSecure() { return Features.platform.passcode(); }
    public boolean isDeviceLocked() { return false; }
    public boolean isDeviceSecure() { return Features.platform.passcode(); }
    public void requestDismissKeyguard(Activity a, KeyguardDismissCallback cb) { if (cb != null) cb.onDismissSucceeded(); }
    public static abstract class KeyguardDismissCallback { public void onDismissError() {} public void onDismissSucceeded() {} public void onDismissCancelled() {} }
    public android.content.Intent createConfirmDeviceCredentialIntent(CharSequence t, CharSequence d) {
        if (!Features.platform.passcode()) return null;   // as Android: null when there is no lock to confirm
        android.content.Intent i = new android.content.Intent(LAB_CONFIRM);
        i.putExtra("title", t == null ? null : t.toString()); i.putExtra("description", d == null ? null : d.toString());
        return i;
    }
}
