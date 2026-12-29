package android.speech;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import java.util.ArrayList;
import lab.droid.Droid;
import lab.droid.Features;

/** Android's speech recognizer as iPhone's (the Speech framework, listening through the microphone). */
public class SpeechRecognizer {
    public static final int ERROR_NETWORK_TIMEOUT = 1, ERROR_NETWORK = 2, ERROR_AUDIO = 3, ERROR_SERVER = 4, ERROR_CLIENT = 5, ERROR_SPEECH_TIMEOUT = 6,
        ERROR_NO_MATCH = 7, ERROR_RECOGNIZER_BUSY = 8, ERROR_INSUFFICIENT_PERMISSIONS = 9, ERROR_TOO_MANY_REQUESTS = 10, ERROR_SERVER_DISCONNECTED = 11,
        ERROR_LANGUAGE_NOT_SUPPORTED = 12, ERROR_LANGUAGE_UNAVAILABLE = 13, ERROR_CANNOT_CHECK_SUPPORT = 14, ERROR_CANNOT_LISTEN_TO_DOWNLOAD_EVENTS = 15;
    public static final String RESULTS_RECOGNITION = "results_recognition", CONFIDENCE_SCORES = "confidence_scores", RESULTS_ALTERNATIVES = "results_alternatives",
        DETECTED_LANGUAGE = "detected_language", LANGUAGE_DETECTION_CONFIDENCE_LEVEL = "language_detection_confidence_level";
    private RecognitionListener mListener; private boolean mOn;
    private static SpeechRecognizer sActive;
    SpeechRecognizer() {}
    public static boolean isRecognitionAvailable(Context c) { return Features.platform.speechAvailable(); }
    public static boolean isOnDeviceRecognitionAvailable(Context c) { return Features.platform.speechAvailable(); }
    public static SpeechRecognizer createSpeechRecognizer(Context c) { return new SpeechRecognizer(); }
    public static SpeechRecognizer createSpeechRecognizer(Context c, android.content.ComponentName service) { return new SpeechRecognizer(); }
    public static SpeechRecognizer createOnDeviceSpeechRecognizer(Context c) { return new SpeechRecognizer(); }
    public void setRecognitionListener(RecognitionListener l) { mListener = l; }
    public void startListening(Intent i) {
        if (mListener == null) { Droid.log("droid: SpeechRecognizer started without a listener"); return; }
        if (sActive != null && sActive != this && sActive.mOn) { sActive.cancel(); }
        sActive = this; mOn = true;
        final RecognitionListener l = mListener;
        String lang = i == null ? null : i.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE);
        boolean partial = i != null && i.getBooleanExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false);
        boolean offline = i != null && i.getBooleanExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false);
        Features.platform.listen(lang, partial, offline, new Features.SpeechSink() {
            public void ready() { if (mOn) l.onReadyForSpeech(new Bundle()); }
            public void speaking() { if (mOn) l.onBeginningOfSpeech(); }
            public void level(float db) { if (mOn) l.onRmsChanged(db); }
            public void partial(String t) { if (mOn) l.onPartialResults(bundle(new String[] { t }, null)); }
            public void ended() { if (mOn) l.onEndOfSpeech(); }
            public void results(String[] t, float[] c) { if (!mOn) return; mOn = false; l.onResults(bundle(t, c)); }
            public void error(int code) { if (!mOn) return; mOn = false; l.onError(code); }
        });
    }
    static Bundle bundle(String[] t, float[] c) {
        Bundle b = new Bundle(); ArrayList<String> a = new ArrayList<String>(); for (String s : t) a.add(s);
        b.putStringArrayList(RESULTS_RECOGNITION, a); if (c != null) b.putFloatArray(CONFIDENCE_SCORES, c);
        return b;
    }
    public void stopListening() { if (mOn) Features.platform.stopListening(false); }
    public void cancel() { if (mOn) { mOn = false; Features.platform.stopListening(true); } }
    public void destroy() { cancel(); mListener = null; if (sActive == this) sActive = null; }
    public void checkRecognitionSupport(Intent i, java.util.concurrent.Executor e, Object cb) {}
    public void triggerModelDownload(Intent i) {}
}
