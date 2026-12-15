package com.builder.htmlapp.localbrain

import java.security.MessageDigest

data class StoredMessage(val role: String, val content: String, val ts: Long)

/** Storage behind [LocalMemory]. SQLite on the phone, in memory in tests. */
interface MemoryStore {
    /** Returns false when the row already exists (same id or same hash). */
    fun insert(convId: String, msgId: String?, hash: String, role: String, content: String, ts: Long): Boolean
    fun last(convId: String, n: Int): List<StoredMessage>
    fun trim(convId: String, keep: Int)
    fun trimConversations(keep: Int)
    fun deleteOlderThan(ts: Long)
    fun clear(convId: String)
    fun clearAll()
    fun count(convId: String): Int
}

/** Keeps API keys and similar secrets out of stored text. */
object SecretScrubber {
    private val patterns = listOf(
        Regex("AIza[0-9A-Za-z_\\-]{20,}"),
        Regex("\\b(?:sk|pk|ghp|gho|xox[bap])[-_][0-9A-Za-z_\\-]{16,}"),
        Regex("(?i)bearer\\s+[0-9A-Za-z._\\-]{16,}"),
        Regex("(?i)(?:api[_-]?key|secret|token|password|passwd|كلمة السر|باسورد)\\s*[:=]\\s*\\S+"),
        Regex("\\b[0-9A-Fa-f]{32,}\\b"),
        Regex("\\b[0-9A-Za-z+/]{40,}={0,2}")
    )
    const val MASK = "[removed secret]"
    fun scrub(text: String): String {
        var t = text
        for (p in patterns) t = p.replace(t, MASK)
        return t
    }
}

/**
 * Independent chat memory for the local brain. Separate from PersonalMemory.
 * Policy: context window = last 12 messages; at most 500 messages per conversation,
 * 20 conversations and 30 days are kept; identical consecutive messages and repeated ids are ignored.
 */
class LocalMemory(
    private val store: MemoryStore,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    companion object {
        const val CONTEXT_MESSAGES = 12
        const val MAX_PER_CONVERSATION = 500
        const val MAX_CONVERSATIONS = 20
        const val MAX_AGE_MS = 30L * 24 * 60 * 60 * 1000
        const val MAX_MESSAGE_CHARS = 4000
    }

    /** Returns true if stored, false if it was a duplicate or empty. */
    fun add(convId: String, role: String, content: String, msgId: String? = null): Boolean {
        if (role != "user" && role != "assistant") return false
        val clean = SecretScrubber.scrub(content).trim().take(MAX_MESSAGE_CHARS)
        if (clean.isEmpty()) return false
        val prev = store.last(convId, 1).firstOrNull()
        if (prev != null && prev.role == role && prev.content == clean) return false
        val ts = clock()
        val ok = store.insert(convId, msgId, hash(convId, role, clean, msgId), role, clean, ts)
        if (ok) {
            store.trim(convId, MAX_PER_CONVERSATION)
            store.trimConversations(MAX_CONVERSATIONS)
            store.deleteOlderThan(ts - MAX_AGE_MS)
        }
        return ok
    }

    /** The messages to send to the model on the next turn, oldest first. */
    fun context(convId: String): List<StoredMessage> = store.last(convId, CONTEXT_MESSAGES)

    fun clear(convId: String) = store.clear(convId)
    fun clearAll() = store.clearAll()
    fun count(convId: String) = store.count(convId)

    private fun hash(convId: String, role: String, content: String, msgId: String?): String {
        val key = if (msgId != null) "id:$convId:$msgId" else "c:$convId:$role:$content"
        val d = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        return d.joinToString("") { "%02x".format(it) }
    }
}

/** Test and fallback store. */
class InMemoryStore : MemoryStore {
    private data class Row(val conv: String, val hash: String, val msg: StoredMessage)
    private val rows = ArrayList<Row>()
    @Synchronized override fun insert(convId: String, msgId: String?, hash: String, role: String, content: String, ts: Long): Boolean {
        if (rows.any { it.conv == convId && it.hash == hash }) return false
        rows.add(Row(convId, hash, StoredMessage(role, content, ts)))
        return true
    }
    @Synchronized override fun last(convId: String, n: Int) = rows.filter { it.conv == convId }.map { it.msg }.takeLast(n)
    @Synchronized override fun trim(convId: String, keep: Int) {
        val mine = rows.filter { it.conv == convId }
        if (mine.size > keep) rows.removeAll(mine.take(mine.size - keep).toSet())
    }
    @Synchronized override fun trimConversations(keep: Int) {
        val order = rows.map { it.conv }.distinct()
        if (order.size > keep) { val drop = order.take(order.size - keep).toSet(); rows.removeAll { it.conv in drop } }
    }
    @Synchronized override fun deleteOlderThan(ts: Long) { rows.removeAll { it.msg.ts < ts } }
    @Synchronized override fun clear(convId: String) { rows.removeAll { it.conv == convId } }
    @Synchronized override fun clearAll() { rows.clear() }
    @Synchronized override fun count(convId: String) = rows.count { it.conv == convId }
}
