package com.nova.core

/**
 * What the owner picked, and what will actually run.
 *
 * The bug this encodes cost a night: the settings screen highlighted a row derived from the
 * tier the RAM-based pin resolved to, while the owner's real choice lived in a different field
 * that nothing read. Two facts, two fields, one screen, and they disagreed.
 *
 * Here the choice and the running tier are two named values, and every derived view comes from
 * this one object, so a screen cannot read the wrong one by accident.
 */
data class ModelChoice(
    /** The owner's pick, or null when he has not chosen and the app decides. */
    val chosen: String? = null,
    /** The tier that will actually run right now. */
    val running: String? = null
) {
    /** The row the screen highlights: the owner's choice wins even if that tier is not installed yet. */
    fun highlighted(): String? = chosen ?: running

    /** What the summary says will happen: the running tier, never the phone's model number. */
    fun summary(): String = running ?: "لسه مفيش موديل شغال"

    /** True when the owner chose something that is not the one running, so the screen can say so. */
    fun choiceDiffers(): Boolean = chosen != null && running != null && chosen != running
}
