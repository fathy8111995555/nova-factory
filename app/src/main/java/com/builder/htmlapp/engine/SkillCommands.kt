package com.builder.htmlapp.engine

/** One audited skill, exposed as a short named command: `/skill <name>`. */
data class SkillEntry(
    val name: String,
    val repo: String,
    val commit: String,
    val license: String,
    val verdict: String,
    val files: String,
) {
    val command: String get() = "/skill $name"
}

/**
 * Registry of audited skills (docs/SKILL-COMMANDS.md, bundled as assets/skills/skill-commands.tsv).
 * Skill text is inert data: this registry holds only names, pinned commits, licenses and file paths.
 * It never loads, runs or follows skill text. Rows are re-validated on load: anything that is not
 * CLEAN or CLEAN-TEXT-ONLY, has a bad name/commit/URL, or looks like money is dropped, so the
 * table cannot widen permissions. RiskGate, AppPolicy and the money refusal still decide every action.
 * Dropping is fail-safe: a row that is wrongly dropped just has no command.
 */
object SkillCommands {
    private val nameRe = Regex("^[a-z0-9][a-z0-9_-]{0,80}$")
    private val commitRe = Regex("^[0-9a-f]{40}$")
    private val repoRe = Regex("^https://github\\.com/[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")
    private val okVerdicts = setOf("CLEAN", "CLEAN-TEXT-ONLY")
    private val blocked = Regex("nsfw|porn|erotic|autoskill", RegexOption.IGNORE_CASE)
    private val moneyWords = Regex(
        "pay|bank|bill|money|wallet|invoice|checkout|purchase|billing|stripe|paypal|crypto|trading|finance|fintech|loan|credit|donat",
        RegexOption.IGNORE_CASE
    )

    /** True when the name or repo looks like money. Own check plus the shared RiskGate. */
    internal fun looksMoney(name: String, repo: String): Boolean {
        val t = (name + " " + repo.removePrefix("https://github.com/")).replace(Regex("[-_/.:]"), " ")
        return moneyWords.containsMatchIn(t) || RiskGate.classify(t) == Risk.MONEY
    }

    fun parse(tsv: String): List<SkillEntry> {
        val seen = HashSet<String>()
        val out = ArrayList<SkillEntry>()
        for (line in tsv.lineSequence()) {
            if (line.isBlank()) continue
            val f = line.split('\t')
            if (f.size < 6) continue
            val e = SkillEntry(f[0].trim(), f[1].trim(), f[2].trim(), f[3].trim(), f[4].trim(), f[5].trim())
            if (!nameRe.matches(e.name) || !commitRe.matches(e.commit) || !repoRe.matches(e.repo)) continue
            if (e.verdict !in okVerdicts) continue
            if (blocked.containsMatchIn(e.repo + " " + e.name + " " + e.files)) continue
            if (looksMoney(e.name, e.repo)) continue
            if (!seen.add(e.name)) continue
            out.add(e)
        }
        return out
    }

    fun find(entries: List<SkillEntry>, name: String): SkillEntry? {
        val input = name.trim()
        val n = if (input.startsWith("/")) {
            val parts = input.split(Regex("\\s+"), limit = 2)
            if (parts.size != 2 || !parts[0].equals("/skill", ignoreCase = true)) return null
            parts[1].trim().lowercase()
        } else input.lowercase()
        if (!nameRe.matches(n)) return null
        return entries.firstOrNull { it.name == n }
    }

    fun search(entries: List<SkillEntry>, term: String, limit: Int = 15): List<SkillEntry> {
        val t = term.trim().lowercase()
        if (limit <= 0) return emptyList()
        if (t.isEmpty()) return entries.take(limit)
        return entries.filter { it.name.contains(t) || it.repo.lowercase().contains(t) }.take(limit)
    }

    /** Inert description. Skill text is not loaded or executed here. */
    fun describe(e: SkillEntry): String =
        "${e.command}\nمصدر: ${e.repo}\nنسخة مثبتة: ${e.commit.take(8)}\nترخيص: ${e.license}\nملفات: ${e.files}\n" +
            "(نص المهارة مرجع بس، مش بيتنفذ. بوابات الأمان وحظر الفلوس بتسري دايمًا.)"
}
