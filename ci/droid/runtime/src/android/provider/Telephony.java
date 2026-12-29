package android.provider;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.telephony.SmsMessage;

/**
 * Text messages. iPhone apps can't read the Messages inbox or be the texting app, so the content URIs here answer
 * nothing; what works is Sms.Intents.getMessagesFromIntent for the texts Messages asks the app's spam filter about
 * (lab.droid.SmsFilter, an iPhone Message Filter extension).
 */
public final class Telephony {
    private Telephony() {}
    public interface BaseMmsColumns { String _ID = "_id", THREAD_ID = "thread_id", DATE = "date", READ = "read", SUBJECT = "sub", MESSAGE_BOX = "msg_box"; }
    public interface TextBasedSmsColumns {
        String TYPE = "type", THREAD_ID = "thread_id", ADDRESS = "address", PERSON = "person", DATE = "date", DATE_SENT = "date_sent", READ = "read", SEEN = "seen",
            STATUS = "status", SUBJECT = "subject", BODY = "body", SERVICE_CENTER = "service_center", LOCKED = "locked", ERROR_CODE = "error_code", CREATOR = "creator", SUBSCRIPTION_ID = "sub_id";
        int MESSAGE_TYPE_ALL = 0, MESSAGE_TYPE_INBOX = 1, MESSAGE_TYPE_SENT = 2, MESSAGE_TYPE_DRAFT = 3, MESSAGE_TYPE_OUTBOX = 4, MESSAGE_TYPE_FAILED = 5, MESSAGE_TYPE_QUEUED = 6;
    }
    public static final class Sms implements BaseColumns, TextBasedSmsColumns {
        private Sms() {}
        public static final Uri CONTENT_URI = Uri.parse("content://sms");
        public static final String DEFAULT_SORT_ORDER = "date DESC";
        /** the phone's texting app: never this one on iPhone */
        public static String getDefaultSmsPackage(Context c) { return "com.apple.MobileSMS"; }
        public static final class Inbox implements BaseColumns, TextBasedSmsColumns { private Inbox() {} public static final Uri CONTENT_URI = Uri.parse("content://sms/inbox"); public static final String DEFAULT_SORT_ORDER = "date DESC"; }
        public static final class Sent implements BaseColumns, TextBasedSmsColumns { private Sent() {} public static final Uri CONTENT_URI = Uri.parse("content://sms/sent"); public static final String DEFAULT_SORT_ORDER = "date DESC"; }
        public static final class Draft implements BaseColumns, TextBasedSmsColumns { private Draft() {} public static final Uri CONTENT_URI = Uri.parse("content://sms/draft"); }
        public static final class Outbox implements BaseColumns, TextBasedSmsColumns { private Outbox() {} public static final Uri CONTENT_URI = Uri.parse("content://sms/outbox"); }
        public static final class Conversations implements BaseColumns, TextBasedSmsColumns { private Conversations() {} public static final Uri CONTENT_URI = Uri.parse("content://sms/conversations"); public static final String SNIPPET = "snippet", MESSAGE_COUNT = "msg_count"; }
        public static final class Intents {
            private Intents() {}
            public static final String SMS_RECEIVED_ACTION = "android.provider.Telephony.SMS_RECEIVED", SMS_DELIVER_ACTION = "android.provider.Telephony.SMS_DELIVER",
                WAP_PUSH_RECEIVED_ACTION = "android.provider.Telephony.WAP_PUSH_RECEIVED", WAP_PUSH_DELIVER_ACTION = "android.provider.Telephony.WAP_PUSH_DELIVER",
                SMS_REJECTED_ACTION = "android.provider.Telephony.SMS_REJECTED", ACTION_CHANGE_DEFAULT = "android.provider.Telephony.ACTION_CHANGE_DEFAULT",
                ACTION_DEFAULT_SMS_PACKAGE_CHANGED = "android.provider.action.DEFAULT_SMS_PACKAGE_CHANGED", EXTRA_PACKAGE_NAME = "package";
            public static final int RESULT_SMS_HANDLED = 1, RESULT_SMS_GENERIC_ERROR = 2, RESULT_SMS_OUT_OF_MEMORY = 3, RESULT_SMS_UNSUPPORTED = 4;
            public static SmsMessage[] getMessagesFromIntent(Intent intent) {
                Object[] pdus = (Object[]) intent.getSerializableExtra("pdus");
                if (pdus == null) return new SmsMessage[0];
                String format = intent.getStringExtra("format");
                SmsMessage[] out = new SmsMessage[pdus.length];
                for (int i = 0; i < pdus.length; i++) out[i] = SmsMessage.createFromPdu((byte[]) pdus[i], format);
                return out;
            }
        }
    }
    public static final class Mms implements BaseMmsColumns { private Mms() {} public static final Uri CONTENT_URI = Uri.parse("content://mms"); }
    public static final class MmsSms { private MmsSms() {} public static final Uri CONTENT_URI = Uri.parse("content://mms-sms/"), CONTENT_CONVERSATIONS_URI = Uri.parse("content://mms-sms/conversations"); }
    public static final class Threads { private Threads() {} public static final Uri CONTENT_URI = Uri.parse("content://mms-sms/conversations"); }
}
