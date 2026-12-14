package com.builder.htmlapp.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class ModelSettingsTest {
    @Test fun nothingSetGivesOllamaDefaults() {
        val s = ModelSettings.fromValues(null, null, null, null)
        assertEquals(ModelSettings.DEFAULT, s)
        assertEquals("ollama", s.provider)
        assertEquals("http://127.0.0.1:11434/v1", s.baseUrl)
    }

    @Test fun lanAddressGetsV1Added() {
        val s = ModelSettings.fromValues("", "http://192.168.1.20:11434/", "llama3.2:3b", null)
        assertEquals("http://192.168.1.20:11434/v1", s.baseUrl)
        assertEquals("llama3.2:3b", s.model)
    }

    @Test fun otherProviderKeepsUrlAsGiven() {
        val s = ModelSettings.fromValues("llamacpp", "http://10.0.0.5:8080/v1/", "x", " k ")
        assertEquals("http://10.0.0.5:8080/v1", s.baseUrl)
        assertEquals("k", s.apiKey)
    }
}
