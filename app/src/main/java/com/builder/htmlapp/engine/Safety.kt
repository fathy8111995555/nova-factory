
package com.builder.htmlapp.engine

/** سطر في سجل الأفعال: كل فعل بيتسجل، خطر أو آمن، عشان تراجع الوكيل بعدين. */
data class AuditEntry(
    val step: Int,
    val action: String,
    val risk: Risk,
    val approved: Boolean,
    val note: String = ""
)

class AuditLog(private val maxEntries: Int = 200) {

    init { require(maxEntries > 0) { "maxEntries must be positive" } }

    private val entries = ArrayList<AuditEntry>(maxEntries)

    fun record(entry: AuditEntry) {
        if (entries.size >= maxEntries) entries.removeAt(0)
        entries.add(entry)
    }

    fun all(): List<AuditEntry> = entries.toList()

    fun summary(): String = buildString {
        appendLine("سجل الأفعال (${entries.size}):")
        for (e in entries) {
            appendLine("$e")
        }
    }
}

/**
 * بوابة الموافقة: مين محتاج يسأل ومين بيمر.
 * القاعدة: الفلوس بتترفض نهائيًا من غير سؤال. الأمان بيسأل دايمًا. الحذف والإرسال بيمروا بس لو
 * الطلب نفسه ذكر الهدف/النص — غير كده بيسألوا.
 */
object ApprovalGate {

    enum class Decision { REFUSE, ASK, ALLOW }

    fun decide(userRequest: String, action: Action): Decision {
        val risk = RiskGate.classify(
            listOfNotNull(action.text, action.why, action.type).joinToString(" ")
        )
        return when (risk) {
            Risk.MONEY -> Decision.REFUSE
            Risk.SECURITY -> Decision.ASK
            Risk.DELETE, Risk.SEND -> {
                val target = action.text?.trim().orEmpty()
                if (target.isEmpty() || !userRequest.contains(target)) Decision.ASK else Decision.ALLOW
            }
            Risk.SAFE -> Decision.ALLOW
        }
    }

    /** True when the action cannot pass silently. Money is refused, never approved: see decide(). */
    fun requiresUser(userRequest: String, action: Action): Boolean =
        decide(userRequest, action) != Decision.ALLOW
}
