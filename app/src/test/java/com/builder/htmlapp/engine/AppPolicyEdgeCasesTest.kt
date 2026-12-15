package com.builder.htmlapp.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** innovator: AppPolicy edge cases: saved-string quirks, case, lookalike packages, money apps without the usual keywords (JVM only). */
class AppPolicyEdgeCasesTest {

    @Test fun windowsLineEndingsAndBlankLinesParseCleanly() {
        val s = AppPolicy.parse("com.whatsapp\r\n\r\n  com.android.chrome  \r\n\n")
        assertEquals(setOf("com.whatsapp", "com.android.chrome"), s)
    }

    @Test fun roundTripKeepsExactlyTheNonSensitiveApps() {
        val s = setOf("com.whatsapp", "com.android.chrome", "com.example.bank", "com.example.wallet")
        assertEquals(setOf("com.whatsapp", "com.android.chrome"), AppPolicy.parse(AppPolicy.serialize(s)))
    }

    @Test fun uppercaseMoneyPackagesAreStillBlockedEverywhere() {
        val p = "com.EXAMPLE.BANK.app"
        assertTrue(AppPolicy.isSensitive(p))
        assertFalse(AppPolicy.isAllowed(setOf(p), p))
        assertFalse(AppPolicy.parse(p).contains(p))
        assertFalse(AppPolicy.toggle(emptySet(), p, true).contains(p))
    }

    @Test fun togglingOffASensitivePackageRemovesIt() {
        val p = "com.example.bank"
        assertEquals(emptySet<String>(), AppPolicy.toggle(setOf(p), p, false))
    }

    @Test fun lookupIsExactSoPaddedOrDifferentCasePackagesAreNotAllowed() {
        val s = setOf("com.whatsapp")
        assertFalse(AppPolicy.isAllowed(s, " com.whatsapp"))
        assertFalse(AppPolicy.isAllowed(s, "COM.WHATSAPP"))
        assertFalse(AppPolicy.isAllowed(s, ""))
    }

    @Test fun suggestedDefaultsAreAllNonSensitive() {
        assertEquals(emptyList<String>(), AppPolicy.suggested.filter { AppPolicy.isSensitive(it) })
    }

    @Test fun harmlessAppsWithShortLookalikeLettersStayAllowed() {
        val ok = listOf("com.android.camera2", "com.google.android.keep", "com.spotify.music", "com.example.display", "com.example.company")
        for (p in ok) assertFalse("[" + p + "]", AppPolicy.isSensitive(p))
    }

    @Test fun moneyAppsWithoutTheUsualKeywordsAreSensitive() {
        val money = listOf(
            "com.example.mobilemoney", "com.example.moneytransfer", "com.example.remittance",
            "com.example.creditcard", "com.example.loans", "com.example.investing"
        )
        for (p in money) assertTrue("[" + p + "]", AppPolicy.isSensitive(p))
    }
}
