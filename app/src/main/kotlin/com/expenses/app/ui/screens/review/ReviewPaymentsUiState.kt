package com.expenses.app.ui.screens.review

import androidx.compose.runtime.Immutable
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CategoryChoice
import com.expenses.app.data.category.CustomCategory
import com.expenses.app.data.model.CategoryTotal
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.PaidWith
import com.expenses.app.lend.PayBackFace
import com.expenses.app.notify.PaymentApp
import com.expenses.app.ui.screens.payment.PaymentAccount
import com.expenses.app.ui.screens.payment.PaymentTime
import java.time.YearMonth

/** What Review payments (design 02-everyday/34 to 38) shows. */
sealed interface ReviewPaymentsUiState {
    /** 1.0.0: the currency what is shown was read in (an ISO 4217 code), or null when nothing of one is shown. */
    val readIn: String? get() = null

    /** The waiting payments are being read. */
    data object Loading : ReviewPaymentsUiState

    /**
     * A payment waits on top of the stack (design 34 to 37).
     *
     * @param card the payment on top, the oldest still waiting.
     * @param cardsBehind how many plain cards to draw behind it, 0 to 2.
     * @param position the place of [card] among every payment of this run, from 1: "3" in "3 of 14".
     * @param total every payment of this run, decided and split ones included: "14" in "3 of 14".
     * @param canUndo true when there is a decision to take back.
     * @param addAll what the Add all sheet shows while it is open, or null when it is closed.
     * @param edit what the Edit payment sheet shows while it is open (v0.3.3 design 09), or null when it is closed.
     * @param currency 1.0.0: the open currency (an ISO 4217 code); another than rupees shows its Tag under the title
     * (build/keep/v1.0.0/plan-1.0.md 2.7), and the Add all total and lines count only the payments in it. Each card
     * keeps its own ([ReviewCard.currency]).
     */
    @Immutable
    data class Reviewing(
        val card: ReviewCard,
        val cardsBehind: Int,
        val position: Int,
        val total: Int,
        val canUndo: Boolean,
        val addAll: AddAllSummary?,
        val edit: ReviewEdit? = null,
        val currency: String = Expense.INR,
    ) : ReviewPaymentsUiState {
        override val readIn: String get() = currency
    }

    /**
     * Nothing waits any more (design 38, "All sorted").
     *
     * @param addedCount payments added in this run, the ones split from it included.
     * @param addedMinor what they add to the person's spending (their share), in paise: card bill payments are left
     * out, as the month's total leaves them out.
     * @param ignoredCount payments ignored in this run.
     * @param month the current month, for "is in your November expenses" and "November so far".
     * @param addedAllInMonth true when every payment added falls in [month]; otherwise the line does not name it.
     * @param monthTotalMinor what is spent in [month] so far, in paise.
     * @param canUndo true when there is an Add or Ignore to take back. False when the run's only payments were split
     * (Undo on "Split. Sorted." takes a split back, not this screen), so Undo is hidden as on the stack.
     * @param notCountedCount how many of the payments added pay a card bill: added, but not counted in [addedMinor];
     * the screen says so in words.
     * @param lentCount payments marked as lent to a friend in this run (design/spec/screens/02-everyday 252): "Lent 1"
     * / "Not counted. Listed under Lent and borrowed." (1.0.0, E 123).
     * @param currency 1.0.0: the open currency [addedMinor] and [monthTotalMinor] are in.
     * @param notificationCount 1.0.0 part A (W4 review, BW4-4): of the [sortedCount] payments, how many were read from a
     * notification. None: "3 payments from your SMS are sorted." (as drawn); all: "3 payments from your notifications
     * are sorted."; some: "3 payments are sorted.".
     * @param paidBackCount 1.0.0 part E2 (S12, E 123): payments marked as paying back money borrowed in this run: "Paid
     * back 1" / "Not counted. Listed under Lent and borrowed."
     */
    @Immutable
    data class Sorted(
        val addedCount: Int,
        val addedMinor: Long,
        val ignoredCount: Int,
        val month: YearMonth,
        val addedAllInMonth: Boolean,
        val monthTotalMinor: Long,
        val canUndo: Boolean = true,
        val notCountedCount: Int = 0,
        val lentCount: Int = 0,
        val currency: String = Expense.INR,
        val notificationCount: Int = 0,
        val paidBackCount: Int = 0,
    ) : ReviewPaymentsUiState {
        override val readIn: String get() = currency

        /** Every payment decided in this review. */
        val sortedCount: Int get() = addedCount + ignoredCount + lentCount + paidBackCount

        /** The payments added that count as spending, so [addedMinor] is said only when there is one. */
        val countedCount: Int get() = addedCount - notCountedCount
    }

    /** Nothing waits and nothing was decided here (for example everything was handled elsewhere): the caller leaves. */
    data object NothingWaiting : ReviewPaymentsUiState
}

/**
 * One waiting payment as the Swipe Card shows it.
 *
 * @param id the expense id.
 * @param amountMinor the amount paid, in paise.
 * @param payee who was paid, or their UPI ID when the SMS gives no name, or null when it names neither.
 * @param time when it was paid.
 * @param account the account or card it was paid from, or null.
 * @param paidWith how it was paid, named when the SMS names no account.
 * @param category the suggested category, or the one the person chose.
 * @param scope who it will count for once added: Family shows as a "Count it in" row, so a payment is never shared
 * with the family without the person seeing it (a "Do this every time" rule can make it wait as Family).
 * @param note the person's note, or null; shown as a "Note" row when set.
 * @param custom the person's own category, shown in place of [category] (Other); null for a built-in one.
 * @param lendable true when the payment can be lent ([com.expenses.app.lend.LendMath.canLend]): the footer has "Lent"
 * (design/spec/screens/02-everyday 34). False for a card bill payment, whose footer stays Ignore and Add.
 * @param currency 1.0.0: the payment's own currency (an ISO 4217 code), whose mark the card writes: "$12.99", never
 * "₹12.99" (spec-G.md decision 14).
 * @param app 1.0.0 part A: the listed app whose notification the payment was read from, or null for an SMS's: the Tag
 * reads "From a notification", a "Read from" row names the app ("Gmail notification"), and the Account row is left out
 * when no account is known (design/spec/v1.0.0 A 12).
 * @param payBack 1.0.0 part E2 (S12; build/keep/v1.0.0/spec-E.md b6, b7, E 113): non-null when the payment can be paying
 * back money borrowed: "Lent" (its word kept) is named "Lent or paid back" to screen readers and opens the chooser, and
 * the hint ("You borrowed ₹3,000 from Sneha on 2 Nov.") shows under the payee.
 */
@Immutable
data class ReviewCard(
    val id: Long,
    val amountMinor: Long,
    val payee: String?,
    val time: PaymentTime,
    val account: PaymentAccount?,
    val paidWith: PaidWith,
    val category: Category,
    val scope: ExpenseScope = ExpenseScope.ME,
    val note: String? = null,
    val custom: CustomCategory? = null,
    val lendable: Boolean = true,
    val currency: String = Expense.INR,
    val app: PaymentApp? = null,
    val payBack: PayBackFace? = null,
)

/**
 * What the Edit payment sheet shows (v0.3.3 design 09): the payment, read-only in one line, and the details being
 * edited. Nothing is stored until Save; Save does not add the payment.
 *
 * @param card the payment being edited, for the line with its amount, when and account.
 * @param payee the "Paid to" field.
 * @param category the category chosen in the sheet (or on Choose category from its "More").
 * @param scope Just me or Family.
 * @param note the note field.
 * @param alwaysThisCategory "Do this every time".
 * @param saving true while Save is written; Save does nothing more meanwhile.
 * @param custom the person's own category chosen in the sheet, with [category] Other; null for a built-in one.
 */
@Immutable
data class ReviewEdit(
    val card: ReviewCard,
    val payee: String,
    val category: Category,
    val scope: ExpenseScope,
    val note: String,
    val alwaysThisCategory: Boolean,
    val saving: Boolean = false,
    val custom: CustomCategory? = null,
) {
    /** The category chosen in the sheet, as one value. */
    val choice: CategoryChoice get() = CategoryChoice(category, custom?.id)
}

/**
 * What the Add all sheet shows.
 *
 * @param count how many payments it adds, every card on the stack.
 * @param totalMinor the amounts of those in the open currency together, in its minor units (paise for rupees).
 * @param byCategory per category in Choose category order, how many payments in the open currency and how much; the
 * person's own categories after the built-in ones.
 * @param otherCurrencyCount 1.0.0: how many of them are in another currency (with rupees open, one not added yet: spec-G.md
 * b1). They are added, and listed, but never counted, so they are in neither [totalMinor] nor [byCategory]; the sheet says
 * so in words.
 */
@Immutable
data class AddAllSummary(
    val count: Int,
    val totalMinor: Long,
    val byCategory: List<CategoryTotal>,
    val otherCurrencyCount: Int = 0,
)

/** Which way a payment was decided. */
enum class ReviewDecision {
    /** Swiped right or "Add": counted in the person's spending. */
    Add,

    /** Swiped left or "Ignore": not counted. */
    Ignore,

    /**
     * "Lent", then "Mark as lent" on Lent to a friend (design/spec/screens/02-everyday 34): not counted, listed under
     * Lent. Never a swipe; it becomes a decision once the payment is lent.
     */
    Lent,

    /**
     * 1.0.0 part E2 (S12, E 123): "Lent", then marked as paying back money borrowed on Lent or paid back: not counted,
     * listed under Lent and borrowed. Never a swipe; it becomes a decision once the payment is marked.
     */
    PaidBack,
}

/** Everything the person can do on Review payments. */
sealed interface ReviewPaymentsEvent {
    /** The payment [paymentId] was swiped, or its Add or Ignore button or TalkBack action was used. */
    data class Decide(val paymentId: Long, val decision: ReviewDecision) : ReviewPaymentsEvent

    /** "Undo": takes back the last decision (after Add all, every payment it added). */
    data object Undo : ReviewPaymentsEvent

    /** "Add all" in the top bar: opens the sheet. */
    data object OpenAddAll : ReviewPaymentsEvent

    /** "Add all N" on the sheet. */
    data object ConfirmAddAll : ReviewPaymentsEvent

    /** "Cancel" on the sheet, a tap on the scrim, or Back while it is open. */
    data object CancelAddAll : ReviewPaymentsEvent

    /** The category chip of [paymentId]: opens Choose category. Handled by the caller. */
    data class ChangeCategory(val paymentId: Long) : ReviewPaymentsEvent

    /** "Edit details" on [paymentId], or its TalkBack action: opens the Edit payment sheet. */
    data class OpenEdit(val paymentId: Long) : ReviewPaymentsEvent

    /** The sheet's "Paid to" field changed to [text]. */
    data class EditPayee(val text: String) : ReviewPaymentsEvent

    /**
     * A category chip in the sheet, or the category chosen on Choose category from its "More".
     *
     * @param customId the person's own category, with [category] Other; null for a built-in one.
     */
    data class EditCategory(val category: Category, val customId: Long? = null) : ReviewPaymentsEvent

    /** "More" in the sheet: opens Choose category for the sheet's choice. Handled by the caller. */
    data object EditMoreCategories : ReviewPaymentsEvent

    /** Just me or Family in the sheet. */
    data class EditScope(val scope: ExpenseScope) : ReviewPaymentsEvent

    /** The sheet's note field changed to [text]. */
    data class EditNote(val text: String) : ReviewPaymentsEvent

    /** "Do this every time" in the sheet turned [on] or off. */
    data class EditAlways(val on: Boolean) : ReviewPaymentsEvent

    /** "Save" in the sheet: the payment keeps the details and stays on the stack, still waiting. */
    data object SaveEdit : ReviewPaymentsEvent

    /** "Cancel" in the sheet, a tap on the scrim, a drag down, or Back while it is open: nothing changes. */
    data object CancelEdit : ReviewPaymentsEvent

    /**
     * "Split it instead" on [paymentId]: the payment becomes one of the run's splits (counted as added once it is
     * split), and the caller opens Split it.
     */
    data class Split(val paymentId: Long) : ReviewPaymentsEvent

    /**
     * "Lent" on [paymentId], or its TalkBack action "Lent to a friend" (design/spec/screens/02-everyday 34): the
     * payment becomes one of the run's lent payments (a decision once it is lent), and the caller opens Lent to a
     * friend.
     */
    data class Lend(val paymentId: Long) : ReviewPaymentsEvent

    /**
     * 1.0.0 part E2 (S12, E 113): "Lent" (or its TalkBack action "Lent or paid back") on [paymentId], one that can be
     * paying back money borrowed: the payment becomes one of the run's lent payments, a decision once it is lent or
     * marked as paying back, and the caller opens Lent or paid back.
     */
    data class PayBack(val paymentId: Long) : ReviewPaymentsEvent

    /** The back button. Handled by the caller. */
    data object Back : ReviewPaymentsEvent

    /** "Done" on All sorted, or Back there: the run ends, and the caller goes back to Home. */
    data object Done : ReviewPaymentsEvent
}
