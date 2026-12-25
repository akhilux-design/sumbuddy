package com.expenses.app.ui.screens.paynotif

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.model.ReadOutcome
import com.expenses.app.data.settings.SettingsRepository
import com.expenses.app.notify.PaymentApp
import com.expenses.app.notify.PaymentApps
import com.expenses.app.ui.nav.PayNotif
import com.expenses.app.ui.nav.PayNotifIntro
import com.expenses.app.ui.screens.family.ClearedViewModels
import java.io.File
import java.nio.file.Files
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Payment notifications' screens (1.0.0, part A; build/keep/v1.0.0/spec.md b6): the apps found and their switches, the
 * counts, which tip, the main switch, the access checks on coming back, and every row of b6's table.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PayNotifViewModelTest {
    private val folder: File = Files.createTempDirectory("paynotif").toFile()
    private val viewModels = ClearedViewModels()
    private val zone = ZoneId.of("Asia/Kolkata")
    private val now = Instant.parse("2026-11-16T04:00:00Z")
    private val clock = Clock.fixed(now, zone)
    private val counts = MutableStateFlow<Map<ReadOutcome, Int>>(emptyMap())
    private var found: List<PaymentApp> = apps(PaymentApps.GMAIL, GPAY, PHONEPE, PAYTM, ICICI)
    private var access = true
    private var restricted = false
    private var rebinds = 0

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        folder.deleteRecursively()
    }

    private fun TestScope.settings(): SettingsRepository = SettingsRepository(
        PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "settings.preferences_pb") },
    )

    private fun TestScope.settingsScreen(settings: SettingsRepository): PayNotifViewModel {
        val vm = viewModels.keep {
            PayNotifViewModel(settings, counts, clock, foundApps = { found }, hasAccess = { access }, rebind = { rebinds++ })
        }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private fun TestScope.intro(settings: SettingsRepository, at: Clock = clock, saved: SavedStateHandle = SavedStateHandle()): PayNotifIntroViewModel {
        val vm = viewModels.keep {
            PayNotifIntroViewModel(settings, at, hasAccess = { access }, restricted = { restricted }, rebind = { rebinds++ }, savedState = saved)
        }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun PayNotifViewModel.shown(predicate: (PayNotifUiState) -> Boolean = { true }): PayNotifUiState =
        state.first { it != null && predicate(it) }!!

    @Test fun theFoundAppsAreListedInOrderAllOnAndTheOthersAreNamedAfter() = runTest {
        val settings = settings().apply { setPaymentNotificationsOn(true, Instant.parse("2026-11-12T05:00:00Z")) }

        val state = settingsScreen(settings).shown { it.on }

        assertEquals(listOf(PaymentApps.GMAIL, GPAY, PHONEPE, PAYTM, ICICI), state.apps.map { it.app.packageName })
        assertTrue(state.apps.all { it.on })
        assertEquals(LocalDate.of(2026, 11, 12), state.since)
        assertEquals(LocalDate.of(2026, 11, 16), state.today)
        assertEquals(
            listOf(PaymentApps.OUTLOOK, "in.org.npci.upiapp", "in.amazon.mShop.android.shopping", "com.dreamplug.androidapp",
                "com.snapwork.hdfc", "com.sbi.lotusintouch", "com.msf.kbank.mobile", "com.axis.mobile"),
            state.notFound.map { it.packageName },
        )
        assertTrue(state.showsAlsoReads)
        assertEquals(EmailTip.Gmail, state.tip)
    }

    @Test fun anAppsSwitchIsKept() = runTest {
        val settings = settings().apply { setPaymentNotificationsOn(true, now) }
        val vm = settingsScreen(settings)

        vm.onEvent(PayNotifEvent.SetAppOn(GPAY, on = false))

        assertFalse(vm.shown { s -> s.apps.any { !it.on } }.apps.single { it.app.packageName == GPAY }.on)
        assertEquals(setOf(GPAY), settings.settings.first().paymentNotificationsAppsOff)
        vm.onEvent(PayNotifEvent.SetAppOn(GPAY, on = true))
        assertTrue(vm.shown { s -> s.apps.all { it.on } }.apps.all { it.on })
        // Back on reads from now: what it posted while off is never read (spec.md edge case 11, W3 deep review).
        assertEquals(mapOf(GPAY to now), settings.settings.first().paymentNotificationsAppsOnSince)
    }

    @Test fun theMainSwitchOnReadsFromNowAndAsksForTheListenerOffKeepsTheDay() = runTest {
        val settings = settings()
        val vm = settingsScreen(settings)
        assertFalse(vm.shown().on)

        vm.onEvent(PayNotifEvent.SetOn(true))
        assertTrue(vm.shown { it.on }.on)
        assertEquals(now, settings.settings.first().paymentNotificationsSince)
        assertEquals(1, rebinds)

        vm.onEvent(PayNotifEvent.SetOn(false))
        assertFalse(vm.shown { !it.on }.on)
        assertEquals(1, rebinds)
    }

    @Test fun theCountsByOutcome() = runTest {
        val vm = settingsScreen(settings())
        assertTrue(vm.shown().counts.nothing)

        // Three known alerts and two that only ask: five payments found.
        counts.value = mapOf(ReadOutcome.PAYMENT to 3, ReadOutcome.PAYMENT_UNSURE to 2, ReadOutcome.DUPLICATE to 3, ReadOutcome.UNREADABLE to 2, ReadOutcome.SKIPPED to 40)

        assertEquals(PayNotifCounts(found = 5, already = 3, unreadable = 2), vm.shown { !it.counts.nothing }.counts)
    }

    @Test fun theOutlookTipShowsOnlyWithoutGmailOn() = runTest {
        val settings = settings()
        found = apps(PaymentApps.OUTLOOK, GPAY)
        assertEquals(EmailTip.Outlook, settingsScreen(settings).shown().tip)

        found = apps(PaymentApps.GMAIL, PaymentApps.OUTLOOK)
        settings.setPaymentNotificationAppOff(PaymentApps.GMAIL, off = true, now = now)
        assertEquals(EmailTip.Outlook, settingsScreen(settings).shown { it.apps.any { !it.on } }.tip)

        settings.setPaymentNotificationAppOff(PaymentApps.OUTLOOK, off = true, now = now)
        assertNull(settingsScreen(settings).shown { s -> s.apps.none { it.on } }.tip)

        found = apps(GPAY)
        assertNull(settingsScreen(settings).shown().tip)
    }

    @Test fun withNoListedAppTheBlockShowsAndNothingElseIsNamed() = runTest {
        found = emptyList()

        val state = settingsScreen(settings()).shown()

        assertTrue(state.apps.isEmpty())
        assertFalse(state.showsAlsoReads)
        assertNull(state.tip)
    }

    @Test fun anAppInstalledMeanwhileShowsWhenTheScreenIsShownAgain() = runTest {
        found = apps(GPAY)
        val vm = settingsScreen(settings())
        assertEquals(1, vm.shown().apps.size)

        found = apps(GPAY, PHONEPE)
        vm.onResumed()

        assertEquals(listOf(GPAY, PHONEPE), vm.shown { it.apps.size == 2 }.apps.map { it.app.packageName })
    }

    @Test fun withoutAccessTheSettingsScreenGivesWayToTheIntro() = runTest {
        val vm = settingsScreen(settings())
        access = false

        vm.onResumed()

        assertEquals(PayNotifEffect.AccessGone, vm.effect.first())
    }

    @Test fun theIntroSaysFromOrSinceJanuaryByIndiasDate() = runTest {
        val settings = settings()
        assertFalse(intro(settings).state.first { it != null }!!.sinceJanuary)

        // 31 Dec 2026 19:00 in UTC is already 1 Jan 2027 in India.
        val newYear = Clock.fixed(Instant.parse("2026-12-31T19:00:00Z"), ZoneId.of("UTC"))
        assertTrue(intro(settings, newYear).state.first { it != null }!!.sinceJanuary)
    }

    @Test fun theIntroWarnsOnlyWhenTheFeatureIsOnWithoutAccess() = runTest {
        val settings = settings()
        access = false
        assertFalse(intro(settings).state.first { it != null }!!.accessOff)

        settings.setPaymentNotificationsOn(true, now)
        assertTrue(intro(settings).state.first { it?.accessOff == true }!!.accessOff)
    }

    @Test fun backFromAndroidWithAccessTurnsTheFeatureOn() = runTest {
        val settings = settings()
        access = false
        val vm = intro(settings)

        vm.onAllow()
        access = true
        vm.onResumed()

        assertEquals(PayNotifIntroEffect.AccessOn, vm.effect.first())
        val stored = settings.settings.first()
        assertTrue(stored.paymentNotificationsOn)
        assertEquals(now, stored.paymentNotificationsSince)
        assertEquals(1, rebinds)
    }

    @Test fun backWithoutAccessOnALockedInstallShowsTheHelpOtherwiseNothing() = runTest {
        val settings = settings()
        access = false
        val vm = intro(settings)

        vm.onAllow()
        vm.onResumed()
        assertFalse(settings.settings.first().paymentNotificationsOn)

        restricted = true
        vm.onAllow()
        vm.onResumed()
        assertEquals(PayNotifIntroEffect.Restricted, vm.effect.first())
        assertEquals(0, rebinds)
    }

    @Test fun beingShownWithoutAskingAndroidChangesNothing() = runTest {
        val settings = settings()
        val vm = intro(settings)

        // Access is given, but the person has not tapped "Allow notification access" here.
        vm.onResumed()

        assertFalse(settings.settings.first().paymentNotificationsOn)
        assertEquals(0, rebinds)
    }

    @Test fun theYouRowsStatusFollowsTheTable() {
        val five = apps(PaymentApps.GMAIL, GPAY, PHONEPE, PAYTM, ICICI)
        assertEquals(PayNotifStatus.Off, payNotifStatus(on = false, hasAccess = true, found = five, appsOff = emptySet()))
        assertEquals(PayNotifStatus.Off, payNotifStatus(on = false, hasAccess = false, found = five, appsOff = emptySet()))
        assertEquals(PayNotifStatus.On(5), payNotifStatus(on = true, hasAccess = true, found = five, appsOff = emptySet()))
        assertEquals(PayNotifStatus.On(4), payNotifStatus(on = true, hasAccess = true, found = five, appsOff = setOf(GPAY, "com.whatsapp")))
        assertEquals(PayNotifStatus.NoAppsFound, payNotifStatus(on = true, hasAccess = true, found = emptyList(), appsOff = emptySet()))
        assertEquals(PayNotifStatus.AllAppsOff, payNotifStatus(on = true, hasAccess = true, found = apps(GPAY), appsOff = setOf(GPAY)))
        assertEquals(PayNotifStatus.NeedsAccess, payNotifStatus(on = true, hasAccess = false, found = five, appsOff = emptySet()))
    }

    @Test fun theRowOpensTheSettingsWithAccessAndTheIntroWithout() {
        assertEquals(PayNotif, payNotifRoute(hasAccess = true))
        assertEquals(PayNotifIntro, payNotifRoute(hasAccess = false))
    }

    private fun apps(vararg packages: String): List<PaymentApp> = PaymentApps.ALL.filter { it.packageName in packages }

    private companion object {
        const val GPAY = "com.google.android.apps.nbu.paisa.user"
        const val PHONEPE = "com.phonepe.app"
        const val PAYTM = "net.one97.paytm"
        const val ICICI = "com.csam.icici.bank.imobile"
    }
}
