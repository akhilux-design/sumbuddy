package com.expenses.app.ui.screens.onboarding

import androidx.compose.runtime.mutableStateOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Restricted settings (build/keep/v1.0.0/spec.md b8): which installs Android locks, the answer to an ask for SMS
 * access on each kind of install, and the steps of the help as the person goes to App info and back.
 */
class RestrictedSettingsTest {
    private val unspecified = 0 // PackageInstaller.PACKAGE_SOURCE_UNSPECIFIED
    private val other = 1 // PACKAGE_SOURCE_OTHER: adb
    private val store = 2 // PACKAGE_SOURCE_STORE: a store, Obtainium
    private val localFile = 3 // PACKAGE_SOURCE_LOCAL_FILE: the Files app
    private val downloadedFile = 4 // PACKAGE_SOURCE_DOWNLOADED_FILE: a browser download

    @Test fun notificationAccessIsLockedFromAndroid13ForAnInstallFromAFile() {
        for (source in listOf(localFile, downloadedFile)) {
            assertFalse(restrictedByAndroid(32, source, Guarded.NOTIFICATION_ACCESS))
            assertTrue(restrictedByAndroid(33, source, Guarded.NOTIFICATION_ACCESS))
            assertTrue(restrictedByAndroid(36, source, Guarded.NOTIFICATION_ACCESS))
        }
    }

    @Test fun smsAccessIsLockedFromAndroid15ForAnInstallFromAFile() {
        for (source in listOf(localFile, downloadedFile)) {
            assertFalse(restrictedByAndroid(33, source, Guarded.SMS))
            assertFalse(restrictedByAndroid(34, source, Guarded.SMS))
            assertTrue(restrictedByAndroid(35, source, Guarded.SMS))
            assertTrue(restrictedByAndroid(36, source, Guarded.SMS))
        }
    }

    @Test fun anyOtherInstallIsNeverLocked() {
        for (what in Guarded.entries) {
            for (source in listOf(null, unspecified, other, store)) {
                for (sdk in listOf(26, 33, 35, 36)) {
                    assertFalse("$what $source $sdk", restrictedByAndroid(sdk, source, what))
                }
            }
        }
    }

    // ---- The answer to one ask for SMS access (b8) ----

    private fun answer(
        granted: Boolean = false,
        explainedNow: Boolean = false,
        explainedBefore: Boolean = false,
        unanswered: Int = 0,
        askedBefore: Boolean = false,
        restricted: Boolean = false,
    ) = smsAnswer(granted, explainedNow, explainedBefore, unanswered, askedBefore, restricted)

    @Test fun allowedIsGrantedOnEveryInstall() {
        assertEquals(SmsAccessResult.Granted, answer(granted = true))
        assertEquals(SmsAccessResult.Granted, answer(granted = true, restricted = true))
    }

    @Test fun dontAllowOnTheRealDialogIsDeniedOnEveryInstall() {
        assertEquals(SmsAccessResult.Denied, answer(explainedNow = true))
        assertEquals(SmsAccessResult.Denied, answer(explainedNow = true, restricted = true))
    }

    /** Android 16 showed "App was denied access to SMS" and left the request unexplained (emulator, 21 Dec). */
    @Test fun aNoAndroidDoesNotExplainIsTheLockOnALockedInstall() {
        assertEquals(SmsAccessResult.Restricted, answer(restricted = true))
        assertEquals(SmsAccessResult.Restricted, answer(restricted = true, askedBefore = true))
        assertEquals(SmsAccessResult.Restricted, answer(restricted = true, explainedBefore = true))
        assertEquals(SmsAccessResult.Restricted, answer(restricted = true, unanswered = 1))
    }

    @Test fun otherInstallsAnswerAsBefore() {
        assertNull(answer())
        assertEquals(SmsAccessResult.Blocked, answer(explainedBefore = true))
        assertEquals(SmsAccessResult.Blocked, answer(unanswered = 1))
        assertEquals(SmsAccessResult.Blocked, answer(askedBefore = true))
    }

    private fun before(
        granted: Boolean = false,
        explainedBefore: Boolean = false,
        askedBefore: Boolean = false,
        restricted: Boolean = false,
    ) = smsAnswerBeforeAsking(granted, explainedBefore, askedBefore, restricted)

    @Test fun onlyAnUnlockedInstallSkipsTheDialogAfterDontAskAgain() {
        assertEquals(SmsAccessResult.Blocked, before(askedBefore = true))
        assertNull(before(askedBefore = true, restricted = true))
        assertNull(before(askedBefore = true, explainedBefore = true))
        assertNull(before())
        assertNull(before(granted = true, askedBefore = true))
    }

    // ---- The help's steps (C 50 to C 52, C 55, C 56) ----

    @Test fun backFromAppInfoAsksAgain() {
        for (step in RestrictedHelpStep.entries) {
            val after = RestrictedHelpFlow.afterReturn(step, RestrictedHelpAway.AppInfo)
            assertEquals(RestrictedHelpStep.BackFromAppInfo, after)
        }
    }

    @Test fun backFromTheAccessPageWithoutAccessShowsTheStepsAgain() {
        assertEquals(
            RestrictedHelpStep.Steps,
            RestrictedHelpFlow.afterReturn(RestrictedHelpStep.BackFromAppInfo, RestrictedHelpAway.AccessPage),
        )
    }

    @Test fun comingBackFromElsewhereChangesNothing() {
        for (step in RestrictedHelpStep.entries) assertEquals(step, RestrictedHelpFlow.afterReturn(step, null))
    }

    private fun help(): RestrictedHelpState =
        RestrictedHelpState(mutableStateOf(RestrictedHelpStep.Steps), mutableStateOf(null), mutableStateOf(false))

    @Test fun theStateFollowsTheTripsToAppInfoAndTheSecondNo() {
        val help = help()
        var on = 0
        help.shownAgain(hasAccess = false) { on++ }
        assertEquals(RestrictedHelpStep.Steps, help.step)

        help.leaveFor(RestrictedHelpAway.AppInfo)
        help.shownAgain(hasAccess = false) { on++ }
        assertEquals(RestrictedHelpStep.BackFromAppInfo, help.step)

        help.refused()
        assertEquals(RestrictedHelpStep.StillOff, help.step)
        // The resume after Android's dialog is not a return from App info.
        help.shownAgain(hasAccess = false) { on++ }
        assertEquals(RestrictedHelpStep.StillOff, help.step)

        help.leaveFor(RestrictedHelpAway.AppInfo)
        help.shownAgain(hasAccess = false) { on++ }
        assertEquals(RestrictedHelpStep.BackFromAppInfo, help.step)
        assertEquals(0, on)
    }

    @Test fun accessOnGoesOnOnceWhetherTheAnswerOrTheResumeComesFirst() {
        val help = help()
        var on = 0
        help.accessOn { on++ }
        help.shownAgain(hasAccess = true) { on++ }
        help.accessOn { on++ }
        assertEquals(1, on)

        val other = help()
        other.leaveFor(RestrictedHelpAway.AppInfo)
        other.shownAgain(hasAccess = true) { on++ }
        other.accessOn { on++ }
        assertEquals(2, on)
    }
}
