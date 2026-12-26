package com.expenses.app.preview.screens

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.unit.dp
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.preview.PreviewEntry
import com.expenses.app.ui.screens.currency.KeepApartAsk
import com.expenses.app.ui.screens.payment.AddExpenseUiState
import com.expenses.app.ui.screens.payment.AddToExpensesScreen
import com.expenses.app.ui.screens.payment.AddToExpensesUiState
import com.expenses.app.ui.screens.payment.ExpenseAddedScreen
import com.expenses.app.ui.screens.payment.ExpenseAddedUiState
import com.expenses.app.ui.screens.payment.ExpenseDetailScreen
import com.expenses.app.ui.screens.payment.ExpenseDetailUiState
import com.expenses.app.ui.screens.payment.ExpenseDetails
import com.expenses.app.ui.screens.payment.ExpenseEdit
import com.expenses.app.ui.screens.payment.NeedsReviewScreen
import com.expenses.app.ui.screens.payment.NeedsReviewUiState
import com.expenses.app.ui.screens.payment.PaymentAccount
import com.expenses.app.ui.screens.payment.PaymentSamples
import com.expenses.app.ui.screens.payment.PaymentTime
import com.expenses.app.ui.screens.payment.ReviewEntry
import com.expenses.app.ui.screens.payment.ReviewForm
import com.expenses.app.ui.screens.stats.StatsExportMessage
import com.expenses.app.ui.screens.stats.StatsSamples
import com.expenses.app.ui.screens.stats.StatsScreen
import com.expenses.parser.Direction
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * The payment screens with currencies (1.0.0 part G, S18; design/spec/README.md G 212 to G 228), one entry per state they
 * draw, named after the design's number: Add expense's chips in dollars (G 216) and rupees (G 217), Expense added in
 * rupees while dollars are open (G 218), Expense detail of a dollar payment (G 220) and of one in dollars not added
 * (G 221), "Moved to US dollars" on a forex load (G 224), a moved payment (G 225), "Moved to which currency?" (G 227),
 * Needs review with a message in dollars (G 228) and the export's Saved bar (G 212, scrolled to the end as 89). G 219
 * and H 245 are with the photo previews. Not drawn: "payment-g216-cents-cut" (decimals cut by a chip), "payment-g221-
 * keep-apart" (the question before Add US dollars), "payment-g228-not-added" and "payment-g228-another-currency" (b8).
 * Drawn since: "payment-g221c-a-refund-in-us-dollars-not-added", "payment-g221-money-in-not-added" as G 221b, and
 * "payment-g228d-needs-review-money-that-came-in".
 * Not drawn when built (W9 review): "payment-g221-money-in-not-added" (money in, in a currency not added, BW9-7),
 * "payment-g220-edit-us-dollars" (Edit with no Count it in, BW9-2) and "payment-g223-add-to-expenses-us-dollars" (Add
 * to expenses for a dollar payment, no Count it in, BW9-2).
 */
val currencyPaymentPreviews: List<PreviewEntry> = listOf(
    PreviewEntry(name = "payment-g216-add-expense-us-dollars", fullScreen = true) { InUsd { AddTabForm(DollarsForm) } },
    PreviewEntry(name = "payment-g217-add-expense-rupees-chosen", fullScreen = true) {
        InUsd { AddTabForm(RupeesForm, scrolled = 136.dp) }
    },
    PreviewEntry(name = "payment-g216-cents-cut", fullScreen = true) {
        InUsd { AddTabForm(DollarsForm.copy(currency = "JPY", currencies = listOf(Expense.INR, "USD", "JPY"), amountText = "12", decimalsCut = true)) }
    },
    PreviewEntry(name = "payment-g218-expense-added-saved-in-rupees", fullScreen = true) {
        InUsd { ExpenseAddedScreen(state = AutoAdded, onEvent = {}) }
    },
    PreviewEntry(name = "payment-g220-expense-detail-us-dollars", fullScreen = true) {
        InUsd { ExpenseDetailScreen(state = WholeFoods, onEvent = {}) }
    },
    PreviewEntry(name = "payment-g221-expense-detail-us-dollars-not-added", fullScreen = true) {
        ExpenseDetailScreen(state = AmazonNotAdded, onEvent = {})
    },
    PreviewEntry(name = "payment-g221-keep-apart", fullScreen = true) {
        ExpenseDetailScreen(state = AmazonNotAdded.copy(addingCurrency = KeepApartAsk("USD", moving = 1)), onEvent = {})
    },
    PreviewEntry(name = "payment-g221-money-in-not-added", fullScreen = true) {
        ExpenseDetailScreen(state = MoneyInNotAdded, onEvent = {})
    },
    PreviewEntry(name = "payment-g221c-a-refund-in-us-dollars-not-added", fullScreen = true) {
        ExpenseDetailScreen(state = RefundNotAdded, onEvent = {})
    },
    PreviewEntry(name = "payment-g220-edit-us-dollars", fullScreen = true) {
        InUsd { ExpenseDetailScreen(state = WholeFoodsEditing, onEvent = {}) }
    },
    PreviewEntry(name = "payment-g223-add-to-expenses-us-dollars", fullScreen = true) {
        InUsd { AddToExpensesScreen(state = NetflixToAdd, onEvent = {}) }
    },
    PreviewEntry(name = "payment-g224-expense-detail-a-rupee-forex-load", fullScreen = true) {
        ExpenseDetailScreen(state = ForexLoad, onEvent = {})
    },
    PreviewEntry(name = "payment-g225-expense-detail-moved", fullScreen = true) {
        ExpenseDetailScreen(
            state = ForexLoad.copy(details = ForexLoad.details.copy(status = ExpenseStatus.MOVED, movedTo = "USD"), moveTo = emptyList(), lendable = false),
            onEvent = {},
        )
    },
    PreviewEntry(name = "payment-g227-moved-to-which-currency", fullScreen = true) {
        ExpenseDetailScreen(state = ForexLoad.copy(moveTo = listOf("USD", "AED", "EUR"), choosingMoveTo = true), onEvent = {})
    },
    PreviewEntry(name = "payment-g228-needs-review-a-message-in-us-dollars", fullScreen = true) {
        NeedsReviewScreen(state = DollarReview, onEvent = {})
    },
    PreviewEntry(name = "payment-g228-not-added", fullScreen = true) {
        NeedsReviewScreen(state = DollarReview.withForm { it.copy(canSave = false) }, onEvent = {})
    },
    PreviewEntry(name = "payment-g228-another-currency", fullScreen = true) {
        NeedsReviewScreen(
            state = DollarReview.withForm { it.copy(amountText = "", currency = Expense.INR, messageCurrency = "XXX") },
            onEvent = {},
        )
    },
    PreviewEntry(name = "payment-g228d-needs-review-money-that-came-in", fullScreen = true) {
        NeedsReviewScreen(state = MoneyInReview, onEvent = {})
    },
    PreviewEntry(name = "stats-g212-statistics-export-us-dollars", fullScreen = true) {
        InUsd { StatsAtTheEnd() }
    },
)

private val today: LocalDate = LocalDate.of(2026, 11, 16)

/** G 216: dollars open, so the form starts in dollars: Cash and Card only, no Paid by, Split this or Count it in. */
private val DollarsForm: AddExpenseUiState = AddExpenseUiState.empty(today).copy(
    currency = "USD",
    currencies = listOf(Expense.INR, "USD"),
    category = Category.OTHER,
    paidWith = PaidWith.CASH,
)

/** G 217: the rupee chip chosen on the same form: Paid by, UPI and Split this are back. */
private val RupeesForm: AddExpenseUiState = DollarsForm.copy(currency = Expense.INR)

/** G 218: ₹180 by hand for Travel in cash while dollars are open; November in rupees at ₹18,420. */
private val AutoAdded: ExpenseAddedUiState.Shown = ExpenseAddedUiState.Shown(
    expenseId = 1,
    merchant = null,
    amountMinor = 18_000,
    category = Category.TRAVEL,
    account = null,
    paidWith = PaidWith.CASH,
    scope = ExpenseScope.ME,
    month = november,
    monthTotalMinor = 1_842_000,
    currency = Expense.INR,
)

/** The shared look of the dollar detail pages: an SMS from a card, read in November. */
private fun dollarDetails(merchant: String, amountMinor: Long, category: Category, at: LocalDateTime, message: String) = ExpenseDetails(
    source = ExpenseSource.SMS,
    status = ExpenseStatus.ADDED,
    direction = Direction.DEBIT,
    merchant = merchant,
    amountMinor = amountMinor,
    currency = "USD",
    category = category,
    scope = ExpenseScope.ME,
    note = null,
    time = PaymentTime(at = at, today = today),
    account = PaymentAccount(name = "ICICI", type = AccountType.CREDIT_CARD, last4 = "4521", upiId = null),
    paidWith = PaidWith.CARD,
    originalMessage = message,
    month = november,
)

/** G 220: $54.10 at Whole Foods with dollars added: no Counted in, "Lent to a friend" and "Delete expense". */
private val WholeFoods: ExpenseDetailUiState.Shown = ExpenseDetailUiState.Shown(
    details = dollarDetails(
        "Whole Foods", 5_410, Category.GROCERIES, LocalDateTime.of(2026, 11, 14, 18, 40),
        "USD 54.10 spent on ICICI Bank Card XX4521 at WHOLE FOODS on 14-11-26",
    ),
    edit = null,
    confirmingDelete = false,
    lendable = true,
)

/** G 221: $12.50 at Amazon today with dollars not added: the block with "Add US dollars", then only "Delete expense". */
private val AmazonNotAdded: ExpenseDetailUiState.Shown = ExpenseDetailUiState.Shown(
    details = dollarDetails(
        "Amazon", 1_250, Category.SHOPPING, LocalDateTime.of(2026, 11, 16, 9, 12),
        "USD 12.50 spent on HDFC card XX4521 at AMAZON on 16-11-26",
    ).copy(account = PaymentAccount(name = "HDFC", type = AccountType.CREDIT_CARD, last4 = "4521", upiId = null)),
    edit = null,
    confirmingDelete = false,
    lendable = false,
    notAddedCurrency = "USD",
)

/** BW9-7, G 221b: $200 from Sam Lee into the bank today with dollars not added: G 221's block in money-in words. */
private val MoneyInNotAdded: ExpenseDetailUiState.Shown = ExpenseDetailUiState.Shown(
    details = dollarDetails(
        "Sam Lee", 20_000, Category.OTHER, LocalDateTime.of(2026, 11, 16, 10, 5),
        "USD 200.00 credited to A/c XX4521 from SAM LEE on 16-11-26",
    ).copy(
        direction = Direction.CREDIT,
        paidWith = PaidWith.UPI,
        account = PaymentAccount(name = "HDFC Bank", type = AccountType.BANK_ACCOUNT, last4 = "4521", upiId = null),
    ),
    edit = null,
    confirmingDelete = false,
    lendable = false,
    notAddedCurrency = "USD",
    borrowableOnceAdded = true,
)

/** G 221c: Amazon's refund of $24.99 to the ICICI credit card with dollars not added: listed once added, never borrowed. */
private val RefundNotAdded: ExpenseDetailUiState.Shown = ExpenseDetailUiState.Shown(
    details = dollarDetails(
        "Amazon", 2_499, Category.SHOPPING, LocalDateTime.of(2026, 11, 16, 10, 5),
        "Refund of USD 24.99 from AMAZON has been credited to your ICICI Bank Credit Card XX4521 on 16-11-26",
    ).copy(direction = Direction.CREDIT),
    edit = null,
    confirmingDelete = false,
    lendable = false,
    notAddedCurrency = "USD",
)

/** BW9-2, not drawn: G 220 in Edit: the amount, payee, category and note; no Count it in outside rupees. */
private val WholeFoodsEditing: ExpenseDetailUiState.Shown = WholeFoods.copy(
    edit = ExpenseEdit(
        amountText = null,
        amountError = false,
        payee = "Whole Foods",
        note = "",
        scope = ExpenseScope.ME,
        category = Category.GROCERIES,
        saving = false,
    ),
)

/** BW9-2, not drawn: Add to expenses for $12.99 to Netflix by card, dollars open: no Count it in. */
private val NetflixToAdd: AddToExpensesUiState.Form = (PaymentSamples.addToExpenses as AddToExpensesUiState.Form).copy(
    amountMinor = 1_299,
    currency = "USD",
    account = PaymentAccount(name = "ICICI", type = AccountType.CREDIT_CARD, last4 = "4521", upiId = null),
    payee = "Netflix",
    category = Category.FUN,
    note = "",
)

/** G 224: ₹40,000 to BookMyForex on 10 Nov, Travel, Just me, with "Moved to US dollars" after the rows. */
private val ForexLoad: ExpenseDetailUiState.Shown = ExpenseDetailUiState.Shown(
    details = ExpenseDetails(
        source = ExpenseSource.SMS,
        status = ExpenseStatus.ADDED,
        direction = Direction.DEBIT,
        merchant = "BookMyForex",
        amountMinor = 4_000_000,
        currency = Expense.INR,
        category = Category.TRAVEL,
        scope = ExpenseScope.ME,
        note = null,
        time = PaymentTime(at = LocalDateTime.of(2026, 11, 10, 11, 20), today = today),
        account = PaymentAccount(name = "HDFC Bank", type = AccountType.BANK_ACCOUNT, last4 = "4521", upiId = null),
        paidWith = PaidWith.UPI,
        originalMessage = "Rs 40,000.00 debited from A/c XX4521 to BOOKMYFOREX on 10-11-26. UPI Ref 631408827715",
        month = november,
    ),
    edit = null,
    confirmingDelete = false,
    lendable = true,
    moveTo = listOf("USD"),
)

/** G 228: "Card XX4521 used for USD 25.00 at AMZN MKTP US", dollars added: "$25", Amazon, Save. */
private val DollarReview: NeedsReviewUiState.Shown = (PaymentSamples.needsReview as NeedsReviewUiState.Shown).let { sample ->
    sample.copy(
        items = listOf(
            ReviewEntry(
                id = 1,
                sender = "VM-HDFCBK",
                body = "Card XX4521 used for USD 25.00 at AMZN MKTP US on 15-11-26",
                date = LocalDate.of(2026, 11, 15),
                amountMinor = 2_500,
                currency = "USD",
            ),
        ) + sample.items.drop(1),
        form = ReviewForm(
            itemId = 1, amountText = "25", payee = "Amazon", amountError = false, saving = false,
            messageCurrency = "USD", currency = "USD",
        ),
    )
}

/** G 228d: SBI's message of money that came in, without its amount; the person typed ₹2,000. */
private val MoneyInReview: NeedsReviewUiState.Shown = (PaymentSamples.needsReview as NeedsReviewUiState.Shown).copy(
    items = listOf(
        ReviewEntry(
            id = 1,
            sender = "VM-SBIINB",
            body = "Your a/c no. XXXXXXXX7788 is credited by Rs. on 10-11-26 by a/c linked to mobile " +
                "8XXXXXX456-KAVITA RAO (IMPS Ref no 631445612378). -SBI",
            date = LocalDate.of(2026, 11, 10),
            amountMinor = null,
        ),
    ),
    form = ReviewForm(itemId = 1, amountText = "2,000", payee = "Kavita Rao", amountError = false, saving = false),
)

/** [this] with its form changed by [change]. */
private fun NeedsReviewUiState.Shown.withForm(change: (ReviewForm) -> ReviewForm) = copy(form = form?.let(change))

/** G 212: Statistics in dollars after Save to Downloads, scrolled to the export. */
@Composable
private fun StatsAtTheEnd() {
    val state = StatsSamples.exportSaved.let {
        it.copy(
            content = it.content?.copy(currency = "USD"),
            exportMessage = StatsExportMessage.Saved("sumbuddy-USD-2026-11.csv", "content://media/external/downloads/42", inDownloads = true, canOpen = true),
        )
    }
    val list = rememberLazyListState()
    LaunchedEffect(list) {
        withFrameNanos { }
        list.scrollToItem((list.layoutInfo.totalItemsCount - 1).coerceAtLeast(0))
    }
    StatsScreen(state = state, listState = list)
}
