package com.expenses.app.ui.screens.activity

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Account
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.ExpenseWithAccount
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.nov
import com.expenses.app.lend.LendLabel
import com.expenses.app.lend.LoanStatus
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.theme.AppTheme
import com.expenses.parser.Direction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A payment marked as lent as a row (design/spec/screens/02-everyday 274): the cash icon, its whole amount, "Lent to
 * Priya · UPI" and "Not spending" under the amount, whatever its category or split label. Money in that paid a loan
 * back: "Rahul paid you back · UPI", "+₹2,000", "Not spending". 1.0.0 part I: money in that counts as income: "Salary ·
 * HDFC Bank ••4521", "+₹85,000", "Income".
 */
@RunWith(RobolectricTestRunner::class)
class ActivityRowsTest {
    @get:Rule
    val compose = createComposeRule()

    private val lent = ExpenseWithAccount(
        expense = Expense(
            id = 7, amountMinor = 250_000, direction = Direction.DEBIT, counterparty = "Priya Nair", category = Category.FOOD,
            occurredAt = nov(16, 9, 12), source = ExpenseSource.SMS, status = ExpenseStatus.LENT, paidWith = PaidWith.UPI,
            myShareMinor = 250_000,
        ),
        account = null,
    )

    private val label = LendLabel.Lent(
        personId = 1, name = "Priya Nair", shortName = "Priya", loanId = 3, status = LoanStatus.NOT_REPAID, outMinor = 250_000,
    )

    @Test fun aLentPaymentIsALentRowNamingItsFriend() {
        val item = lent.toActivityItem(lendLabels = mapOf(7L to label))
        assertEquals(
            ActivityItem(
                id = ActivityItemId.Expense(7),
                title = "Priya Nair",
                icon = AppIcon.Cash,
                amountPaise = 250_000,
                detail = ActivityItemDetail.Lent("Priya", PaidWithLabel.Method(PaidWith.UPI)),
            ),
            item,
        )
    }

    @Test fun beforeItsLoanIsReadItSaysLentToAFriend() {
        assertEquals(ActivityItemDetail.Lent(null, PaidWithLabel.Method(PaidWith.UPI)), lent.toActivityItem().detail)
    }

    @Test fun theRowSaysLentToPriyaAndNotSpending() {
        val item = lent.toActivityItem(lendLabels = mapOf(7L to label))
        compose.setContent { AppTheme(dark = false) { ActivityItemRow(item = item, onClick = {}) } }
        compose.onNodeWithText("Lent to Priya · UPI", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Not spending", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("₹2,500", useUnmergedTree = true).assertExists()
    }

    private val moneyIn = ExpenseWithAccount(
        expense = Expense(
            id = 8, amountMinor = 200_000, direction = Direction.CREDIT, counterparty = "Rahul Menon", category = Category.OTHER,
            occurredAt = nov(16, 9, 12), source = ExpenseSource.SMS, status = ExpenseStatus.ADDED, paidWith = PaidWith.UPI,
            myShareMinor = 200_000,
        ),
        account = null,
    )

    private val paidBack = LendLabel.PaidBack(personId = 2, name = "Rahul Menon", shortName = "Rahul", loanIds = listOf(5), amountMinor = 200_000)

    @Test fun moneyInThatPaidALoanBackIsAPaidBackRowWithTheCashIcon() {
        val item = moneyIn.toActivityItem(lendLabels = mapOf(8L to paidBack))
        assertEquals(ActivityItemDetail.PaidBack("Rahul", PaidWithLabel.Method(PaidWith.UPI)), item.detail)
        assertEquals(AppIcon.Cash, item.icon)
        assertEquals(200_000L, item.amountPaise)
        // Plain money in stays as it was.
        assertEquals(ActivityItemDetail.MoneyIn(PaidWithLabel.Method(PaidWith.UPI)), moneyIn.toActivityItem().detail)
    }

    @Test fun thePaidBackRowSaysWhoPaidAndNotSpending() {
        val item = moneyIn.toActivityItem(lendLabels = mapOf(8L to paidBack))
        compose.setContent { AppTheme(dark = false) { ActivityItemRow(item = item, onClick = {}) } }
        compose.onNodeWithText("Rahul paid you back · UPI", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("+₹2,000", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Not spending", useUnmergedTree = true).assertExists()
    }

    @Test fun withoutItsLoanTheRowSaysLentToAFriend() {
        val item = lent.toActivityItem()
        compose.setContent { AppTheme(dark = false) { ActivityItemRow(item = item, onClick = {}) } }
        compose.onNodeWithText("Lent to a friend · UPI", useUnmergedTree = true).assertExists()
    }

    // ---- 1.0.0 part E1 (spec-E.md b1, b11): money in marked as borrowed. ----

    private val borrowedLabel = LendLabel.Borrowed(personId = 4, name = "Sneha Rao", shortName = "Sneha", loanId = 9, note = "Rent share")

    @Test fun moneyInMarkedAsBorrowedIsABorrowedRowWithTheCashIcon() {
        val item = moneyIn.toActivityItem(lendLabels = mapOf(8L to borrowedLabel))
        assertEquals(ActivityItemDetail.Borrowed("Sneha", PaidWithLabel.Method(PaidWith.UPI)), item.detail)
        assertEquals(AppIcon.Cash, item.icon)
        assertEquals(200_000L, item.amountPaise)
    }

    @Test fun theBorrowedRowSaysFromWhomAndNotSpending() {
        val item = moneyIn.toActivityItem(lendLabels = mapOf(8L to borrowedLabel))
        compose.setContent { AppTheme(dark = false) { ActivityItemRow(item = item, onClick = {}) } }
        compose.onNodeWithText("Borrowed from Sneha · UPI", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("+₹2,000", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Not spending", useUnmergedTree = true).assertExists()
    }

    // ---- 1.0.0 part I4 (spec-I.md b1, b12; I 275, I 276): money in that counts as income. ----

    private val salary = moneyIn.copy(
        expense = moneyIn.expense.copy(
            id = 11, amountMinor = 8_500_000, counterparty = "Bluepeak Software Pvt Ltd", category = Category.SALARY,
            paidWith = PaidWith.BANK_TRANSFER,
        ),
        account = Account(id = 1, bank = "HDFC Bank", type = AccountType.BANK_ACCOUNT, last4 = "4521", firstSeenAt = nov(1)),
    )

    private val hdfc = PaidWithLabel.Account("HDFC Bank", "4521")

    private fun ExpenseWithAccount.with(change: Expense.() -> Expense) = copy(expense = expense.change())

    @Test fun moneyInThatCountsAsIncomeIsAnIncomeRowWithItsCategorysIcon() {
        val item = salary.toActivityItem(openCurrency = "INR")
        assertEquals(ActivityItemDetail.Income(Category.SALARY, hdfc), item.detail)
        assertEquals(AppIcon.Bank, item.icon)
        assertEquals(8_500_000L, item.amountPaise)
        assertEquals("Bluepeak Software Pvt Ltd", item.title)
    }

    /** The one rule: what no income figure counts keeps the look of money in. */
    @Test fun whatDoesNotCountKeepsTheMoneyInRow() {
        val plain = ActivityItemDetail.MoneyIn(hdfc)
        assertEquals("a list with no currency", plain, salary.toActivityItem().detail)
        assertEquals("another currency open", plain, salary.toActivityItem(openCurrency = "USD").detail)
        assertEquals("deleted", plain, salary.with { copy(status = ExpenseStatus.IGNORED) }.toActivityItem(openCurrency = "INR").detail)
        assertEquals("not an income category", plain, salary.with { copy(category = Category.OTHER) }.toActivityItem(openCurrency = "INR").detail)
        val off = salary.copy(account = salary.account!!.copy(tracked = false))
        assertEquals("an account switched off", plain, off.toActivityItem(openCurrency = "INR").detail)
        val out = salary.with { copy(direction = Direction.DEBIT) }.toActivityItem(openCurrency = "INR").detail
        assertTrue("money out: $out", out !is ActivityItemDetail.Income && out !is ActivityItemDetail.MoneyIn)
    }

    @Test fun whatLendingSaysWinsOverIncome() {
        val paid = salary.toActivityItem(lendLabels = mapOf(11L to paidBack), openCurrency = "INR").detail
        assertEquals(ActivityItemDetail.PaidBack("Rahul", hdfc), paid)
        val taken = salary.toActivityItem(lendLabels = mapOf(11L to borrowedLabel), openCurrency = "INR").detail
        assertEquals(ActivityItemDetail.Borrowed("Sneha", hdfc), taken)
    }

    @Test fun theIncomeRowNamesItsCategoryAndSaysIncomeInOneSentence() {
        val item = salary.toActivityItem(openCurrency = "INR")
        var taps = 0
        compose.setContent { AppTheme(dark = false) { ActivityItemRow(item = item, onClick = { taps++ }) } }
        compose.onNodeWithText("Salary · HDFC Bank ••4521", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("+₹85,000", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Income", useUnmergedTree = true).assertExists()
        compose.onNodeWithContentDescription("Bluepeak Software Pvt Ltd, salary, HDFC Bank ••4521, plus ₹85,000, income")
            .assertHasClickAction()
            .performClick()
        assertEquals(1, taps)
    }

    @Test fun incomeThatNamesNobodyIsTitledWithItsCategoryAndSaysItOnce() {
        val item = salary.with { copy(counterparty = null) }.toActivityItem(openCurrency = "INR")
        compose.setContent { AppTheme(dark = false) { ActivityItemRow(item = item, onClick = {}) } }
        compose.onNodeWithContentDescription("Salary, HDFC Bank ••4521, plus ₹85,000, income").assertExists()
    }

    /** Read by its own currency's name in a list of it. */
    @Test fun dollarIncomeIsReadInDollars() {
        val item = salary.with { copy(currency = "USD", amountMinor = 120_000, category = Category.OTHER_INCOME, counterparty = "Harbor Labs") }
            .toActivityItem(openCurrency = "USD")
        compose.setContent { AppTheme(dark = false) { ActivityItemRow(item = item, onClick = {}) } }
        compose.onNodeWithContentDescription("Harbor Labs, other income, HDFC Bank ••4521, plus 1,200 US dollars, income").assertExists()
    }
}
