package com.nova.ui.access

/**
 * Where the phone stands with Shizuku. Every value here is something the app can actually observe:
 * the manager is installed or not, its service answers or not, and the grant is there or not.
 * Nothing is guessed, and nothing is shown as ready because a library happens to be present.
 */
enum class ShizukuState { CHECKING, MISSING, STOPPED, NEEDS_GRANT, GRANTED, DENIED, ASKING }

/** The microphone has its own permission and its own timing: it is asked for when it is used. */
enum class MicState { NOT_ASKED, GRANTED, DENIED, BLOCKED }

data class AccessSnapshot(
    val shizuku: ShizukuState = ShizukuState.CHECKING,
    val mic: MicState = MicState.NOT_ASKED,
    val notice: String? = null,
    val micSeconds: Int? = null,
)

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
    data object PairingOpened : AccessEvent
    data object Reset : AccessEvent
    data object Reconnect : AccessEvent
    data class MicLanded(val granted: Boolean, val permanent: Boolean) : AccessEvent
    data class MicRecorded(val seconds: Int) : AccessEvent
    data class MicStopped(val reason: String) : AccessEvent
}

fun AccessSnapshot.next(event: AccessEvent): AccessSnapshot = when (event) {
    is AccessEvent.Probed -> when {
        !event.installed -> copy(shizuku = ShizukuState.MISSING, notice = "شيزوكو مش متسطّب على الجهاز.")
        event.granted -> copy(shizuku = ShizukuState.GRANTED, notice = "نوفا متوصلة بشيزوكو.")
        event.running -> copy(shizuku = ShizukuState.NEEDS_GRANT, notice = "خدمة شيزوكو شغالة، وناقص موافقتك.")
        else -> copy(shizuku = ShizukuState.STOPPED, notice = "شيزوكو متسطّب، بس الخدمة مش شغالة.")
    }

    AccessEvent.AskGrant -> when (shizuku) {
        ShizukuState.GRANTED -> copy(notice = "الصلاحية موجودة أصلًا.")
        ShizukuState.MISSING -> copy(notice = "سطّب شيزوكو الأول، وبعدها ارجع هنا.")
        else -> copy(shizuku = ShizukuState.ASKING, notice = "بنستنى موافقتك في نافذة أندرويد.")
    }

    AccessEvent.GrantLanded -> copy(shizuku = ShizukuState.GRANTED, notice = "تم. نوفا متوصلة بشيزوكو.")
    AccessEvent.GrantRefused -> copy(
        shizuku = ShizukuState.DENIED,
        notice = "رفضت الصلاحية. تقدر ترجعها من «إعادة إعداد».",
    )

    AccessEvent.AskCancelled -> copy(
        shizuku = if (shizuku == ShizukuState.ASKING) ShizukuState.NEEDS_GRANT else shizuku,
        notice = "اتلغى الطلب، ومن غير ما نسأل تاني لحد ما تقول.",
    )

    AccessEvent.PairingOpened -> copy(notice = "افتح شيزوكو، اقترن من «التصحيح اللاسلكي»، وبعدها ارجع هنا.")
    AccessEvent.Reset -> copy(shizuku = ShizukuState.CHECKING, notice = "بنبدأ من الأول.")
    AccessEvent.Reconnect -> copy(shizuku = ShizukuState.CHECKING, notice = "بنحاول نتصل تاني.")

    is AccessEvent.MicLanded -> when {
        event.granted -> copy(mic = MicState.GRANTED, notice = "المايك مسموح، وهيتطلب وقت الاستخدام بس.")
        event.permanent -> copy(mic = MicState.BLOCKED, notice = "المايك مرفوض نهائيًا. افتح إعدادات التطبيق.")
        else -> copy(mic = MicState.DENIED, notice = "المايك مرفوض. تقدر تجرّب تاني.")
    }

    is AccessEvent.MicRecorded -> copy(
        mic = MicState.GRANTED,
        micSeconds = event.seconds,
        notice = "المايك سجّل ${event.seconds} ثانية.",
    )

    is AccessEvent.MicStopped -> copy(micSeconds = null, notice = event.reason)
}
