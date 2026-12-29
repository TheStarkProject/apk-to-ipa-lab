package android.speech;

public class RecognizerIntent {
    public static final String ACTION_RECOGNIZE_SPEECH = "android.speech.action.RECOGNIZE_SPEECH", ACTION_WEB_SEARCH = "android.speech.action.WEB_SEARCH",
        ACTION_VOICE_SEARCH_HANDS_FREE = "android.speech.action.VOICE_SEARCH_HANDS_FREE", ACTION_GET_LANGUAGE_DETAILS = "android.speech.action.GET_LANGUAGE_DETAILS",
        EXTRA_LANGUAGE_MODEL = "android.speech.extra.LANGUAGE_MODEL", LANGUAGE_MODEL_FREE_FORM = "free_form", LANGUAGE_MODEL_WEB_SEARCH = "web_search",
        EXTRA_PROMPT = "android.speech.extra.PROMPT", EXTRA_LANGUAGE = "android.speech.extra.LANGUAGE", EXTRA_MAX_RESULTS = "android.speech.extra.MAX_RESULTS",
        EXTRA_PARTIAL_RESULTS = "android.speech.extra.PARTIAL_RESULTS", EXTRA_PREFER_OFFLINE = "android.speech.extra.PREFER_OFFLINE",
        EXTRA_CALLING_PACKAGE = "calling_package", EXTRA_RESULTS = "android.speech.extra.RESULTS", EXTRA_CONFIDENCE_SCORES = "android.speech.extra.CONFIDENCE_SCORES",
        EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS = "android.speech.extras.SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS",
        EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS = "android.speech.extras.SPEECH_INPUT_MINIMUM_LENGTH_MILLIS",
        EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS = "android.speech.extras.SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS",
        EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE = "android.speech.extra.ONLY_RETURN_LANGUAGE_PREFERENCE", EXTRA_LANGUAGE_PREFERENCE = "android_speech_extra_language_preference",
        EXTRA_SUPPORTED_LANGUAGES = "android.speech.extra.SUPPORTED_LANGUAGES", EXTRA_SECURE = "android.speech.extras.EXTRA_SECURE",
        EXTRA_ENABLE_FORMATTING = "android.speech.extra.ENABLE_FORMATTING", EXTRA_ENABLE_LANGUAGE_DETECTION = "android.speech.extra.ENABLE_LANGUAGE_DETECTION",
        EXTRA_AUDIO_SOURCE = "android.speech.extra.AUDIO_SOURCE", EXTRA_ORIGIN = "android.speech.extra.ORIGIN";
    public static final int RESULT_NO_MATCH = 1, RESULT_CLIENT_ERROR = 2, RESULT_SERVER_ERROR = 3, RESULT_NETWORK_ERROR = 4, RESULT_AUDIO_ERROR = 5;
    private RecognizerIntent() {}
    public static android.content.Intent getVoiceDetailsIntent(android.content.Context c) { return null; }
}
