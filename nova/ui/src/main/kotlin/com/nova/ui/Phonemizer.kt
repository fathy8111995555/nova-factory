package com.nova.ui

/**
 * Text to the phonemes the voice model reads.
 *
 * It is its own thing because it is the one part of the voice that is not the model: the Egyptian
 * front end runs outside this process, and the app has to survive it failing. A phonemiser that
 * returns an empty string is a failure, not silence.
 */
interface Phonemizer {

    /** Phonemes for [text], space separated words. Throws [PhonemizeFailed] with the reason. */
    fun phonemes(text: String): String
}

/** The front end could not turn this text into phonemes, and says why in words a person can read. */
class PhonemizeFailed(val why: String, cause: Throwable? = null) : Exception(why, cause)
