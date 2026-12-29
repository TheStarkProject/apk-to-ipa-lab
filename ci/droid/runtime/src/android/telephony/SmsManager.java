package android.telephony;

import android.app.PendingIntent;
import java.util.ArrayList;
import lab.droid.Droid;
import lab.droid.Features;

/**
 * Sending a text. iPhone never lets an app send one by itself, so the Messages compose sheet opens with the number and
 * the text filled in, and the person taps Send. sentIntent runs once it was sent (deliveryIntent too: iPhone doesn't
 * report delivery). Reading or receiving texts isn't possible on iPhone.
 */
public class SmsManager {
    public static final int RESULT_ERROR_GENERIC_FAILURE = 1, RESULT_ERROR_RADIO_OFF = 2, RESULT_ERROR_NULL_PDU = 3, RESULT_ERROR_NO_SERVICE = 4, RESULT_ERROR_LIMIT_EXCEEDED = 5,
        STATUS_ON_ICC_FREE = 0, STATUS_ON_ICC_READ = 1, STATUS_ON_ICC_UNREAD = 3, STATUS_ON_ICC_SENT = 5, STATUS_ON_ICC_UNSENT = 7, RESULT_CANCELLED = 23;
    public static final String EXTRA_MMS_DATA = "android.telephony.extra.MMS_DATA";
    private static final SmsManager INSTANCE = new SmsManager();
    public SmsManager() {}
    public static SmsManager getDefault() { return INSTANCE; }
    public static SmsManager getSmsManagerForSubscriptionId(int id) { return INSTANCE; }
    public SmsManager createForSubscriptionId(int id) { return INSTANCE; }
    public static int getDefaultSmsSubscriptionId() { return 1; }
    public int getSubscriptionId() { return 1; }

    public void sendTextMessage(String dest, String sc, String text, final PendingIntent sent, final PendingIntent delivered) {
        if (dest == null || dest.isEmpty()) throw new IllegalArgumentException("Invalid destinationAddress");
        if (text == null || text.isEmpty()) throw new IllegalArgumentException("Invalid message body");
        compose(new String[] { dest }, text, sent, delivered);
    }
    public void sendTextMessage(String dest, String sc, String text, PendingIntent sent, PendingIntent delivered, long messageId) { sendTextMessage(dest, sc, text, sent, delivered); }
    public void sendTextMessageWithoutPersisting(String dest, String sc, String text, PendingIntent sent, PendingIntent delivered) { sendTextMessage(dest, sc, text, sent, delivered); }
    public void sendMultipartTextMessage(String dest, String sc, ArrayList<String> parts, ArrayList<PendingIntent> sent, ArrayList<PendingIntent> delivered) {
        StringBuilder b = new StringBuilder(); for (String p : parts) b.append(p);
        compose(new String[] { dest }, b.toString(), sent == null || sent.isEmpty() ? null : sent.get(sent.size() - 1), delivered == null || delivered.isEmpty() ? null : delivered.get(delivered.size() - 1));
    }
    public void sendMultipartTextMessage(String dest, String sc, java.util.List<String> parts, java.util.List<PendingIntent> sent, java.util.List<PendingIntent> delivered, long messageId) {
        sendMultipartTextMessage(dest, sc, new ArrayList<String>(parts), sent == null ? null : new ArrayList<PendingIntent>(sent), delivered == null ? null : new ArrayList<PendingIntent>(delivered));
    }
    public void sendDataMessage(String dest, String sc, short port, byte[] data, PendingIntent sent, PendingIntent delivered) { Droid.missing("SmsManager.sendDataMessage (iPhone sends no data texts)"); }
    public ArrayList<String> divideMessage(String text) {
        ArrayList<String> r = new ArrayList<String>();
        if (text == null) return r;
        for (int i = 0; i < text.length(); i += 153) r.add(text.substring(i, Math.min(text.length(), i + 153)));
        if (r.isEmpty()) r.add("");
        return r;
    }
    public static int[] calculateLength(CharSequence text, boolean use7bit) { int n = text == null ? 0 : text.length(); return new int[] { Math.max(1, (n + 152) / 153), n, n <= 160 ? 160 - n : 153 - n % 153, 1 }; }

    static void compose(String[] to, String text, final PendingIntent sent, final PendingIntent delivered) {
        Droid.log("droid: text to " + java.util.Arrays.toString(to) + " goes to the Messages compose sheet for the person to send");
        Droid.runOnMain(new Runnable() { public void run() {
            Features.platform.composeSms(to(to), text, new Features.Done<Integer>() { public void done(Integer r) {
                if (r != null && r == 1) {
                    try { if (sent != null) sent.send(); if (delivered != null) delivered.send(); } catch (Exception e) { Droid.report("sms sent", e); }
                } else Droid.log("droid: text " + (r != null && r == 0 ? "not sent (the person cancelled)" : "could not be sent (no Messages)"));
            }});
        }});
    }
    private static String[] to(String[] t) { return t; }
}
