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
     * A message the person sent. Whether it is a fact at all is decided by the gate behind this port,
     * not here: the reply path hands over what was said and stays out of the decision.
     */
    fun rememberFact(text: String)

    /** What is worth putting in front of the model now, as text, capped. Empty when nothing is held. */
    fun promptBlock(maxChars: Int): String

    /** How many facts are held. One number for the diagnostic line, so a run can see the store is alive. */
    fun count(): Int
}
