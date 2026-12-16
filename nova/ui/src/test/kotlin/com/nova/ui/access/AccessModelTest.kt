package com.nova.ui.access

import com.nova.ui.screens.NovaDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
        assertEquals(ShizukuState.GRANTED, state(asking.next(AccessEvent.GrantLanded)))
    }

    @Test
    fun askingOnAGrantedServiceChangesNothing() {
        val s = AccessSnapshot(shizuku = ShizukuState.GRANTED)
            .next(AccessEvent.Probed(true, true, true))
            .next(AccessEvent.AskGrant)
        assertEquals(ShizukuState.GRANTED, state(s))
    }

    @Test
    fun askingWithoutShizukuDoesNotPretendToAsk() {
        val s = AccessSnapshot(shizuku = ShizukuState.MISSING).next(AccessEvent.AskGrant)
        assertEquals(ShizukuState.MISSING, state(s))
    }

    @Test
    fun refusingTheAndroidDialogIsRecorded() {
        val s = AccessSnapshot().next(AccessEvent.Probed(true, true, false)).next(AccessEvent.GrantRefused)
        assertEquals(ShizukuState.DENIED, state(s))
    }

    @Test
    fun cancellingGoesBackToWaitingForTheGrant() {
        val asking = AccessSnapshot().next(AccessEvent.Probed(true, true, false)).next(AccessEvent.AskGrant)
        assertEquals(ShizukuState.NEEDS_GRANT, state(asking.next(AccessEvent.AskCancelled)))
    }

    @Test
    fun settingUpAgainStartsFromTheBeginning() {
        assertEquals(ShizukuState.CHECKING, state(AccessSnapshot(shizuku = ShizukuState.DENIED).next(AccessEvent.Reset)))
    }

    @Test
    fun reconnectingChecksTheServiceAgain() {
        assertEquals(ShizukuState.CHECKING, state(AccessSnapshot(shizuku = ShizukuState.GRANTED).next(AccessEvent.Reconnect)))
    }

    @Test
    fun openingShizukuHandsOverWithoutClaimingAPairingHappened() {
        val s = AccessSnapshot().next(AccessEvent.Probed(true, false, false)).next(AccessEvent.ManagerOpened)
        assertEquals(ShizukuState.STOPPED, state(s))
        assertFalse(s.entered)
    }

    /**
     * The microphone card reads the phone, not this app's own history: a grant that happened in the
     * system dialog or in Settings shows as granted, a revoked one stops showing as granted, and a
     * permission nobody has asked for is not turned into a refusal.
     */
    @Test
    fun theMicrophoneIsReadFromThePhoneAndNotFromThisAppsOwnRequest() {
        val grantedElsewhere = AccessSnapshot(mic = MicState.NOT_ASKED)
            .next(AccessEvent.MicObserved(granted = true, permanent = false))
        assertEquals(MicState.GRANTED, mic(grantedElsewhere))

        val revoked = AccessSnapshot(mic = MicState.GRANTED, micSeconds = 2)
            .next(AccessEvent.MicObserved(granted = false, permanent = false))
        assertEquals(MicState.DENIED, mic(revoked))
        assertNull(revoked.micSeconds)

        val neverAsked = AccessSnapshot(mic = MicState.NOT_ASKED)
            .next(AccessEvent.MicObserved(granted = false, permanent = true))
        assertEquals("إذن ما اتطلبش مش رفض", MicState.NOT_ASKED, mic(neverAsked))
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
        assertNull(s.micFailure)
    }

    @Test
    fun aFailedRecordingClearsTheClaimAndKeepsTheReason() {
        val s = AccessSnapshot(mic = MicState.GRANTED, micSeconds = 2)
            .next(AccessEvent.MicStopped(MicFailure.UNKNOWN))
        assertNull(s.micSeconds)
        assertEquals(MicFailure.UNKNOWN, s.micFailure)
    }

    /** The page talks to a person: no class name, no English machine words, just what happened. */
    @Test
    fun aRecordingFailureNeverShowsTheMachineNameToThePerson() {
        val s = AccessSnapshot(mic = MicState.GRANTED, micSeconds = 2)
            .next(AccessEvent.MicStopped(MicFailure.UNKNOWN))
        val shown = s.micFailure?.text ?: ""
        assertTrue("مفيش رسالة", shown.isNotBlank())
        assertTrue("الرسالة فيها حروف لاتينية: $shown", shown.none { it in 'A'..'Z' || it in 'a'..'z' })
        assertTrue("الرسالة مش عربية: $shown", shown.any { it in '\u0600'..'\u06FF' })
        assertTrue("الرسالة مش بتقول إيه اللي حصل: $shown", shown.contains("التسجيل"))
        MicFailure.values().forEach { failure ->
            assertTrue(
                "الرسالة فيها حروف لاتينية: ${failure.text}",
                failure.text.none { it in 'A'..'Z' || it in 'a'..'z' },
            )
        }
    }

    /**
     * Fa's proof, in code: saying "مش عايز" opens the app with no Shizuku and no microphone, and
     * the shell it opens still has the chat and the settings. Nothing about either permission can
     * keep the app shut.
     */
    @Test
    fun sayingNoEntersTheAppWithoutShizukuAndWithoutTheMicrophone() {
        val refused = AccessSnapshot(
            shizuku = ShizukuState.MISSING,
            mic = MicState.BLOCKED,
        ).next(AccessEvent.Skip)

        assertTrue(refused.entered)
        assertFalse(refused.showsPermissions(decided = false))
        assertEquals(ShizukuState.MISSING, state(refused))
        assertEquals(MicState.BLOCKED, mic(refused))

        val destinations = NovaDestination.entries.map { it.label }
        assertTrue("الشات", "الشات" in destinations)
        assertTrue("الإعدادات", "الإعدادات" in destinations)
    }

    @Test
    fun aRefusedMicrophoneNeverClosesTheApp() {
        val afterMic = AccessSnapshot(shizuku = ShizukuState.GRANTED, entered = true)
            .next(AccessEvent.MicLanded(granted = false, permanent = true))
        assertTrue(afterMic.entered)
        assertFalse(afterMic.showsPermissions(decided = true))
        assertEquals(MicState.BLOCKED, mic(afterMic))
        assertEquals(ShizukuState.GRANTED, state(afterMic))
    }
}
