package com.expenses.app.ui.screens.payment

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.model.PaidWith
import com.expenses.app.groups.G1
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.photo.FakePhotoFiles
import com.expenses.app.photo.FakePhotoReader
import com.expenses.app.ui.nav.AddRequest
import com.expenses.app.ui.screens.family.ClearedViewModels
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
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
 * 1.0.0 part G (S18; build/keep/v1.0.0/spec-G.md b5, b7, R2, R12, R14; design/spec/v1.0.0 G 216, G 217): the currency
 * chips of Add expense. They show with two or more added currencies, start on the open one, change this payment only,
 * keep what was typed (cutting decimals the currency does not have), and outside rupees leave only Cash and Card, no
 * Split this, no Paid by and no Family. The payment is stored in the chosen currency. A chip never changes what the
 * person did with Keep this photo, and only a Keep turned on by hand holds Split this off when the rupee chip would give
 * it back (OW-6, spec-J.md 9.1 K7).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AddExpenseCurrencyTest {
    private val env = GroupsTestEnv()
    private val viewModels = ClearedViewModels()
    private val today = LocalDate.of(2026, 11, 16)
    private val root: File = Files.createTempDirectory("add-expense-currency").toFile()
    private val photos = PhotoTools(
        reader = FakePhotoReader(),
        files = FakePhotoFiles(root),
        canTakePhoto = true,
        cleanup = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
        work = Dispatchers.Unconfined,
        words = { "Word $it" },
    )

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        env.close()
        root.deleteRecursively()
    }

    private fun TestScope.addExpense(
        open: String = Expense.INR,
        added: Set<String> = setOf(Expense.INR, "USD"),
        groupId: String? = null,
        savedState: SavedStateHandle = SavedStateHandle(),
        family: Boolean = false,
    ): AddExpenseViewModel {
        val vm = viewModels.keep {
            AddExpenseViewModel(
                groupId, env.expenses, env.groups, env.clock, savedState,
                openCurrency = open,
                photoTools = photos,
                currencies = flowOf(OpenCurrency.of(open, added)),
            )
        }
        // As the Add tab opens from Home's Family side (part J).
        if (family) vm.shown(AddRequest(number = 1, family = true))
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    @Test fun theChipsShowWithTwoCurrenciesAndStartOnTheOpenOne() = runTest {
        val vm = addExpense(open = "USD", added = setOf(Expense.INR, "USD", "EUR"))
        val state = vm.state.first { it.currencies.isNotEmpty() }
        // Rupees first, then the Currency sheet's order (SUGGESTED, then A to Z).
        assertEquals(listOf(Expense.INR, "USD", "EUR"), state.currencies)
        assertEquals("USD", state.currency)
        assertTrue(state.showsCurrencies)

        val one = addExpense(added = setOf(Expense.INR))
        assertFalse(one.state.first { it.currencies.isNotEmpty() }.showsCurrencies)
    }

    @Test fun fromAGroupThereAreNoChipsAndItIsRupees() = runTest {
        env.seedGroup()
        val vm = addExpense(open = "USD", groupId = G1)
        val state = vm.state.first { it.payers.isNotEmpty() }
        assertTrue(state.currencies.isEmpty())
        assertEquals(Expense.INR, state.currency)
        vm.onEvent(AddExpenseEvent.CurrencyChosen("USD"))
        assertEquals(Expense.INR, vm.state.value.currency)
    }

    @Test fun aChipChangesThisPaymentAndKeepsTheDigits() = runTest {
        val vm = addExpense()
        vm.state.first { it.showsCurrencies }
        vm.onEvent(AddExpenseEvent.AmountChanged("25"))
        vm.onEvent(AddExpenseEvent.CurrencyChosen("USD"))
        val state = vm.state.first { it.currency == "USD" }
        assertEquals("25", state.amountText)
        assertFalse(state.decimalsCut)
        assertFalse(state.inRupees)
        // A currency that is not a chip is refused.
        vm.onEvent(AddExpenseEvent.CurrencyChosen("EUR"))
        assertEquals("USD", vm.state.value.currency)
    }

    @Test fun decimalsTheCurrencyDoesNotHaveAreCutAndSaid() = runTest {
        val vm = addExpense(added = setOf(Expense.INR, "USD", "JPY"))
        vm.state.first { it.showsCurrencies }
        vm.onEvent(AddExpenseEvent.CurrencyChosen("USD"))
        vm.onEvent(AddExpenseEvent.AmountChanged("12.99"))
        vm.onEvent(AddExpenseEvent.CurrencyChosen("JPY"))
        val yen = vm.state.first { it.currency == "JPY" }
        assertEquals("12", yen.amountText)
        assertTrue(yen.decimalsCut)
        // Typing again clears the line.
        vm.onEvent(AddExpenseEvent.AmountChanged("125"))
        assertFalse(vm.state.first { it.amountText == "125" }.decimalsCut)
    }

    @Test fun rupeeDecimalsBeyondTwoAreCutWhenTheChipChanges() {
        assertEquals("12.99", amountTextIn("12.999", "USD"))
        assertEquals("12.99", amountTextIn("12.999", Expense.INR))
        assertEquals("4,500", amountTextIn("4,500.50", "JPY"))
    }

    @Test fun outsideRupeesOnlyCashAndCardAndNoSplitPaidByOrFamily() = runTest {
        val vm = addExpense(family = true)
        vm.state.first { it.showsCurrencies }
        vm.onEvent(AddExpenseEvent.PaidWithChosen(PaidWith.UPI))
        vm.onEvent(AddExpenseEvent.ScopeChosen(ExpenseScope.FAMILY))
        vm.onEvent(AddExpenseEvent.SplitThisChanged(true))
        vm.onEvent(AddExpenseEvent.CurrencyChosen("USD"))
        var state = vm.state.first { it.currency == "USD" }
        assertEquals(PaidWith.CASH, state.paidWith)
        assertEquals(ExpenseScope.ME, state.scope)
        assertFalse(state.splitThis)
        assertNull(state.paidBy)
        assertEquals(listOf(PaidWith.CASH, PaidWith.CARD), manualPaidWith("USD"))

        // None of them can be chosen back while in dollars.
        vm.onEvent(AddExpenseEvent.PaidWithChosen(PaidWith.UPI))
        vm.onEvent(AddExpenseEvent.ScopeChosen(ExpenseScope.FAMILY))
        vm.onEvent(AddExpenseEvent.SplitThisChanged(true))
        state = vm.state.value
        assertEquals(PaidWith.CASH, state.paidWith)
        assertEquals(ExpenseScope.ME, state.scope)
        assertFalse(state.splitThis)
        assertNull(vm.splitDraft())

        vm.onEvent(AddExpenseEvent.PaidWithChosen(PaidWith.CARD))
        assertEquals(PaidWith.CARD, vm.state.first { it.paidWith == PaidWith.CARD }.paidWith)
    }

    @Test fun thePaymentIsStoredInTheChosenCurrency() = runTest {
        val vm = addExpense()
        vm.state.first { it.showsCurrencies }
        vm.onEvent(AddExpenseEvent.CurrencyChosen("USD"))
        vm.onEvent(AddExpenseEvent.AmountChanged("25.50"))
        vm.onEvent(AddExpenseEvent.CategoryChosen(Category.FOOD))
        vm.onEvent(AddExpenseEvent.Add)
        val id = vm.state.first { it.addedId != null }.addedId!!
        val row = env.expenses.get(id)!!
        assertEquals("USD", row.currency)
        assertEquals(2_550L, row.amountMinor)
        assertEquals(ExpenseScope.ME, row.scope)
    }

    @Test fun backInRupeesTheDraftForSplitItIsRupees() = runTest {
        val vm = addExpense(open = "USD")
        vm.state.first { it.showsCurrencies }
        vm.onEvent(AddExpenseEvent.CurrencyChosen(Expense.INR))
        vm.onEvent(AddExpenseEvent.SplitThisChanged(true))
        vm.onEvent(AddExpenseEvent.AmountChanged("600"))
        val draft = vm.splitDraft()!!
        assertEquals(Expense.INR, draft.currency)
        assertEquals(60_000L, draft.amountMinor)
        assertEquals(today.toEpochDay(), draft.epochDay)
    }

    @Test fun theChosenCurrencyIsKeptWhenAndroidStopsTheApp() = runTest {
        val saved = SavedStateHandle()
        val vm = addExpense(savedState = saved)
        vm.state.first { it.showsCurrencies }
        vm.onEvent(AddExpenseEvent.CurrencyChosen("USD"))
        vm.state.first { it.currency == "USD" }
        val again = addExpense(savedState = saved)
        assertEquals("USD", again.state.first { it.showsCurrencies }.currency)
    }

    /**
     * W9 review (BW9-8; spec-G.md G14, b2): "12,50" typed in US dollars is 12.50. A chip keeps that amount: yen cut it to
     * "12" and say so, rupees keep "12.50", never ₹1,250. A grouping comma stays a grouping comma.
     */
    @Test fun aDecimalCommaKeepsItsAmountWhenTheChipChanges() {
        assertEquals("12", amountTextIn("12,50", "JPY", from = "USD"))
        assertEquals("12.50", amountTextIn("12,50", Expense.INR, from = "USD"))
        assertEquals("12.50", amountTextIn("12,50", "EUR", from = "USD"))
        assertEquals("1,250", amountTextIn("1,250", "JPY", from = "USD"))
        // In rupees "12,50" is ₹1,250: in dollars it is $1250, not $12.50.
        assertEquals("1250", amountTextIn("12,50", "USD", from = Expense.INR))
    }

    @Test fun aDecimalCommaInDollarsIsCutForYenAndKeptForRupees() = runTest {
        val vm = addExpense(added = setOf(Expense.INR, "USD", "JPY"))
        vm.state.first { it.showsCurrencies }
        vm.onEvent(AddExpenseEvent.CurrencyChosen("USD"))
        vm.onEvent(AddExpenseEvent.AmountChanged("12,50"))
        vm.onEvent(AddExpenseEvent.CurrencyChosen("JPY"))
        val yen = vm.state.first { it.currency == "JPY" }
        assertEquals("12", yen.amountText)
        assertTrue(yen.decimalsCut)

        vm.onEvent(AddExpenseEvent.CurrencyChosen("USD"))
        vm.onEvent(AddExpenseEvent.AmountChanged("12,50"))
        vm.onEvent(AddExpenseEvent.CurrencyChosen(Expense.INR))
        val rupees = vm.state.first { it.currency == Expense.INR }
        assertEquals(1_250L, parseAmountMinor(rupees.amountText, Expense.INR))
    }

    /**
     * W9 review (BW9-14): Family, UPI and Split this chosen in rupees are taken away by the dollar chip and come back with
     * the rupee chip; Add stores Family.
     */
    @Test fun theRupeeChipGivesBackWhatDollarsTookAway() = runTest {
        val vm = addExpense(family = true)
        vm.state.first { it.showsCurrencies }
        assertEquals(ExpenseScope.FAMILY, vm.state.value.scope)
        vm.onEvent(AddExpenseEvent.PaidWithChosen(PaidWith.UPI))
        vm.onEvent(AddExpenseEvent.CurrencyChosen("USD"))
        val usd = vm.state.first { it.currency == "USD" }
        assertEquals(ExpenseScope.ME, usd.scope)
        assertEquals(PaidWith.CASH, usd.paidWith)

        vm.onEvent(AddExpenseEvent.CurrencyChosen(Expense.INR))
        val back = vm.state.first { it.currency == Expense.INR }
        assertEquals(ExpenseScope.FAMILY, back.scope)
        assertEquals(PaidWith.UPI, back.paidWith)

        vm.onEvent(AddExpenseEvent.AmountChanged("450"))
        vm.onEvent(AddExpenseEvent.CategoryChosen(Category.FOOD))
        vm.onEvent(AddExpenseEvent.Add)
        val row = env.expenses.get(vm.state.first { it.addedId != null }.addedId!!)!!
        assertEquals(ExpenseScope.FAMILY, row.scope)
        assertEquals(PaidWith.UPI, row.paidWith)
    }

    @Test fun splitThisComesBackAndAWayOfPayingChosenInDollarsStays() = runTest {
        val vm = addExpense()
        vm.state.first { it.showsCurrencies }
        vm.onEvent(AddExpenseEvent.PaidWithChosen(PaidWith.UPI))
        vm.onEvent(AddExpenseEvent.SplitThisChanged(true))
        vm.onEvent(AddExpenseEvent.CurrencyChosen("USD"))
        assertFalse(vm.state.first { it.currency == "USD" }.splitThis)
        vm.onEvent(AddExpenseEvent.PaidWithChosen(PaidWith.CARD))
        vm.onEvent(AddExpenseEvent.CurrencyChosen(Expense.INR))
        val back = vm.state.first { it.currency == Expense.INR }
        assertTrue(back.splitThis)
        assertEquals(PaidWith.CARD, back.paidWith)
    }

    @Test fun whatRupeesHadIsKeptWhenAndroidStopsTheApp() = runTest {
        val saved = SavedStateHandle()
        val vm = addExpense(savedState = saved, family = true)
        vm.state.first { it.showsCurrencies }
        vm.onEvent(AddExpenseEvent.PaidWithChosen(PaidWith.UPI))
        vm.onEvent(AddExpenseEvent.CurrencyChosen("USD"))
        vm.state.first { it.currency == "USD" && it.rupeeChoices != null }
        val again = addExpense(savedState = saved, family = true)
        again.state.first { it.showsCurrencies && it.currency == "USD" }
        again.onEvent(AddExpenseEvent.CurrencyChosen(Expense.INR))
        val back = again.state.first { it.currency == Expense.INR }
        assertEquals(ExpenseScope.FAMILY, back.scope)
        assertEquals(PaidWith.UPI, back.paidWith)
    }

    // ---- Keep this photo and the chips (OW-6, spec-J.md 9.1 K7) ----

    /** The form's state once the chip of [code] is chosen. */
    private suspend fun AddExpenseViewModel.chip(code: String): AddExpenseUiState {
        state.first { it.showsCurrencies }
        onEvent(AddExpenseEvent.CurrencyChosen(code))
        return state.first { it.currency == code }
    }

    /** Picks a photo and waits until it was read. */
    private suspend fun AddExpenseViewModel.takePhoto(): AddExpenseUiState {
        onEvent(AddExpenseEvent.PhotoPicked("content://media/picker/0/1"))
        return state.first { it.news != null }
    }

    private suspend fun AddExpenseViewModel.turnKeep(on: Boolean): AddExpenseUiState {
        onEvent(AddExpenseEvent.KeepPhotoChanged(on))
        return state.first { it.keepPhotoChoice == on }
    }

    private suspend fun AddExpenseViewModel.turnSplit(on: Boolean): AddExpenseUiState {
        onEvent(AddExpenseEvent.SplitThisChanged(on))
        return state.first { it.splitThis == on }
    }

    /** The saved values [saved] holds, in a new handle, as after Android stopped the app. */
    private fun stopped(saved: SavedStateHandle) = SavedStateHandle(saved.keys().associateWith { saved.get<Any?>(it) })

    /** A photo taken in dollars is on by itself: the rupee chip still gives Split this back, and Keep goes off with it. */
    @Test fun splitThisComesBackOverAPhotoTakenInDollars() = runTest {
        val vm = addExpense()
        vm.turnSplit(true)
        assertFalse(vm.chip("USD").splitThis)
        assertTrue(vm.takePhoto().keepPhoto)

        val back = vm.chip(Expense.INR)
        assertTrue(back.splitThis)
        assertFalse(back.keepPhoto)
        // The person never touched the switch: Split this off gives it back, on.
        assertTrue(vm.turnSplit(false).keepPhoto)
    }

    /** A photo in a split is not kept; the dollar chip takes Split this away, so it is, until the rupee chip. */
    @Test fun aPhotoInASplitIsKeptWhileThePaymentIsInDollars() = runTest {
        val vm = addExpense()
        vm.turnSplit(true)
        assertFalse(vm.takePhoto().keepPhoto)
        val usd = vm.chip("USD")
        assertFalse(usd.splitThis)
        assertTrue(usd.keepPhoto)

        val back = vm.chip(Expense.INR)
        assertTrue(back.splitThis)
        assertFalse(back.keepPhoto)
    }

    @Test fun keepTurnedOffStaysOffWhateverTheChip() = runTest {
        val vm = addExpense(added = setOf(Expense.INR, "USD", "JPY"))
        vm.takePhoto()
        assertFalse(vm.turnKeep(false).keepPhoto)
        assertFalse(vm.chip("USD").keepPhoto)
        assertFalse(vm.chip("JPY").keepPhoto)
        assertFalse(vm.chip(Expense.INR).keepPhoto)

        // Turned off in dollars, it does not hold Split this off either, and stays off after the split.
        vm.turnSplit(true)
        vm.chip("USD")
        val back = vm.chip(Expense.INR)
        assertTrue(back.splitThis)
        assertFalse(vm.turnSplit(false).keepPhoto)
    }

    /** Only a Keep the person turned on by hand wins over the Split this the rupee chip would give back. */
    @Test fun keepTurnedOnByHandHoldsSplitThisOff() = runTest {
        val vm = addExpense()
        vm.turnSplit(true)
        vm.chip("USD")
        vm.takePhoto()
        vm.turnKeep(false)
        vm.turnKeep(true)

        val back = vm.chip(Expense.INR)
        assertFalse(back.splitThis)
        assertTrue(back.keepPhoto)
    }

    /** With its photo cleared there is no Keep to hold Split this off: it comes back, as it did before OW-6. */
    @Test fun aClearedPhotoDoesNotHoldSplitThisOff() = runTest {
        val vm = addExpense()
        vm.turnSplit(true)
        vm.chip("USD")
        vm.takePhoto()
        vm.turnKeep(false)
        vm.turnKeep(true)
        vm.onEvent(AddExpenseEvent.ClearPhoto)
        vm.state.first { it.photoName == null }
        assertTrue(vm.chip(Expense.INR).splitThis)
    }

    /** Split this turned on after Keep was turned on by hand is the newer choice: a round trip of the chips keeps it. */
    @Test fun splitThisChosenAfterKeepComesBack() = runTest {
        val vm = addExpense()
        vm.takePhoto()
        vm.turnKeep(false)
        vm.turnKeep(true)
        assertNull(vm.turnSplit(true).keepPhotoChoice)
        vm.chip("USD")
        assertTrue(vm.chip(Expense.INR).splitThis)
    }

    /** The person's choice, or that they made none, is kept with the chosen currency when Android stops the app. */
    @Test fun theKeepChoiceIsKeptWithTheCurrencyWhenAndroidStopsTheApp() = runTest {
        suspend fun afterStop(turned: List<Boolean>): AddExpenseUiState {
            val saved = SavedStateHandle()
            val vm = addExpense(savedState = saved)
            vm.turnSplit(true)
            vm.chip("USD")
            vm.takePhoto()
            turned.forEach { vm.turnKeep(it) }
            val again = addExpense(savedState = stopped(saved))
            val restored = again.state.first { it.showsCurrencies && it.photoName != null }
            assertEquals("USD", restored.currency)
            assertEquals(turned.lastOrNull(), restored.keepPhotoChoice)
            assertEquals(turned.lastOrNull() != false, restored.keepPhoto)
            return again.chip(Expense.INR)
        }

        // Not touched: on by itself, so Split this comes back.
        assertTrue(afterStop(emptyList()).splitThis)
        // Turned on by hand: it holds Split this off.
        afterStop(listOf(false, true)).let {
            assertFalse(it.splitThis)
            assertTrue(it.keepPhoto)
        }
        // Turned off: Split this comes back, and nothing is kept.
        afterStop(listOf(false)).let {
            assertTrue(it.splitThis)
            assertFalse(it.keepPhoto)
        }
    }
}
