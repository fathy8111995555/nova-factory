package com.builder.htmlapp.engine

/** Text front end for `/skill`: list, search, show. Read-only and inert. */
object SkillCommandHandler {
    fun handle(tsv: String, arg: String): String {
        val entries = SkillCommands.parse(tsv)
        if (entries.isEmpty()) return "جدول المهارات فاضي"
        val a = arg.trim()
        val lower = a.lowercase()
        if (a.isEmpty() || lower == "list") {
            return "المهارات المراجعة (" + entries.size + "):\n" + entries.take(30).joinToString("\n") { "/skill " + it.name } +
                "\n... /skill search كلمة للبحث"
        }
        if (lower.startsWith("search")) {
            val hits = SkillCommands.search(entries, a.substring(6))
            return if (hits.isEmpty()) "مفيش نتايج" else hits.joinToString("\n") { "/skill " + it.name }
        }
        val e = SkillCommands.find(entries, a) ?: return "مفيش مهارة بالاسم ده. جرّب /skill search كلمة"
        return SkillCommands.describe(e)
    }
}
