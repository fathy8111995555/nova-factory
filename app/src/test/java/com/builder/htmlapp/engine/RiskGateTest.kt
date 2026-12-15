package com.builder.htmlapp.engine

import com.builder.htmlapp.engine.Risk
import com.builder.htmlapp.engine.RiskGate
import com.builder.htmlapp.engine.parseAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RiskGateTest {

    @Test
    fun `الدفع والتحويل بيتصنفوا فلوس`() {
        assertEquals(Risk.MONEY, RiskGate.classify("ادفع 50 جنيه"))
        assertEquals(Risk.MONEY, RiskGate.classify("transfer 100 EGP"))
    }

    @Test
    fun `كلمة السر وخيارات المطور بيتصنفوا أمان`() {
        assertEquals(Risk.SECURITY, RiskGate.classify("افتح كلمة السر"))
        assertEquals(Risk.SECURITY, RiskGate.classify("developer options"))
    }

    @Test
    fun `الحذف والإرسال بيتصنفوا خطر`() {
        assertEquals(Risk.DELETE, RiskGate.classify("احذف المنبّه"))
        assertEquals(Risk.SEND, RiskGate.classify("ابعت الرسالة"))
    }

    @Test
    fun `الأفعال العادية بتمر`() {
        assertEquals(Risk.SAFE, RiskGate.classify("افتح الإعدادات"))
        assertEquals(Risk.SAFE, RiskGate.classify("scroll down"))
        assertFalse(RiskGate.needsConfirmation(Risk.SAFE))
        assertTrue(RiskGate.needsConfirmation(Risk.MONEY))
    }

    @Test
    fun `قراءة فعل من رد النموذج`() {
        val action = parseAction("""هبدأ بالضغط {"action":"tap","index":3,"why":"زر الإعدادات"}""")
        assertNotNull(action)
        assertEquals("tap", action!!.type)
        assertEquals(3, action.index ?: -1)
    }

    @Test
    fun `رد مش فيه JSON بيترجع فاضي`() {
        assertNull(parseAction("مش فاهم الطلب"))
    }
}
