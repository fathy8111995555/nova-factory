package com.nova.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** One line in the diagnostics log. */
data class DiagEvent(val at: Long, val tag: String, val text: String) {
    fun clock(): String = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(at))
}

/**
 * The app's own account of what happened.
 *
 * Every state change writes here, and the diagnostics screen reads it back. It holds what actually
 * happened - not a summary someone typed - so a wrong line is visible as wrong instead of hidden.
 */
object DiagLog {
    private const val MAX = 200
    private val items = ArrayDeque<DiagEvent>()
    private var lastFailure: String? = null

    @Synchronized
    fun add(tag: String, text: String) {
        items.addLast(DiagEvent(System.currentTimeMillis(), tag, text))
        while (items.size > MAX) items.removeFirst()
    }

    @Synchronized
    fun error(tag: String, text: String) {
        lastFailure = "$tag: $text"
        add(tag, text)
    }

    @Synchronized
    fun snapshot(): List<DiagEvent> = items.toList()

    @Synchronized
    fun lastError(): String? = lastFailure

    @Synchronized
    fun clear() {
        items.clear()
        lastFailure = null
    }
}
