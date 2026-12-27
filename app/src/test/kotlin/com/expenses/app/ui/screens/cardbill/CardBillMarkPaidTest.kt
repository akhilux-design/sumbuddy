package com.expenses.app.ui.screens.cardbill

import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import com.expenses.app.cardbill.BillState
import com.expenses.app.cardbill.CardBillDetail
import com.expenses.app.cardbill.PaidHow
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Account
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.CardBill
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.ExpenseWithAccount
import com.expenses.app.groups.api.ApiResult
import com.expenses.app.groups.data.RemindResult
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.app.ui.theme.AppTheme
import com.expenses.parser.Direction
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Mark as paid on the Card bill view (v0.3.3 12 to 16; docs/card-bills.md D28): asked first, stored as today, "Not paid
 * yet" clears it, and the paid state says how the bill was closed, in words.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
class CardBillMarkPaidTest {
    @get:Rule
    val compose = createComposeRule()

    private val zone = ZoneId.of("Asia/Kolkata")
    private val now: Instant = LocalDateTime.of(2026, 11, 18, 12, 0).atZone(zone).toInstant()
    private val clock = Clock.fixed(now, zone)
    private val viewModels = ClearedViewModels()
    private val marks = CopyOnWriteArrayList<Pair<Long, LocalDate?>>()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
    }

    private val card = Account(id = 1, bank = "HDFC Bank", type = AccountType.CREDIT_CARD, last4 = "2217", displayName = "HDFC Millennia", firstSeenAt = now)
    private val bank = Account(id = 2, bank = "HDFC Bank", type = AccountType.BANK_ACCOUNT, last4 = "4521", firstSeenAt = now)
    private val bill = CardBill(
        id = 7, accountId = 1, bank = "HDFC Bank", cardLast4 = "2217", totalDueMinor = 2_430_000, minimumDueMinor = 121_500,
        dueDate = LocalDate.of(2026, 11, 21), receivedAt = now.minusSeconds(17 * 86_400L), smsId = 1,
    )
    private val payment = Expense(
        id = 23, amountMinor = 2_430_000, direction = Direction.DEBIT, counterparty = null, category = Category.CARD_BILL,
        occurredAt = now, source = ExpenseSource.SMS, status = ExpenseStatus.DETECTED, accountId = 2, paysCardLast4 = "2217",
    )

    private fun detail(paidOn: LocalDate? = null, how: PaidHow = PaidHow.ByCard, current: Boolean = true) = CardBillDetail(
        bill = bill, account = card, statementDate = LocalDate.of(2026, 11, 1), paidOn = paidOn, signedIn = true,
        friends = emptyList(), current = current, paidHow = how,
    )

    private val bills = MutableStateFlow<CardBillDetail?>(detail())

    private fun TestScope.viewModel(): CardBillViewModel {
        val vm = viewModels.keep {
            CardBillViewModel(
                billId = 7,
                remindOnOpen = false,
                detail = bills,
                remind = { _, ids -> ApiResult.Ok(RemindResult(ids, emptyMap()), 200) },
                online = MutableStateFlow(true),
                clock = clock,
                saved = SavedStateHandle(),
                ticks = flowOf(now),
                setMarkedPaid = { id, on -> marks += id to on },
            )
        }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun CardBillViewModel.shown(predicate: (CardBillUiState.Shown) -> Boolean = { true }): CardBillUiState.Shown =
        state.first { it is CardBillUiState.Shown && predicate(it) } as CardBillUiState.Shown

    @Test fun markAsPaidAsksFirstThenStoresToday() = runTest {
        val vm = viewModel()
        val open = vm.shown()
        assertTrue(open.canMarkPaid)
        assertFalse(open.canUnmark)
        assertNull(open.paidBy)

        vm.onEvent(CardBillEvent.MarkPaid)
        assertTrue(vm.shown().confirmingMarkPaid)
        vm.onEvent(CardBillEvent.DismissMarkPaid)
        assertFalse(vm.shown().confirmingMarkPaid)
        assertTrue(marks.isEmpty())

        vm.onEvent(CardBillEvent.MarkPaid)
        vm.onEvent(CardBillEvent.ConfirmMarkPaid)
        assertFalse(vm.shown().confirmingMarkPaid)
        assertEquals(listOf(7L to LocalDate.of(2026, 11, 18)), marks.toList())
    }

    @Test fun leavingRightAfterConfirmingStillStoresTheMark() = runTest {
        // The confirm haptic plays, then Back at once: the view's ViewModel is cleared while the write is still on its
        // way. The write runs in the app's scope, so it is not cut.
        val gate = CompletableDeferred<Unit>()
        val leaving = ClearedViewModels()
        val vm = leaving.keep {
            CardBillViewModel(
                billId = 7,
                remindOnOpen = false,
                detail = bills,
                remind = { _, ids -> ApiResult.Ok(RemindResult(ids, emptyMap()), 200) },
                online = MutableStateFlow(true),
                clock = clock,
                saved = SavedStateHandle(),
                ticks = flowOf(now),
                setMarkedPaid = { id, on ->
                    gate.await()
                    marks += id to on
                },
                writeScope = backgroundScope,
            )
        }
        backgroundScope.launch { vm.state.collect {} }
        vm.shown()

        vm.onEvent(CardBillEvent.MarkPaid)
        vm.onEvent(CardBillEvent.ConfirmMarkPaid)
        runCurrent()
        leaving.clear()
        gate.complete(Unit)
        runCurrent()

        assertEquals(listOf(7L to LocalDate.of(2026, 11, 18)), marks.toList())
    }

    @Test fun markedByYouOffersNotPaidYet() = runTest {
        val vm = viewModel()
        bills.value = detail(paidOn = LocalDate.of(2026, 11, 18), how = PaidHow.ByYou)
        val paid = vm.shown { it.status is BillState.Paid }
        assertEquals(CardBillPaidBy.You(LocalDate.of(2026, 11, 18)), paid.paidBy)
        assertFalse(paid.canMarkPaid)
        assertTrue(paid.canUnmark)

        vm.onEvent(CardBillEvent.NotPaidYet)
        assertEquals(listOf(7L to null), marks.toList())
    }

    @Test fun paidByAPaymentNamesItsAccountAndOffersNoUndo() = runTest {
        val vm = viewModel()
        bills.value = detail(paidOn = LocalDate.of(2026, 11, 18), how = PaidHow.ByPayments(listOf(ExpenseWithAccount(payment, bank))))
        val paid = vm.shown { it.status is BillState.Paid }
        assertEquals(
            CardBillPaidBy.Payments(listOf(PaidFromRow(23, "HDFC Bank", "4521", 2_430_000, LocalDate.of(2026, 11, 18)))),
            paid.paidBy,
        )
        assertFalse(paid.canUnmark)
        assertFalse(paid.canMarkPaid)
    }

    @Test fun theCardsOwnCreditNeedsNoRowAndAReplacedBillCannotBeMarked() = runTest {
        val vm = viewModel()
        bills.value = detail(paidOn = LocalDate.of(2026, 11, 18), how = PaidHow.ByCard)
        assertNull(vm.shown { it.status is BillState.Paid }.paidBy)
        bills.value = detail(current = false)
        val replaced = vm.shown { it.status !is BillState.Paid }
        assertFalse(replaced.canMarkPaid)
        vm.onEvent(CardBillEvent.MarkPaid)
        assertFalse("no question for a bill that cannot be marked", vm.shown().confirmingMarkPaid)
    }

    // ---- What the screen draws ----

    @Test fun theFooterAndTheQuestionAsDrawn() {
        val events = CopyOnWriteArrayList<CardBillEvent>()
        val state = MutableStateFlow(CardBillSamples.nothingOwed)
        compose.setContent {
            val shown = state.collectAsState().value
            AppTheme(dark = true) { CardBillScreen(state = shown, onEvent = { events += it }) }
        }
        // Its buttons work half a second after a page or a question opens (DoubleTapAsksFirstTest).
        compose.mainClock.advanceTimeBy(600)
        compose.onAllNodesWithText("Remind everyone", useUnmergedTree = true).assertCountEquals(0)
        compose.onNodeWithText("Mark as paid", useUnmergedTree = true).performClick()
        assertEquals(listOf<CardBillEvent>(CardBillEvent.MarkPaid), events.toList())

        state.value = CardBillSamples.markPaidQuestion
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("Mark this bill as paid?", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("It leaves Home and no reminder is sent. You can take this back on the bill.", useUnmergedTree = true)
            .assertExists()
        compose.onNodeWithText("Not yet", useUnmergedTree = true).performClick()
        assertEquals(CardBillEvent.DismissMarkPaid, events.last())
    }

    @Test fun thePaidStatesSayHowInWords() {
        val events = CopyOnWriteArrayList<CardBillEvent>()
        val state = MutableStateFlow(CardBillSamples.paidByYou)
        compose.setContent {
            val shown = state.collectAsState().value
            AppTheme(dark = true) { CardBillScreen(state = shown, onEvent = { events += it }) }
        }
        // Its buttons work half a second after a page or a question opens (DoubleTapAsksFirstTest).
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("Marked as paid by you", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("On 18 Nov", useUnmergedTree = true).assertExists()
        compose.onAllNodesWithText("Mark as paid", useUnmergedTree = true).assertCountEquals(0)
        compose.onNodeWithText("Not paid yet", useUnmergedTree = true).performClick()
        assertEquals(listOf<CardBillEvent>(CardBillEvent.NotPaidYet), events.toList())

        state.value = CardBillSamples.paidByPayment
        compose.onNodeWithText("Paid from HDFC Bank ••4521", useUnmergedTree = true).performClick()
        compose.onNodeWithText("₹24,300 on 18 Nov · Card bill", useUnmergedTree = true).assertExists()
        compose.onAllNodesWithText("Not paid yet", useUnmergedTree = true).assertCountEquals(0)
        assertEquals(CardBillEvent.OpenPayment(23), events.last())
    }
}
