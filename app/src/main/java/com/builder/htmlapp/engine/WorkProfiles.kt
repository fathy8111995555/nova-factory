package com.builder.htmlapp.engine

/**
 * A work profile: which apps Nova may control and which model it uses while the profile
 * is active. Pure logic. Switching a profile replaces the allowed-apps list, so the
 * Nova Control switches always show what is really allowed.
 */
data class WorkProfile(
    val id: String,
    val name: String,
    val apps: Set<String>,
    /** Ollama model for this profile, or null to keep the default. */
    val ollamaModel: String? = null,
    /** False keeps every task on the local model even if a Gemini key is saved. */
    val allowGemini: Boolean = true
)

object WorkProfiles {
    val builtins: List<WorkProfile> = listOf(
        WorkProfile("daily", "يومي", AppPolicy.suggested.toSet()),
        WorkProfile(
            "work", "شغل",
            setOf(
                "com.google.android.gm", "com.google.android.calendar", "com.android.chrome",
                "com.google.android.apps.docs", "com.google.android.apps.messaging", "com.whatsapp"
            )
        ),
        WorkProfile(
            "dev", "برمجة",
            setOf("com.termux", "com.android.chrome", "com.github.android", "com.android.settings"),
            ollamaModel = "qwen2.5-coder:1.5b"
        ),
        WorkProfile(
            "media", "ميديا",
            setOf(
                "com.google.android.youtube", "com.google.android.apps.photos",
                "org.schabi.newpipe", "com.spotify.music"
            )
        ),
        WorkProfile(
            "travel", "سفر",
            setOf(
                "com.google.android.apps.maps", "com.google.android.apps.translate",
                "com.android.chrome", "com.google.android.calendar", "com.google.android.gm"
            )
        ),
        WorkProfile("private", "خصوصي", emptySet(), allowGemini = false)
    )

    fun byId(id: String?): WorkProfile? {
        val k = id?.trim()?.lowercase() ?: return null
        return builtins.firstOrNull { it.id == k || it.name == k }
    }

    /** The string to store as the allowed-apps list. Empty set gives an empty string, meaning nothing allowed. */
    fun policyString(p: WorkProfile): String = AppPolicy.serialize(p.apps)

    fun modelFor(p: WorkProfile, base: ModelSettings): ModelSettings =
        if (p.ollamaModel == null) base else base.copy(model = p.ollamaModel)

    fun listText(): String = builtins.joinToString("\n") { "${it.id} (${it.name}): ${it.apps.size} تطبيق" }
}
