package com.builder.htmlapp.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppPolicyMoneyTest {

    @Test
    fun `تطبيقات البنوك والمحافظ مش بتتضاف ولا بتتحفظ`() {
        val start = setOf("com.whatsapp")
        assertEquals(start, AppPolicy.toggle(start, "com.paypal.android.p2pmobile", true))
        assertEquals(start, AppPolicy.toggle(start, "com.banquemisr.live", true))
        assertEquals(start + "com.android.chrome", AppPolicy.toggle(start, "com.android.chrome", true))
    }

    @Test
    fun `قائمة محفوظة قديمة فيها بنك بتتنضف وقت القراءة والكتابة`() {
        val saved = "com.whatsapp\ncom.cib.bankapp\ncom.android.chrome\ncom.vodafonecash.app"
        assertEquals(setOf("com.whatsapp", "com.android.chrome"), AppPolicy.parse(saved))
        assertEquals("com.whatsapp", AppPolicy.serialize(setOf("com.whatsapp", "com.cib.bankapp")))
    }

    @Test
    fun `isAllowed بترفض تطبيق فلوس حتى لو في المجموعة`() {
        assertFalse(AppPolicy.isAllowed(setOf("com.my.wallet"), "com.my.wallet"))
        assertTrue(AppPolicy.isAllowed(setOf("com.whatsapp"), "com.whatsapp"))
    }

    @Test
    fun `الافتراضي والبروفايلات مفيهاش تطبيق فلوس`() {
        assertTrue(AppPolicy.suggested.none { AppPolicy.isSensitive(it) })
        for (p in WorkProfiles.builtins) assertTrue(p.id, p.apps.none { AppPolicy.isSensitive(it) })
    }
}
