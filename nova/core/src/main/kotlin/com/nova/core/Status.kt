package com.nova.core

/**
 * Everything the app can be, in one type.
 *
 * A failure is a variant of the state, not a field beside it, so a reason cannot outlive the
 * state that produced it. This is the whole fix for the class of bug that cost tonight: a screen
 * that showed «جاهز» while a stale error string underneath still said otherwise.
 */
sealed interface NovaStatus {

    /** Nothing decided yet. */
    data object Starting : NovaStatus

    /** Work in progress, with an optional percentage. */
    data class Working(val step: String, val progress: Int? = null) : NovaStatus

    /** Built and honest, but a part is not wired yet. */
    data class Standby(val what: String, val why: String?) : NovaStatus

    /** Running, and these are the two facts that matter. */
    data class Ready(val model: String?, val engine: String?) : NovaStatus

    /** Not running, and the cause is part of the state, not a leftover string. */
    data class Failed(val code: String, val cause: String, val at: Long) : NovaStatus
}

/** The one rendered line. Derived at read time; never stored. */
data class StatusLine(val level: Level, val text: String, val cause: String?) {
    enum class Level { INFO, WORK, OK, ERROR }
}

object Diagnostic {

    fun line(status: NovaStatus): StatusLine = when (status) {
        NovaStatus.Starting ->
            StatusLine(StatusLine.Level.WORK, "بيفتح…", null)

        is NovaStatus.Working ->
            StatusLine(StatusLine.Level.WORK, status.step + (status.progress?.let { " · $it%" } ?: ""), null)

        is NovaStatus.Standby ->
            StatusLine(StatusLine.Level.INFO, status.what, status.why)

        is NovaStatus.Ready ->
            StatusLine(
                StatusLine.Level.OK,
                "جاهز" +
                    (status.model?.let { " · $it" } ?: "") +
                    (status.engine?.let { " · $it" } ?: ""),
                null
            )

        is NovaStatus.Failed ->
            /* The screen speaks to a person: an Arabic sentence, never a code and never a raw
               exception. The code and the machine's own words go to the log below. */
            StatusLine(StatusLine.Level.ERROR, arabicFor(status.code), status.cause.takeIf { it.hasArabic() })
    }

    /**
     * What a failure says on the screen, in the app's own language. An unknown code is still a
     * sentence, not the code: the person reading it gets the same line for anything unforeseen, and
     * the diagnostics screen has the code.
     */
    private fun arabicFor(code: String): String = when (code) {
        "empty_reply" -> "نوفا مرجّعتش رد. جرّب تاني."
        "prompt_too_long" -> "السؤال أطول من سعة الموديل. قصّره شوية."
        "native_generate", "native_init", "native_load", "not_loaded", "model_load" ->
            "المحرك المحلي مش شغال دلوقتي."
        "model_copy" -> "الملف ما اتنسخش. اتأكد من المساحة وحاول تاني."
        "chat_read" -> "مش قادر أقرا الشات المحفوظ."
        "chat_write" -> "الرسالة ما اتحفظتش. اتأكد إن فيه مساحة."
        "online_key" -> "مفتاح المزوّد مش متظبط."
        "online_missing" -> "مفيش مزوّد أونلاين متظبط."
        "voice_config" -> "الصوت المختار مش معروف للموديل."
        else -> "حصلت مشكلة. جرّب تاني."
    }

    /** A user-facing sentence, as opposed to the engine's own words. */
    private fun String.hasArabic(): Boolean = any { it in '\u0600'..'\u06FF' }

    /** The one line that goes to logcat, produced from the same object at the same moment. */
    fun log(status: NovaStatus): String {
        val l = line(status)
        val code = (status as? NovaStatus.Failed)?.code ?: "-"
        return "NOVA|STATE|${l.level}|${l.text}|code=$code|cause=${l.cause ?: "-"}"
    }
}
