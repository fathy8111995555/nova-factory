package com.builder.htmlapp.engine

/**
 * Which apps Nova may control. Pure logic, stored by the UI as one string.
 * Nothing is allowed unless it is in the set. Money apps (banking, wallets, payments) can
 * never be allowed: parse, toggle, serialize and isAllowed all drop them, whatever was saved.
 */
object AppPolicy {
    val suggested: List<String> = listOf(
        "com.whatsapp",
        "com.google.android.youtube",
        "com.android.chrome",
        "com.google.android.apps.maps",
        "com.google.android.deskclock",
        "com.google.android.apps.messaging",
        "com.google.android.calendar",
        "com.google.android.apps.photos",
        "com.google.android.gm",
        "com.android.settings"
    )

    private val sensitiveWords = listOf("bank", "wallet", "pay", "finance", "vodafonecash", "instapay", "paypal", "binance",
        "banquemisr", "alexbank", "qnb", "hsbc", "fawry", "telda", "gpay", "venmo", "cashapp", "stripe",
        "money", "remit", "credit", "loan", "invest", "transfer"
    )

    fun isSensitive(pkg: String): Boolean {
        val p = pkg.lowercase()
        return sensitiveWords.any { p.contains(it) }
    }

    /** null (never saved) gives the suggested defaults. Empty string means the user turned everything off. */
    fun parse(saved: String?): Set<String> {
        if (saved == null) return suggested.toSet()
        return saved.split('\n').map { it.trim() }.filter { it.isNotEmpty() && !isSensitive(it) }.toSet()
    }

    fun serialize(allowed: Set<String>): String =
        allowed.filter { !isSensitive(it) }.sorted().joinToString("\n")

    fun toggle(allowed: Set<String>, pkg: String, on: Boolean): Set<String> =
        if (on && !isSensitive(pkg)) allowed + pkg else allowed - pkg

    fun isAllowed(allowed: Set<String>, pkg: String): Boolean = pkg in allowed && !isSensitive(pkg)
}

