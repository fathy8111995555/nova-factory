package com.nova.ui

/**
 * What the reply path needs from the memory, and nothing else.
 *
 * The store lives in `:memory`, and `:ui` may not see it: checkDeps keeps the memory a leaf so it can
 * never learn about screens or the app. The screen side therefore holds this port, and `nova-app`
 * implements it over the encrypted store. Facts only - presence is a state, not something the person
 * said, so it never travels through here.
 */
interface MemoryPort {

    /**
     * A fact the person just said. It is confirmed because they said it, not because the model used
     * it; the store decides that from its own source enum without knowing who calls it.
     */
    /**
     * A fact the person stated. [correction] says they are fixing something already held, so the
     * store replaces it instead of keeping both: two versions of the same belief is a wrong answer
     * waiting for a question.
     */
    fun rememberFact(text: String, correction: Boolean)

    /** What is worth putting in front of the model now, as text, capped. Empty when nothing is held. */
    fun promptBlock(maxChars: Int): String

    /** How many facts are held. One number for the diagnostic line, so a run can see the store is alive. */
    fun count(): Int
}
