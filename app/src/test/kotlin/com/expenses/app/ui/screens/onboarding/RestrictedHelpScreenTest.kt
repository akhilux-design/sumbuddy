package com.expenses.app.ui.screens.onboarding

import android.content.Intent
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * "One more step" (design/spec/README.md C 50 to C 56; spec b8): the words of each kind, the main button of each step,
 * the warning of C 52, the picture the screen reader skips, and the notification-access help part A will open.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
class RestrictedHelpScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val calls = mutableListOf<String>()
    private var step by mutableStateOf(RestrictedHelpStep.Steps)

    private fun show(kind: RestrictedHelpKind) {
        compose.setContent {
            AppTheme(dark = true, reducedMotion = true) {
                RestrictedHelpScreen(
                    kind = kind,
                    step = step,
                    onOpenAppInfo = { calls += "app info" },
                    onAllow = { calls += "allow" },
                    onNotNow = { calls += "not now" },
                    onBack = { calls += "back" },
                )
            }
        }
    }

    /** A button whose only words are [label]: not the first step, which starts with the same words. */
    private fun button(label: String) = compose.onNode(
        SemanticsMatcher("only the words '$label'") { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.map { it.text } == listOf(label)
        } and hasClickAction(),
    )

    private fun texts(text: String) = compose.onAllNodesWithText(text, useUnmergedTree = true)

    private fun shows(vararg texts: String) = texts.forEach { texts(it).onFirst().assertExists() }

    private fun hides(vararg texts: String) = texts.forEach { texts(it).assertCountEquals(0) }

    private val warning = "SMS access is still off. In App info, check Allow restricted settings. If Android asked " +
        "and you chose Don't allow, tap Permissions, then SMS, then Allow."

    private val smsBody = "Android locks SMS access for apps installed from a downloaded file, until you unlock it " +
        "once. That is what Android's message meant."

    /** C 50: no top bar, the SMS words and steps, "Open App info" and "Not now, I'll type them in". */
    @Test fun c50SaysWhatToDoForSms() {
        show(RestrictedHelpKind.SmsOnboarding)
        shows(
            "One more step for SMS",
            "Android locks SMS access for apps installed from a downloaded file, until you unlock it once. That is " +
                "what Android's message meant.",
            "Open App info",
            "Tap the button below. It opens SumBuddy's page in Settings.",
            "Tap the three dots at the top right, then Allow restricted settings",
            "Android may ask for your PIN or fingerprint.",
            "Come back and tap Allow SMS access",
            "This time Android asks as usual. Choose Allow.",
        )
        hides("SMS auto-tracking", warning)
        texts("Open App info").assertCountEquals(2) // the first step's title and the main button
        compose.onNodeWithContentDescription("Back").assertDoesNotExist()

        button("Open App info").performClick()
        button("Not now, I'll type them in").performClick()
        assertEquals(listOf("app info", "not now"), calls)
    }

    /** The first step opens App info too, and the picture beside the tile is not read out: the steps say the same. */
    @Test fun theFirstStepOpensAppInfoAndThePictureIsSkipped() {
        show(RestrictedHelpKind.SmsOnboarding)
        val firstStep = "Tap the button below. It opens SumBuddy's page in Settings."
        compose.onNode(hasText(firstStep, substring = true) and hasClickAction()).performClick()
        assertEquals(listOf("app info"), calls)
        // "App info" alone is only in the picture.
        compose.onNodeWithText("App info").assertDoesNotExist()
        compose.onNodeWithText("Allow restricted settings").assertDoesNotExist()
    }

    /** C 51 and C 52: back from App info the main button asks again; after a second no, the warning and App info. */
    @Test fun theMainButtonFollowsTheStep() {
        show(RestrictedHelpKind.SmsOnboarding)
        step = RestrictedHelpStep.BackFromAppInfo
        button("Allow SMS access").performClick()
        hides(warning)
        shows(smsBody)

        step = RestrictedHelpStep.StillOff
        shows(warning)
        // C 52: the warning takes the paragraph's place, and all three steps show.
        hides(smsBody)
        shows("Open App info", "Tap the three dots at the top right, then Allow restricted settings", "Come back and tap Allow SMS access")
        button("Open App info").performClick()
        assertEquals(listOf("allow", "app info"), calls)

        step = RestrictedHelpStep.BackFromAppInfo
        shows(smsBody)
    }

    /** C 52 on a phone screen: the third step's last line ends above the warning, nothing under it. */
    @Test fun c52ShowsTheThirdStepWholeAboveTheWarning() {
        step = RestrictedHelpStep.StillOff
        show(RestrictedHelpKind.SmsOnboarding)
        val lastLine = compose.onNodeWithText("This time Android asks as usual. Choose Allow.", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val warningTop = compose.onNodeWithText(warning, useUnmergedTree = true).getUnclippedBoundsInRoot().top
        assertTrue("step 3 ends at ${lastLine.bottom}, the warning starts at $warningTop", lastLine.bottom <= warningTop)
    }

    /** C 53: under the top bar "SMS auto-tracking", the same words; "Not now" and Back. */
    @Test fun c53HasTheTopBarAndNotNow() {
        show(RestrictedHelpKind.SmsLater)
        shows("SMS auto-tracking", "One more step for SMS", "Come back and tap Allow SMS access")
        hides("Not now, I'll type them in")
        button("Not now").performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        assertEquals(listOf("not now", "back"), calls)
    }

    /** C 55 and C 56: the notification-access words; back from App info, "Allow notification access". */
    @Test fun c55SaysWhatToDoForNotificationAccess() {
        show(RestrictedHelpKind.NotificationAccess)
        shows(
            "Payment notifications",
            "One more step for notification access",
            "Android locks notification access for apps installed from a downloaded file, until you unlock it once.",
            "Tap the button below.",
            "Tap the three dots at the top right, then Allow restricted settings",
            "Not there? Go back to Notification access, tap SumBuddy once, then try again.",
            "Come back and tap Allow notification access",
            "Then turn SumBuddy on.",
        )
        button("Open App info").assertExists()
        step = RestrictedHelpStep.BackFromAppInfo
        button("Allow notification access").performClick()
        assertEquals(listOf("allow"), calls)
    }

    /**
     * The piece part A opens: Open App info starts App info; back from there it offers Android's page again; back from
     * Android's page without access it shows the steps; with access on it goes on once.
     */
    @Test fun theNotificationAccessHelpFollowsTheTrips() {
        var access = false
        var opened = 0
        var on = 0
        compose.setContent {
            AppTheme(dark = true, reducedMotion = true) {
                NotificationAccessRestrictedHelp(
                    hasAccess = { access },
                    openAccessPage = { opened++ },
                    onAccessOn = { on++ },
                    onNotNow = { calls += "not now" },
                    onBack = { calls += "back" },
                )
            }
        }
        button("Open App info").performClick()
        val started: Intent = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, started.action)
        assertEquals("package:${compose.activity.packageName}", started.dataString)

        comeBack()
        button("Allow notification access").performClick()
        assertEquals(1, opened)

        comeBack()
        button("Open App info").assertExists()

        access = true
        comeBack()
        comeBack()
        assertEquals(1, on)
    }

    /** The app goes to the background and is shown again, as after a page outside it. */
    private fun comeBack() {
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
    }
}
