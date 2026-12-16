package com.nova.ui.access

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The permissions page is only as honest as these transitions. Every option Fa asked for -
 * reject, cancel, set up again, reconnect - has a case here, plus the two the phone sends by itself:
 * the grant landing and the microphone answer.
 */
class AccessModelTest {

    private fun state(snapshot: AccessSnapshot) = snapshot.shizuku
    private fun mic(snapshot: AccessSnapshot) = snapshot.mic

    @Test
    fun aPhoneWithoutShizukuSaysSo() {
        val s = AccessSnapshot().next(AccessEvent.Probed(installed = false, running = false, granted = false))
        assertEquals(ShizukuState.MISSING, state(s))
        assertEquals("شيزوكو مش متسطّب على الجهاز.", s.notice)
    }

    @Test
    fun installedButStoppedIsNotGranted() {
        val s = AccessSnapshot().next(AccessEvent.Probed(installed = true, running = false, granted = false))
        assertEquals(ShizukuState.STOPPED, state(s))
    }

    @Test
    fun aRunningServiceStillNeedsTheGrant() {
        val s = AccessSnapshot().next(AccessEvent.Probed(installed = true, running = true, granted = false))
        assertEquals(ShizukuState.NEEDS_GRANT, state(s))
    }

    @Test
    fun aGrantedServiceIsGranted() {
        val s = AccessSnapshot().next(AccessEvent.Probed(installed = true, running = true, granted = true))
        assertEquals(ShizukuState.GRANTED, state(s))
    }

    @Test
    fun askingWaitsAndTheGrantLands() {
        val asking = AccessSnapshot().next(AccessEvent.Probed(true, true, false)).next(AccessEvent.AskGrant)
        assertEquals(ShizukuState.ASKING, state(asking))
        val landed = asking.next(AccessEvent.GrantLanded)
        assertEquals(ShizukuState.GRANTED, state(landed))
        assertEquals("تم. نوفا متوصلة بشيزوكو.", landed.notice)
    }

    @Test
    fun askingOnAGrantedServiceDoesNotOpenADialog() {
        val s = AccessSnapshot(shizuku = ShizukuState.GRANTED)
            .next(AccessEvent.Probed(true, true, true))
            .next(AccessEvent.AskGrant)
        assertEquals(ShizukuState.GRANTED, state(s))
        assertEquals("الصلاحية موجودة أصلًا.", s.notice)
    }

    @Test
    fun askingWithoutShizukuDoesNotPretendToAsk() {
        val s = AccessSnapshot(shizuku = ShizukuState.MISSING).next(AccessEvent.AskGrant)
        assertEquals(ShizukuState.MISSING, state(s))
        assertEquals("سطّب شيزوكو الأول، وبعدها ارجع هنا.", s.notice)
    }

    @Test
    fun rejectingStopsTheQuestion() {
        val s = AccessSnapshot().next(AccessEvent.Probed(true, true, false)).next(AccessEvent.GrantRefused)
        assertEquals(ShizukuState.DENIED, state(s))
        assertEquals("رفضت الصلاحية. تقدر ترجعها من «إعادة إعداد».", s.notice)
    }

    @Test
    fun cancellingGoesBackToWaitingForTheGrant() {
        val asking = AccessSnapshot().next(AccessEvent.Probed(true, true, false)).next(AccessEvent.AskGrant)
        val cancelled = asking.next(AccessEvent.AskCancelled)
        assertEquals(ShizukuState.NEEDS_GRANT, state(cancelled))
        assertEquals("اتلغى الطلب، ومن غير ما نسأل تاني لحد ما تقول.", cancelled.notice)
    }

    @Test
    fun settingUpAgainStartsFromTheBeginning() {
        val s = AccessSnapshot(shizuku = ShizukuState.DENIED).next(AccessEvent.Reset)
        assertEquals(ShizukuState.CHECKING, state(s))
        assertEquals("بنبدأ من الأول.", s.notice)
    }

    @Test
    fun reconnectingChecksTheServiceAgain() {
        val s = AccessSnapshot(shizuku = ShizukuState.GRANTED).next(AccessEvent.Reconnect)
        assertEquals(ShizukuState.CHECKING, state(s))
        assertEquals("بنحاول نتصل تاني.", s.notice)
    }

    @Test
    fun pairingHandsOverToShizukuAndSaysSo() {
        val s = AccessSnapshot().next(AccessEvent.Probed(true, false, false)).next(AccessEvent.PairingOpened)
        assertEquals(ShizukuState.STOPPED, state(s))
        assertEquals("افتح شيزوكو، اقترن من «التصحيح اللاسلكي»، وبعدها ارجع هنا.", s.notice)
    }

    @Test
    fun theMicrophoneIsAskedForOnlyWhenUsed() {
        val fresh = AccessSnapshot().next(AccessEvent.Probed(true, true, true))
        assertEquals(MicState.NOT_ASKED, mic(fresh))
        assertEquals(MicState.GRANTED, mic(fresh.next(AccessEvent.MicLanded(granted = true, permanent = false))))
        assertEquals(MicState.DENIED, mic(fresh.next(AccessEvent.MicLanded(granted = false, permanent = false))))
        assertEquals(MicState.BLOCKED, mic(fresh.next(AccessEvent.MicLanded(granted = false, permanent = true))))
    }

    @Test
    fun aFinishedRecordingIsTheMicrophoneWorking() {
        val s = AccessSnapshot(mic = MicState.GRANTED).next(AccessEvent.MicRecorded(2))
        assertEquals(2, s.micSeconds ?: -1)
        assertEquals("المايك سجّل 2 ثانية.", s.notice)
    }

    @Test
    fun aFailedRecordingClearsTheClaimAndKeepsTheReason() {
        val s = AccessSnapshot(mic = MicState.GRANTED, micSeconds = 2).next(AccessEvent.MicStopped("التسجيل فشل: IllegalStateException"))
        assertNull(s.micSeconds)
        assertEquals("التسجيل فشل: IllegalStateException", s.notice)
    }
}
