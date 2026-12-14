package com.builder.htmlapp.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkProfilesTest {
    @Test fun findsByIdOrName() {
        assertNotNull(WorkProfiles.byId("dev"))
        assertNotNull(WorkProfiles.byId(" DEV "))
        assertEquals("work", WorkProfiles.byId("شغل")?.id)
        assertNull(WorkProfiles.byId("nope"))
        assertNull(WorkProfiles.byId(null))
    }

    @Test fun privateAllowsNothingAndNoGemini() {
        val p = WorkProfiles.byId("private")!!
        assertEquals("", WorkProfiles.policyString(p))
        assertTrue(AppPolicy.parse(WorkProfiles.policyString(p)).isEmpty())
        assertFalse(p.allowGemini)
    }

    @Test fun noBuiltinAllowsASensitiveApp() {
        for (p in WorkProfiles.builtins) for (a in p.apps) assertFalse("$a in ${p.id}", AppPolicy.isSensitive(a))
    }

    @Test fun devProfileChangesModelOnly() {
        val base = ModelSettings.DEFAULT
        val m = WorkProfiles.modelFor(WorkProfiles.byId("dev")!!, base)
        assertEquals("qwen2.5-coder:1.5b", m.model)
        assertEquals(base.baseUrl, m.baseUrl)
        assertEquals(base, WorkProfiles.modelFor(WorkProfiles.byId("daily")!!, base))
    }

    @Test fun policyRoundTrip() {
        val p = WorkProfiles.byId("work")!!
        assertEquals(p.apps, AppPolicy.parse(WorkProfiles.policyString(p)))
    }
}
