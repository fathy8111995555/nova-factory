package com.builder.htmlapp.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppPolicyTest {
    @Test fun neverSavedGivesSuggested() {
        assertTrue(AppPolicy.isAllowed(AppPolicy.parse(null), "com.whatsapp"))
    }

    @Test fun emptySavedMeansNothingAllowed() {
        assertTrue(AppPolicy.parse("").isEmpty())
    }

    @Test fun toggleAndRoundTrip() {
        var s = AppPolicy.parse("")
        s = AppPolicy.toggle(s, "com.a", true)
        s = AppPolicy.toggle(s, "com.b", true)
        s = AppPolicy.toggle(s, "com.a", false)
        assertEquals(setOf("com.b"), AppPolicy.parse(AppPolicy.serialize(s)))
    }

    @Test fun sensitiveAppsFlaggedAndNotDefault() {
        assertTrue(AppPolicy.isSensitive("com.vodafonecash.app"))
        assertFalse(AppPolicy.isSensitive("com.whatsapp"))
        assertTrue(AppPolicy.suggested.none { AppPolicy.isSensitive(it) })
    }
}
