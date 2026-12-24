package com.expenses.app.preview.screens

import androidx.compose.runtime.Composable
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.PaidWith
import com.expenses.app.preview.PreviewEntry
import com.expenses.app.ui.screens.income.IncomeSamples
import com.expenses.app.ui.screens.payment.AddExpenseScreen
import com.expenses.app.ui.screens.payment.AddExpenseUiState
import com.expenses.app.ui.screens.payment.AlreadyIncome
import com.expenses.app.ui.screens.payment.ExpenseAddedScreen
import com.expenses.app.ui.screens.payment.ExpenseAddedUiState
import java.time.LocalDate

/**
 * Add income (1.0.0 part I, build/keep/v1.0.0/spec-I.md b5; design/spec/v1.0.0 I 266 to I 274; S22), one entry per drawn
 * state, named after the design's number. The sample is [IncomeSamples]: Monday 16 Nov 2026. The form is drawn with the
 * keyboard down; I 266's keyboard is the phone's own.
 *
 * The frames of Add expense this step changes (the switch first, everything under it 56 lower) keep their own names:
 * "photo-f158-…" to "photo-f175-…", "payment-g216-…", "payment-g217-…" and "payment-g219-…"; B 33 (Add expense from the
 * quick add tile) is I 266's form.
 *
 * Not drawn (build/keep/v1.0.0/not-drawn.md, "Build S22"): "income-i266-with-family-chosen" (the switch is there with
 * Family chosen), "income-i270-no-payer", "income-i271-rupees-chosen" (rupees chosen while dollars are open),
 * "income-i274-no-payer", "income-i274-us-dollars" (an income saved in dollars while rupees are open) and
 * "income-i274-rupees-dollars-open" (in rupees while dollars are open).
 */
val addIncomePreviews: List<PreviewEntry> = listOf(
    form("income-i266-add-expense-with-the-switch", Empty.copy(income = false)),
    form("income-i267-add-income-empty", Empty),
    form("income-i268-add-income-filled", FromMom),
    form("income-i269-add-income-no-amount", Empty.copy(amountError = true)),
    form("income-i270-add-income-already-in-your-income", AlreadyIn),
    PreviewEntry(name = "income-i271-add-income-in-us-dollars", fullScreen = true) { InUsd { Form(InDollars) } },
    PreviewEntry(name = "income-i272-add-income-at-the-largest-text", fullScreen = true) {
        FontScale(LARGEST_FONT_SCALE) { Form(FromMom) }
    },
    // Opened from Your month, the form stays a page with Back (spec-J.md R38).
    PreviewEntry(name = "income-i273-add-income-from-a-past-month", fullScreen = true) {
        AddExpenseScreen(state = Empty.copy(date = LocalDate.of(2026, 10, 31)), onEvent = {}, focusAmount = false)
    },
    added("income-i274-added-to-november-income", MomAdded),
    // Not drawn.
    form("income-i266-with-family-chosen", Empty.copy(income = false, scope = ExpenseScope.FAMILY)),
    form("income-i270-no-payer", AlreadyIn.copy(alreadyIncome = AlreadyIn.alreadyIncome?.copy(payer = null))),
    PreviewEntry(name = "income-i271-rupees-chosen", fullScreen = true) {
        InUsd { Form(FromMom.copy(currencies = listOf(Expense.INR, "USD"))) }
    },
    added("income-i274-no-payer", MomAdded.copy(merchant = null)),
    added("income-i274-us-dollars", DollarsAdded),
    PreviewEntry(name = "income-i274-rupees-dollars-open", fullScreen = true) {
        InUsd { ExpenseAddedScreen(state = MomAdded, onEvent = {}) }
    },
)

private fun form(name: String, state: AddExpenseUiState) = PreviewEntry(name = name, fullScreen = true) { Form(state) }

private fun added(name: String, state: ExpenseAddedUiState.Shown) =
    PreviewEntry(name = name, fullScreen = true) { ExpenseAddedScreen(state = state, onEvent = {}) }

@Composable
private fun Form(state: AddExpenseUiState) = AddTabForm(state)

/** I 267: Income chosen on an empty form. */
private val Empty: AddExpenseUiState
    get() = AddExpenseUiState.empty(IncomeSamples.today).copy(canTakePhoto = true, income = true)

/** I 268: Mom's ₹2,000 by UPI, Pocket money guessed from "Mom". */
private val FromMom: AddExpenseUiState
    get() = Empty.copy(amountText = "2000", whatFor = "Mom", incomeCategory = Category.POCKET_MONEY, cameInAs = PaidWith.UPI)

/** I 270: Bluepeak's salary typed by hand, which was read from the bank's message already. */
private val AlreadyIn: AddExpenseUiState
    get() = Empty.copy(
        amountText = "85000",
        whatFor = "Bluepeak Software",
        incomeCategory = Category.SALARY,
        cameInAs = PaidWith.BANK_TRANSFER,
        date = IncomeSamples.bluepeak.day,
        alreadyIncome = with(IncomeSamples.bluepeak) { AlreadyIncome(amountMinor, currency, payer, day) },
    )

/** I 271: $1,200 from Harbor Labs while US dollars are open. */
private val InDollars: AddExpenseUiState
    get() = Empty.copy(
        amountText = "1200",
        whatFor = IncomeSamples.harborLabs.payer,
        cameInAs = PaidWith.BANK_TRANSFER,
        date = IncomeSamples.harborLabs.day,
        currency = "USD",
        currencies = listOf(Expense.INR, "USD"),
    )

/** I 274: Mom's ₹2,000 added; November's income is ₹87,000 with it. */
private val MomAdded: ExpenseAddedUiState.Shown
    get() = ExpenseAddedUiState.Shown(
        expenseId = 1,
        merchant = "Mom",
        amountMinor = 200_000,
        category = Category.POCKET_MONEY,
        account = null,
        paidWith = PaidWith.UPI,
        scope = ExpenseScope.ME,
        month = IncomeSamples.november,
        monthTotalMinor = IncomeSamples.NOVEMBER_INCOME_AFTER_MOM_MINOR,
        income = true,
    )

/** Not drawn: Harbor Labs' $1,200 saved in dollars. */
private val DollarsAdded: ExpenseAddedUiState.Shown
    get() = MomAdded.copy(
        merchant = IncomeSamples.harborLabs.payer,
        amountMinor = IncomeSamples.harborLabs.amountMinor,
        category = Category.OTHER_INCOME,
        paidWith = PaidWith.BANK_TRANSFER,
        monthTotalMinor = IncomeSamples.harborLabs.amountMinor,
        currency = "USD",
    )
