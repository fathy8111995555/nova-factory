package com.builder.htmlapp.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelRouterForegroundTest {

    private class Fake(val reply: String) : ModelClient {
        override fun decide(system: String, user: String) = reply
    }

    @Test
    fun `تطبيق بنك في المقدمة بيجبر النموذج المحلي`() {
        assertEquals(ModelRouter.Target.OLLAMA, ModelRouter.choose("summarize this page", true, "com.cib.bankapp"))
        assertEquals(ModelRouter.Target.OLLAMA, ModelRouter.choose("لخص الصفحة دي", true, "com.paypal.android.p2pmobile"))
        assertEquals(ModelRouter.Target.OLLAMA, ModelRouter.choose("summarize this page", true, "com.x.authenticator"))
    }

    @Test
    fun `تطبيق عادي أو مجهول بيسيب القرار للمهمة`() {
        assertEquals(ModelRouter.Target.GEMINI, ModelRouter.choose("summarize this page", true, "com.android.chrome"))
        assertEquals(ModelRouter.Target.GEMINI, ModelRouter.choose("summarize this page", true))
        assertEquals(ModelRouter.Target.GEMINI, ModelRouter.choose("summarize this page", true, null))
    }

    @Test
    fun `من غير مفتاح دايمًا محلي`() {
        assertEquals(ModelRouter.Target.OLLAMA, ModelRouter.choose("summarize this page", false, "com.android.chrome"))
    }

    @Test
    fun `أسماء الباكدجات الحساسة`() {
        assertTrue(PrivacyGuard.isSensitivePackage("com.paypal.android.p2pmobile"))
        assertTrue(PrivacyGuard.isSensitivePackage("org.bitwarden.app"))
        assertTrue(PrivacyGuard.isSensitivePackage("com.google.android.apps.walletnfcrel"))
        assertFalse(PrivacyGuard.isSensitivePackage("com.whatsapp"))
        assertFalse(PrivacyGuard.isSensitivePackage("com.google.android.youtube"))
        assertFalse(PrivacyGuard.isSensitivePackage(""))
    }

    @Test
    fun `العميل بيفحص التطبيق في كل خطوة وبيفشل مقفول`() {
        var pkg: String? = "com.android.chrome"
        val c = ModelRouter.GuardedClient(Fake("remote"), Fake("local")) { pkg }
        assertEquals("remote", c.decide("s", "u"))
        pkg = "com.my.bank"
        assertEquals("local", c.decide("s", "u"))
        pkg = null
        assertEquals("local", c.decide("s", "u"))
        val boom = ModelRouter.GuardedClient(Fake("remote"), Fake("local")) { throw IllegalStateException("x") }
        assertEquals("local", boom.decide("s", "u"))
    }
}
