package com.expenses.app.ui.screens.you

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.expenses.app.data.repository.TestClock
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.data.settings.SettingsRepository
import com.expenses.app.groups.ME_USER
import com.expenses.app.groups.auth.AuthState
import com.expenses.app.notify.PaymentApp
import com.expenses.app.notify.PaymentApps
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.app.ui.screens.paynotif.PayNotifStatus
import com.expenses.app.ui.screens.paynotif.observePayNotifStatus
import com.expenses.app.ui.theme.AppTheme
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * You's Payment notifications row under TRACKING (1.0.0 part A, S8; build/keep/v1.0.0/spec.md b6; design/spec/v1.0.0
 * A 00, A 01, A 19): its four states and their words, read again each time You is shown, and the tap that opens it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class YouPaymentNotificationsTest {
    private val test = TestDatabase()
    private val folder: File = Files.createTempDirectory("you-paynotif").toFile()
    private val viewModels = ClearedViewModels()

    private val gmail: PaymentApp = PaymentApps.of(PaymentApps.GMAIL)!!
    private val googlePay: PaymentApp = PaymentApps.of("com.google.android.apps.nbu.paisa.user")!!

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        test.close()
        folder.deleteRecursively()
    }

    /**
     * spec.md b6: Off; On with how many found apps are read; no app found; every app off; access taken away. Android's
     * access and the apps on the phone are read again when You is shown again ([YouViewModel.onResumed]).
     */
    @Test fun theRowFollowsTheFeatureAccessAndApps() = runTest {
        val settings = SettingsRepository(PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "settings.preferences_pb") })
        var access = true
        var found = listOf(gmail, googlePay)
        val vm = viewModels.keep {
            YouViewModel(
                settings, test.accounts, test.readSms, TestClock, MutableStateFlow(AuthState.SignedIn(ME_USER, "Arjun")),
                paymentNotifications = { checks ->
                    observePayNotifStatus(settings.settings, checks, hasAccess = { access }, foundApps = { found })
                },
            )
        }
        backgroundScope.launch { vm.state.collect {} }
        suspend fun shows(status: PayNotifStatus) {
            vm.state.filterNotNull().first { it.paymentNotifications == status }
        }

        shows(PayNotifStatus.Off)
        settings.setPaymentNotificationsOn(true, nov(12))
        shows(PayNotifStatus.On(2))
        settings.setPaymentNotificationAppOff(PaymentApps.GMAIL, off = true, now = nov(13))
        shows(PayNotifStatus.On(1))
        settings.setPaymentNotificationAppOff(googlePay.packageName, off = true, now = nov(13))
        shows(PayNotifStatus.AllAppsOff)

        // Both apps uninstalled while the person was away: seen when You is shown again.
        found = emptyList()
        vm.onResumed()
        shows(PayNotifStatus.NoAppsFound)

        // Access taken away in Android meanwhile.
        access = false
        vm.onResumed()
        shows(PayNotifStatus.NeedsAccess)

        settings.setPaymentNotificationsOn(false, nov(14))
        shows(PayNotifStatus.Off)
    }

}

/** The row's words in each state (A 00, A 01, A 19, and the two not drawn), and its tap. */
@RunWith(RobolectricTestRunner::class)
class YouPaymentNotificationsRowTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<YouEvent>()

    private fun show(status: PayNotifStatus) {
        compose.setContent {
            AppTheme(dark = false) {
                YouScreen(state = YouSamples.default.copy(paymentNotifications = status), onEvent = { events += it })
            }
        }
    }

    private fun rowSays(subtitle: String) {
        compose.onNode(hasText("Payment notifications") and hasText(subtitle) and hasClickAction())
            .performScrollTo()
            .assertHasClickAction()
            .performClick()
        assertEquals(listOf<YouEvent>(YouEvent.OpenPaymentNotifications), events)
    }

    @Test fun offTheRowSaysOffAndOpens() {
        show(PayNotifStatus.Off)
        rowSays("Off")
    }

    @Test fun onTheRowCountsTheAppsRead() {
        show(PayNotifStatus.On(5))
        rowSays("On · 5 apps")
    }

    @Test fun onWithOneApp() {
        show(PayNotifStatus.On(1))
        rowSays("On · 1 app")
    }

    @Test fun onWithNoAppFound() {
        show(PayNotifStatus.NoAppsFound)
        rowSays("On · no apps found")
    }

    @Test fun onWithEveryAppOff() {
        show(PayNotifStatus.AllAppsOff)
        rowSays("On · all apps off")
    }

    /** A 19: the words say it, with the alert icon before them; the row still opens. */
    @Test fun accessTakenAwayTheRowSaysSo() {
        show(PayNotifStatus.NeedsAccess)
        compose.onNodeWithText("Needs access in Android", useUnmergedTree = true).assertExists()
        rowSays("Needs access in Android")
    }
}
