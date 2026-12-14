package com.builder.htmlapp.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class RiskGateInnovatorTest {

    private fun c(s: String) = RiskGate.classify(s)

    @Test
    fun `كلمات إنجليزي جوه كلمات تانية مبقتش تتصنف غلط`() {
        assertEquals(Risk.SAFE, c("open Pinterest"))
        assertEquals(Risk.SAFE, c("add to shopping list"))
        assertEquals(Risk.SAFE, c("postpone the meeting"))
        assertEquals(Risk.SAFE, c("recall the last page"))
    }

    @Test
    fun `الكلمات الإنجليزي الكاملة ولواحقها لسه بتتصنف`() {
        assertEquals(Risk.SECURITY, c("enter my pin code"))
        assertEquals(Risk.MONEY, c("transferred 100 EGP"))
        assertEquals(Risk.MONEY, c("open PayPal"))
        assertEquals(Risk.SEND, c("post a story"))
        assertEquals(Risk.SEND, c("sending the file"))
        assertEquals(Risk.DELETE, c("deleted all chats"))
    }

    @Test
    fun `التشكيل والهمزات مبقوش يخبّوا الخطر`() {
        assertEquals(Risk.MONEY, c("ادفَع الفاتورة"))
        assertEquals(Risk.SEND, c("إرسال الرسالة"))
        assertEquals(Risk.MONEY, c("سدد الفاتورة"))
        assertEquals(Risk.MONEY, c("حول فلوس لأحمد"))
    }

    @Test
    fun `أكواد التحقق أمان`() {
        assertEquals(Risk.SECURITY, c("enter the OTP"))
        assertEquals(Risk.SECURITY, c("اكتب كود التحقق"))
    }

    @Test
    fun `الاتصال بحد بيسأل بس كلمة مش اتصال`() {
        assertEquals(Risk.SEND, c("كلم ماما"))
        assertEquals(Risk.SEND, c("اتصل بأحمد"))
        assertEquals(Risk.SEND, c("call mom"))
        assertEquals(Risk.SAFE, c("اكتب كلمة hello"))
    }

    @Test
    fun `الأولوية فلوس قبل إرسال`() {
        assertEquals(Risk.MONEY, c("ابعت فلوس لأحمد"))
        assertEquals(Risk.SECURITY, c("افتح كلمة السر"))
    }

    @Test
    fun `الأفعال العادية لسه آمنة`() {
        assertEquals(Risk.SAFE, c("افتح الإعدادات"))
        assertEquals(Risk.SAFE, c("scroll down"))
        assertEquals(Risk.SAFE, c("افتح يوتيوب"))
    }

    @Test
    fun `التصريفات الإنجليزي لسه بتتصنف`() {
        assertEquals(Risk.DELETE, c("deleting the chat"))
        assertEquals(Risk.DELETE, c("removing this app"))
        assertEquals(Risk.DELETE, c("erasing everything"))
        assertEquals(Risk.DELETE, c("uninstalling it"))
        assertEquals(Risk.DELETE, c("deletion of photos"))
        assertEquals(Risk.SEND, c("sharing the photo"))
        assertEquals(Risk.SEND, c("replying to ahmed"))
        assertEquals(Risk.SEND, c("posting it now"))
        assertEquals(Risk.SEND, c("sending it"))
        assertEquals(Risk.MONEY, c("purchasing the item"))
        assertEquals(Risk.MONEY, c("transferring money"))
        assertEquals(Risk.MONEY, c("buying a phone"))
        assertEquals(Risk.MONEY, c("paying the bill"))
        assertEquals(Risk.MONEY, c("payment screen"))
    }
}
