package com.expenses.app.ui.screens.payment

import androidx.compose.runtime.Immutable
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CategoryChoice
import com.expenses.app.data.category.CustomCategory
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.lend.LoanStatus
import com.expenses.app.notify.PaymentApp
import com.expenses.app.ui.screens.currency.KeepApartAsk
import com.expenses.parser.Direction
import com.expenses.splits.SplitMethod
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/** What Expense detail (design 02-everyday/08-expense-detail, 47-expense-detail-delete-split) shows. */
sealed interface ExpenseDetailUiState {
    /** The expense is being read. */
    data object Loading : ExpenseDetailUiState

    /** No expense has this id. */
    data object Gone : ExpenseDetailUiState

    /** The person deleted the expense from the month; the caller goes back. */
    data object Removed : ExpenseDetailUiState

    /**
     * The expense, and the edit form while the person edits it.
     *
     * @param details the stored expense.
     * @param edit the edit form, or null when not editing.
     * @param confirmingDelete true while "Delete this expense?" (or, for a split, "Delete Swiggy from Flat 302?") is
     * asked.
     * @param split the group expense this row is part of, or null when it is not split.
     * @param cardBill the card bill a Card bill payment pays, or that it pays none (v0.3.3 18, 19); null for every other
     * payment.
     * @param customCategories the person's own categories, for the chip of one chosen in the edit form.
     * @param samePayee "Change the others too?", asked after the category changed (v0.3.3 76, 78), or null.
     * @param moved the bar after "Move all" with its Undo (v0.3.3 77), or null.
     * @param lendable true when "Lent to a friend" shows (design/spec/screens/02-everyday 08, 62): a payment of the
     * person's own that is added or ignored and can be lent ([com.expenses.app.lend.LendMath.canLend]): not split, not
     * a card bill payment, not money in, not a friend's expense.
     * @param lent the loan of a payment marked as lent (A 14), or null.
     * @param confirmingNotLent true while "Not lent after all?" is asked (A 15).
     * @param paidBack what money in paid back, when it was marked as a repayment (design/spec/screens/02-everyday 270,
     * 271); null otherwise.
     * @param canMarkRepaid true when "Mark as repaid" shows (B 41): listed rupee money in that is no repayment yet, while
     * a loan is open.
     * @param confirmingNotRepayment true while "Not a repayment?" is asked (B 43).
     * @param borrowable 1.0.0 (spec-E.md b3, E 100, E 101): true when "Borrowed from a friend" shows: money in that can be
     * marked as borrowed ([com.expenses.app.lend.LendMath.whyNotBorrow] gives no reason).
     * @param borrowed 1.0.0 (E 109): the borrowed loan of money in marked as borrowed, or null.
     * @param confirmingNotBorrowed 1.0.0: true while "Not borrowed after all?" is asked (E 110).
     * @param payBackable 1.0.0 part E2 (S12; spec-E.md b6): true when the friend button of an added or ignored payment
     * reads "Lent or paid back" and opens the chooser: it can be paying back money borrowed. Only with [lendable].
     * @param gaveBack 1.0.0 part E2 (E 121): what a payment marked as paying back money borrowed paid, or null.
     * @param confirmingNotGaveBack 1.0.0 part E2: true while "Not a repayment?" is asked for such a payment (E 122).
     * @param photo 1.0.0 part F4 (S15, spec-F.md b10, F 176): the photo kept with this expense, while its file is on the
     * phone; null for none (a file gone hides the Photo section; the daily sweep forgets its name). Shown on every page
     * of the row, and named by the Delete question.
     * @param notAddedCurrency 1.0.0 part G (S18, spec-G.md b10, G 221): the currency of a payment in a currency the
     * person has not added, or null: a block says it is not counted, with "Add US dollars" (b4's question first).
     * @param borrowableOnceAdded 1.0.0 (G 221b, G 221c): true when money in in [notAddedCurrency] can be marked as borrowed
     * once that currency is added, so the block may say so; a refund to a credit card or a wallet never can, nor can money
     * in that counts as income then.
     * @param moveTo 1.0.0 part G (S18, spec-G.md b9, G 224, G 227, H 245): the currencies a rupee payment can be marked as
     * moved to (the added ones but rupees, in the Currency sheet's order), while it can be moved; empty hides the offer.
     * One reads "Moved to US dollars"; more read "Moved to another currency" and open "Moved to which currency?".
     * @param choosingMoveTo true while "Moved to which currency?" is open (G 227).
     * @param addingCurrency "Keep US dollars apart?" while it is asked for [notAddedCurrency] (b4, G 191, G 192), or null.
     * @param income 1.0.0 part I (S21; build/keep/v1.0.0/spec-I.md b1, b4; I 288 to I 291): why this money in counts as
     * income, while the one rule counts it (ADDED, an income category, its currency added, listed, not linked); null for
     * everything else. With it the page is the income page: the title "Income", the INCOME Tag, the signed amount, the
     * "Counted in November's income" row, and "Not income" and "Delete income" at the bottom.
     * @param countable 1.0.0 part I (I 283; A 15, E 100, E 101, H 246): true when the "Count as income" card shows: plain
     * money in that can be counted ([com.expenses.app.lend.LendMath.whyNotIncome] gives no reason).
     * @param incomeBar 1.0.0 part I: the bar after "Count as income" (I 288) or "Not income" (I 292) with its Undo, or
     * null.
     * @param notIncome 1.0.0 part I (I 292): "Not income?" while it is asked, with its switch; null otherwise.
     */
    @Immutable
    data class Shown(
        val details: ExpenseDetails,
        val edit: ExpenseEdit?,
        val confirmingDelete: Boolean,
        val split: ExpenseSplit? = null,
        val cardBill: PaysCardBill? = null,
        val customCategories: List<CustomCategory> = emptyList(),
        val samePayee: SamePayeeOffer? = null,
        val moved: MovedOthers? = null,
        val lendable: Boolean = false,
        val lent: LentInfo? = null,
        val confirmingNotLent: Boolean = false,
        val paidBack: PaidBackInfo? = null,
        val canMarkRepaid: Boolean = false,
        val confirmingNotRepayment: Boolean = false,
        val borrowable: Boolean = false,
        val borrowed: BorrowedInfo? = null,
        val confirmingNotBorrowed: Boolean = false,
        val payBackable: Boolean = false,
        val gaveBack: GaveBackInfo? = null,
        val confirmingNotGaveBack: Boolean = false,
        val photo: File? = null,
        val notAddedCurrency: String? = null,
        val borrowableOnceAdded: Boolean = false,
        val moveTo: List<String> = emptyList(),
        val choosingMoveTo: Boolean = false,
        val addingCurrency: KeepApartAsk? = null,
        val income: IncomeInfo? = null,
        val countable: Boolean = false,
        val incomeBar: IncomeBar? = null,
        val notIncome: NotIncomeAsk? = null,
    ) : ExpenseDetailUiState {
        /**
         * True when "Split this expense" shows: a counted rupee debit that is not part of a split and not a card bill
         * payment (it is not spending; what the card bought is split instead).
         */
        val canSplit: Boolean
            get() = details.status == ExpenseStatus.ADDED && details.direction == Direction.DEBIT &&
                details.currency == Expense.INR && !details.linked && details.category.countsAsSpending
    }
}

/**
 * Why money in counts as income, for the line under "Counted in November's income" (1.0.0 part I, spec-I.md b4 "Why it
 * counted"). Nothing stores how a row came to count, so it is worked out when the page opens; the first that fits wins.
 */
enum class IncomeReason {
    /** Typed in by hand: "Added by hand." */
    TYPED,

    /** Its kept SMS, read again in memory, says salary: "The bank's message says salary." */
    SALARY_WORDS,

    /** The person's payer rule names an income category for its payer: "You chose every time from Sunita Sharma." */
    PAYER_RULE,

    /** Anything else (counted once from the sheet, a salary read from a notification): "Counted as income." */
    COUNTED,
}

/**
 * An income, as its page says it (1.0.0 part I; I 288 to I 292).
 *
 * @param reason why it counts.
 * @param canStop true when "Not income?" offers the switch "Don't count money from <payer> by itself": a read income
 * with a payer name or a UPI ID, not from an email (spec-I.md b4).
 */
@Immutable
data class IncomeInfo(val reason: IncomeReason, val canStop: Boolean)

/**
 * The bar at the top of money in's page after an income action, with Undo (1.0.0 part I; I 288, I 292).
 *
 * @param counted true after "Count as income" ("Counted as income"), false after "Not income" ("Not counted as income").
 * @param everyTime with [counted]: "Every time" wrote the payer rule, so the bar says later money counts by itself.
 */
@Immutable
data class IncomeBar(val counted: Boolean, val everyTime: Boolean = false)

/**
 * "Not income?" while it is asked (1.0.0 part I; I 292).
 *
 * @param canStop the switch "Don't count money from <payer> by itself" shows ([IncomeInfo.canStop]).
 * @param stop the switch is on; off at the start.
 */
@Immutable
data class NotIncomeAsk(val canStop: Boolean, val stop: Boolean = false)

/**
 * The loan of a payment marked as lent, as Expense detail says it (design/spec/screens/02-everyday 263, 266): "Lent to
 * Priya" / "₹2,500 · not repaid".
 *
 * @param loanId the loan.
 * @param friend the friend's short name.
 * @param status where the loan stands.
 * @param amountMinor the loan, in paise.
 * @param outMinor what is still out on it.
 * @param before what the payment was before it was lent, which "Not lent" puts back: waiting, added or ignored.
 * @param repayments how many repayments "Not lent" removes too.
 * @param currency 1.0.0: the loan's currency, the payment's (spec-G.md b10).
 */
@Immutable
data class LentInfo(
    val loanId: Long,
    val friend: String,
    val status: LoanStatus,
    val amountMinor: Long,
    val outMinor: Long,
    val before: ExpenseStatus,
    val repayments: Int,
    val currency: String = Expense.INR,
)

/**
 * The loan of money in marked as borrowed, as Expense detail says it (1.0.0, spec-E.md E 109, E 110): "Borrowed from
 * Sneha" / "₹3,000 · not repaid".
 *
 * @param loanId the loan.
 * @param friend the friend's short name.
 * @param status where the loan stands.
 * @param amountMinor the loan, in minor units of [currency].
 * @param outMinor what is still to give back on it.
 * @param repayments how many repayments typed in by hand "Not borrowed" removes too.
 * @param payments how many payments that gave it back "Not borrowed" puts back as they were.
 * @param currency the loan's currency, the money in's.
 */
@Immutable
data class BorrowedInfo(
    val loanId: Long,
    val friend: String,
    val status: LoanStatus,
    val amountMinor: Long,
    val outMinor: Long,
    val repayments: Int = 0,
    val payments: Int = 0,
    val currency: String = Expense.INR,
)

/**
 * What money in paid back, as Expense detail says it (design/spec/screens/02-everyday 270, 271): "Rahul paid you back"
 * / "₹2,000 of the ₹5,000 lent on 12 Nov" for one loan (the row opens it), "₹6,000 for 2 loans" for several (the row
 * opens the friend's page).
 *
 * @param friend the friend's short name.
 * @param personId the friend ([com.expenses.app.lend.LendPerson.id]).
 * @param placedMinor what of the money went to loans.
 * @param loans how many loans it went to.
 * @param loanId the first loan it went to: the one the row opens when [loans] is 1.
 * @param loanMinor that loan's amount.
 * @param lentOn the day that loan was lent.
 * @param currency 1.0.0: the currency of the money in and its loans (spec-G.md b10).
 */
@Immutable
data class PaidBackInfo(
    val friend: String,
    val personId: Long,
    val placedMinor: Long,
    val loans: Int,
    val loanId: Long,
    val loanMinor: Long,
    val lentOn: LocalDate,
    val currency: String = Expense.INR,
)

/**
 * What a payment marked as paying back money borrowed paid (1.0.0 part E2, build/keep/v1.0.0/spec-E.md E 121, E 122;
 * step S12): "Paid Sneha back" / "₹3,000 of the ₹3,000 borrowed on 2 Nov" for one loan (the row opens it), "₹4,000 for 2
 * loans" for several (the row opens the lender's page); "The other ₹1,000 is not counted." when the rest was left out,
 * or a row of its own for the rest lent ("Lent to Sneha" / "₹1,000 · not repaid", which opens that loan).
 *
 * @param friend the lender's short name.
 * @param personId the lender ([com.expenses.app.lend.LendPerson.id]).
 * @param placedMinor what of the payment went to borrowed loans.
 * @param loans how many borrowed loans it went to.
 * @param loanId the first loan it went to: the one the row opens when [loans] is 1.
 * @param loanMinor that loan's amount.
 * @param borrowedOn the day that loan was borrowed.
 * @param leftOutMinor what the payment paid over everything owed that is in no loan ("Not a loan", b8 3); 0 when none.
 * @param extra the lent loan made from the rest, or null.
 * @param before the payment's status before it was marked: what "Not a repayment" puts back (E 122).
 * @param currency the payment's and the loans' currency.
 */
@Immutable
data class GaveBackInfo(
    val friend: String,
    val personId: Long,
    val placedMinor: Long,
    val loans: Int,
    val loanId: Long,
    val loanMinor: Long,
    val borrowedOn: LocalDate,
    val leftOutMinor: Long = 0,
    val extra: GaveBackExtra? = null,
    val before: ExpenseStatus = ExpenseStatus.DETECTED,
    val currency: String = Expense.INR,
)

/**
 * The lent loan made from what a paying-back payment paid over (1.0.0, E 121): "Lent to Sneha" / "₹1,000 · not repaid".
 *
 * @param loanId the loan, which the row opens.
 * @param amountMinor its amount.
 * @param outMinor what is still to come back on it.
 * @param status where it stands.
 */
@Immutable
data class GaveBackExtra(val loanId: Long, val amountMinor: Long, val outMinor: Long, val status: LoanStatus)

/**
 * "Change the others too?" (v0.3.3 76, 78; flow lane 05, suggestion 3): the category of this payment was just changed,
 * and older payments of the person's own to the same payee are in other categories. "Move all 5 to Medical" (or "Move
 * it to Medical" for one) moves them; "Only this one" leaves them.
 *
 * @param payee the payee as Expense detail shows it ("Apollo Pharmacy").
 * @param count how many older payments would move; at least 1. The words follow it.
 * @param target the category this payment is in now, which they would move to.
 * @param targetCustom the person's own category [target] is, or null for a built-in one.
 * @param now the one category they are all in now, or null when they are in several (not drawn).
 * @param nowCustom the person's own category [now] is, or null.
 * @param still true when [now] is the category this payment was moved from: "are still in Other".
 */
@Immutable
data class SamePayeeOffer(
    val payee: String,
    val count: Int,
    val target: CategoryChoice,
    val targetCustom: CustomCategory? = null,
    val now: CategoryChoice? = null,
    val nowCustom: CustomCategory? = null,
    val still: Boolean = false,
)

/**
 * The bar at the top of Expense detail after "Move all 5 to Medical" (v0.3.3 77): "5 payments moved" / "Now in
 * Medical", with Undo that puts each one back in its own old category.
 *
 * @param count how many payments moved.
 * @param target the category they moved to.
 * @param targetCustom the person's own category [target] is, or null for a built-in one.
 */
@Immutable
data class MovedOthers(val count: Int, val target: CategoryChoice, val targetCustom: CustomCategory? = null)

/** Which card bill a Card bill payment pays (docs/card-bills.md D27), as Expense detail's last row says it. */
@Immutable
sealed interface PaysCardBill {
    /**
     * It pays this bill (v0.3.3 18): "Pays the HDFC Millennia bill" / "₹24,300 due 21 Nov · now paid". A tap opens the
     * bill.
     *
     * @param billId the bill.
     * @param cardName the card's name, or null for "Credit card".
     * @param totalMinor the bill, in paise.
     * @param dueDate its due date, or null when the SMS printed none.
     * @param paid true once the bill is paid, by anything.
     */
    data class Bill(val billId: Long, val cardName: String?, val totalMinor: Long, val dueDate: LocalDate?, val paid: Boolean) :
        PaysCardBill

    /** No bill could be told (v0.3.3 19): "Not matched to a card bill" / "If it paid one, open that bill and tap Mark as paid." */
    data object NotMatched : PaysCardBill
}

/**
 * The split a payment is part of, as Expense detail's split row says it (design 02-everyday/47): "Flat 302" / "Split
 * equally · your share ₹150".
 *
 * @param groupName the group's name; for a split with one friend, the friend's name.
 * @param method how it is divided.
 * @param myShareMinor the person's share in paise, the part that counts in the month.
 * @param splitsItself true when payments to this merchant split themselves with this group ("· splits itself"); a
 * tap on the row then opens Same split?, where it can be turned off (not designed).
 * @param paidByName who paid when it was not the person (a friend's expense), else null.
 */
@Immutable
data class ExpenseSplit(
    val groupName: String,
    val method: SplitMethod,
    val myShareMinor: Long,
    val splitsItself: Boolean,
    val paidByName: String?,
)

/**
 * One stored expense as Expense detail shows it.
 *
 * @param source read from SMS or typed in by hand. Only a typed-in amount can be changed.
 * @param status ADDED (counted), IGNORED (not counted) or DETECTED (still waiting for a decision).
 * @param direction DEBIT for money out, CREDIT for money in, which never counts.
 * @param merchant who was paid, or who paid for a credit, or null.
 * @param amountMinor the whole amount, in minor units of [currency].
 * @param currency ISO code; only "INR" is shown with the rupee sign.
 * @param category its category; Other for one of the person's own.
 * @param scope Just me or Family.
 * @param note the person's note, or null.
 * @param time when it was paid.
 * @param account the account it came from, or null.
 * @param paidWith how it was paid, shown when there is no account.
 * @param originalMessage the SMS text it was read from, shown on this phone only, or null.
 * @param month the month it counts in.
 * @param linked true when it is part of a split (it has a group expense), even one whose group is no longer on this
 * phone: it cannot be split again.
 * @param inFamilyMonth true while it is shared in the family month (it has a family expense): the delete question says
 * it leaves the family month too (06-family/26).
 * @param custom the person's own category it is in, shown in place of [category]; null for a built-in one.
 * @param app 1.0.0 part A: the listed app whose notification it was read from (design/spec/v1.0.0 A 14, A 15), or null:
 * the Tag reads "From a notification", the line under the amount names the app when no account is known, and WHERE IT
 * CAME FROM takes the original message's place.
 * @param movedTo 1.0.0 part G (S18, spec-G.md b9): the currency a MOVED payment was moved to, kept by name even when
 * that currency is removed (edge case 25); null otherwise.
 * @param readAt when that notification was read (its post time), in the phone's time zone: "Read at 9:12"; null when
 * [app] is null.
 */
@Immutable
data class ExpenseDetails(
    val source: ExpenseSource,
    val status: ExpenseStatus,
    val direction: Direction,
    val merchant: String?,
    val amountMinor: Long,
    val currency: String,
    val category: Category,
    val scope: ExpenseScope,
    val note: String?,
    val time: PaymentTime,
    val account: PaymentAccount?,
    val paidWith: PaidWith,
    val originalMessage: String?,
    val month: YearMonth,
    val linked: Boolean = false,
    val inFamilyMonth: Boolean = false,
    val custom: CustomCategory? = null,
    val app: PaymentApp? = null,
    val readAt: LocalDateTime? = null,
    val movedTo: String? = null,
) {
    /**
     * True for a payment of a card bill that is added or waits (category Card bill, money out): it is listed but not
     * counted, and Expense detail says so in place of who it counts for. An ignored one says "Not counted in November"
     * as any ignored payment does.
     */
    val paysCardBill: Boolean
        get() = !category.countsAsSpending && direction == Direction.DEBIT && status != ExpenseStatus.IGNORED

    /** 1.0.0 part I: money in with one of the five income categories, counted or not (a deleted or linked one too). */
    val hasIncomeCategory: Boolean get() = direction == Direction.CREDIT && category.isIncome

    /**
     * 1.0.0 part I (I 294, after): an income the person deleted ("Delete income" made it IGNORED; it keeps its
     * category): the page says "Not counted" / "Deleted. It is listed under Ignored in Activity." and offers "Count it
     * again".
     */
    val isDeletedIncome: Boolean get() = hasIncomeCategory && status == ExpenseStatus.IGNORED

    /**
     * Whether Edit offers Count it in (Just me / Family) for spending in [editCategory]: not for a split (its share counts
     * in the person's own month), not for a card bill payment (it counts for nobody), and, 1.0.0 part G (W9 review,
     * BW9-2), only for a payment in rupees that is not moved: Family is rupees only (spec-G.md decision 7, R12; G 220,
     * G 221 and G 225 draw no Counted in for either).
     */
    fun choosesScope(editCategory: Category): Boolean =
        !linked && editCategory.countsAsSpending && currency == Expense.INR && status != ExpenseStatus.MOVED
}

/**
 * The edit form of Expense detail.
 *
 * @param amountText the amount field as typed, or null when the amount came from SMS, or the expense is split (the
 * amount is the group's), and cannot be changed here.
 * @param amountError true when the typed amount is not a valid amount; the field says so.
 * @param payee the "Paid to" field as typed.
 * @param note the note field as typed.
 * @param scope Just me or Family; not shown for a split.
 * @param category the category picked in the form; stored only by Save changes. Other for one of the person's own.
 * @param saving true while the changes are stored.
 * @param refusedSubmits how many times Save changes was refused for the amount in this edit; each one shakes the amount
 * and plays the reject haptic.
 * @param customCategoryId the person's own category picked in the form, with [category] Other; null for a built-in one.
 */
@Immutable
data class ExpenseEdit(
    val amountText: String?,
    val amountError: Boolean,
    val payee: String,
    val note: String,
    val scope: ExpenseScope,
    val category: Category,
    val saving: Boolean,
    val refusedSubmits: Int = 0,
    val customCategoryId: Long? = null,
) {
    /** The category picked, as one value. */
    val choice: CategoryChoice get() = CategoryChoice(category, customCategoryId)
}

/** Everything the person can do on Expense detail. */
sealed interface ExpenseDetailEvent {
    /** "Edit" in the top bar. */
    data object Edit : ExpenseDetailEvent

    /** "Cancel" in the top bar, the back arrow or the system Back while editing: the changes are dropped. */
    data object CancelEdit : ExpenseDetailEvent

    /** The amount field changed to [text]. */
    data class AmountChanged(val text: String) : ExpenseDetailEvent

    /** The "Paid to" field changed to [text]. */
    data class PayeeChanged(val text: String) : ExpenseDetailEvent

    /** The note field changed to [text]. */
    data class NoteChanged(val text: String) : ExpenseDetailEvent

    /** Just me or Family was tapped. */
    data class ScopeChosen(val scope: ExpenseScope) : ExpenseDetailEvent

    /** "Save changes". */
    data object SaveEdit : ExpenseDetailEvent

    /**
     * A category was picked while editing (a chip, or a row on Choose category); stored by Save changes.
     *
     * @param category the built-in category; Other for one of the person's own.
     * @param customId the person's own category, or null.
     */
    data class CategoryChosen(val category: Category, val customId: Long? = null) : ExpenseDetailEvent

    /** The category row or "More" was tapped: open Choose category. */
    data object ChangeCategory : ExpenseDetailEvent

    /**
     * Choose category stored a new category for this payment, in place of [from]: ask about the payee's older
     * payments ([SamePayeeOffer]). Sent by the caller.
     */
    data class CategoryChanged(val from: CategoryChoice) : ExpenseDetailEvent

    /** "Move all 5 to Medical" (or "Move it to Medical") in "Change the others too?". */
    data object MoveOthers : ExpenseDetailEvent

    /** "Only this one" in "Change the others too?", or the question was dismissed: nothing else changes. */
    data object OnlyThisOne : ExpenseDetailEvent

    /** Undo on "5 payments moved": each one goes back to its own old category. */
    data object UndoMove : ExpenseDetailEvent

    /** "Split this expense": open Split it. Handled by the caller. */
    data object Split : ExpenseDetailEvent

    /** The split row of a split that splits itself: open Same split?, where it can be turned off. Handled by the caller. */
    data object OpenSplitRule : ExpenseDetailEvent

    /** "Delete expense": ask first. */
    data object Delete : ExpenseDetailEvent

    /**
     * "Delete" in the question: the expense stops counting in its month. A split is deleted for everyone in the group
     * first ("Delete for everyone").
     */
    data object ConfirmDelete : ExpenseDetailEvent

    /** "Keep it" in the question, or the question was dismissed. */
    data object DismissDelete : ExpenseDetailEvent

    /** "Count it again" on a deleted expense. */
    data object CountAgain : ExpenseDetailEvent

    /** "Add or ignore it" on a payment still waiting for a decision: open Add to expenses. */
    data object Review : ExpenseDetailEvent

    /** The back button. */
    data object Back : ExpenseDetailEvent

    /** "Lent to a friend" (A 04, A 05): open Lent to a friend. Handled by the caller. */
    data object Lend : ExpenseDetailEvent

    /** "Not lent" on a lent payment (A 14): ask first (A 15). */
    data object NotLent : ExpenseDetailEvent

    /** "Not lent" in the question: the loan goes, and the payment is as it was before it was lent. */
    data object ConfirmNotLent : ExpenseDetailEvent

    /** "Keep it" in the question, or the question was dismissed. */
    data object DismissNotLent : ExpenseDetailEvent

    /** The "Lent to Priya" row: open the loan ([loanId]). Handled by the caller. */
    data class OpenLoan(val loanId: Long) : ExpenseDetailEvent

    /** "Mark as repaid" on money in (B 41): open Money received for a loan. Handled by the caller. */
    data object MarkRepaid : ExpenseDetailEvent

    /** "Not a repayment" on money in that is a repayment (B 42): ask first (B 43). */
    data object NotRepayment : ExpenseDetailEvent

    /** "Not a repayment" in the question: every repayment made from this money in goes; it is plain money in again. */
    data object ConfirmNotRepayment : ExpenseDetailEvent

    /** "Keep it" in the question, or the question was dismissed. */
    data object DismissNotRepayment : ExpenseDetailEvent

    /** The "Rahul paid you back" row of money in that repaid several loans (B 46): open the friend's page. Handled by the caller. */
    data class OpenPerson(val personId: Long) : ExpenseDetailEvent

    /** The "Pays the HDFC Millennia bill" row: open the Card bill view of [billId]. Handled by the caller. */
    data class OpenCardBill(val billId: Long) : ExpenseDetailEvent

    /** 1.0.0: "Borrowed from a friend" on money in (E 100, E 101): open Borrowed from a friend. Handled by the caller. */
    data object Borrow : ExpenseDetailEvent

    /** 1.0.0: "Not borrowed" on money in marked as borrowed (E 109): ask first (E 110). */
    data object NotBorrowed : ExpenseDetailEvent

    /** 1.0.0: "Not borrowed" in the question: the loan goes; the money in stays plain money in. */
    data object ConfirmNotBorrowed : ExpenseDetailEvent

    /** 1.0.0: "Keep it" in the question, or the question was dismissed. */
    data object DismissNotBorrowed : ExpenseDetailEvent

    /**
     * 1.0.0 part E2 (S12): "Lent or paid back" on an added or ignored payment that can be paying back money borrowed:
     * open Lent or paid back. Handled by the caller.
     */
    data object PayBack : ExpenseDetailEvent

    /** 1.0.0 part E2 (E 121): "Not a repayment" on a payment marked as paying back: ask first (E 122). */
    data object NotGaveBack : ExpenseDetailEvent

    /**
     * 1.0.0 part E2 (E 122): "Not a repayment" in the question: every part of the payment goes, with the lent loan made
     * from its rest, and the payment is as it was before (spec-E.md b9).
     */
    data object ConfirmNotGaveBack : ExpenseDetailEvent

    /** 1.0.0 part E2: "Keep it" in the question, or the question was dismissed. */
    data object DismissNotGaveBack : ExpenseDetailEvent

    /** 1.0.0 part F4 (F 176): the photo card: open the photo (F 177). Handled by the caller. */
    data object OpenPhoto : ExpenseDetailEvent

    /**
     * 1.0.0 part G (S18, G 224): the "Moved to US dollars" row: marks the payment moved to the one other currency, or
     * opens "Moved to which currency?" when there are more (G 227).
     */
    data object MoveTo : ExpenseDetailEvent

    /** 1.0.0 part G (S18, G 227): a currency of "Moved to which currency?": the payment is moved to [code]. */
    data class MovedToChosen(val code: String) : ExpenseDetailEvent

    /** 1.0.0 part G (S18): "Moved to which currency?" closed without a choice. */
    data object DismissMoveTo : ExpenseDetailEvent

    /** 1.0.0 part G (S18, G 225): "Not moved": the payment is as it was before it was moved. */
    data object NotMoved : ExpenseDetailEvent

    /** 1.0.0 part G (S18, G 221): "Add US dollars": ask "Keep US dollars apart?" first (b4). */
    data object AddCurrency : ExpenseDetailEvent

    /** 1.0.0 part G (S18): "Add US dollars" in the question: the currency is added and opened (b4 step 3). */
    data object ConfirmAddCurrency : ExpenseDetailEvent

    /** 1.0.0 part G (S18): "Cancel" in the question, or it was dismissed. */
    data object DismissAddCurrency : ExpenseDetailEvent

    /** 1.0.0 part I (I 283): the "Count as income" card: open the Count as income sheet. Handled by the caller. */
    data object CountAsIncome : ExpenseDetailEvent

    /**
     * 1.0.0 part I (I 288): the Count as income sheet counted this money in. [token] is what it changed
     * (`IncomeBefore.encode`), for the bar's Undo. Sent by the caller.
     */
    data class IncomeCounted(val token: String) : ExpenseDetailEvent

    /** 1.0.0 part I: Undo on "Counted as income" or "Not counted as income": everything is as it was before. */
    data object UndoIncome : ExpenseDetailEvent

    /** 1.0.0 part I (I 288): "Not income" on an income's page: ask first (I 292). */
    data object NotIncome : ExpenseDetailEvent

    /** 1.0.0 part I (I 292): the switch "Don't count money from <payer> by itself" was turned [on] or off. */
    data class NotIncomeStop(val on: Boolean) : ExpenseDetailEvent

    /** 1.0.0 part I (I 292): "Not income" in the question: it is plain money in again. */
    data object ConfirmNotIncome : ExpenseDetailEvent

    /** 1.0.0 part I (I 292): "Keep it" in the question, or the question was dismissed. */
    data object DismissNotIncome : ExpenseDetailEvent
}
