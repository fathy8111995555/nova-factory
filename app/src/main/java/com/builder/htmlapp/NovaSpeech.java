package com.builder.htmlapp;

import android.content.Context;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;

import java.util.Locale;
import java.util.Set;

/**
 * The whole speech output system: Android's own TextToSpeech. Nothing downloaded, no keys, no model
 * files, no engine picker. One switch on the page, one status line that says what it bound to.
 */
public class NovaSpeech {

    private final Context ctx;
    private TextToSpeech tts = null;
    private volatile boolean ready = false;
    private volatile String lang = "";
    private volatile String voiceName = "";
    private volatile String reason = "بيبدأ";
    private volatile int gen = 0;

    public NovaSpeech(Context c) {
        this.ctx = c.getApplicationContext();
        init();
    }

    /** Called once at startup; also safe to call again after a language change. */
    public void init() {
        try {
            tts = new TextToSpeech(ctx, new TextToSpeech.OnInitListener() {
                public void onInit(int status) { bind(status); }
            });
        } catch (Throwable t) {
            ready = false;
            reason = "المحرك مش موجود على الجهاز (" + t + ")";
        }
    }

    private void bind(int status) {
        if (tts == null || status != TextToSpeech.SUCCESS) {
            ready = false;
            reason = "المحرك مش متاح (status " + status + ")";
            return;
        }
        Locale eg = new Locale("ar", "EG");
        Locale ar = new Locale("ar");
        Locale[] order = new Locale[] { eg, ar };
        for (int i = 0; i < order.length; i++) {
            Locale l = order[i];
            int r = tts.setLanguage(l);
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) { continue; }
            lang = l.toLanguageTag();
            voiceName = pickVoice("ar");
            ready = true;
            reason = "شغال";
            return;
        }
        int r = tts.setLanguage(Locale.getDefault());
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            ready = false;
            reason = "مفيش صوت عربي على الجهاز، ومفيش صوت افتراضي كمان";
            return;
        }
        lang = Locale.getDefault().toLanguageTag();
        voiceName = pickVoice(lang);
        ready = true;
        reason = "مفيش صوت عربي على الجهاز، بنتكلم بـ " + lang;
    }

    private String pickVoice(String languagePrefix) {
        try {
            Set<Voice> vs = tts.getVoices();
            if (vs == null) { return ""; }
            for (Voice v : vs) {
                if (v == null || v.getLocale() == null) { continue; }
                if (v.getLocale().getLanguage().toLowerCase(Locale.US).startsWith(languagePrefix)) {
                    return v.getName();
                }
            }
        } catch (Throwable ignored) { }
        return "";
    }

    public void speak(String text) {
        if (!ready || tts == null || text == null || text.trim().isEmpty()) { return; }
        gen++;
        try {
            /* QUEUE_ADD: lines wait their turn instead of cutting the one before it off. */
            tts.speak(text, TextToSpeech.QUEUE_ADD, null, "nova-" + gen);
        } catch (Throwable t) {
            reason = "النطق فشل: " + t;
        }
    }

    public void stop() {
        gen++;
        try { if (tts != null) { tts.stop(); } } catch (Throwable ignored) { }
    }

    public void shutdown() {
        try { if (tts != null) { tts.stop(); tts.shutdown(); } } catch (Throwable ignored) { }
        tts = null;
        ready = false;
    }

    /** The page reads this; CI parses the same shape before an APK is built. */
    public String status() {
        return SpeechStatus.describe(ready, lang, voiceName, reason);
    }

    public String line() {
        return SpeechStatus.line(ready, lang, voiceName, reason);
    }
}
