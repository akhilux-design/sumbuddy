package com.expenses.app.ui.screens.home

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.expenses.app.data.model.Expense
import com.expenses.app.data.repository.TestZone
import com.expenses.app.data.settings.SettingsRepository
import com.expenses.app.data.settings.TrackingMode
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.groups.ME_USER
import com.expenses.app.groups.auth.AuthState
import com.expenses.app.quickadd.TileAnswer
import com.expenses.app.ui.screens.family.ClearedViewModels
import java.io.File
import java.nio.file.Files
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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
 * Home's note about the banks' SMS for small payments (build/keep/v1.0.0/spec.md b9; design/spec/v1.0.0 D 70 to D 80):
 * who sees it and when, its words by date and mode, its rows, the sheet, and "Got it".
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class HomeNoteTest {
    private val folder: File = Files.createTempDirectory("home-note").toFile()
    private val viewModels = ClearedViewModels()
    private val envs = mutableListOf<GroupsTestEnv>()
    private val homeView = MutableStateFlow(HomeView.Me)

    /** One thread, as a phone's Main is: the test's own, so a tap's change is on the page before the next line reads it. */
    private val main = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(main)

    @After fun tearDown() {
        viewModels.clear(main.scheduler)
        Dispatchers.resetMain()
        envs.forEach { it.close() }
        folder.deleteRecursively()
    }

    /** Does [event], and lets Main show what it changed before the next. */
    private fun HomeViewModel.does(event: HomeEvent) {
        onEvent(event)
        main.scheduler.runCurrent()
    }

    private fun env(clock: Clock? = null): GroupsTestEnv =
        (if (clock == null) GroupsTestEnv() else GroupsTestEnv(clock)).also { envs += it }

    private suspend fun TestScope.settings(
        onboarded: Boolean = true,
        mode: TrackingMode = TrackingMode.SMS,
    ): SettingsRepository = SettingsRepository(
        PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "settings.preferences_pb") },
    ).apply {
        setTrackingMode(mode)
        if (onboarded) completeOnboarding()
    }

    private fun TestScope.viewModel(
        settings: SettingsRepository,
        env: GroupsTestEnv = env(),
        notifications: Flow<PaymentNotificationsNote> = flowOf(PaymentNotificationsNote.Off),
        whatsNew: suspend () -> WhatsNew? = { null },
    ): HomeViewModel {
        val vm = viewModels.keep {
            HomeViewModel(
                env.expenses, settings, env.clock, env.groups, MutableStateFlow(AuthState.SignedIn(ME_USER, "Arjun")),
                MutableStateFlow(true), env.family, homeView,
                whatsNew = whatsNew,
                paymentNotifications = { notifications },
            )
        }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun HomeViewModel.shown(predicate: (HomeUiState) -> Boolean = { true }): HomeUiState =
        state.first { it != null && predicate(it) }!!

    private suspend fun HomeViewModel.note(predicate: (SmsCutNote) -> Boolean = { true }): SmsCutNote =
        shown { it.note?.let(predicate) == true }.note!!

    @Test fun afterOnboardingTheNoteShowsInSmsModeBeforeJanuary() = runTest {
        val vm = viewModel(settings())

        assertEquals(
            SmsCutNote(NoteDate.FromJanuary, manual = false, tileAdded = false, notifications = PaymentNotificationsNote.Off),
            vm.note(),
        )
    }

    @Test fun beforeOnboardingThereIsNoNote() = runTest {
        val vm = viewModel(settings(onboarded = false))

        assertNull(vm.shown().note)
    }

    @Test fun anUpdateShowsTheNoteUnderWhatsNew() = runTest {
        val vm = viewModel(settings(), whatsNew = { WhatsNew040 })

        val shown = vm.shown { it.whatsNew != null && it.note != null }

        assertEquals(WhatsNew040, shown.whatsNew?.whatsNew)
        assertEquals(NoteDate.FromJanuary, shown.note?.date)
    }

    @Test fun theBannerOpensTheSheetAndClosingKeepsTheBanner() = runTest {
        val vm = viewModel(settings())
        vm.note()

        vm.does(HomeEvent.OpenNote)
        assertEquals(NoteSheet.Note, vm.note { it.sheet != null }.sheet)

        vm.does(HomeEvent.CloseNote)
        assertNull(vm.note { it.sheet == null }.sheet)
    }

    @Test fun gotItEndsTheNoteForGoodEvenAfterARestart() = runTest {
        val settings = settings()
        val vm = viewModel(settings)
        vm.note()
        vm.does(HomeEvent.OpenNote)

        vm.does(HomeEvent.NoteGotIt)

        assertNull(vm.shown { it.note == null }.note)
        assertTrue(settings.settings.first { it.smsCutNoteDismissed }.smsCutNoteDismissed)
        // A new Home, as after the app restarts, reads the kept flag.
        assertNull(viewModel(settings).shown().note)
    }

    @Test fun theWordsChangeAtMidnightOnTheFirstOfJanuaryInIndia() = runTest {
        val lastMinute = Clock.fixed(Instant.parse("2026-12-31T18:29:00Z"), TestZone)
        val newYear = Clock.fixed(Instant.parse("2026-12-31T18:30:00Z"), TestZone)
        val settings = settings()

        assertEquals(NoteDate.FromJanuary, viewModel(settings, env(lastMinute)).note().date)
        assertEquals(NoteDate.SinceJanuary, viewModel(settings, env(newYear)).note().date)
    }

    @Test fun theDateIsReadInIndiaWhateverThePhonesZone() {
        // 20:00 on 31 Dec in London is 01:30 on 1 Jan in India.
        val london = Instant.parse("2026-12-31T20:00:00Z")
        assertEquals(NoteDate.SinceJanuary, noteDateAt(london))
        assertEquals(NoteDate.FromJanuary, noteDateAt(Instant.parse("2026-12-31T18:29:59Z")))
        assertEquals(NoteDate.SinceJanuary, noteDateAt(Instant.parse("2027-03-01T00:00:00Z")))
        assertEquals(LocalDate.of(2026, 12, 31), london.atZone(ZoneOffset.UTC).toLocalDate())
    }

    @Test fun inManualModeTheTipWaitsUntilGotIt() = runTest {
        val vm = viewModel(settings(mode = TrackingMode.MANUAL))

        val shown = vm.shown { it.note != null }
        assertTrue(shown.note!!.manual)
        assertFalse((shown.content as HomeContent.Manual).showTrackingTip)

        vm.does(HomeEvent.NoteGotIt)
        val after = vm.shown { it.note == null }
        assertTrue((after.content as HomeContent.Manual).showTrackingTip)
    }

    @Test fun theTileRowTurnsIntoItsTickOnceTheTileIsAdded() = runTest {
        val settings = settings()
        val vm = viewModel(settings)
        assertFalse(vm.note().tileAdded)

        settings.setQuickTileAdded(true)

        assertTrue(vm.note { it.tileAdded }.tileAdded)
    }

    @Test fun androidsAnswerAddedMarksTheTileAndOneAskAtATime() = runTest {
        val settings = settings()
        val vm = viewModel(settings)
        vm.note()

        // Not while the sheet is closed.
        assertFalse(vm.startTileRequest())
        vm.does(HomeEvent.OpenNote)
        vm.note { it.sheet != null }
        assertTrue(vm.startTileRequest())
        // A second tap while Android's dialog is up asks nothing.
        assertFalse(vm.startTileRequest())

        vm.onTileAnswer(TileAnswer.Added)

        assertTrue(vm.note { it.tileAdded }.tileAdded)
        assertTrue(settings.settings.first { it.quickTileAdded }.quickTileAdded)
        // The sheet stays open, and the next tap may ask again.
        assertEquals(NoteSheet.Note, vm.note().sheet)
        assertTrue(vm.startTileRequest())
    }

    @Test fun androidsAnswerNotAddedChangesNothing() = runTest {
        val settings = settings()
        val vm = viewModel(settings)
        vm.note()
        vm.does(HomeEvent.OpenNote)
        vm.note { it.sheet != null }
        vm.startTileRequest()

        vm.onTileAnswer(TileAnswer.NotAdded)

        assertFalse(vm.note().tileAdded)
        assertFalse(settings.settings.first().quickTileAdded)
        assertTrue(vm.startTileRequest())
    }

    @Test fun onAndroid12TheFirstRowOpensTheStepsAndDoneClosesThem() = runTest {
        val vm = viewModel(settings())
        vm.note()
        vm.does(HomeEvent.OpenNote)
        vm.note { it.sheet != null }

        vm.does(HomeEvent.NoteAddTile)
        assertEquals(NoteSheet.TileSteps, vm.note { it.sheet == NoteSheet.TileSteps }.sheet)

        vm.does(HomeEvent.CloseNote)
        assertNull(vm.note { it.sheet == null }.sheet)
    }

    /** Part A is in (S8): the second row offers payment notifications, and turns into its tick while apps are read. */
    @Test fun theNotificationsRowFollowsPaymentNotifications() = runTest {
        val state = MutableStateFlow<PaymentNotificationsNote>(PaymentNotificationsNote.Off)
        val vm = viewModel(settings(), notifications = state)

        assertEquals(PaymentNotificationsNote.Off, vm.note().notifications)
        state.value = PaymentNotificationsNote.On(apps = 5)
        assertEquals(PaymentNotificationsNote.On(5), vm.note { it.notifications is PaymentNotificationsNote.On }.notifications)
        state.value = PaymentNotificationsNote.Off
        assertEquals(PaymentNotificationsNote.Off, vm.note { it.notifications == PaymentNotificationsNote.Off }.notifications)
    }

    @Test fun tryingPaymentNotificationsClosesTheSheet() = runTest {
        val vm = viewModel(settings())
        vm.note()
        vm.does(HomeEvent.OpenNote)
        vm.note { it.sheet != null }

        vm.does(HomeEvent.TryPaymentNotifications)

        assertNull(vm.note { it.sheet == null }.sheet)
    }

    @Test fun theNoteIsOnTheFamilySideWithAndWithoutAFamily() = runTest {
        val env = env()
        val vm = viewModel(settings(), env)
        vm.note()

        vm.does(HomeEvent.ViewChanged(HomeView.Family))
        assertEquals(NoteDate.FromJanuary, vm.shown { it.view == HomeView.Family && it.note != null }.note?.date)

        env.seedFamily()
        val withFamily = vm.shown { it.content is HomeContent.FamilyMonth && it.note != null }
        assertEquals(NoteDate.FromJanuary, withFamily.note?.date)
    }

    /**
     * In both modes the note is on the Family side too (D 81), and in manual mode the tip waits for Got it there as on
     * Me (D 74).
     */
    @Test fun inManualModeTheNoteIsOnTheFamilySideAndTheTipWaits() = runTest {
        val vm = viewModel(settings(mode = TrackingMode.MANUAL))
        vm.note()

        vm.does(HomeEvent.ViewChanged(HomeView.Family))
        val family = vm.shown { it.view == HomeView.Family && it.note != null }
        assertTrue(family.note!!.manual)
        assertFalse((family.content as HomeContent.Manual).showTrackingTip)
    }

    /**
     * The note is about rupee payments: Home in another currency does not show it (plan-1.0.md 2.1, "Another
     * currency"); back in rupees it is there again, as it never had its Got it.
     */
    @Test fun inAnotherCurrencyTheNoteIsNotShown() = runTest {
        val settings = settings()
        val vm = viewModel(settings)
        vm.note()

        settings.setCurrencies(setOf("USD"))
        settings.setCurrentCurrency("USD")
        assertNull(vm.shown { it.currency == "USD" }.note)

        settings.setCurrentCurrency(Expense.INR)
        assertEquals(NoteDate.FromJanuary, vm.shown { it.currency == Expense.INR && it.note != null }.note?.date)
        assertFalse(settings.settings.first().smsCutNoteDismissed)
    }
}
