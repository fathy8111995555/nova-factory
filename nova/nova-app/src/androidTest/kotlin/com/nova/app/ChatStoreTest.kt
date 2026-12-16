package com.nova.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The continuity gate, on the storage the app actually ships: a real SQLite file on the device,
 * closed and opened again the way the app is closed and opened again.
 */
@RunWith(AndroidJUnit4::class)
class ChatStoreTest {

    @Test
    fun conversationSurvivesClosingAndReopeningTheDatabase() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase("nova-chat-test.db")

        val first = StoreFor(context, "nova-chat-test.db")
        val sent = first.append(true, "إزيك يا نوفا")
        val answer = first.append(false, "أهلاً بيك. تحت أمرك.")
        assertEquals("ids increase in order", sent.id + 1, answer.id)
        first.close()

        val second = StoreFor(context, "nova-chat-test.db")
        val restored = second.read()
        second.close()

        assertEquals(2, restored.size)
        assertEquals(listOf("إزيك يا نوفا", "أهلاً بيك. تحت أمرك."), restored.map { it.text })
        assertEquals(listOf(true, false), restored.map { it.fromUser })
        assertEquals("the ids survive too, so the list keys stay stable", listOf(sent.id, answer.id), restored.map { it.id })
    }

    @Test
    fun anEmptyTranscriptIsEmptyAndNotAnError() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase("nova-chat-empty.db")
        val store = StoreFor(context, "nova-chat-empty.db")
        assertTrue(store.read().isEmpty())
        store.close()
    }
}
