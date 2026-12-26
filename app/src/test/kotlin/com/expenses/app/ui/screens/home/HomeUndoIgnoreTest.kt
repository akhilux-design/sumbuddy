package com.expenses.app.ui.screens.home

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.settings.SettingsRepository
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.groups.ME_USER
import com.expenses.app.groups.auth.AuthState
import com.expenses.app.ui.format.PayeeWording
import com.expenses.app.ui.nav.AppLink
import com.expenses.app.ui.nav.LinkCurrency
import com.expenses.app.ui.screens.family.ClearedViewModels
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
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
 * Undo after Ignore on Home (v0.3.3 70, 71; flow lane 10): "Payment ignored" with Undo in the card's place, the next
 * payment under it, the time limit (none with TalkBack), and Undo bringing back only the last one ignored.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class HomeUndoIgnoreTest {
    private val env = GroupsTestEnv()
    private val folder: File = Files.createTempDirectory("home-undo").toFile()
    private val viewModels = ClearedViewModels()

    /** The waits the bar's time limit asked for, and the gate that ends them. */
    private val slept = CopyOnWriteArrayList<Long>()
    private val timeUp = Channel<Unit>(Channel.UNLIMITED)

    /** Every state Home showed, in order. */
    private val seen = CopyOnWriteArrayList<HomeUiState>()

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

    private fun TestScope.settings() = SettingsRepository(
        PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "settings.preferences_pb") },
    )

    private fun TestScope.viewModel(
        timeout: Long? = 6_000,
        settings: SettingsRepository = settings(),
        homeView: MutableStateFlow<HomeView> = MutableStateFlow(HomeView.Me),
    ): HomeViewModel {
        val vm = viewModels.keep {
            HomeViewModel(
                env.expenses, settings, env.clock, env.groups, MutableStateFlow(AuthState.SignedIn(ME_USER, "Arjun")),
                MutableStateFlow(true), env.family, homeView,
                undoTimeout = { timeout },
                sleep = { millis ->
                    slept += millis
                    timeUp.receive()
                },
            )
        }
        backgroundScope.launch { vm.state.collect { shown -> shown?.let(seen::add) } }
        return vm
    }

    private suspend fun HomeViewModel.shown(predicate: (HomeUiState) -> Boolean): HomeUiState =
        state.first { it != null && predicate(it) }!!

    private val HomeUiState.card: DetectedPayment? get() = (content as? HomeContent.Tracking)?.detected

    private suspend fun status(id: Long): ExpenseStatus? = env.expenses.get(id)?.status

    private suspend fun waitForStatus(id: Long, status: ExpenseStatus) {
        env.expenses.observe(id).first { it?.expense?.status == status }
    }

    /**
     * Waits until Home read its waiting list after everything written so far: a payment that comes and is ignored
     * elsewhere takes the card and leaves it. A person taps Undo long after that read; a test can be faster, and Undo on
     * a list from before the ignore lets the bar go to a card that the older read then takes away again.
     */
    private suspend fun HomeViewModel.listReadAgain() {
        val passing = env.smsPayment(31_200, "Blinkit")
        shown { it.card?.id == passing }
        env.expenses.ignoreWaiting(listOf(passing))
        shown { it.card == null }
    }

    /** The bar and the card never name the same payment at once. */
    private fun assertNeverBoth() {
        seen.forEach { state -> assertFalse("bar and card at once: $state", state.ignored != null && state.ignored?.paymentId == state.card?.id) }
    }

    @Test fun ignoreShowsTheBarInTheCardsPlaceAndIgnoresThePayment() = runTest {
        val swiggy = env.smsPayment(45_000, "Swiggy")
        val vm = viewModel()
        vm.shown { it.card?.id == swiggy }

        vm.does(HomeEvent.IgnoreDetectedPayment(swiggy))

        val shown = vm.shown { it.ignored != null }
        assertEquals(IgnoredPayment(paymentId = swiggy, merchant = "Swiggy", payeeWording = PayeeWording.AT, amountMinor = 45_000), shown.ignored)
        assertNull(shown.card)
        waitForStatus(swiggy, ExpenseStatus.IGNORED)
        assertEquals(listOf(6_000L), slept.toList())
        assertNeverBoth()
    }

    @Test fun undoPutsThePaymentBackOnTheCardStillWaitingWithoutItsSmsText() = runTest {
        val swiggy = env.smsPayment(45_000, "Swiggy")
        val vm = viewModel()
        vm.shown { it.card?.id == swiggy }
        vm.does(HomeEvent.IgnoreDetectedPayment(swiggy))
        vm.shown { it.ignored != null }
        waitForStatus(swiggy, ExpenseStatus.IGNORED)
        vm.listReadAgain()
        val beforeUndo = seen.size

        vm.does(HomeEvent.UndoIgnore(swiggy))

        val back = vm.shown { it.card?.id == swiggy && it.ignored == null }
        assertEquals(0, back.card?.othersWaiting)
        assertEquals(ExpenseStatus.DETECTED, status(swiggy))
        // Ignore dropped the SMS text, and Undo does not bring it back (docs/architecture.md).
        assertNull(env.expenses.get(swiggy)?.originalMessage)
        // From the tap on, Home shows the bar or the card: never neither, never both.
        seen.drop(beforeUndo).forEach { state -> assertTrue("neither bar nor card: $state", state.ignored?.paymentId == swiggy || state.card?.id == swiggy) }
        assertNeverBoth()
    }

    @Test fun theBarGoesWhenItsTimeIsUpAndThePaymentStaysIgnored() = runTest {
        val swiggy = env.smsPayment(45_000, "Swiggy")
        val vm = viewModel()
        vm.shown { it.card?.id == swiggy }
        vm.does(HomeEvent.IgnoreDetectedPayment(swiggy))
        vm.shown { it.ignored != null }
        // The bar's time is seconds, long after the ignore is written and Home's waiting list read again; time-up sent
        // sooner finds the list still holding the payment. A payment that comes in after the write takes the card only
        // from a list read after it, so its card shows that read happened.
        waitForStatus(swiggy, ExpenseStatus.IGNORED)
        val blinkit = env.smsPayment(31_200, "Blinkit")
        vm.shown { it.card?.id == blinkit }

        timeUp.send(Unit)

        val after = vm.shown { it.ignored == null }
        assertEquals(blinkit, after.card?.id)
        // Undo can no longer be reached; a late one does nothing.
        vm.does(HomeEvent.UndoIgnore(swiggy))
        assertEquals(ExpenseStatus.IGNORED, status(swiggy))
    }

    @Test fun withTalkBackOnTheBarHasNoTimeLimitAndGoesWhenHomeIsLeft() = runTest {
        val swiggy = env.smsPayment(45_000, "Swiggy")
        val vm = viewModel(timeout = null)
        vm.shown { it.card?.id == swiggy }
        vm.does(HomeEvent.IgnoreDetectedPayment(swiggy))
        vm.shown { it.ignored != null }
        waitForStatus(swiggy, ExpenseStatus.IGNORED)
        assertTrue(slept.isEmpty())

        vm.onHomeLeft()

        vm.shown { it.ignored == null }
        assertEquals(ExpenseStatus.IGNORED, status(swiggy))
    }

    @Test fun withMoreWaitingTheNextTakesTheCardAndUndoBringsBackOnlyTheLastOneIgnored() = runTest {
        val swiggy = env.smsPayment(45_000, "Swiggy")
        val blinkit = env.smsPayment(31_200, "Blinkit")
        val uber = env.smsPayment(18_600, "Uber")
        val vm = viewModel()
        assertEquals(2, vm.shown { it.card?.id == swiggy }.card?.othersWaiting)

        vm.does(HomeEvent.IgnoreDetectedPayment(swiggy))
        // 71: the bar above the next payment, which now has one more after it.
        val next = vm.shown { it.ignored?.paymentId == swiggy && it.card?.id == blinkit }
        assertEquals(1, next.card?.othersWaiting)
        delay(A_LOOK)

        vm.does(HomeEvent.IgnoreDetectedPayment(blinkit))
        // The bar names the one ignored last.
        val last = vm.shown { it.ignored?.paymentId == blinkit && it.card?.id == uber }
        assertEquals("Blinkit", last.ignored?.merchant)
        assertEquals(0, last.card?.othersWaiting)
        waitForStatus(blinkit, ExpenseStatus.IGNORED)

        vm.does(HomeEvent.UndoIgnore(blinkit))

        val back = vm.shown { it.card?.id == blinkit && it.ignored == null }
        assertEquals(1, back.card?.othersWaiting)
        assertEquals(ExpenseStatus.IGNORED, status(swiggy))
        assertEquals(ExpenseStatus.DETECTED, status(blinkit))
        assertEquals(ExpenseStatus.DETECTED, status(uber))
        assertNeverBoth()
    }

    /**
     * With the bar there already, the next card's Ignore is where the finger is: the second tap of a double tap ignored a
     * payment nobody read, and the bar then named that one, so the payment before it had no Undo.
     */
    @Test fun aDoubleTapOnIgnoreIgnoresOnePayment() = runTest {
        val swiggy = env.smsPayment(45_000, "Swiggy")
        val blinkit = env.smsPayment(31_200, "Blinkit")
        val uber = env.smsPayment(18_600, "Uber")
        val vm = viewModel()
        vm.shown { it.card?.id == swiggy }
        vm.does(HomeEvent.IgnoreDetectedPayment(swiggy))
        waitForStatus(swiggy, ExpenseStatus.IGNORED)
        // Counted only once Home read its list after the write, as it has long before a person taps again.
        val zepto = env.smsPayment(9_900, "Zepto")
        vm.shown { it.card?.id == blinkit && it.card?.othersWaiting == 2 }
        delay(A_LOOK)

        vm.does(HomeEvent.IgnoreDetectedPayment(blinkit))
        main.scheduler.advanceTimeBy(A_DOUBLE_TAP)
        assertEquals("the next card is there", uber, vm.state.value?.card?.id)
        vm.does(HomeEvent.IgnoreDetectedPayment(uber))
        assertEquals("and stays", uber, vm.state.value?.card?.id)
        assertEquals("the bar still offers the one ignored", blinkit, vm.state.value?.ignored?.paymentId)
        waitForStatus(blinkit, ExpenseStatus.IGNORED)
        env.smsPayment(12_000, "Dunzo")
        vm.shown { it.card?.id == uber && it.card?.othersWaiting == 2 }

        // Once the card has been there for a moment, Ignore takes it.
        delay(A_LOOK)
        vm.does(HomeEvent.IgnoreDetectedPayment(uber))
        waitForStatus(uber, ExpenseStatus.IGNORED)
        vm.shown { it.ignored?.paymentId == uber && it.card?.id == zepto }
    }

    @Test fun aSecondUndoTapDoesNothingMore() = runTest {
        val swiggy = env.smsPayment(45_000, "Swiggy")
        val blinkit = env.smsPayment(31_200, "Blinkit")
        val vm = viewModel()
        vm.shown { it.card?.id == swiggy }
        vm.does(HomeEvent.IgnoreDetectedPayment(swiggy))
        vm.shown { it.ignored?.paymentId == swiggy && it.card?.id == blinkit }
        waitForStatus(swiggy, ExpenseStatus.IGNORED)

        vm.does(HomeEvent.UndoIgnore(swiggy))
        vm.does(HomeEvent.UndoIgnore(swiggy))

        val back = vm.shown { it.card?.id == swiggy && it.ignored == null }
        assertEquals(1, back.card?.othersWaiting)
        assertEquals(ExpenseStatus.DETECTED, status(blinkit))
    }

    /**
     * W14, CL-15: dollars open, Netflix ignored on Home, then "Meera joined Home" tapped in the notification shade: Home is
     * never left, the link opens rupees and the Family side. Back on Me the bar still offers Undo; Undo makes Netflix wait
     * again, in dollars, so no card of it comes on the rupee Home: the bar goes, and the line says one waits in dollars.
     * Before, it waited for that card, with an Undo that did nothing, until Home was left.
     */
    @Test fun afterALinkOpenedAnotherCurrencyUndoStillTakesTheBarAway() = runTest {
        env.seedFamily()
        val swiggy = env.smsPayment(45_000, "Swiggy")
        val netflix = env.expenses.insert(env.expenses.get(env.smsPayment(1_299, "Netflix"))!!.copy(id = 0, currency = "USD", smsId = 9_001))
        val settings = settings()
        settings.setCurrencies(setOf("USD"))
        settings.setCurrentCurrency("USD")
        val homeView = MutableStateFlow(HomeView.Me)
        val vm = viewModel(settings = settings, homeView = homeView)
        vm.shown { it.card?.id == netflix }
        vm.does(HomeEvent.IgnoreDetectedPayment(netflix))
        vm.shown { it.ignored?.paymentId == netflix }
        waitForStatus(netflix, ExpenseStatus.IGNORED)

        // The app's link: its currency first, then Home on the Family side.
        val links = LinkCurrency(settings.openCurrency, { settings.setCurrentCurrency(it) }, { env.expenses.get(it)?.currency })
        assertTrue(links.switchFor(AppLink.Family))
        homeView.value = HomeView.Family
        vm.shown { it.view == HomeView.Family && it.currency == Expense.INR }
        vm.does(HomeEvent.ViewChanged(HomeView.Me))
        val bar = vm.shown { it.view == HomeView.Me && it.ignored != null && it.card?.id == swiggy }
        assertEquals(netflix to "USD", bar.ignored?.paymentId to bar.ignored?.currency)
        assertNull(bar.waitingElsewhere)

        vm.does(HomeEvent.UndoIgnore(netflix))
        waitForStatus(netflix, ExpenseStatus.DETECTED)

        // In real time: the test's own runs ahead while the database is read.
        val after = withContext(Dispatchers.Default) {
            withTimeoutOrNull(10_000) { vm.shown { it.ignored == null && it.waitingElsewhere != null } }
        }
        assertEquals("the bar goes", WaitingElsewhere(1, "USD"), after?.waitingElsewhere)
        assertEquals(swiggy, after?.card?.id)
    }

    private companion object {
        /** From one tap of a double tap to the other, and long enough to read the next card. */
        const val A_DOUBLE_TAP = 200L
        const val A_LOOK = 1_000L
    }
}
