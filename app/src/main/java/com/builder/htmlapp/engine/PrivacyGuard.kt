package com.builder.htmlapp.engine

/**
 * innovator: tasks that touch money, passwords or personal ID/card data must be answered by the
 * local model only. ModelRouter calls this before it ever picks Gemini, so the screen text of
 * those tasks never leaves the phone. Pure logic, no Android APIs.
 */
object PrivacyGuard {

    private val sensitiveWords = listOf(
        "bank", "wallet", "visa", "cvv", "iban", "ssn", "passport", "credit card", "debit card", "card number",
        "بنك", "محفظه", "فيزا", "بطاقه", "الرقم القومي", "رقم قومي", "جواز سفر", "كارت"
    )

    fun mustStayLocal(task: String): Boolean {
        val t = IntentRouter.normalize(task)
        if (t.isEmpty()) return false
        val risk = RiskGate.classify(task)
        if (risk == Risk.MONEY || risk == Risk.SECURITY) return true
        if (AppPolicy.isSensitive(t)) return true
        return RiskMatcher.hit(t, sensitiveWords)
    }

    private val sensitivePackageWords = listOf(
        "authenticator", "password", "bitwarden", "keepass", "lastpass", "onepassword",
        "banquemisr", "alexbank", "qnb", "hsbc", "fawry", "telda"
    )

    /** Package name of the foreground app. Not exhaustive: banking apps with unusual names can be missed. */
    fun isSensitivePackage(pkg: String): Boolean {
        val p = pkg.trim().lowercase()
        if (p.isEmpty()) return false
        return AppPolicy.isSensitive(p) || sensitivePackageWords.any { p.contains(it) }
    }
}
