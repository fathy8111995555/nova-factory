package com.nova.agent

/**
 * Reads a call out of a reply while the reply is still arriving.
 *
 * Waiting for the whole answer before acting spends seconds the person can see. A fenced block is
 * complete the moment its closing fence arrives, so that is when it is read: the first complete
 * block wins and nothing after it is used, which is the same rule [ToolParse] applies to a finished
 * reply.
 */
class StreamingParse {
    private val buffer = StringBuilder()
    private var emitted = false

    /** Add a chunk. Returns a call or a done block the moment one closes, otherwise null. */
    fun feed(chunk: String): Parsed? {
        if (emitted) return null
        buffer.append(chunk)
        val text = buffer.toString()
        if (countFences(text) < 2) return null
        val parsed = ToolParse.parse(text)
        if (parsed is Parsed.Call || parsed is Parsed.Done) {
            emitted = true
            return parsed
        }
        return null
    }

    fun done(): Boolean = emitted

    fun reset() {
        buffer.setLength(0)
        emitted = false
    }

    private fun countFences(text: String): Int {
        var count = 0
        var index = text.indexOf("```")
        while (index >= 0) {
            count++
            index = text.indexOf("```", index + 3)
        }
        return count
    }
}

/** A rectangle on the screen, in device pixels. */
data class Region(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    fun contains(x: Int, y: Int): Boolean = x in left..right && y in top..bottom

    fun padded(pad: Int): Region = Region(left - pad, top - pad, right + pad, bottom + pad)
}

/**
 * A pinned look at the screen, with the part that must never leave the phone.
 *
 * The snapshot is pinned by a digest so two looks can be compared without keeping the screen: "the
 * screen changed" is then a fact about the pixels' digest, not about a description. [masked] marks
 * the regions a person asked to keep out of anything sent onward, and [textFor] returns only what
 * falls outside them.
 */
data class Snapshot(val digest: String, val nodes: List<Spot>, val masked: List<Region>) {

    /** One piece of text and where it sits. */
    data class Spot(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int)

    /** The text that is not inside any masked region. */
    fun textFor(): List<String> = nodes.filter { spot ->
        masked.none { region -> region.contains((spot.left + spot.right) / 2, (spot.top + spot.bottom) / 2) }
    }.map { it.text }

    companion object {
        /**
         * Pins a snapshot with our own dialog masked out.
         *
         * The person's confirmation is not content: the model must never see the overlay or the
         * button it would have to press, so the dialog's region is added to the mask every time.
         */
        fun pinWithApproval(nodes: List<Spot>, approval: Region, extra: List<Region> = emptyList()): Snapshot =
            pin(nodes, extra + approval.padded(8))

        /** Pins a snapshot: the digest covers every node and every masked region. */
        fun pin(nodes: List<Spot>, masked: List<Region>): Snapshot {
            val payload = buildString {
                nodes.forEach { append(it.text).append('|').append(it.left).append(',').append(it.top).append(';') }
                append('#')
                masked.forEach {
                    append(it.left).append(',').append(it.top).append(',').append(it.right).append(',').append(it.bottom).append(';')
                }
            }
            val md = java.security.MessageDigest.getInstance("SHA-256")
            val digest = md.digest(payload.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }.take(16)
            return Snapshot(digest, nodes, masked)
        }
    }
}
