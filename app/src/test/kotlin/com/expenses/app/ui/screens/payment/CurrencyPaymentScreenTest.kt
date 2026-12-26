package com.expenses.app.ui.screens.payment

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.ui.format.LocalOpenCurrency
import com.expenses.app.ui.theme.AppTheme
import com.expenses.parser.Direction
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 1.0.0 part G (S18; design/spec/README.md G 216 to G 228) as the person sees it: Add expense's chips, label and the
 * fields hidden outside rupees; "Use US dollars"; the decimals line; Expense added naming rupees; Expense detail's moved
 * and not-added blocks, the "Moved to" row and no Counted in for dollars; Needs review's currency line and "Add US
 * dollars" in Save's place.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
class CurrencyPaymentScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 11, 16)
    private val addEvents = mutableListOf<AddExpenseEvent>()
    private val detailEvents = mutableListOf<ExpenseDetailEvent>()
    private val reviewEvents = mutableListOf<NeedsReviewEvent>()
    private val form = AddExpenseUiState.empty(today).copy(currencies = listOf(Expense.INR, "USD"), canTakePhoto = true)

    private fun show(open: String = Expense.INR, content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalOpenCurrency provides open) {
                AppTheme(dark = false, reducedMotion = true) { content() }
            }
        }
    }

    private fun shows(vararg texts: String) = texts.forEach {
        compose.onNodeWithText(it, useUnmergedTree = true).performScrollTo().assertExists()
    }

    /** For Expense detail, whose page fits the test screen without scrolling. */
    private fun has(vararg texts: String) = texts.forEach { compose.onNodeWithText(it, useUnmergedTree = true).assertExists() }

    private fun hides(vararg texts: String) = texts.forEach { compose.onNodeWithText(it, useUnmergedTree = true).assertDoesNotExist() }

    private fun addExpense(state: AddExpenseUiState) = show {
        AddExpenseScreen(state = state, onEvent = { addEvents += it }, focusAmount = false)
    }

    /** G 216: in dollars, the label says so; only Cash and Card; no Paid by, Split this or Count it in. */
    @Test fun inDollarsTheFormHasOnlyWhatDollarsCanDo() {
        addExpense(form.copy(currency = "USD", paidWith = PaidWith.CASH))
        shows("AMOUNT IN US DOLLARS", "Cash", "Card")
        hides("UPI", "Paid by", "Split this", "Count it in")
    }

    /** G 217: in rupees with dollars added, the label names rupees and everything is back. */
    @Test fun inRupeesWithTheChipsEverythingIsThere() {
        addExpense(form)
        shows("AMOUNT IN RUPEES", "UPI", "Split this")
    }

    @Test fun withOneCurrencyThereAreNoChipsAndTheLabelIsAsBefore() {
        addExpense(form.copy(currencies = listOf(Expense.INR)))
        hides("AMOUNT IN RUPEES", "INR", "USD")
        compose.onNode(hasContentDescription("US dollars")).assertDoesNotExist()
    }

    @Test fun aChipIsARadioButtonThatChoosesItsCurrency() {
        addExpense(form)
        compose.onNode(hasContentDescription("US dollars") and hasClickAction()).performScrollTo().performClick()
        assertEquals(listOf<AddExpenseEvent>(AddExpenseEvent.CurrencyChosen("USD")), addEvents)
    }

    /** G 219: "This bill looks like US dollars." and the Ghost "Use US dollars". */
    @Test fun aBillInAnAddedCurrencyOffersToUseIt() {
        addExpense(
            form.copy(
                photo = PhotoUi.Filled(FilledNote.ALL), photoName = "a.jpg", whatFor = "Harbour Cafe", category = Category.FOOD,
                billCurrency = "USD", photoFilled = setOf(PhotoField.WHAT_FOR, PhotoField.CATEGORY),
            ),
        )
        shows("This bill looks like US dollars.")
        compose.onNode(hasText("Use US dollars") and hasClickAction()).performScrollTo().performClick()
        assertTrue(AddExpenseEvent.UseBillCurrency in addEvents)
    }

    @Test fun decimalsCutBySwitchingAreSaid() {
        addExpense(form.copy(currency = "JPY", currencies = listOf(Expense.INR, "JPY"), amountText = "12", decimalsCut = true))
        shows("Japanese yen have no decimals")
    }

    /** G 218: saved in rupees while dollars are open. */
    @Test fun expenseAddedNamesTheCurrencyWhenItIsNotTheOpenOne() {
        val added = ExpenseAddedUiState.Shown(
            expenseId = 1, merchant = null, amountMinor = 18_000, category = Category.TRAVEL, account = null, paidWith = PaidWith.CASH,
            scope = ExpenseScope.ME, month = YearMonth.of(2026, 11), monthTotalMinor = 1_842_000, currency = Expense.INR,
        )
        show(open = "USD") { ExpenseAddedScreen(state = added, onEvent = {}) }
        shows("₹180 is in your expenses in rupees.")
    }

    @Test fun expenseAddedInTheOpenCurrencyIsAsBefore() {
        val added = ExpenseAddedUiState.Shown(
            expenseId = 1, merchant = null, amountMinor = 18_000, category = Category.TRAVEL, account = null, paidWith = PaidWith.CASH,
            scope = ExpenseScope.ME, month = YearMonth.of(2026, 11), monthTotalMinor = 1_842_000, currency = Expense.INR,
        )
        show { ExpenseAddedScreen(state = added, onEvent = {}) }
        shows("₹180 is in your expenses.")
    }

    private fun detail(state: ExpenseDetailUiState) = show { ExpenseDetailScreen(state = state, onEvent = { detailEvents += it }) }

    private val swiggy = PaymentSamples.expenseDetail as ExpenseDetailUiState.Shown

    /** G 224: the row after the list card, which moves the payment. */
    @Test fun aRupeePaymentOffersMovedToUsDollars() {
        detail(swiggy.copy(moveTo = listOf("USD")))
        has("Moved to US dollars", "A forex card load or cash for a trip. Not counted as spending.")
        compose.onNode(hasText("Moved to US dollars") and hasClickAction()).performClick()
        assertEquals(listOf<ExpenseDetailEvent>(ExpenseDetailEvent.MoveTo), detailEvents)
    }

    @Test fun withMoreCurrenciesTheRowAsksWhichAndTheSheetListsThem() {
        detail(swiggy.copy(moveTo = listOf("USD", "EUR"), choosingMoveTo = true))
        has("Moved to another currency", "Moved to which currency?", "US dollar", "Euro")
        compose.onNode(hasText("Euro") and hasClickAction()).performClick()
        assertTrue(ExpenseDetailEvent.MovedToChosen("EUR") in detailEvents)
    }

    /** G 225: one Tag, the block with "Not moved", no Counted in and only "Delete expense". */
    @Test fun aMovedPaymentSaysSoAndCanBeNotMoved() {
        detail(swiggy.copy(details = swiggy.details.copy(status = ExpenseStatus.MOVED, movedTo = "USD"), lendable = false))
        has("MOVED", "Moved to US dollars, so not counted in November.", "Delete expense")
        hides("Counted in November", "Split this expense", "Lent to a friend")
        compose.onNode(hasText("Not moved") and hasClickAction()).assertHasClickAction().performClick()
        assertEquals(listOf<ExpenseDetailEvent>(ExpenseDetailEvent.NotMoved), detailEvents)
    }

    /** G 221: in dollars not added: the block, "Add US dollars", no Counted in, only Delete. */
    @Test fun aPaymentInACurrencyNotAddedOffersToAddIt() {
        detail(
            swiggy.copy(
                details = swiggy.details.copy(currency = "USD", amountMinor = 1_250),
                notAddedCurrency = "USD",
                lendable = false,
            ),
        )
        has("In US dollars, so not counted in November.", "Add US dollars to count it there, or to lend it.", "Delete expense")
        hides("Lent to a friend", "Split this expense")
        compose.onNodeWithText("Not in rupees", substring = true).assertDoesNotExist()
        compose.onNode(hasText("Add US dollars") and hasClickAction()).performClick()
        assertEquals(listOf<ExpenseDetailEvent>(ExpenseDetailEvent.AddCurrency), detailEvents)
    }

    /** G 220: dollars added: no Counted in row. */
    @Test fun aDollarPaymentHasNoCountedInRow() {
        detail(swiggy.copy(details = swiggy.details.copy(currency = "USD", amountMinor = 5_410), lendable = true))
        has("\$54.10", "Lent to a friend")
        compose.onNodeWithText("Not in rupees", substring = true).assertDoesNotExist()
        hides("Just you", "Just me")
    }

    private val review = PaymentSamples.needsReview as NeedsReviewUiState.Shown

    /** G 228: the line and "$" before the amount; Save stays. */
    @Test fun aDollarMessageSaysItsCurrency() {
        show {
            NeedsReviewScreen(
                state = review.copy(form = review.form!!.copy(amountText = "25", messageCurrency = "USD", currency = "USD")),
                onEvent = { reviewEvents += it },
            )
        }
        shows("This message is in US dollars.", "Save")
        compose.onNodeWithText("\$25", useUnmergedTree = true).assertExists()
    }

    @Test fun notAddedAddUsDollarsTakesSavesPlace() {
        show {
            NeedsReviewScreen(
                state = review.copy(form = review.form!!.copy(amountText = "", messageCurrency = "USD", canSave = false)),
                onEvent = { reviewEvents += it },
            )
        }
        shows("This message is in US dollars. Add US dollars to keep it, or skip it.")
        hides("Save")
        compose.onNode(hasText("Add US dollars") and hasClickAction()).performScrollTo().performClick()
        assertEquals(listOf<NeedsReviewEvent>(NeedsReviewEvent.AddCurrency), reviewEvents)
    }

    @Test fun aSignTheAppCannotNameIsAnotherCurrency() {
        show {
            NeedsReviewScreen(
                state = review.copy(form = review.form!!.copy(messageCurrency = UNKNOWN_MESSAGE_CURRENCY)),
                onEvent = {},
            )
        }
        shows("This message is in another currency.", "Save")
    }

    // ---- W9 review ----

    /** BW9-2 (spec-G.md decision 7, R12): Add to expenses for a dollar payment has no Count it in; rupees still do. */
    @Test fun addToExpensesOutsideRupeesHasNoCountItIn() {
        val form = PaymentSamples.addToExpenses as AddToExpensesUiState.Form
        show { AddToExpensesScreen(state = form.copy(currency = "USD", amountMinor = 1_299), onEvent = {}) }
        shows("\$12.99")
        hides("COUNT IT IN", "Family")
    }

    @Test fun addToExpensesInRupeesHasCountItIn() {
        show { AddToExpensesScreen(state = PaymentSamples.addToExpenses, onEvent = {}) }
        shows("COUNT IT IN", "Family")
    }

    /** BW9-2: Expense detail's Edit has no Count it in for a dollar payment, nor for a moved one (G 225). */
    @Test fun expenseDetailsEditOutsideRupeesHasNoCountItIn() {
        val edit = PaymentSamples.expenseDetailEdit as ExpenseDetailUiState.Shown
        show { ExpenseDetailScreen(state = edit.copy(details = edit.details.copy(currency = "USD", amountMinor = 5_410)), onEvent = {}) }
        hides("COUNT IT IN")
    }

    @Test fun expenseDetailsEditOfAMovedPaymentHasNoCountItIn() {
        val edit = PaymentSamples.expenseDetailEdit as ExpenseDetailUiState.Shown
        show { ExpenseDetailScreen(state = edit.copy(details = edit.details.copy(status = ExpenseStatus.MOVED, movedTo = "USD")), onEvent = {}) }
        hides("COUNT IT IN")
    }

    @Test fun expenseDetailsEditInRupeesHasCountItIn() {
        show { ExpenseDetailScreen(state = PaymentSamples.expenseDetailEdit, onEvent = {}) }
        shows("COUNT IT IN")
    }

    /** BW9-7 (spec-G.md b10; not drawn): money in, in a currency not added, says so with its own words and "Add US dollars". */
    @Test fun moneyInInACurrencyNotAddedOffersToAddIt() {
        detail(
            swiggy.copy(
                details = swiggy.details.copy(currency = "USD", amountMinor = 20_000, direction = Direction.CREDIT, merchant = "Sam Lee"),
                notAddedCurrency = "USD",
                borrowableOnceAdded = true,
                lendable = false,
            ),
        )
        has("In US dollars, so not counted in November.", "Add US dollars to list it there, or to mark it as borrowed.")
        hides("Add US dollars to count it there, or to lend it.", "Add US dollars to list it there.", "Borrowed from a friend")
        compose.onNode(hasText("Add US dollars") and hasClickAction()).performClick()
        assertEquals(listOf<ExpenseDetailEvent>(ExpenseDetailEvent.AddCurrency), detailEvents)
    }

    /** G 221c: a refund to a credit card or a wallet can never be marked as borrowed, so the line ends before it. */
    @Test fun aRefundInACurrencyNotAddedIsOnlyListed() {
        detail(
            swiggy.copy(
                details = swiggy.details.copy(currency = "USD", amountMinor = 2_499, direction = Direction.CREDIT, merchant = "Amazon"),
                notAddedCurrency = "USD",
                borrowableOnceAdded = false,
                lendable = false,
            ),
        )
        has("In US dollars, so not counted in November.", "Add US dollars to list it there.", "Delete expense")
        hides("Add US dollars to list it there, or to mark it as borrowed.", "Add US dollars to count it there, or to lend it.")
        compose.onNode(hasText("Add US dollars") and hasClickAction()).performClick()
        assertEquals(listOf<ExpenseDetailEvent>(ExpenseDetailEvent.AddCurrency), detailEvents)
    }

    /**
     * BW9-10 (spec-G.md "Accessibility names"): Expense added reads a payment's amounts by its currency's name when that is
     * not the open one: an AED payment added with rupees open, a yen one with US dollars open.
     */
    @Test fun expenseAddedReadsItsAmountsByTheirCurrencysName() {
        val dirhams = ExpenseAddedUiState.Shown(
            expenseId = 1, merchant = null, amountMinor = 5_000, category = Category.TRAVEL, account = null, paidWith = PaidWith.CASH,
            scope = ExpenseScope.ME, month = YearMonth.of(2026, 11), monthTotalMinor = 124_000, currency = "AED",
        )
        show(open = Expense.INR) { ExpenseAddedScreen(state = dirhams, onEvent = {}) }
        compose.onNodeWithContentDescription("50 UAE dirhams is in your expenses", substring = true, useUnmergedTree = true).assertExists()
        compose.onNodeWithContentDescription("1,240 UAE dirhams", substring = true, useUnmergedTree = true).assertExists()
    }

    @Test fun expenseAddedInYenWithDollarsOpenReadsYen() {
        val yen = ExpenseAddedUiState.Shown(
            expenseId = 1, merchant = "Lawson", amountMinor = 4_500, category = Category.FOOD, account = null, paidWith = PaidWith.CASH,
            scope = ExpenseScope.ME, month = YearMonth.of(2026, 11), monthTotalMinor = 4_500, currency = "JPY",
        )
        show(open = "USD") { ExpenseAddedScreen(state = yen, onEvent = {}) }
        compose.onAllNodes(hasContentDescription("4,500 Japanese yen", substring = true), useUnmergedTree = true)
            .fetchSemanticsNodes().let { assertTrue("read by name: ${it.size}", it.isNotEmpty()) }
    }

    /**
     * BW9-9 (spec-G.md "Accessibility names"): the rupee chip is read "Rupees", as the amount's label names them, never
     * "Indian rupees" (the Tag's word); dollars stay "US dollars".
     */
    @Test fun theRupeeChipIsReadRupees() {
        addExpense(form)
        compose.onNode(hasContentDescription("Rupees") and hasClickAction()).assertExists()
        compose.onNode(hasContentDescription("Indian rupees") and hasClickAction()).assertDoesNotExist()
        compose.onNode(hasContentDescription("US dollars") and hasClickAction()).assertExists()
    }
}
