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
            StatusLine(StatusLine.Level.ERROR, "مش شغال: ${status.code}", status.cause)
    }

    /** The one line that goes to logcat, produced from the same object at the same moment. */
    fun log(status: NovaStatus): String {
        val l = line(status)
        return "NOVA|STATE|${l.level}|${l.text}|cause=${l.cause ?: "-"}"
    }
}
