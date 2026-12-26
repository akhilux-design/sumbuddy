package com.expenses.app.ui.screens.home

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.nov
import com.expenses.app.data.settings.SettingsRepository
import com.expenses.app.data.settings.TrackingMode
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.groups.ME_USER
import com.expenses.app.groups.auth.AuthState
import com.expenses.app.notify.PaymentApps
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.app.ui.screens.paynotif.PayNotifStatus
import com.expenses.parser.Direction
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Home with payment notifications (1.0.0 part A, S8; design/spec/README.md A 11, A 17, H 233): the payment card names the
 * app it was read from, manual mode shows a waiting payment while the feature is on, Ignore works there too, and the
 * note's second row follows the feature, read again each time Home is shown.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class HomePaymentNotificationsTest {
    private val env = GroupsTestEnv()
    private val folder: File = Files.createTempDirectory("home-paynotif").toFile()
    private val viewModels = ClearedViewModels()
    private val gmail = PaymentApps.of(PaymentApps.GMAIL)!!

    /** One thread, as a phone's Main is: the test's own, so a tap's change is on the page before the next line reads it. */
    private val main = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(main)

    @After fun tearDown() {
        viewModels.clear(main.scheduler)
        Dispatchers.resetMain()
        env.close()
        folder.deleteRecursively()
    }

    /** Does [event], and lets Main show what it changed before the next. */
    private fun HomeViewModel.does(event: HomeEvent) {
        onEvent(event)
        main.scheduler.runCurrent()
    }

    private suspend fun TestScope.settings(mode: TrackingMode): SettingsRepository = SettingsRepository(
        PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "settings.preferences_pb") },
    ).apply {
        setTrackingMode(mode)
        completeOnboarding()
    }

    private fun TestScope.viewModel(
        settings: SettingsRepository,
        notifications: (Flow<Unit>) -> Flow<PaymentNotificationsNote> = { flowOf(PaymentNotificationsNote.Off) },
    ): HomeViewModel {
        val vm = viewModels.keep {
            HomeViewModel(
                env.expenses, settings, env.clock, env.groups, MutableStateFlow(AuthState.SignedIn(ME_USER, "Arjun")),
                MutableStateFlow(true), env.family, MutableStateFlow(HomeView.Me),
                paymentNotifications = notifications,
            )
        }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    /** A payment read from [app]'s notification, waiting: no SMS behind it and no text kept. */
    private suspend fun fromNotification(amountMinor: Long, payee: String, app: String = PaymentApps.GMAIL, day: Int = 16): Long =
        env.expenses.insert(
            Expense(
                amountMinor = amountMinor,
                direction = Direction.DEBIT,
                counterparty = payee,
                category = Category.FOOD,
                occurredAt = nov(day, 9, 12),
                source = ExpenseSource.SMS,
                status = ExpenseStatus.DETECTED,
                paidWith = PaidWith.UPI,
                smsSender = app,
                smsReceivedAt = nov(day, 9, 12),
                notificationApp = app,
            ),
        )

    private suspend fun HomeViewModel.manual(check: (HomeContent.Manual) -> Boolean): HomeContent.Manual =
        state.first { (it?.content as? HomeContent.Manual)?.let(check) == true }!!.content as HomeContent.Manual

    /** A 17: in manual mode the oldest waiting payment shows only while payment notifications are on. */
    @Test fun manualModeShowsAWaitingPaymentWhilePaymentNotificationsAreOn() = runTest {
        val settings = settings(TrackingMode.MANUAL)
        val swiggy = fromNotification(18_000, "Swiggy", day = 15)
        fromNotification(6_000, "Chai Point")
        val vm = viewModel(settings)
        assertNull(vm.manual { true }.detected)

        settings.setPaymentNotificationsOn(true, nov(14))

        val detected = vm.manual { it.detected != null }.detected!!
        assertEquals(swiggy, detected.id)
        assertEquals(gmail, detected.app)
        // "Review all 2" as on the tracking card (02-everyday/33).
        assertEquals(1, detected.othersWaiting)

        settings.setPaymentNotificationsOn(false, nov(16))
        vm.manual { it.detected == null }
    }

    /** Ignore on A 17's card: "Payment ignored" with Undo, as in tracking mode, and the payment is ignored. */
    @Test fun ignoreInManualModeShowsTheBar() = runTest {
        val settings = settings(TrackingMode.MANUAL)
        settings.setPaymentNotificationsOn(true, nov(14))
        val swiggy = fromNotification(18_000, "Swiggy")
        val vm = viewModel(settings)
        vm.manual { it.detected?.id == swiggy }

        vm.does(HomeEvent.IgnoreDetectedPayment(swiggy))

        val shown = vm.state.first { it?.ignored != null }!!
        assertEquals(swiggy, shown.ignored!!.paymentId)
        assertNull((shown.content as HomeContent.Manual).detected)
        env.expenses.observe(swiggy).first { it?.expense?.status == ExpenseStatus.IGNORED }
    }

    /** A 11: a notification's payment names its app; an SMS's names none. */
    @Test fun thePaymentCardNamesTheAppItWasReadFrom() = runTest {
        val settings = settings(TrackingMode.SMS)
        val swiggy = fromNotification(18_000, "Swiggy", day = 15)
        val vm = viewModel(settings)
        val tracking = vm.state.first { (it?.content as? HomeContent.Tracking)?.detected?.id == swiggy }!!.content as HomeContent.Tracking
        assertEquals(gmail, tracking.detected!!.app)

        env.expenses.ignoreWaiting(listOf(swiggy))
        env.smsPayment(45_000, "Uber")
        val sms = vm.state.first { (it?.content as? HomeContent.Tracking)?.detected?.merchant == "Uber" }!!.content as HomeContent.Tracking
        assertNull(sms.detected!!.app)
    }

    /** The note's second row is read again each time Home is shown: access or the apps may have changed meanwhile. */
    @Test fun theNoteIsReadAgainWhenHomeIsShownAgain() = runTest {
        val settings = settings(TrackingMode.SMS)
        var apps = 5
        val vm = viewModel(settings) { checks -> checks.map { PaymentNotificationsNote.On(apps) } }
        assertEquals(PaymentNotificationsNote.On(5), vm.state.first { it?.note != null }!!.note!!.notifications)

        apps = 3
        vm.onResumed()

        assertEquals(PaymentNotificationsNote.On(3), vm.state.first { it?.note?.notifications == PaymentNotificationsNote.On(3) }!!.note!!.notifications)
    }

    /** The note's tick only while apps are read; off, no app read or access gone offer "Try payment notifications". */
    @Test fun theNoteFollowsTheStatus() {
        assertEquals(PaymentNotificationsNote.On(5), PaymentNotificationsNote.of(PayNotifStatus.On(5)))
        assertEquals(PaymentNotificationsNote.Off, PaymentNotificationsNote.of(PayNotifStatus.Off))
        assertEquals(PaymentNotificationsNote.Off, PaymentNotificationsNote.of(PayNotifStatus.NeedsAccess))
        assertEquals(PaymentNotificationsNote.Off, PaymentNotificationsNote.of(PayNotifStatus.NoAppsFound))
        assertEquals(PaymentNotificationsNote.Off, PaymentNotificationsNote.of(PayNotifStatus.AllAppsOff))
    }
}
