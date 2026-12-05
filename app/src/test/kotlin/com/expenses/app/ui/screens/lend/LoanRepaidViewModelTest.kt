package com.expenses.app.ui.screens.lend

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.lend.PersonChoice
import com.expenses.app.ui.components.AvatarColor
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.parser.Direction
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
 * Paid back (result) (design/spec/screens/03-getting-paid-back 91, 92, 94, 95): what it says for a loan repaid in full,
 * in part, over two loans and with money left over, and Undo making the money in plain money in again.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class LoanRepaidViewModelTest {
    private val test = TestDatabase()
    private val viewModels = ClearedViewModels()
    private val nov12 = LocalDate.of(2026, 11, 12)
    private val nov14 = LocalDate.of(2026, 11, 14)
    private val today = LocalDate.of(2026, 11, 16)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        test.close()
    }

    private suspend fun credit(amount: Long): Long = test.expenses.insert(
        Expense(
            amountMinor = amount, direction = Direction.CREDIT, counterparty = "RAHUL MENON", category = Category.OTHER,
            occurredAt = nov(16, 11), source = ExpenseSource.SMS, status = ExpenseStatus.ADDED, paidWith = PaidWith.UPI,
            smsId = amount, smsReceivedAt = nov(16, 11), smsSender = "VM-HDFCBK", originalMessage = "Rs credited",
        ),
    )

    /** Rahul's ₹5,000 of 12 Nov and ₹1,500 of 14 Nov, oldest first. */
    private suspend fun rahul(): List<Long> = listOf(
        test.loans.addLoan(PersonChoice.Typed("Rahul Menon"), 500_000, nov12, "Bike repair")!!,
        test.loans.addLoan(PersonChoice.Typed("Rahul Menon"), 150_000, nov14, "Concert tickets")!!,
    )

    private fun TestScope.open(creditId: Long): LoanRepaidViewModel {
        val vm = viewModels.keep { LoanRepaidViewModel(creditId, test.expenses, test.loans, test.clock) }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun LoanRepaidViewModel.shown() = state.first { it is LoanRepaidUiState.Shown } as LoanRepaidUiState.Shown

    @Test fun partOfALoanBackSaysWhatIsStillToComeBack() = runTest {
        val (bike) = rahul()
        val money = credit(200_000)
        test.loans.repayFromCredit(money, bike)

        assertEquals(
            LoanRepaidUiState.Shown(
                friend = "Rahul",
                initial = "R",
                avatarColor = AvatarColor.Green,
                placedMinor = 200_000,
                allRepaid = false,
                line = RepaidLine.StillOut(300_000, 500_000, nov12),
                leftoverMinor = 0,
                stillOutMinor = 450_000,
                today = today,
            ),
            open(money).shown(),
        )
    }

    @Test fun aLoanRepaidInFullHasTheTickAndSaysSo() = runTest {
        val (_, concert) = rahul()
        val money = credit(150_000)
        test.loans.repayFromCredit(money, concert)

        val shown = open(money).shown()
        assertTrue(shown.allRepaid)
        assertEquals(RepaidLine.InFull(150_000, nov14), shown.line)
        assertEquals(500_000L, shown.stillOutMinor)
    }

    @Test fun overTwoLoansItSaysEachAndWhatIsLeftOver() = runTest {
        val (bike) = rahul()
        val two = credit(600_000)
        test.loans.repayFromCredit(two, bike)

        val shown = open(two).shown()
        assertEquals(RepaidLine.Spread(listOf(PartFace(500_000, nov12), PartFace(100_000, nov14))), shown.line)
        assertTrue(!shown.allRepaid)
        assertEquals(50_000L, shown.stillOutMinor)
        assertEquals(0L, shown.leftoverMinor)

        test.loans.unmarkCredit(two)
        val all = credit(700_000)
        test.loans.repayFromCredit(all, bike)
        val leftOver = open(all).shown()
        assertEquals(RepaidLine.Spread(listOf(PartFace(500_000, nov12), PartFace(150_000, nov14))), leftOver.line)
        assertTrue(leftOver.allRepaid)
        assertEquals(50_000L, leftOver.leftoverMinor)
        assertEquals(0L, leftOver.stillOutMinor)
    }

    @Test fun undoMakesItPlainMoneyInAgain() = runTest {
        val (bike) = rahul()
        val money = credit(200_000)
        test.loans.repayFromCredit(money, bike)
        val vm = open(money)
        vm.shown()

        vm.onEvent(LoanRepaidEvent.Undo)

        assertEquals(LoanRepaidUiState.Undone, vm.state.first { it == LoanRepaidUiState.Undone })
        assertTrue(test.db.lendDao().repaymentsOfCredit(money).isEmpty())
        assertEquals(ExpenseStatus.ADDED, test.expenses.get(money)!!.status)
    }

    @Test fun takenBackElsewhereItIsGone() = runTest {
        val (bike) = rahul()
        val money = credit(200_000)
        test.loans.repayFromCredit(money, bike)
        val vm = open(money)
        vm.shown()

        test.loans.unmarkCredit(money)

        assertEquals(LoanRepaidUiState.Gone, vm.state.first { it !is LoanRepaidUiState.Shown })
    }
}
