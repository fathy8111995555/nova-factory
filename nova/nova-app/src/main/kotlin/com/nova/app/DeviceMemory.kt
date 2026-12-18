package com.nova.app

import android.content.Context
import com.nova.ui.MemoryPort
import com.nova.ui.NovaDiag
import nova.memory.Kind
import nova.memory.RememberResult
import nova.memory.Source
import nova.prompt.FactGate
import nova.prompt.FactKind
import nova.prompt.MemoryFact

/**
 * The encrypted store, seen through the port the reply path knows.
 *
 * The decision about what counts as a fact is [FactGate]'s, not this class's and not the reply path's:
 * a message arrives, the gate returns a fact or a reason, and only a fact is written. The gate's three
 * outcomes each land differently - a duplicate confirms the entry already held instead of adding a
 * second copy, a correction removes the entry it supersedes, and anything else is a new fact. Two
 * versions of one belief is a wrong answer waiting for a question, which is why a correction replaces
 * rather than sits beside.
 *
 * Every line carries a hash, never the text: a fact is something the person said in private.
 */
class DeviceMemory(context: Context) : MemoryPort {

    private val store = MemoryOnDevice.store(context.applicationContext)

    override fun rememberFact(text: String) {
        val held = runCatching { store.all() }.getOrDefault(emptyList())
        val facts = held.map {
            MemoryFact(
                id = it.id.toString(),
                text = it.text,
                kind = it.kind.toFactKind(),
                days = 0,
                firstSeen = it.ts,
                lastSeen = it.ts,
            )
        }
        val result = runCatching { FactGate.candidate(text, facts) }.getOrNull() ?: return
        /* The line comes before any write: a rejected message is still a fact about the gate. */
        NovaDiag.gate(text, result.reason.name, result.rule)

        val fact = result.fact ?: return

        /* Duplicate: the same belief again is a confirmation, not a second entry. */
        fact.confirmsFactId?.let { id ->
            held.firstOrNull { it.id.toString() == id }?.let { old ->
                runCatching { store.confirm(old.id) }
                NovaDiag.mem(old.id.toString(), fact.kind.name, fact.pinned, 0, old.text)
            }
            return
        }

        /* Correction: the entry it supersedes goes first, so a failed write cannot leave both. */
        fact.supersedesId?.let { id ->
            held.firstOrNull { it.id.toString() == id }?.let { old ->
                runCatching { store.forget(old.text) }
            }
        }

        when (val added = runCatching { store.remember(fact.text, Kind.PREFERENCE, Source.USER) }.getOrNull()) {
            is RememberResult.Ok ->
                NovaDiag.mem(added.id.toString(), fact.kind.name, fact.pinned, 0, fact.text)
            is RememberResult.Refused ->
                NovaDiag.line("memory store refused chars=" + fact.text.length + " why=" + added.reason)
            null -> NovaDiag.line("memory store threw chars=" + fact.text.length)
        }
    }

    override fun promptBlock(maxChars: Int): String =
        runCatching { store.promptBlock(maxChars) }.getOrDefault("")

    override fun count(): Int = runCatching { store.all().size }.getOrDefault(0)
}

private fun Kind.toFactKind(): FactKind = when (this) {
    Kind.PREFERENCE -> FactKind.PREFERENCE
    Kind.TASK -> FactKind.OTHER
    Kind.LESSON -> FactKind.OTHER
}
