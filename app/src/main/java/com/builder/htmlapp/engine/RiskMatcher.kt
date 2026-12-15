package com.builder.htmlapp.engine

/**
 * innovator: مطابقة كلمات الخطر بشكل أدق.
 * - الكلام العربي بيتوحّد (تشكيل، همزات، تاء مربوطة) قبل المقارنة.
 * - الكلمات الإنجليزية بتتطابق كلمة كاملة بجذرها مع تصريفاتها (delete/deleting/deletion, reply/replying, transfer/transferring)، فـ "Pinterest" و"postpone" و"shopping"
 *   مبقوش يتصنفوا أمان/إرسال/شراء بالغلط.
 * - كلمة تنتهي بـ "=" معناها كلمة عربية كاملة (زي "كلم=") عشان "كلمة السر" متتحسبش اتصال.
 * القائمة الأساسية في RiskGate، والإضافات هنا.
 */
object RiskMatcher {

    val extraSecurity = listOf(
        "otp", "2fa", "رمز التحقق", "كود التحقق", "verification code", "قفل الشاشة", "screen lock",
        "reset password", "administrator"
    )
    val extraMoney = listOf(
        "فلوس", "جنيه", "egp", "سدد", "سداد", "تسديد", "حول فلوس", "حول مبلغ", "حولي فلوس", "اتمام الشراء", "اتمام الدفع",
        "تاكيد الطلب", "اكد الطلب", "place order", "confirm order", "paid", "paypal", "instapay",
        "انستاباي", "فودافون كاش", "vodafone cash", "withdraw", "سحب فلوس", "donate", "تبرع",
        "بنك", "بنوك", "bank", "محفظه", "credit card", "كارت ائتمان", "بطاقه ائتمان"
    )
    val extraDelete = listOf(
        "wipe", "format", "فورمات", "ازاله", "ازل=", "شيل=", "شيله=", "حظر", "block", "بلوك"
    )
    val extraSend = listOf(
        "ارسال", "sent", "forward", "tweet", "publish", "انشر", "dial", "call",
        "كلم=", "كلمني=", "اتصل=", "اتصلي=", "اتصل ب"
    )

    private val cache = HashMap<String, Regex>()

    private fun isAscii(w: String) = w.all { it.code < 128 }

    private fun regexFor(raw: String): Regex = synchronized(cache) {
        cache.getOrPut(raw) {
            if (raw.endsWith("=")) {
                val w = Regex.escape(IntentRouter.normalize(raw.dropLast(1)))
                Regex("(?<![\\u0600-\\u06FFa-z0-9])و?$w(?![\\u0600-\\u06FFa-z0-9])")
            } else {
                val w = IntentRouter.normalize(raw)
                if (isAscii(w)) {
                    val core = when {
                        w.endsWith("e") && w.length > 3 -> Regex.escape(w.dropLast(1)) + "(?:e|es|ed|ing|ion|al|als)"
                        w.endsWith("y") && w.length > 2 -> Regex.escape(w.dropLast(1)) + "(?:y|ies|ied|ying|yment|yments)"
                        else -> Regex.escape(w) + "(?:s|es|ed|ing|ion|ment|ments|[a-z]ed|[a-z]ing)?"
                    }
                    Regex("(?<![a-z0-9])$core(?![a-z0-9])")
                }
                else Regex(Regex.escape(w))
            }
        }
    }

    /** text لازم يكون متطبّع (IntentRouter.normalize). */
    fun hit(normalizedText: String, words: List<String>): Boolean =
        words.any { regexFor(it).containsMatchIn(normalizedText) }
}

