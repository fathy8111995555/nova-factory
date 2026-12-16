package com.nova.ui.access

/**
 * Where the phone stands with Shizuku. Every value here is something the app can actually observe:
 * the manager is installed or not, its service answers or not, and the grant is there or not.
 * Nothing is guessed, and nothing is shown as ready because a library happens to be present.
 */
enum class ShizukuState { CHECKING, MISSING, STOPPED, NEEDS_GRANT, GRANTED, DENIED, ASKING }

/** The microphone has its own permission and its own timing: it is asked for when it is used. */
enum class MicState { NOT_ASKED, GRANTED, DENIED, BLOCKED }

/**
 * Why a recording did not happen, in the app's own words. The class name of whatever the phone
 * threw stays in the log; the page shows one short Arabic line and nothing technical.
 */
enum class MicFailure(val text: String) {
    /** The recorder could not be created, prepared or started - the microphone is busy or missing. */
    START("التسجيل ما بدأش. المايك مشغول أو مش متاح، جرّب تاني."),
    EMPTY("المايك سجّل ملف فاضي. جرّب تاني."),
    UNKNOWN("التسجيل وقف قبل ما يخلص. جرّب تاني."),
}

data class AccessSnapshot(
    val shizuku: ShizukuState = ShizukuState.CHECKING,
    val mic: MicState = MicState.NOT_ASKED,
    val micSeconds: Int? = null,
    val micFailure: MicFailure? = null,
    /** True once the person moved past the page. Neither permission is required to use the app. */
    val entered: Boolean = false,
)

/**
 * What the app shows. The permissions page comes first, and it stops coming first the moment the
 * person says they are not interested - not when both permissions happen to be granted.
 */
fun AccessSnapshot.showsPermissions(decided: Boolean): Boolean = !decided && !entered

/**
 * One event per thing that can happen on the permissions page, or arrive from Android while it is
 * open. The page renders the snapshot; it never keeps a second copy of the state.
 */
sealed interface AccessEvent {
    data class Probed(val installed: Boolean, val running: Boolean, val granted: Boolean) : AccessEvent
    data object AskGrant : AccessEvent
    data object GrantLanded : AccessEvent
    data object GrantRefused : AccessEvent
    data object AskCancelled : AccessEvent
    /** The Shizuku app was opened, which is where the wireless pairing actually happens. */
    data object ManagerOpened : AccessEvent
    data object Reset : AccessEvent
    data object Reconnect : AccessEvent
    data object Skip : AccessEvent
    data class MicLanded(val granted: Boolean, val permanent: Boolean) : AccessEvent
    /** What the phone says about the microphone right now, read from the permission itself. */
    data class MicObserved(val granted: Boolean, val permanent: Boolean) : AccessEvent
    data class MicRecorded(val seconds: Int) : AccessEvent
    data class MicStopped(val failure: MicFailure) : AccessEvent
}

fun AccessSnapshot.next(event: AccessEvent): AccessSnapshot = when (event) {
    is AccessEvent.Probed -> when {
        !event.installed -> copy(shizuku = ShizukuState.MISSING)
        event.granted -> copy(shizuku = ShizukuState.GRANTED)
        event.running -> copy(shizuku = ShizukuState.NEEDS_GRANT)
        else -> copy(shizuku = ShizukuState.STOPPED)
    }

    AccessEvent.AskGrant -> when (shizuku) {
        ShizukuState.GRANTED -> this
        ShizukuState.MISSING -> this
        else -> copy(shizuku = ShizukuState.ASKING)
    }

    AccessEvent.GrantLanded -> copy(shizuku = ShizukuState.GRANTED)
    AccessEvent.GrantRefused -> copy(shizuku = ShizukuState.DENIED)
    AccessEvent.AskCancelled -> copy(
        shizuku = if (shizuku == ShizukuState.ASKING) ShizukuState.NEEDS_GRANT else shizuku,
    )

    AccessEvent.ManagerOpened -> this
    AccessEvent.Reset -> copy(shizuku = ShizukuState.CHECKING)
    AccessEvent.Reconnect -> copy(shizuku = ShizukuState.CHECKING)
    AccessEvent.Skip -> copy(entered = true)

    is AccessEvent.MicLanded -> when {
        event.granted -> copy(mic = MicState.GRANTED, micFailure = null)
        event.permanent -> copy(mic = MicState.BLOCKED)
        else -> copy(mic = MicState.DENIED)
    }

    /* The phone is the source of truth for its own permission. A grant that happened outside this
       page - in the system dialog, in Settings, before the app was opened - must show as granted,
       and a grant that was taken away must stop showing as granted. A refusal is never invented
       from a permission that was simply never asked for. */
    is AccessEvent.MicObserved -> when {
        event.granted -> copy(mic = MicState.GRANTED, micFailure = null)
        mic == MicState.GRANTED && event.permanent -> copy(mic = MicState.BLOCKED, micSeconds = null)
        mic == MicState.GRANTED -> copy(mic = MicState.DENIED, micSeconds = null)
        else -> this
    }

    is AccessEvent.MicRecorded -> copy(
        mic = MicState.GRANTED,
        micSeconds = event.seconds,
        micFailure = null,
    )

    is AccessEvent.MicStopped -> copy(micSeconds = null, micFailure = event.failure)
}
