package com.nova.ui

import com.nova.ui.providers.Provider
import com.nova.ui.providers.chatCompletionsUrl
import com.nova.ui.providers.providerError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What a person reads when a provider refuses.
 *
 * The screen must never show an HTTP status or a Java exception name, so the mapping from a status to
 * one Arabic sentence is checked here rather than trusted by eye.
 */
class ProviderErrorTest {

    @Test
    fun aRejectedKeySaysSoInArabic() {
        assertEquals("المفتاح مش مقبول", providerError(401, false))
        assertEquals("المفتاح مش مقبول", providerError(403, false))
    }

    @Test
    fun anExhaustedQuotaSaysSo() {
        assertEquals("الحصة خلصت", providerError(429, false))
        assertEquals("الحصة خلصت", providerError(402, false))
    }

    @Test
    fun noNetworkSaysSo() {
        assertEquals("مفيش نت", providerError(null, true))
    }

    @Test
    fun aMissingModelSaysSo() {
        assertEquals("الموديل مش موجود", providerError(404, false))
        assertEquals("الموديل مش موجود", providerError(400, false, "{\"error\":{\"code\":\"model_not_found\"}}"))
    }

    @Test
    fun anythingElseIsOneShortSentenceAndNeverAnHttpStatus() {
        val sentence = providerError(418, false, "teapot")
        assertEquals("المزوّد مردّش، جرّب تاني", sentence)
        assertTrue("no digits from a status may reach the screen", sentence.none { it.isDigit() })
    }

    @Test
    fun theChatPathIsAddedOnce() {
        assertEquals("https://openrouter.ai/api/v1/chat/completions", chatCompletionsUrl("https://openrouter.ai/api/v1"))
        assertEquals("https://api.groq.com/openai/v1/chat/completions", chatCompletionsUrl("https://api.groq.com/openai/v1/"))
        assertEquals("https://example.test/v1/chat/completions", chatCompletionsUrl("  https://example.test/v1  "))
    }

    @Test
    fun everyOnlineProviderCarriesAUrlAndAModelAndANote() {
        assertTrue("there is more than one provider to choose from", Provider.online.size >= 8)
        Provider.online.forEach { entry ->
            assertTrue("${entry.id} needs a note for the screen", entry.note.isNotBlank())
            assertTrue("${entry.id} needs a key hint", entry.keyHint.isNotBlank())
            if (entry != Provider.CUSTOM) {
                assertTrue("${entry.id} needs a base url", entry.baseUrl.startsWith("https://"))
                assertTrue("${entry.id} needs a default model", entry.defaultModel.isNotBlank())
            }
        }
    }

    @Test
    fun everyProviderHasAUniqueIdAndTheListStartsWithTheOfflineModel() {
        val ids = Provider.entries.map { it.id }
        assertEquals("ids must be unique", ids.size, ids.toSet().size)
        assertEquals(Provider.LOCAL, Provider.entries.first())
        assertTrue("the offline model needs no key", !Provider.LOCAL.needsKey)
        Provider.byId("groq").let { assertEquals(Provider.GROQ, it) }
        assertEquals("an unknown id falls back to the offline model", Provider.LOCAL, Provider.byId("nope"))
    }
}
