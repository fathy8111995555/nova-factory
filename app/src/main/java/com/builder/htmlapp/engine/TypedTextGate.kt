package com.builder.htmlapp.engine

/**
 * Money words typed in pieces ("pa" then "y") must be caught too, because each type action is
 * gated alone. Keeps the text typed so far in this run (last 200 chars) and checks the pieces joined
 * both with and without a space. Money is refused outright, no confirmation.
 */
class TypedTextGate {
    private val typed = StringBuilder()

    /** Adds [piece] and returns the risk of what has been typed so far plus this piece. */
    fun add(piece: String): Risk {
        val joinedTight = typed.toString() + piece
        val joinedSpaced = typed.toString() + " " + piece
        typed.append(piece)
        if (typed.length > 200) typed.delete(0, typed.length - 200)
        val a = RiskGate.classify(joinedTight)
        if (a == Risk.MONEY) return a
        return if (RiskGate.classify(joinedSpaced) == Risk.MONEY) Risk.MONEY else RiskGate.classify(piece)
    }
}
