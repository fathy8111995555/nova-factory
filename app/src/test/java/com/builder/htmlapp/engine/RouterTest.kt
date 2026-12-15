package com.builder.htmlapp.engine

import com.builder.htmlapp.engine.IntentRouter
import com.builder.htmlapp.engine.RouteKind
import com.builder.htmlapp.engine.StepSettle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouterTest {

    @Test
    fun `فتح تطبيق معروف بيروح مباشرة للباكدج`() {
        val r = IntentRouter.route("افتح واتساب")
        assertEquals(RouteKind.DIRECT_TOOL, r.kind)
        assertEquals("open_app", r.tool)
        assertEquals("com.whatsapp", r.arg)
    }

    @Test
    fun `فتح تطبيق مش معروف بيبعت الاسم زي ما هو`() {
        val r = IntentRouter.route("open MyFitnessPal")
        assertEquals("open_app", r.tool)
        assertEquals("MyFitnessPal", r.arg)
    }

    @Test
    fun `المنبه بيتحول لأداة مباشرة`() {
        val r = IntentRouter.route("نبهني 6:30")
        assertEquals("set_alarm", r.tool)
        assertTrue(r.arg.contains("6"))
    }

    @Test
    fun `المهام المعقدة بتروح لحلقة الوكيل`() {
        assertEquals(RouteKind.AGENT_LOOP, IntentRouter.route("اطلبلي اكل من تطبيق ودفع عند الباب").kind)
    }

    @Test
    fun `الشاشة بتعتبر مستقرة بعد سكون او تطابق او سقف الوقت`() {
        assertFalse(StepSettle.isSettled("a", "b", quietMs = 10, waitedMs = 100))
        assertTrue(StepSettle.isSettled("a", "a", quietMs = 10, waitedMs = 100))
        assertTrue(StepSettle.isSettled("a", "b", quietMs = 200, waitedMs = 300))
        assertTrue(StepSettle.isSettled("a", "b", quietMs = 0, waitedMs = 1600))
    }
}
