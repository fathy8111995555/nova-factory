package com.builder.htmlapp.engine

/** مكان رقم العنصر على الصورة (Set-of-Mark). */
data class Tag(val index: Int, val x: Int, val y: Int)

/**
 * توزيع أرقام العناصر على السكرين شوت: هندسة بحتة، من غير أندرويد، عشان تتختبر على الـ JVM.
 * نفس فكرة MarkLayout في OpenPhoneUse (MIT) — سقف عدد الأرقام عشان الصورة تفضل مقروءة.
 */
object MarkLayout {

    fun place(
        nodes: List<ScreenNode>,
        screenWidth: Int,
        screenHeight: Int,
        maxTags: Int = 120,
        minGap: Int = 28
    ): List<Tag> {
        val placed = ArrayList<Tag>(maxTags)
        for (node in nodes) {
            if (placed.size >= maxTags) break
            if (node.right <= node.left || node.bottom <= node.top) continue
            var x = node.left + minGap / 2
            var y = node.top + minGap / 2
            var attempts = 0
            while (attempts < 6 && placed.any { kotlin.math.abs(it.x - x) < minGap && kotlin.math.abs(it.y - y) < minGap }) {
                x += minGap
                y += minGap / 2
                attempts++
            }
            x = x.coerceIn(minGap, (screenWidth - minGap).coerceAtLeast(minGap))
            y = y.coerceIn(minGap, (screenHeight - minGap).coerceAtLeast(minGap))
            placed.add(Tag(node.index, x, y))
        }
        return placed
    }
}
