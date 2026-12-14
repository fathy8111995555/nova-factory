package com.builder.htmlapp.engine

import org.junit.Assert.assertEquals
import org.junit.Test

/** innovator: RiskGate and ApprovalGate edge cases: Arabic marks and variants, odd Unicode, mixed-case Latin (JVM only). */
class RiskGateEdgeCasesTest {

    private fun risk(s: String) = RiskGate.classify(s)

    private fun assertMoney(vararg texts: String) {
        for (t in texts) assertEquals("[" + t + "]", Risk.MONEY, risk(t))
    }

    private fun assertSafe(vararg texts: String) {
        for (t in texts) assertEquals("[" + t + "]", Risk.SAFE, risk(t))
    }

    @Test fun arabicDiacriticsDoNotHideMoneyWords() {
        assertMoney("اِدْفَعْ الفاتورة", "تَحْوِيل", "اِشْتَرِي الحاجة دي", "رَصِيد")
    }

    @Test fun arabicHamzaAndTaaVariantsStillMatch() {
        assertMoney("أشتري", "إشتري", "افتح المحفظة", "افتح المحفظه", "سَدِّد")
    }

    @Test fun tatweelInsideAMoneyWordStillMatches() {
        assertMoney("تحـــويل", "ادفـــع")
    }

    @Test fun zeroWidthCharactersInsideAMoneyWordStillMatch() {
        assertMoney("ت\u200Dحويل", "اد\u200Cفع", "pa\u200By")
    }

    @Test fun arabicIndicDigitsWithMoneyWordsAreMoney() {
        assertMoney("حوّل ١٠٠ جنيه", "ادفع ٥٠٠ EGP", "transfer ٢٠٠٠")
    }

    @Test fun mixedCaseLatinMoneyWordsAreMoney() {
        assertMoney("PAY now", "Pay Now", "TrAnSfEr", "CHECKOUT", "Open PayPal", "my WALLET", "Place Order")
    }

    @Test fun fullWidthLatinMoneyWordsAreMoney() {
        assertMoney("ｐａｙ now", "ＰＡＹ")
    }

    @Test fun similarLookingHarmlessWordsStaySafe() {
        assertSafe("open Pinterest", "افتح الكاميرا", "set a reminder to buyer-guide notes".replace("buyer-guide", "reading"), "payload viewer")
    }

    @Test fun moneyIsRefusedEvenWhenTheUserTypedTheSameTarget() {
        val a = parseAction("{\"action\":\"tap\",\"index\":1,\"text\":\"تحويل\",\"why\":\"x\"}")!!
        assertEquals("REFUSE", ApprovalGate.decide("حوّل لي تحويل", a).toString())
    }

    @Test fun moneyIsRefusedWhenOnlyTheWhyMentionsIt() {
        val a = parseAction("{\"action\":\"tap\",\"index\":1,\"text\":null,\"why\":\"Pay now\"}")!!
        assertEquals("REFUSE", ApprovalGate.decide("افتح الكاميرا", a).toString())
    }

    @Test fun deleteWithATargetTheUserNeverNamedAsks() {
        val a = parseAction("{\"action\":\"type\",\"index\":null,\"text\":\"delete all photos\",\"why\":\"x\"}")!!
        assertEquals("ASK", ApprovalGate.decide("افتح الكاميرا", a).toString())
    }
}
