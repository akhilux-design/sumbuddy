package com.expenses.app.ui.screens.lend

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.lend.LendMath
import com.expenses.app.lend.LendPerson
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.PersonChoice
import com.expenses.app.lend.PickerPerson
import com.expenses.app.notify.PaymentApp
import com.expenses.app.ui.components.AvatarColors
import com.expenses.app.ui.screens.payment.PaymentAccount
import java.time.LocalDate
import java.time.YearMonth

/**
 * The fields of Add a loan and Edit loan (design/spec/screens/03-getting-paid-back 65, 66, 68, 71, 74), as they show.
 *
 * @param amountText the Amount field as typed (₹ is drawn before it).
 * @param amountError what is wrong with the amount after "Add loan" or "Save changes", or null.
 * @param picker the Name field and the people.
 * @param showPersonError true after "Add loan" with nobody chosen: "Choose who you lent it to." (C 75).
 * @param date the day it was lent; never after [today].
 * @param today today: the last day the date picker allows.
 * @param pickingDate true while the phone's date picker is open.
 * @param note the note as typed.
 * @param saving true while the loan is written; the main button does nothing more meanwhile.
 * @param refusedSubmits how many times the main button was refused; each one shakes the amount and plays the reject
 * haptic.
 * @param currency 1.0.0: the loan's currency (an ISO 4217 code): the open one for a new loan, the loan's own on Edit
 * loan. The amount is typed by its decimals and drawn after its mark (spec-G.md b2).
 * @param direction 1.0.0 part E3 (spec-E.md b10): the side the form is on, which words the heading, the people's lines,
 * the error and the caption ("Who did you borrow it from?").
 * @param side 1.0.0 part E3: how the Lent | Borrowed toggle shows (E 142, E 144).
 */
@Immutable
data class LoanForm(
    val amountText: String,
    val amountError: AmountError? = null,
    val picker: PersonPickerState,
    val showPersonError: Boolean = false,
    val date: LocalDate,
    val today: LocalDate,
    val pickingDate: Boolean = false,
    val note: String = "",
    val saving: Boolean = false,
    val refusedSubmits: Int = 0,
    val currency: String = Expense.INR,
    val direction: LoanDirection = LoanDirection.LENT,
    val side: SideSwitch = SideSwitch.Hidden,
) {
    /** 1.0.0: true on the Borrowed side. */
    val borrowed: Boolean get() = direction == LoanDirection.BORROWED
}

/** 1.0.0 part E3 (spec-E.md b10): how a loan form's Lent | Borrowed toggle shows. */
enum class SideSwitch {
    /** No toggle: a loan from a payment or from money in follows its payment (E 145, E 149). */
    Hidden,

    /** The toggle can move the form to the other side (E 142; E 144 by hand). */
    Open,

    /**
     * The toggle drawn State=Disabled with a lock, and under it "This loan has a repayment from a payment. Remove it
     * first to change the side." (E 144).
     */
    Locked,
}

/** What Add a loan (C 73 to C 75) shows. */
@Immutable
sealed interface AddLoanUiState {
    /** The people are being read. */
    data object Loading : AddLoanUiState

    /**
     * The form.
     *
     * @param moneyIn 1.0.0 part E3 (spec-E.md b10, R1): money in of the last 30 days that could be this loan, newest
     * first: on the Borrowed side, while there is any, "Came into your bank?" opens them (E 142, E 143).
     * @param pickingMoneyIn true while that sheet is open.
     */
    data class Form(
        val form: LoanForm,
        val moneyIn: List<MoneyInRow> = emptyList(),
        val pickingMoneyIn: Boolean = false,
    ) : AddLoanUiState {
        /** True when "Came into your bank?" shows: Borrowed, with money in to pick. */
        val showsMoneyIn: Boolean get() = form.borrowed && moneyIn.isNotEmpty()
    }

    /** The loan [loanId] was just added: the caller replaces the screen with its page. */
    data class Added(val loanId: Long) : AddLoanUiState

    /**
     * 1.0.0 (E 143): money in [creditExpenseId] was picked: the caller replaces Add a loan with "Borrowed from a friend"
     * for it.
     */
    data class OpenBorrow(val creditExpenseId: Long) : AddLoanUiState
}

/**
 * 1.0.0 part E3 (E 143): one money in "Came into your bank?" lists: "Ankit Jain" / "15 Nov · HDFC Bank ••4521",
 * "+₹2,000", "Not spending".
 *
 * @param expenseId the money in.
 * @param payee who sent it, or null when the message names nobody.
 * @param day its day.
 * @param amountMinor its amount, in [currency].
 * @param account its account, or null.
 * @param paidWith how it came.
 * @param app the listed app whose notification it was read from, or null.
 */
@Immutable
data class MoneyInRow(
    val expenseId: Long,
    val payee: String?,
    val day: LocalDate,
    val amountMinor: Long,
    val currency: String,
    val account: PaymentAccount?,
    val paidWith: PaidWith,
    val app: PaymentApp? = null,
)

/** What Edit loan (C 76 to C 78) shows. */
@Immutable
sealed interface EditLoanUiState {
    /** The loan and the people are being read. */
    data object Loading : EditLoanUiState

    /** The loan is gone (deleted elsewhere): the caller goes back. */
    data object Gone : EditLoanUiState

    /** The changes were saved: the caller goes back to the loan. */
    data object Saved : EditLoanUiState

    /** The loan was deleted: the caller goes back past its page. */
    data object Deleted : EditLoanUiState

    /**
     * The form.
     *
     * @param form the fields. For a loan from a payment only the person and the note can change.
     * @param fromPayment for a loan made from a payment, what it says in place of the amount field and the date row
     * (C 76); null for a loan added by hand, which has every field of Add a loan (C 77).
     * @param deleting the question "Delete loan" opened (C 78, or A 15 for a loan from a payment still here), or null.
     */
    @Immutable
    data class Form(
        val form: LoanForm,
        val fromPayment: FromPayment? = null,
        val deleting: DeleteQuestion? = null,
    ) : EditLoanUiState
}

/**
 * The read-only amount of a loan from a payment (C 76): "₹5,000", then "12 Nov · HDFC Bank ••4521. The amount and date
 * come from the payment."
 *
 * @param amountMinor the payment's amount.
 * @param lentOn the payment's day.
 * @param source the payment (its account, or how it was paid), or that it is no longer on this phone.
 * @param borrowed 1.0.0 (E 145): a borrowed loan from money in: "…The amount and date come from the money in."
 * @param staysLentWith 1.0.0 (spec-E.md b10, E 149): for the lent loan made from what a paying-back payment paid over,
 * the friend's short name for "This loan came from paying Sneha back. It stays lent."; null otherwise.
 */
@Immutable
data class FromPayment(
    val amountMinor: Long,
    val lentOn: LocalDate,
    val source: LoanSource,
    val borrowed: Boolean = false,
    val staysLentWith: String? = null,
)

/** The question of "Delete loan" on Edit loan. */
@Immutable
sealed interface DeleteQuestion {
    /**
     * "Delete this loan?" (C 78): a loan added by hand, or one whose payment is no longer on this phone.
     *
     * @param friend the friend's short name.
     * @param amountMinor the loan's amount.
     * @param lentOn the day it was lent.
     * @param repayments how many repayments go with it.
     * @param borrowed 1.0.0 (E 144): a borrowed loan: "The ₹1,500 borrowed from Vikram on 25 Oct is removed…".
     * @param payment 1.0.0 (E 144): the one payment it was given back with, whose mark is taken back with it, or null.
     * @param payments 1.0.0: how many payments it was given back with (more than one: "The payments you gave it back
     * with are put back as they were.").
     * @param paidBackRest 1.0.0 (E 149): the lent loan made from a paying-back payment's extra: "The payment stays
     * marked as paying back, so the ₹1,000 is not counted anywhere."
     */
    data class ByHand(
        val friend: String,
        val amountMinor: Long,
        val lentOn: LocalDate,
        val repayments: Int,
        val borrowed: Boolean = false,
        val payment: RepaymentPayment? = null,
        val payments: Int = 0,
        val paidBackRest: Boolean = false,
    ) : DeleteQuestion

    /**
     * "Not lent after all?" (A 15): a loan from a payment still here, which goes back to [before].
     *
     * @param month the payment's month ("counts in November again").
     */
    data class NotLent(
        val friend: String,
        val amountMinor: Long,
        val month: YearMonth,
        val before: ExpenseStatus,
        val repayments: Int,
    ) : DeleteQuestion

    /**
     * 1.0.0 (E 145, E 110): "Not borrowed after all?" for a borrowed loan from money in still here: the money in stays,
     * no longer marked.
     *
     * @param repayments its repayments typed in by hand.
     * @param payments the payments it was given back with, put back as they were.
     */
    data class NotBorrowed(val friend: String, val amountMinor: Long, val repayments: Int, val payments: Int) : DeleteQuestion
}

/** Everything the person can do on Add a loan and Edit loan. */
sealed interface LoanFormEvent {
    /** The amount field changed to [text]. */
    data class AmountChanged(val text: String) : LoanFormEvent

    /** The Name field changed to [text]. */
    data class QueryChanged(val text: String) : LoanFormEvent

    /** A person's row was tapped. */
    data class PersonPicked(val key: String) : LoanFormEvent

    /** "Add “Sneha”" was tapped. */
    data object NewPersonPicked : LoanFormEvent

    /** The date row: open the phone's date picker. */
    data object PickDate : LoanFormEvent

    /** A day was picked. */
    data class DatePicked(val date: LocalDate) : LoanFormEvent

    /** The date picker closed, after a pick or without one. */
    data object DatePickerClosed : LoanFormEvent

    /** The note changed to [text]. */
    data class NoteChanged(val text: String) : LoanFormEvent

    /** "Add loan" or "Save changes". */
    data object Submit : LoanFormEvent

    /** "Delete loan" (Edit loan): asked first. */
    data object Delete : LoanFormEvent

    /** "Delete loan" or "Not lent" in the question. */
    data object ConfirmDelete : LoanFormEvent

    /** "Keep it", Back or a tap on the scrim: the question closes. */
    data object DismissDelete : LoanFormEvent

    /** 1.0.0 part E3 (E 142, E 144): the Lent | Borrowed toggle: the form moves to [side]. */
    data class Side(val side: LoanDirection) : LoanFormEvent

    /** 1.0.0 (E 142): "Came into your bank?": the money in sheet opens. */
    data object OpenMoneyIn : LoanFormEvent

    /** 1.0.0 (E 143): a money in was picked: Borrowed from a friend opens for it. */
    data class MoneyInPicked(val expenseId: Long) : LoanFormEvent

    /** 1.0.0 (E 143): "Close", Back or the scrim: the money in sheet closes. */
    data object CloseMoneyIn : LoanFormEvent

    /** The back button. Handled by the caller. */
    data object Back : LoanFormEvent
}

/**
 * What a loan form holds while it is filled in, and how each event changes it; the ViewModels of Add a loan and Edit
 * loan keep one, with the people read once ([PickerChoices]). Kept in a [SavedStateHandle] while Android stops the app.
 */
internal data class LoanFormInput(
    val amountText: String = "",
    val query: String = "",
    val chosenKey: String? = null,
    val date: LocalDate,
    val note: String = "",
    val pickingDate: Boolean = false,
    val amountError: AmountError? = null,
    val showPersonError: Boolean = false,
    val saving: Boolean = false,
    val refused: Int = 0,
) {
    /** This input after [event]; events that are not about a field leave it as it is. The amount is in [currency]. */
    fun after(event: LoanFormEvent, listed: List<PickerPerson>, today: LocalDate, currency: String = Expense.INR): LoanFormInput = when (event) {
        is LoanFormEvent.AmountChanged -> copy(amountText = LoanForms.cleanAmountText(event.text, currency), amountError = null)
        is LoanFormEvent.QueryChanged -> {
            val text = event.text.take(LendMath.MAX_NAME)
            val chosen = PickerChoices.chosenAfterTyping(listed, text, chosenKey)
            copy(query = text, chosenKey = chosen, showPersonError = showPersonError && chosen == null)
        }
        is LoanFormEvent.PersonPicked -> copy(chosenKey = event.key, showPersonError = false)
        LoanFormEvent.NewPersonPicked -> if (query.isBlank()) this else copy(chosenKey = PickerChoices.NEW_PERSON_KEY, showPersonError = false)
        LoanFormEvent.PickDate -> copy(pickingDate = true)
        is LoanFormEvent.DatePicked -> copy(date = minOf(event.date, today), pickingDate = false)
        LoanFormEvent.DatePickerClosed -> copy(pickingDate = false)
        is LoanFormEvent.NoteChanged -> copy(note = event.text)
        // The side is the ViewModel's (it reads the other side's people): a side change keeps what was typed and chosen.
        LoanFormEvent.Submit, LoanFormEvent.Delete, LoanFormEvent.ConfirmDelete, LoanFormEvent.DismissDelete, LoanFormEvent.Back,
        is LoanFormEvent.Side, LoanFormEvent.OpenMoneyIn, is LoanFormEvent.MoneyInPicked, LoanFormEvent.CloseMoneyIn,
        -> this
    }

    /** Who is chosen, as the repository takes it; null for nobody. */
    fun choice(listed: List<PickerPerson>): PersonChoice? = PickerChoices.choiceOf(listed, query, chosenKey)

    /** The fields as they show; the amount is in [currency]; 1.0.0, the form is on the [direction] side. */
    fun form(
        listed: List<PickerPerson>,
        lentTo: List<LendPerson>,
        colors: AvatarColors,
        today: LocalDate,
        currency: String = Expense.INR,
        direction: LoanDirection = LoanDirection.LENT,
        side: SideSwitch = SideSwitch.Hidden,
    ): LoanForm = LoanForm(
        amountText = amountText,
        amountError = amountError,
        picker = PickerChoices.stateOf(listed, query, chosenKey, lentTo, colors, currency, direction),
        showPersonError = showPersonError,
        date = date,
        today = today,
        pickingDate = pickingDate,
        note = note,
        saving = saving,
        refusedSubmits = refused,
        currency = currency,
        direction = direction,
        side = side,
    )

    /** Writes the fields worth keeping into [saved]. */
    fun saveTo(saved: SavedStateHandle) {
        saved[AMOUNT_KEY] = amountText
        saved[QUERY_KEY] = query
        saved[CHOSEN_KEY] = chosenKey
        saved[DAY_KEY] = date.toEpochDay()
        saved[NOTE_KEY] = note
        saved[PICKING_KEY] = pickingDate
    }

    /** Reading it back. */
    companion object {
        private const val AMOUNT_KEY = "loan_amount"
        private const val QUERY_KEY = "loan_query"
        private const val CHOSEN_KEY = "loan_chosen"
        private const val DAY_KEY = "loan_day"
        private const val NOTE_KEY = "loan_note"
        private const val PICKING_KEY = "loan_picking"

        /** The input kept in [saved] before Android stopped the app, or null when nothing was kept. */
        fun restore(saved: SavedStateHandle, today: LocalDate): LoanFormInput? {
            if (!saved.contains(DAY_KEY)) return null
            return LoanFormInput(
                amountText = saved[AMOUNT_KEY] ?: "",
                query = saved[QUERY_KEY] ?: "",
                chosenKey = saved[CHOSEN_KEY],
                date = saved.get<Long>(DAY_KEY)?.let(LocalDate::ofEpochDay)?.let { minOf(it, today) } ?: today,
                note = saved[NOTE_KEY] ?: "",
                pickingDate = saved[PICKING_KEY] ?: false,
            )
        }
    }
}
