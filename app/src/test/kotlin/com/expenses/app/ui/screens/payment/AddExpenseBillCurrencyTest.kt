package com.expenses.app.ui.screens.payment

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.groups.G1
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.photo.FakePhotoFiles
import com.expenses.app.photo.FakePhotoReader
import com.expenses.app.photo.PhotoReadResult
import com.expenses.app.photo.PhotoSamples
import com.expenses.app.ui.screens.family.ClearedViewModels
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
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
 * 1.0.0 part G (S18; design/spec/README.md G 219): a bill photo in another added currency offers "Use US dollars", which
 * switches the chip and fills the bill's amount; switching back clears an amount the bill filled. A currency not added
 * is only named. Made-up readings ([PhotoSamples]).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AddExpenseBillCurrencyTest {
    private val env = GroupsTestEnv()
    private val viewModels = ClearedViewModels()
    private val root: File = Files.createTempDirectory("add-expense-bill-currency").toFile()
    private val files = FakePhotoFiles(root)
    private val reader = FakePhotoReader()
    private val cleanup = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        env.close()
        root.deleteRecursively()
    }

    private fun TestScope.form(
        added: Set<String>,
        work: CoroutineDispatcher = Dispatchers.Unconfined,
        groupId: String? = null,
    ): AddExpenseViewModel {
        val tools = PhotoTools(
            reader = reader, files = files, canTakePhoto = true, cleanup = cleanup, work = work, words = { "Word $it" },
        )
        val vm = viewModels.keep {
            AddExpenseViewModel(
                groupId, env.expenses, env.groups, env.clock, SavedStateHandle(),
                photoTools = tools,
                currencies = flowOf(OpenCurrency.of(Expense.INR, added)),
            )
        }
        backgroundScope.launch { vm.state.collect {} }
        testScheduler.runCurrent()
        return vm
    }

    private suspend fun AddExpenseViewModel.pickDollarBill(): AddExpenseUiState {
        reader.result = PhotoReadResult.Read(PhotoSamples.dollarBill)
        val before = state.value.news?.id ?: 0
        onEvent(AddExpenseEvent.PhotoPicked("content://media/picker/0/1"))
        return state.first { (it.news?.id ?: 0) > before }
    }

    @Test fun useUsDollarsSwitchesAndFillsTheBillsAmount() = runTest {
        val vm = form(setOf(Expense.INR, "USD"))
        vm.state.first { it.showsCurrencies }
        var state = vm.pickDollarBill()
        assertEquals("", state.amountText)
        assertTrue(state.canUseBillCurrency)

        vm.onEvent(AddExpenseEvent.UseBillCurrency)
        state = vm.state.first { it.currency == "USD" }
        assertEquals("12.75", state.amountText)
        assertTrue(PhotoField.AMOUNT in state.photoFilled)
        assertFalse(state.canUseBillCurrency)
        assertNull(state.otherBillCurrency)

        // Back in rupees, the bill's dollars are not rupees: the amount goes and the offer is back.
        vm.onEvent(AddExpenseEvent.CurrencyChosen(Expense.INR))
        state = vm.state.first { it.currency == Expense.INR }
        assertEquals("", state.amountText)
        assertFalse(PhotoField.AMOUNT in state.photoFilled)
        assertTrue(state.canUseBillCurrency)
    }

    @Test fun aRupeeBillsAmountIsNotTakenAsDollars() = runTest {
        val vm = form(setOf(Expense.INR, "USD"))
        vm.state.first { it.showsCurrencies }
        reader.result = PhotoReadResult.Read(PhotoSamples.bill)
        val before = vm.state.value.news?.id ?: 0
        vm.onEvent(AddExpenseEvent.PhotoPicked("content://media/picker/0/1"))
        val read = vm.state.first { (it.news?.id ?: 0) > before }
        assertTrue(PhotoField.AMOUNT in read.photoFilled)
        val rupees = read.amountText

        vm.onEvent(AddExpenseEvent.CurrencyChosen("USD"))
        var state = vm.state.first { it.currency == "USD" }
        assertEquals("", state.amountText)
        // "This bill looks like rupees." with "Use rupees" (G 219 the other way).
        assertEquals(Expense.INR, state.otherBillCurrency)
        assertTrue(state.canUseBillCurrency)

        vm.onEvent(AddExpenseEvent.UseBillCurrency)
        state = vm.state.first { it.currency == Expense.INR }
        assertEquals(rupees, state.amountText)
        assertTrue(PhotoField.AMOUNT in state.photoFilled)
    }

    @Test fun digitsTheyTypedAreKept() = runTest {
        val vm = form(setOf(Expense.INR, "USD"))
        vm.state.first { it.showsCurrencies }
        vm.onEvent(AddExpenseEvent.AmountChanged("10"))
        vm.pickDollarBill()
        vm.onEvent(AddExpenseEvent.UseBillCurrency)
        val state = vm.state.first { it.currency == "USD" }
        assertEquals("10", state.amountText)
        assertFalse(PhotoField.AMOUNT in state.photoFilled)
    }

    @Test fun aCurrencyNotAddedIsOnlyNamed() = runTest {
        val vm = form(setOf(Expense.INR))
        val state = vm.pickDollarBill()
        assertEquals("USD", state.otherBillCurrency)
        assertFalse(state.canUseBillCurrency)
        vm.onEvent(AddExpenseEvent.UseBillCurrency)
        assertEquals(Expense.INR, vm.state.value.currency)
    }

    /**
     * W9 review (BW9-12): the chip moved to US dollars while the rupee bill was still being read. The bill is read for
     * the currency the form is in when the read ends: ₹612.40 never fills the dollar amount; "Use rupees" offers it.
     */
    @Test fun aChipChangedWhileTheBillIsReadIsTheCurrencyItIsReadFor() = runTest {
        val vm = form(setOf(Expense.INR, "USD"), work = StandardTestDispatcher(testScheduler))
        vm.state.first { it.showsCurrencies }
        reader.result = PhotoReadResult.Read(PhotoSamples.bill)
        vm.onEvent(AddExpenseEvent.PhotoPicked("content://media/picker/0/1"))
        // The read waits on the work dispatcher; the person taps US dollars meanwhile.
        assertEquals(PhotoUi.Reading, vm.state.value.photo)
        vm.onEvent(AddExpenseEvent.CurrencyChosen("USD"))
        advanceUntilIdle()

        val state = vm.state.first { it.news != null }
        assertEquals("USD", state.currency)
        assertEquals("", state.amountText)
        assertFalse(PhotoField.AMOUNT in state.photoFilled)
        assertEquals(Expense.INR, state.otherBillCurrency)
        assertTrue(state.canUseBillCurrency)
        assertEquals(61_240L, state.billAmountMinor)

        vm.onEvent(AddExpenseEvent.UseBillCurrency)
        assertEquals("612.40", vm.state.first { it.currency == Expense.INR }.amountText)
    }

    /**
     * W9 review (BW9-13): from a Group page the payment is rupees only, with no chips. A dollar bill is "not in rupees",
     * never "Add US dollars in You", which dollars already are.
     */
    @Test fun fromAGroupABillInAnAddedCurrencyIsNotInRupees() = runTest {
        env.seedGroup()
        val vm = form(setOf(Expense.INR, "USD"), groupId = G1)
        val state = vm.pickDollarBill()
        assertTrue(state.fromGroup)
        assertEquals("", state.amountText)
        assertEquals(AmountPhotoLine.NotInRupees, billLineOf(state))
        assertNull(state.billCurrency.takeIf { state.canUseBillCurrency })
    }

    /** Outside a group the same bill still offers "Use US dollars", and one not added asks to add it in You. */
    @Test fun outsideAGroupTheBillLineNamesTheCurrency() = runTest {
        val added = form(setOf(Expense.INR, "USD"))
        added.state.first { it.showsCurrencies }
        assertEquals(AmountPhotoLine.LooksLike("USD"), billLineOf(added.pickDollarBill()))
        val notAdded = form(setOf(Expense.INR))
        assertEquals(AmountPhotoLine.AddInYou("USD"), billLineOf(notAdded.pickDollarBill()))
    }
}
