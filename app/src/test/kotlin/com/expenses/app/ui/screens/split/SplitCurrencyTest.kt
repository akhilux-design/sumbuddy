package com.expenses.app.ui.screens.split

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.groups.GroupsTestEnv
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 1.0.0 part G (S18; spec-G.md R2, b9): groups are in rupees. A typed expense in another currency is
 * never split, and a payment moved to another currency says why it is not.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SplitCurrencyTest {
    private val env = GroupsTestEnv()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    /** The database first: its last reads go on into Main, which must not be taken back meanwhile. */
    @After fun tearDown() {
        env.close()
        Dispatchers.resetMain()
    }

    private fun TestScope.splitOf(source: SplitSource): SplitViewModel {
        val vm = SplitViewModel(source, env.groups, env.expenses, env.clock, SavedStateHandle())
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private fun draft(currency: String) = TypedExpense(
        amountMinor = 2_500,
        whatFor = "Museum",
        category = Category.FUN,
        epochDay = LocalDate.of(2026, 11, 15).toEpochDay(),
        paidByMemberId = null,
        paidWith = PaidWith.CASH,
        groupId = null,
        currency = currency,
    )

    @Test fun aTypedExpenseInDollarsIsNotSplit() = runTest {
        env.seedGroup()
        val dollars = TypedExpense.decode(draft("USD").encode())!!
        assertEquals("USD", dollars.currency)
        assertEquals(
            SplitUiState.CannotSplit(CannotSplitReason.NOT_SPLITTABLE),
            splitOf(SplitSource.Typed(dollars)).state.first { it !is SplitUiState.Loading },
        )
        // In rupees it is, as before.
        val rupees = splitOf(SplitSource.Typed(TypedExpense.decode(draft("INR").encode())!!))
        assertTrue((rupees.state.first { it is SplitUiState.Form && it.people.size == 3 } as SplitUiState.Form).canSplit)
    }

    @Test fun aMovedPaymentIsNotSplitAndSaysWhy() = runTest {
        env.seedGroup()
        val payment = env.smsPayment(500_000, "Forex card")
        env.expenses.markMoved(payment, "USD")
        val vm = splitOf(SplitSource.Payment(payment))
        assertEquals(SplitUiState.CannotSplit(CannotSplitReason.MOVED), vm.state.first { it is SplitUiState.CannotSplit })
        assertEquals(ExpenseStatus.MOVED, env.expenses.get(payment)!!.status)
        // Not moved after all: it can be split again.
        env.expenses.unmarkMoved(payment)
        assertTrue((vm.state.first { it is SplitUiState.Form && it.people.size == 3 } as SplitUiState.Form).canSplit)
    }
}
