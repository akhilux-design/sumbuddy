package com.expenses.app.ui.screens.home

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.settings.SettingsRepository
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.groups.ME_USER
import com.expenses.app.groups.auth.AuthState
import com.expenses.app.ui.format.PayeeWording
import com.expenses.app.ui.screens.family.ClearedViewModels
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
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

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        env.close()
        folder.deleteRecursively()
    }

    private fun TestScope.viewModel(timeout: Long? = 6_000): HomeViewModel {
        val settings = SettingsRepository(
            PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "settings.preferences_pb") },
        )
        val vm = viewModels.keep {
            HomeViewModel(
                env.expenses, settings, env.clock, env.groups, MutableStateFlow(AuthState.SignedIn(ME_USER, "Arjun")),
                MutableStateFlow(true), env.family,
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

    /** The bar and the card never name the same payment at once. */
    private fun assertNeverBoth() {
        seen.forEach { state -> assertFalse("bar and card at once: $state", state.ignored != null && state.ignored?.paymentId == state.card?.id) }
    }

    @Test fun ignoreShowsTheBarInTheCardsPlaceAndIgnoresThePayment() = runTest {
        val swiggy = env.smsPayment(45_000, "Swiggy")
        val vm = viewModel()
        vm.shown { it.card?.id == swiggy }

        vm.onEvent(HomeEvent.IgnoreDetectedPayment(swiggy))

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
        vm.onEvent(HomeEvent.IgnoreDetectedPayment(swiggy))
        vm.shown { it.ignored != null }
        waitForStatus(swiggy, ExpenseStatus.IGNORED)
        val beforeUndo = seen.size

        vm.onEvent(HomeEvent.UndoIgnore(swiggy))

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
        vm.onEvent(HomeEvent.IgnoreDetectedPayment(swiggy))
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
        vm.onEvent(HomeEvent.UndoIgnore(swiggy))
        assertEquals(ExpenseStatus.IGNORED, status(swiggy))
    }

    @Test fun withTalkBackOnTheBarHasNoTimeLimitAndGoesWhenHomeIsLeft() = runTest {
        val swiggy = env.smsPayment(45_000, "Swiggy")
        val vm = viewModel(timeout = null)
        vm.shown { it.card?.id == swiggy }
        vm.onEvent(HomeEvent.IgnoreDetectedPayment(swiggy))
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

        vm.onEvent(HomeEvent.IgnoreDetectedPayment(swiggy))
        // 71: the bar above the next payment, which now has one more after it.
        val next = vm.shown { it.ignored?.paymentId == swiggy && it.card?.id == blinkit }
        assertEquals(1, next.card?.othersWaiting)

        vm.onEvent(HomeEvent.IgnoreDetectedPayment(blinkit))
        // The bar names the one ignored last.
        val last = vm.shown { it.ignored?.paymentId == blinkit && it.card?.id == uber }
        assertEquals("Blinkit", last.ignored?.merchant)
        assertEquals(0, last.card?.othersWaiting)
        waitForStatus(blinkit, ExpenseStatus.IGNORED)

        vm.onEvent(HomeEvent.UndoIgnore(blinkit))

        val back = vm.shown { it.card?.id == blinkit && it.ignored == null }
        assertEquals(1, back.card?.othersWaiting)
        assertEquals(ExpenseStatus.IGNORED, status(swiggy))
        assertEquals(ExpenseStatus.DETECTED, status(blinkit))
        assertEquals(ExpenseStatus.DETECTED, status(uber))
        assertNeverBoth()
    }

    @Test fun aSecondUndoTapDoesNothingMore() = runTest {
        val swiggy = env.smsPayment(45_000, "Swiggy")
        val blinkit = env.smsPayment(31_200, "Blinkit")
        val vm = viewModel()
        vm.shown { it.card?.id == swiggy }
        vm.onEvent(HomeEvent.IgnoreDetectedPayment(swiggy))
        vm.shown { it.ignored?.paymentId == swiggy && it.card?.id == blinkit }
        waitForStatus(swiggy, ExpenseStatus.IGNORED)

        vm.onEvent(HomeEvent.UndoIgnore(swiggy))
        vm.onEvent(HomeEvent.UndoIgnore(swiggy))

        val back = vm.shown { it.card?.id == swiggy && it.ignored == null }
        assertEquals(1, back.card?.othersWaiting)
        assertEquals(ExpenseStatus.DETECTED, status(blinkit))
    }
}
