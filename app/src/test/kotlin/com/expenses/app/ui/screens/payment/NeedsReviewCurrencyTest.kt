package com.expenses.app.ui.screens.payment

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ReviewItem
import com.expenses.app.data.repository.RoomTransactionRunner
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.ui.screens.currency.KeepApartAsk
import com.expenses.app.ui.screens.family.ClearedViewModels
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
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
 * 1.0.0 part G (S18; build/keep/v1.0.0/spec-G.md b8, R10, edge cases 18 to 20; design/spec/v1.0.0 G 228) on Needs
 * review: a message in another currency says so; in an added one the amount has its mark and Save stores it in that
 * currency; in one not added "Add US dollars" takes Save's place and Save stores nothing; "¥" is saved in rupees as
 * before. Made-up messages only.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class NeedsReviewCurrencyTest {
    private val test = TestDatabase()
    private val viewModels = ClearedViewModels()
    private val added = MutableStateFlow(setOf(Expense.INR, "USD"))
    private val addedCodes = mutableListOf<String>()

    /** One thread, as a phone's Main is: the test's own, so a tap's change is on the page before the next line reads it. */
    private val main = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(main)

    @After fun tearDown() {
        viewModels.clear(main.scheduler)
        Dispatchers.resetMain()
        test.close()
    }

    /** Does [event], and lets Main show what it changed before the next. */
    private fun NeedsReviewViewModel.does(event: NeedsReviewEvent) {
        onEvent(event)
        main.scheduler.runCurrent()
    }

    private suspend fun message(body: String): Long =
        test.reviews.add(ReviewItem(smsId = 7, sender = "VM-TESTBK", body = body, receivedAt = nov(15, 10), hint = null))

    private fun TestScope.review(): NeedsReviewViewModel {
        val vm = viewModels.keep {
            NeedsReviewViewModel(
                test.reviews, test.expenses, RoomTransactionRunner(test.db), test.clock, SavedStateHandle(),
                currencies = added,
                addCurrency = { code ->
                    addedCodes += code
                    added.value = added.value + code
                    true
                },
                fromPhoneIn = { 2 },
            )
        }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun NeedsReviewViewModel.form(check: (ReviewForm) -> Boolean = { true }): ReviewForm =
        state.first { (it as? NeedsReviewUiState.Shown)?.form?.let(check) == true }.let { (it as NeedsReviewUiState.Shown).form!! }

    @Test fun theMessagesCurrencyIsRead() {
        assertEquals(MessageMoney("USD", 2_500), messageMoney("Card XX4521 used for USD 25.00 at TEST STORE on 15-11-26"))
        assertEquals(MessageMoney("USD", 1_299), messageMoney("Spent \$12.99 on card XX0001 at a test shop"))
        assertEquals(MessageMoney("SGD", 1_000), messageMoney("Card XX0001 charged S$10.00 at TEST MART"))
        assertEquals(MessageMoney("EUR", 4_500), messageMoney("A purchase of 45,00 EUR was made on card XX0001"))
        assertEquals(MessageMoney(Expense.INR, 120_000), messageMoney("Rs 1200.00 debited from A/c XX0001 to VPA test@upi"))
        // "Rs" first wins over a code later in the text, and a word in capitals is not a currency.
        assertEquals(MessageMoney(Expense.INR, 50_000), messageMoney("INR 500 spent on card XX0001 (USD 6.00) UPI 123456"))
        assertEquals(MessageMoney(UNKNOWN_MESSAGE_CURRENCY, null), messageMoney("Card XX0001 used for ¥4500 at TEST"))
        assertEquals(MessageMoney(Expense.INR, null), messageMoney("Your card was used at TEST STORE"))
    }

    @Test fun inAnAddedCurrencyTheAmountHasItsMarkAndSaveStoresIt() = runTest {
        message("Card XX4521 used for USD 25.00 at TEST STORE on 15-11-26")
        val vm = review()
        val form = vm.form()
        assertEquals("USD", form.messageCurrency)
        assertEquals("USD", form.currency)
        assertTrue(form.canSave)
        assertEquals("25", form.amountText)

        vm.does(NeedsReviewEvent.Save)
        val shown = vm.state.first { (it as? NeedsReviewUiState.Shown)?.added != null } as NeedsReviewUiState.Shown
        assertEquals("USD", shown.added!!.currency)
        val row = test.expenses.observeLatest(10).first().single().expense
        assertEquals("USD", row.currency)
        assertEquals(2_500L, row.amountMinor)
    }

    /** Skip leaves the message out, whichever way the money went: nothing is stored and the list has one less. */
    @Test fun skipLeavesTheMessageOut() = runTest {
        message("Your a/c no. XXXXXXXX7788 is credited by Rs. on 15-11-26 by a/c linked to mobile 8XXXXXX456 (IMPS Ref no 631445612378)")
        val vm = review()
        vm.form()

        vm.does(NeedsReviewEvent.Skip)

        assertTrue(test.reviews.observeOpen().first { it.isEmpty() }.isEmpty())
        assertTrue(test.expenses.observeLatest(10).first().isEmpty())
    }

    @Test fun inACurrencyNotAddedSaveStoresNothingAndAddAsksFirst() = runTest {
        added.value = setOf(Expense.INR)
        message("Card XX4521 used for USD 25.00 at TEST STORE on 15-11-26")
        val vm = review()
        var form = vm.form()
        assertEquals("USD", form.messageCurrency)
        assertFalse(form.canSave)
        // The amount is read in dollars already, never as rupees; Save waits for the currency.
        assertEquals("USD", form.currency)
        assertEquals("25", form.amountText)

        vm.does(NeedsReviewEvent.AmountChanged("26"))
        vm.does(NeedsReviewEvent.Save)
        assertTrue(test.expenses.observeLatest(10).first().isEmpty())

        vm.does(NeedsReviewEvent.AddCurrency)
        assertEquals(KeepApartAsk("USD", 2), vm.form { it.addingCurrency != null }.addingCurrency)
        vm.does(NeedsReviewEvent.ConfirmAddCurrency)
        form = vm.form { it.canSave }
        assertEquals(listOf("USD"), addedCodes)
        assertNull(form.addingCurrency)
        assertEquals("USD", form.currency)
        // What was typed before stays, and Save stores it in dollars.
        assertEquals("26", form.amountText)
        vm.does(NeedsReviewEvent.Save)
        val row = test.expenses.observeLatest(10).first { it.isNotEmpty() }.single().expense
        assertEquals("USD", row.currency)
        assertEquals(2_600L, row.amountMinor)
    }

    @Test fun aSignTheAppCannotNameIsSavedInRupees() = runTest {
        message("Card XX0001 used for ¥4500 at TEST")
        val vm = review()
        val form = vm.form()
        assertEquals(UNKNOWN_MESSAGE_CURRENCY, form.messageCurrency)
        assertTrue(form.canSave)
        assertEquals(Expense.INR, form.currency)
        vm.does(NeedsReviewEvent.AmountChanged("300"))
        vm.does(NeedsReviewEvent.Save)
        vm.state.first { (it as? NeedsReviewUiState.Shown)?.added != null }
        val row = test.expenses.observeLatest(10).first().single().expense
        assertEquals(Expense.INR, row.currency)
        assertEquals(30_000L, row.amountMinor)
    }

    @Test fun aRupeeMessageIsAsBefore() = runTest {
        message("Rs 1200.00 debited from A/c XX0001 to VPA test@upi on 15-11-26")
        val form = review().form()
        assertNull(form.messageCurrency)
        assertEquals(Expense.INR, form.currency)
        assertTrue(form.canSave)
        assertEquals("1200", form.amountText)
    }
}
