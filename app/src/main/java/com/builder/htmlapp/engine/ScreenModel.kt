package com.builder.htmlapp.engine

/**
 * عنصر شاشة بشكل خفيف ومستقل عن أندرويد، عشان ينفع نختبره على الـ JVM.
 * مستوحى من TreeCompressor في OpenPhoneUse (MIT).
 */
data class ScreenNode(
    val index: Int,
    val label: String,
    val className: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val clickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean,
    val viewId: String = ""
) {
    val centerX: Int get() = (left + right) / 2
    val centerY: Int get() = (top + bottom) / 2
}

/**
 * بيحوّل الشاشة لنص مرقّم قصير: سطر لكل عنصر، وإشارات "فيه أكتر فوق/تحت"
 * عشان الموديل يعرف إن القايمة مكمّلة مش كلها.
 */
object ScreenDigest {

    fun render(
        nodes: List<ScreenNode>,
        packageName: String,
        screenWidth: Int,
        screenHeight: Int,
        moreAbove: Boolean,
        moreBelow: Boolean,
        limit: Int = 120
    ): String = buildString {
        append("app: ").append(packageName)
        append(" | شاشة ").append(screenWidth).append('x').append(screenHeight)
        if (moreBelow) append(" | فيه أكتر تحت (اعمل scroll)")
        if (moreAbove) append(" | فيه أكتر فوق")
        appendLine()
        if (nodes.isEmpty()) {
            appendLine("(مفيش عناصر مقروءة — جرّب get_screen تاني)")
        }
        for (n in nodes.take(limit)) {
            append('[').append(n.index).append("] ")
            append(n.className.substringAfterLast('.'))
            if (n.label.isNotBlank()) append(" \"").append(n.label).append('"')
            if (n.viewId.isNotBlank()) append(" id=\"").append(n.viewId.substringAfterLast('/')).append('"')
            append(" size=").append(n.right - n.left).append('x').append(n.bottom - n.top)
            val flags = ArrayList<String>(3)
            if (n.clickable) flags.add("قابل للضغط")
            if (n.editable) flags.add("قابل للكتابة")
            if (n.scrollable) flags.add("قابل للتمرير")
            if (flags.isNotEmpty()) append(' ').append(flags.joinToString("+"))
            append(" (").append(n.centerX).append(',').append(n.centerY).append(')')
            appendLine()
        }
        if (nodes.size > limit) {
            appendLine("(+${nodes.size - limit} عنصر مخفي عشان حجم النص)")
        }
    }
}

/**
 * ميزانية السياق: آخر خطوتين كاملين، والقديم يتقصّر لسطر واحد.
 * ده اللي بيخلي البرومبت صغير والـ cache دافي على جهاز ضعيف.
 */
object ContextBudget {

    fun collapse(history: List<String>, keepFull: Int = 2, maxChars: Int = 1200): String {
        if (history.isEmpty()) return ""
        val cut = (history.size - keepFull).coerceAtLeast(0)
        val old = history.take(cut).map { it.lineSequence().firstOrNull().orEmpty().take(80) }
        val recent = history.drop(cut)
        val text = buildString {
            if (old.isNotEmpty()) {
                appendLine("ملخص الخطوات القديمة:")
                old.forEach { appendLine("- $it") }
            }
            if (recent.isNotEmpty()) {
                appendLine("آخر الخطوات:")
                recent.forEach { appendLine(it) }
            }
        }
        return if (text.length <= maxChars) text else text.takeLast(maxChars)
    }
}

/**
 * حواف النظام (سحب من تحت/الجانب) بتسرق اللمس. بنبعد نقطة البداية عن الحواف.
 * نفس فكرة EdgeGuard في OpenPhoneUse.
 */
object EdgeGuard {

    fun clamp(x: Int, y: Int, width: Int, height: Int, margin: Int = 32): Pair<Int, Int> {
        val left = margin
        val right = (width - margin).coerceAtLeast(margin)
        val top = margin
        val bottom = (height - margin * 2).coerceAtLeast(margin)
        return Pair(x.coerceIn(left, right), y.coerceIn(top, bottom))
    }
}
