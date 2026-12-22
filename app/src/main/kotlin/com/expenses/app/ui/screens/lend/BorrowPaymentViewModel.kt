package com.expenses.app.ui.screens.lend

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.payee
import com.expenses.app.data.repository.ExpenseRepository
import com.expenses.app.lend.BorrowRefusal
import com.expenses.app.lend.LendMath
import com.expenses.app.lend.LendRepository
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.PersonChoice
import com.expenses.app.lend.PickerPerson
import com.expenses.app.notify.PaymentApps
import com.expenses.app.ui.components.AvatarColors
import com.expenses.app.ui.screens.payment.PaymentAccount
import com.expenses.app.ui.screens.payment.PaymentTime
import com.expenses.app.ui.state.keepForm
import java.time.Clock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Borrowed from a friend for the money in [creditId] (1.0.0, build/keep/v1.0.0/spec-E.md b3 to b5, E 102 to E 107): who
 * lent it, and a note. "Mark as borrowed" stores a borrowed loan of its whole amount in one write
 * ([LendRepository.borrowPayment]); the money in itself is not touched and never counts as spending. The screen then
 * moves on to Borrowed (result).
 *
 * The people are read once, when the screen opens ([LendRepository.pickerPeople] on the Borrowed side): the people the
 * money in matches first, then people borrowed from before, then people only lent to, then group friends. What it starts
 * with (b5, R2):
 * - opened from "Rahul lent me this" (E 111, [personId]): that person is chosen, whatever the rules below give;
 * - exactly one person matches: they are chosen (E 102);
 * - two or more match: nobody is chosen, and "2 people match. Choose who it was from." shows (E 105);
 * - nobody matches and the SMS names a person: the Name field holds the cleaned name ([LendMath.nameFromMoneyIn]) and
 *   "Add “Sneha Rao”" / "Name on the money in" is chosen (E 103);
 * - otherwise the Name field is empty and nobody is chosen; when the SMS printed only a UPI ID, a line says so (E 104)
 *   until a name is typed or someone is chosen. A UPI ID or a bank's name is never put in as a person's name.
 *
 * Typing works as on Lent to a friend ([PickerChoices]). Money in that cannot be marked shows Nothing to mark here
 * (E 107), at once or when "Mark as borrowed" finds it so ([LendRepository.borrowRefusalFor]). Nothing about the SMS is
 * read here but who it names, its UPI ID and the amount.
 *
 * @param creditId the money in.
 * @param personId the friend to start with ("Rahul lent me this" on Money received), or null for the rules above.
 * @param expenses where the money in is read.
 * @param loans where the loan is written and the people are read.
 * @param clock for "Today 8:15".
 * @param savedState where the typed name, the choice and the note are kept while Android stops the app.
 * @param groupColors the avatar colours of the person's groups, so a group friend has the colour they have in Groups.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BorrowPaymentViewModel(
    private val creditId: Long,
    private val personId: Long?,
    private val expenses: ExpenseRepository,
    private val loans: LendRepository,
    private val clock: Clock,
    savedState: SavedStateHandle = SavedStateHandle(),
    groupColors: Flow<AvatarColors> = flowOf(AvatarColors.None),
) : ViewModel() {
    /** What only this screen holds. */
    private data class Local(
        val query: String = "",
        val chosenKey: String? = null,
        val note: String = "",
        val showError: Boolean = false,
        val saving: Boolean = false,
        val refused: Int = 0,
        val loanId: Long? = null,
        val cannot: BorrowRefusal? = null,
    )

    /** What is read once when the screen opens: the people listed and the name cleaned from the money in. */
    private data class Read(val people: List<PickerPerson>, val cleaned: String?)

    private val local = MutableStateFlow(
        Local(
            query = savedState[QUERY_KEY] ?: "",
            chosenKey = savedState[CHOSEN_KEY],
            note = savedState[NOTE_KEY] ?: "",
        ),
    )

    /** Whether the choice was kept from before Android stopped the app: then the first read does not choose. */
    private val restored = savedState.contains(CHOSEN_KEY) || savedState.contains(QUERY_KEY)

    /** The people and the cleaned name, read once; null until read. */
    private val read = MutableStateFlow<Read?>(null)

    init {
        savedState.keepForm(viewModelScope, local) {
            set(QUERY_KEY, it.query)
            set(CHOSEN_KEY, it.chosenKey)
            set(NOTE_KEY, it.note)
        }
        viewModelScope.launch {
            val credit = expenses.get(creditId)
            val listed = loans.pickerPeople(
                credit?.counterparty,
                credit?.counterpartyVpa,
                LoanDirection.BORROWED,
                credit?.currency ?: Expense.INR,
            )
            val cleaned = credit?.let { LendMath.nameFromMoneyIn(it.counterparty, it.counterpartyVpa) }
            if (!restored) {
                val (query, chosen) = startOf(listed, cleaned)
                local.update { it.copy(query = query, chosenKey = chosen) }
            }
            read.value = Read(listed, cleaned)
        }
    }

    /** Why the money in cannot be marked now, read again whenever it, its loan or its repayments change. */
    private val refusal: Flow<BorrowRefusal?> = combine(
        expenses.observe(creditId),
        loans.observeLoanOfPayment(creditId),
        loans.observeCreditRepayment(creditId),
    ) { row, loan, repaid -> Triple(row?.expense, loan?.loan?.id, repaid != null) }
        .distinctUntilChanged()
        .mapLatest { loans.borrowRefusalFor(creditId) }

    private val avatars = combine(loans.observePeopleByFirstLent(), groupColors) { people, colors -> people to colors }

    /** The screen's state. */
    val state: StateFlow<BorrowPaymentUiState> = combine(
        expenses.observe(creditId),
        refusal,
        read,
        local,
        avatars,
    ) { row, reason, read, local, (people, colors) ->
        val expense = row?.expense
        when {
            local.loanId != null -> BorrowPaymentUiState.Borrowed(local.loanId)
            local.cannot != null -> BorrowPaymentUiState.Cannot(local.cannot)
            // While "Mark as borrowed" is written the loan appears a moment before its id comes back.
            reason != null && !local.saving -> BorrowPaymentUiState.Cannot(reason.shown())
            expense == null || read == null -> BorrowPaymentUiState.Loading
            else -> {
                val picker = PickerChoices.stateOf(
                    read.people, local.query, local.chosenKey, people, colors, expense.currency, LoanDirection.BORROWED, read.cleaned,
                )
                val matching = read.people.count { it.matchesPayment }
                BorrowPaymentUiState.Form(
                    header = BorrowHeader(
                        amountMinor = expense.amountMinor,
                        time = PaymentTime.of(expense.occurredAt, clock),
                        account = PaymentAccount.from(row.account),
                        paidWith = expense.paidWith,
                        from = expense.payee?.trim()?.takeIf(String::isNotEmpty),
                        typed = expense.source == ExpenseSource.MANUAL,
                        currency = expense.currency,
                        app = PaymentApps.of(expense.notificationApp),
                    ),
                    picker = picker,
                    note = local.note,
                    // Only while nobody is chosen (b5): a person picked, or "Rahul lent me this" (E 111), takes it away.
                    upiOnly = local.query.isBlank() && !picker.anyoneChosen && read.cleaned == null && matching == 0 &&
                        printsOnlyUpiId(expense),
                    matching = if (matching >= 2 && !picker.anyoneChosen && local.query.isBlank()) matching else 0,
                    showError = local.showError,
                    saving = local.saving,
                    refusedSubmits = local.refused,
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), BorrowPaymentUiState.Loading)

    /** Handles what the person did. Back is handled by the caller. */
    fun onEvent(event: BorrowPaymentEvent) {
        when (event) {
            is BorrowPaymentEvent.QueryChanged -> typed(event.text.take(LendMath.MAX_NAME))
            is BorrowPaymentEvent.PersonPicked -> local.update { it.copy(chosenKey = event.key, showError = false) }
            BorrowPaymentEvent.NewPersonPicked -> local.update {
                if (it.query.isBlank()) it else it.copy(chosenKey = PickerChoices.NEW_PERSON_KEY, showError = false)
            }
            is BorrowPaymentEvent.NoteChanged -> local.update { it.copy(note = event.text) }
            BorrowPaymentEvent.Mark -> mark()
            BorrowPaymentEvent.Back -> Unit
        }
    }

    /** The Name field changed: see [PickerChoices.chosenAfterTyping]. */
    private fun typed(text: String) {
        val listed = read.value?.people.orEmpty()
        local.update {
            val chosen = PickerChoices.chosenAfterTyping(listed, text, it.chosenKey)
            it.copy(query = text, chosenKey = chosen, showError = it.showError && chosen == null)
        }
    }

    private fun mark() {
        val now = local.value
        if (now.saving || state.value !is BorrowPaymentUiState.Form) return
        val who = choiceOf(now)
        if (who == null) {
            local.update { it.copy(showError = true, refused = it.refused + 1) }
            return
        }
        local.update { it.copy(saving = true, showError = false) }
        viewModelScope.launch {
            val loanId = loans.borrowPayment(creditId, who, now.note)
            val cannot = if (loanId == null) (loans.borrowRefusalFor(creditId) ?: BorrowRefusal.GONE).shown() else null
            local.update { it.copy(saving = false, loanId = loanId, cannot = cannot) }
        }
    }

    /** Who [local] has chosen, as the repository takes it; null for nobody. */
    private fun choiceOf(local: Local): PersonChoice? = PickerChoices.choiceOf(read.value?.people.orEmpty(), local.query, local.chosenKey)

    /** The Name field and the person chosen to start with (spec-E.md b5, R2). */
    private fun startOf(listed: List<PickerPerson>, cleaned: String?): Pair<String, String?> {
        val explicit = personId?.let { id -> listed.firstOrNull { (it.choice as? PersonChoice.Existing)?.personId == id } }
        val matched = listed.filter { it.matchesPayment }
        return when {
            explicit != null -> "" to PickerChoices.pickerKeyOf(explicit)
            matched.size == 1 -> "" to PickerChoices.pickerKeyOf(matched.single())
            matched.size > 1 -> "" to null
            cleaned != null -> cleaned to PickerChoices.chosenAfterTyping(listed, cleaned, null)
            else -> "" to null
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val QUERY_KEY = "borrow_query"
        const val CHOSEN_KEY = "borrow_chosen"
        const val NOTE_KEY = "borrow_note"

        /** Not money in at all says what a gone row says (as A 12 does, questions.md D4). */
        fun BorrowRefusal.shown(): BorrowRefusal = if (this == BorrowRefusal.NOT_MONEY_IN) BorrowRefusal.GONE else this

        /** True when the SMS named nobody but printed a UPI ID (E 104): no name, or the name is itself a UPI ID. */
        fun printsOnlyUpiId(expense: Expense): Boolean {
            val name = expense.counterparty?.trim().orEmpty()
            return !expense.counterpartyVpa.isNullOrBlank() && (name.isEmpty() || '@' in name)
        }
    }
}
