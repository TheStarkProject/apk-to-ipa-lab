package android.telephony;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.TimeZone;

/**
 * One text message as a 3GPP SMS-DELIVER PDU, as Android hands them to SMS_RECEIVED receivers. On iPhone the only texts
 * an app sees are the ones Messages asks its spam filter about (lab.droid.SmsFilter), which arrive as sender and body;
 * lab$deliver makes real PDUs of them (UCS-2, 67 characters a part), so code that reads the PDUs itself works too.
 * createFromPdu reads 7-bit, 8-bit and UCS-2 PDUs.
 */
public class SmsMessage {
    public static final int ENCODING_UNKNOWN = 0, ENCODING_7BIT = 1, ENCODING_8BIT = 2, ENCODING_16BIT = 3;
    public static final int MAX_USER_DATA_BYTES = 140, MAX_USER_DATA_SEPTETS = 160;
    public enum MessageClass { UNKNOWN, CLASS_0, CLASS_1, CLASS_2, CLASS_3 }
    private String mFrom = "", mBody = "", mSc; private long mTime; private byte[] mPdu;

    public static SmsMessage createFromPdu(byte[] pdu) { return createFromPdu(pdu, "3gpp"); }
    public static SmsMessage createFromPdu(byte[] pdu, String format) {
        try { SmsMessage m = new SmsMessage(); m.mPdu = pdu; m.parse(pdu); return m; } catch (RuntimeException e) { return null; }
    }
    public String getOriginatingAddress() { return mFrom; }
    public String getDisplayOriginatingAddress() { return mFrom; }
    public String getMessageBody() { return mBody; }
    public String getDisplayMessageBody() { return mBody; }
    public String getServiceCenterAddress() { return mSc; }
    public long getTimestampMillis() { return mTime; }
    public byte[] getPdu() { return mPdu; }
    public boolean isEmail() { return mFrom.indexOf('@') > 0; }
    public String getEmailFrom() { return isEmail() ? mFrom : null; }
    public String getEmailBody() { return isEmail() ? mBody : null; }
    public String getPseudoSubject() { return ""; }
    public boolean isReplace() { return false; }
    public boolean isCphsMwiMessage() { return false; }
    public boolean isMWIClearMessage() { return false; }
    public boolean isMWISetMessage() { return false; }
    public boolean isMwiDontStore() { return false; }
    public boolean isStatusReportMessage() { return false; }
    public boolean isReplyPathPresent() { return false; }
    public int getProtocolIdentifier() { return 0; }
    public int getStatus() { return 0; }
    public int getStatusOnIcc() { return 0; }
    public int getIndexOnIcc() { return -1; }
    public MessageClass getMessageClass() { return MessageClass.UNKNOWN; }
    public byte[] getUserData() { try { return mBody.getBytes("UTF-16BE"); } catch (Exception e) { return new byte[0]; } }
    public static int[] calculateLength(CharSequence s, boolean use7bitOnly) { return SmsManager.calculateLength(s, use7bitOnly); }
    public static int[] calculateLength(String s, boolean use7bitOnly) { return calculateLength((CharSequence) s, use7bitOnly); }

    /** (lab) the PDUs of one text, as the "pdus" extra of SMS_RECEIVED */
    public static byte[][] lab$deliver(String from, String body, long when) {
        ArrayList<byte[]> l = new ArrayList<byte[]>();
        String b = body == null ? "" : body;
        int i = 0;
        do { int e = Math.min(b.length(), i + 67); if (e < b.length() && Character.isHighSurrogate(b.charAt(e - 1))) e--; l.add(pdu(from == null ? "" : from, b.substring(i, e), when)); i = e; } while (i < b.length());
        return l.toArray(new byte[0][]);
    }
    private static byte[] pdu(String from, String part, long when) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(0);   // no service centre
        o.write(0x04);   // SMS-DELIVER, no more messages
        String digits = from.startsWith("+") ? from.substring(1) : from;
        if (digits.length() > 0 && digits.matches("[0-9]+")) {
            o.write(digits.length()); o.write(from.startsWith("+") ? 0x91 : 0x81);
            for (int i = 0; i < digits.length(); i += 2) { int lo = digits.charAt(i) - '0', hi = i + 1 < digits.length() ? digits.charAt(i + 1) - '0' : 0xF; o.write(hi << 4 | lo); }
        } else {   // a name ("Amazon"): alphanumeric, GSM 7-bit packed, at most 11 characters
            String a = from.length() > 11 ? from.substring(0, 11) : from;
            byte[] packed = pack7(a);
            o.write((a.length() * 7 + 3) / 4); o.write(0xD0); o.write(packed, 0, packed.length);
        }
        o.write(0); o.write(0x08);   // protocol, UCS-2
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC")); c.setTimeInMillis(when);
        int[] t = { c.get(Calendar.YEAR) % 100, c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), c.get(Calendar.SECOND), 0 };
        for (int v : t) o.write((v % 10) << 4 | (v / 10));
        byte[] ud; try { ud = part.getBytes("UTF-16BE"); } catch (Exception e) { ud = new byte[0]; }
        o.write(ud.length); o.write(ud, 0, ud.length);
        return o.toByteArray();
    }
    private static byte[] pack7(String s) {
        int bits = s.length() * 7; byte[] out = new byte[(bits + 7) / 8];
        for (int i = 0; i < s.length(); i++) { int ch = s.charAt(i) & 0x7F, bit = i * 7;
            out[bit / 8] |= (byte) (ch << (bit % 8)); if (bit % 8 > 1) out[bit / 8 + 1] |= (byte) (ch >> (8 - bit % 8)); }
        return out;
    }
    private static String unpack7(byte[] p, int off, int septets, int skipBits) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < septets; i++) { int bit = skipBits + i * 7, at = off + bit / 8, sh = bit % 8;
            int v = (p[at] & 0xFF) >> sh; if (sh > 1 && at + 1 < p.length) v |= (p[at + 1] & 0xFF) << (8 - sh);
            int ch = v & 0x7F; b.append(ch == 0 ? '@' : ch == 2 ? '$' : ch == 0x11 ? '_' : (char) ch); }
        return b.toString();
    }
    private void parse(byte[] p) {
        int i = 0, scLen = p[i++] & 0xFF;
        if (scLen > 1) mSc = semi(p, i + 1, (scLen - 1) * 2, (p[i] & 0xFF) == 0x91);
        i += scLen;
        int first = p[i++] & 0xFF; boolean udhi = (first & 0x40) != 0;
        int oaLen = p[i++] & 0xFF, toa = p[i++] & 0xFF, oaBytes = (oaLen + 1) / 2;
        mFrom = (toa & 0x70) == 0x50 ? unpack7(p, i, oaLen * 4 / 7, 0) : semi(p, i, oaLen, (toa & 0x70) == 0x10);
        i += oaBytes;
        i++;   // protocol
        int dcs = p[i++] & 0xFF;
        int[] t = new int[7]; for (int k = 0; k < 7; k++) { int v = p[i + k] & 0xFF; t[k] = (v & 0xF) * 10 + (v >> 4 & 0x7); }
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC")); c.clear(); c.set(2000 + t[0], t[1] - 1, t[2], t[3], t[4], t[5]); mTime = c.getTimeInMillis();
        i += 7;
        int udl = p[i++] & 0xFF;
        int enc = (dcs & 0xC0) == 0 ? (dcs >> 2 & 3) : (dcs & 0xF0) == 0xF0 ? (dcs >> 2 & 1) : 0;   // 0 7-bit, 1 8-bit, 2 UCS-2
        int hdr = udhi ? (p[i] & 0xFF) + 1 : 0;
        if (enc == 0) { int skip = hdr * 8, fill = (7 - skip % 7) % 7; mBody = unpack7(p, i, udl - (skip + fill) / 7, skip + fill); }
        else { int n = Math.min(udl, p.length - i) - hdr; try { mBody = new String(p, i + hdr, Math.max(0, n), enc == 2 ? "UTF-16BE" : "ISO-8859-1"); } catch (Exception e) { mBody = ""; } }
    }
    private static String semi(byte[] p, int off, int digits, boolean plus) {
        StringBuilder b = new StringBuilder(plus ? "+" : "");
        for (int k = 0; k < digits; k++) { int v = p[off + k / 2] & 0xFF; int d = k % 2 == 0 ? v & 0xF : v >> 4; if (d == 0xF) break; b.append(d < 10 ? (char) ('0' + d) : "*#abc".charAt(d - 10)); }
        return b.toString();
    }
}
