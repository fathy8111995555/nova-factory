package com.builder.htmlapp.engine

import com.builder.htmlapp.engine.Action
import com.builder.htmlapp.engine.ApprovalGate
import com.builder.htmlapp.engine.AuditEntry
import com.builder.htmlapp.engine.AuditLog
import com.builder.htmlapp.engine.Risk
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafetyTest {

    private fun act(type: String, text: String? = null) = Action(type = type, index = null, text = text, why = null)

    @Test
    fun `الدفع بيسأل دايمًا حتى لو الطلب ذكره`() {
        assertTrue(ApprovalGate.requiresUser("ادفع 50 جنيه", act("tap", "دفع 50 جنيه")))
    }

    @Test
    fun `الحذف بيمر لو الطلب ذكر نفس العنصر`() {
        assertFalse(ApprovalGate.requiresUser("احذف منبه 7", act("tap", "منبه 7")))
    }

    @Test
    fun `الحذف بيسأل لو العنصر مش في الطلب`() {
        assertTrue(ApprovalGate.requiresUser("رتب المنبهات", act("tap", "احذف منبه 9")))
    }

    @Test
    fun `الأفعال العادية بتمر`() {
        assertFalse(ApprovalGate.requiresUser("افتح الإعدادات", act("tap", "زر الإعدادات")))
    }

    @Test
    fun `السجل بيحتفظ بآخر عدد محدد`() {
        val log = AuditLog(maxEntries = 2)
        log.record(AuditEntry(1, "tap", Risk.SAFE, true))
        log.record(AuditEntry(2, "type", Risk.SAFE, true))
        log.record(AuditEntry(3, "scroll", Risk.SAFE, true))
        val all = log.all()
        assertTrue(all.size == 2)
        assertTrue(all.last().step == 3)
    }
}
