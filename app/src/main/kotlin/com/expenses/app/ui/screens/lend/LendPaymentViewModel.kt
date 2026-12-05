package com.expenses.app.ui.screens.lend

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.payee
import com.expenses.app.data.repository.ExpenseRepository
import com.expenses.app.lend.CannotLend
import com.expenses.app.lend.LendMath
import com.expenses.app.lend.LendPerson
import com.expenses.app.lend.LendRepository
import com.expenses.app.lend.PersonChoice
import com.expenses.app.lend.PickerPerson
import com.expenses.app.lend.PickerSource
import com.expenses.app.lend.lendAvatarColors
import com.expenses.app.lend.newLendAvatarColor
import com.expenses.app.ui.components.AvatarColors
import com.expenses.app.ui.screens.payment.PaymentAccount
import com.expenses.app.ui.screens.payment.PaymentTime
import com.expenses.app.ui.state.keepForm
import java.time.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Lent to a friend for the payment [expenseId] (design/spec/v0.4.0 A 06 to A 12; spec b3, b9): who it was lent to, and
 * a note. "Mark as lent" marks the whole payment as lent in one write ([LendRepository.lendPayment]); the screen then
 * moves on to Lent (result).
 *
 * The people are read once, when the screen opens ([LendRepository.pickerPeople]): the person the payment's payee
 * names first, and chosen to start with; then people lent to before; then friends from the person's groups. Typing in
 * the Name field filters them; a typed name equal (trimmed, ignoring case) to a listed name chooses that person, any
 * other offers "Add “Sneha”", chosen at once. Clearing a typed new name leaves nobody chosen.
 *
 * A payment that cannot be lent shows Nothing to mark here (A 12), at once or when "Mark as lent" finds it so (split,
 * deleted or lent elsewhere meanwhile). Nothing about the SMS is read here but the payee, its UPI ID and the amount.
 *
 * @param expenseId the payment.
 * @param expenses where the payment is read.
 * @param loans where the loan is written and the people are read.
 * @param clock for "Today 9:12".
 * @param savedState where the typed name, the choice and the note are kept while Android stops the app.
 * @param groupColors the avatar colours of the person's groups (`GroupsRepository.observeAvatarColors`), so a group
 * friend has the colour they have in Groups.
 */
class LendPaymentViewModel(
    private val expenseId: Long,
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
        val cannot: CannotLend? = null,
    )

    private val local = MutableStateFlow(
        Local(
            query = savedState[QUERY_KEY] ?: "",
            chosenKey = savedState[CHOSEN_KEY],
            note = savedState[NOTE_KEY] ?: "",
        ),
    )

    /** Whether the choice was kept from before Android stopped the app: then the first read does not choose. */
    private val restored = savedState.contains(CHOSEN_KEY) || savedState.contains(QUERY_KEY)

    /** The people the picker lists, read once; null until read. */
    private val people = MutableStateFlow<List<PickerPerson>?>(null)

    init {
        savedState.keepForm(viewModelScope, local) {
            set(QUERY_KEY, it.query)
            set(CHOSEN_KEY, it.chosenKey)
            set(NOTE_KEY, it.note)
        }
        viewModelScope.launch {
            val payment = expenses.get(expenseId)
            val listed = loans.pickerPeople(payment?.payee, payment?.counterpartyVpa)
            if (!restored) {
                // The person the payment names is chosen to start with (A 06); with nobody named, nobody is (A 09).
                listed.firstOrNull { it.matchesPayment }?.let { first -> local.update { it.copy(chosenKey = keyOf(first)) } }
            }
            people.value = listed
        }
    }

    /** The screen's state. */
    val state: StateFlow<LendPaymentUiState> = combine(
        expenses.observe(expenseId),
        people,
        local,
        loans.observePeopleByFirstLent(),
        groupColors,
    ) { row, listed, local, lentTo, colors ->
        val expense = row?.expense
        val reason = LendMath.whyNotLend(expense)
        when {
            local.loanId != null -> LendPaymentUiState.Lent(local.loanId)
            local.cannot != null -> LendPaymentUiState.Cannot(local.cannot)
            // While "Mark as lent" is written the row turns LENT a moment before the loan id comes back.
            reason != null && !local.saving -> LendPaymentUiState.Cannot(reason.shown())
            expense == null || listed == null -> LendPaymentUiState.Loading
            else -> LendPaymentUiState.Form(
                header = LendHeader(
                    amountMinor = expense.amountMinor,
                    time = PaymentTime.of(expense.occurredAt, clock),
                    account = PaymentAccount.from(row.account),
                    paidWith = expense.paidWith,
                    payee = expense.payee,
                    typed = expense.source == ExpenseSource.MANUAL,
                ),
                picker = pickerState(listed, local, lentTo, colors),
                note = local.note,
                showError = local.showError,
                saving = local.saving,
                refusedSubmits = local.refused,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), LendPaymentUiState.Loading)

    /** Handles what the person did. Back is handled by the caller. */
    fun onEvent(event: LendPaymentEvent) {
        when (event) {
            is LendPaymentEvent.QueryChanged -> typed(event.text.take(LendMath.MAX_NAME))
            is LendPaymentEvent.PersonPicked -> local.update { it.copy(chosenKey = event.key, showError = false) }
            LendPaymentEvent.NewPersonPicked -> local.update {
                if (it.query.isBlank()) it else it.copy(chosenKey = NEW_KEY, showError = false)
            }
            is LendPaymentEvent.NoteChanged -> local.update { it.copy(note = event.text) }
            LendPaymentEvent.Mark -> mark()
            LendPaymentEvent.Back -> Unit
        }
    }

    /**
     * The Name field changed: a name equal to a listed person's chooses them; any other name is the new person, chosen;
     * a blank field leaves a listed person chosen, and nobody when the new person was.
     */
    private fun typed(text: String) {
        val listed = people.value.orEmpty()
        val name = text.trim()
        val same = listed.firstOrNull { it.name.trim().equals(name, ignoreCase = true) || it.shortName.equals(name, ignoreCase = true) }
        local.update {
            val chosen = when {
                name.isEmpty() -> it.chosenKey.takeUnless { key -> key == NEW_KEY }
                same != null -> keyOf(same)
                else -> NEW_KEY
            }
            it.copy(query = text, chosenKey = chosen, showError = it.showError && chosen == null)
        }
    }

    private fun mark() {
        val now = local.value
        if (now.saving || state.value !is LendPaymentUiState.Form) return
        val who = choiceOf(now)
        if (who == null) {
            local.update { it.copy(showError = true, refused = it.refused + 1) }
            return
        }
        local.update { it.copy(saving = true, showError = false) }
        viewModelScope.launch {
            val loanId = loans.lendPayment(expenseId, who, now.note)
            local.update {
                if (loanId != null) {
                    it.copy(saving = false, loanId = loanId)
                } else {
                    it.copy(saving = false, cannot = (LendMath.whyNotLend(expenses.get(expenseId)) ?: CannotLend.GONE).shown())
                }
            }
        }
    }

    /** Who [local] has chosen, as the repository takes it; null for nobody. */
    private fun choiceOf(local: Local): PersonChoice? = when (val key = local.chosenKey) {
        null -> null
        NEW_KEY -> LendMath.cleanName(local.query)?.let { PersonChoice.Typed(it) }
        else -> people.value.orEmpty().firstOrNull { keyOf(it) == key }?.choice
    }

    private fun pickerState(
        listed: List<PickerPerson>,
        local: Local,
        lentTo: List<LendPerson>,
        colors: AvatarColors,
    ): PersonPickerState {
        val avatars = lendAvatarColors(lentTo, colors)
        val name = local.query.trim()
        val shown = if (name.isEmpty()) {
            listed
        } else {
            listed.filter { it.name.contains(name, ignoreCase = true) }
        }
        val same = listed.any { it.name.trim().equals(name, ignoreCase = true) || it.shortName.equals(name, ignoreCase = true) }
        return PersonPickerState(
            query = local.query,
            rows = shown.map { person ->
                val choice = person.choice
                PickerRow(
                    key = keyOf(person),
                    name = person.shortName,
                    initial = initialOf(person.name),
                    avatarColor = when (choice) {
                        is PersonChoice.Existing -> avatars[choice.personId] ?: newLendAvatarColor(null, lentTo, colors)
                        is PersonChoice.Known -> newLendAvatarColor(choice.key, lentTo, colors)
                        is PersonChoice.Typed -> newLendAvatarColor(null, lentTo, colors)
                    },
                    line = when {
                        person.matchesPayment -> PickerLine.MatchesPayment
                        person.source == PickerSource.GROUP -> PickerLine.FromGroups
                        person.outMinor > 0 -> PickerLine.StillOut(person.outMinor)
                        else -> PickerLine.PaidBack
                    },
                    chosen = keyOf(person) == local.chosenKey,
                )
            },
            newName = name.takeIf { it.isNotEmpty() && !same },
            newChosen = local.chosenKey == NEW_KEY && name.isNotEmpty() && !same,
            nobodyYet = listed.isEmpty() && name.isEmpty(),
        )
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val QUERY_KEY = "lend_query"
        const val CHOSEN_KEY = "lend_chosen"
        const val NOTE_KEY = "lend_note"

        /** The key of the new person typed in the Name field. */
        const val NEW_KEY = "new"

        /** The key of a picker row: the person lent to before, or the group friend. */
        fun keyOf(person: PickerPerson): String = when (val choice = person.choice) {
            is PersonChoice.Existing -> "p:${choice.personId}"
            is PersonChoice.Known -> "k:${choice.key}"
            is PersonChoice.Typed -> "t:${choice.name.lowercase()}"
        }

        /** A friend's expense or money in has no sentence of its own on Nothing to mark here (questions.md D4). */
        fun CannotLend.shown(): CannotLend = if (this == CannotLend.NOT_A_PAYMENT) CannotLend.GONE else this
    }
}

/** The letter in a person's avatar: the first letter of their name, upper case ("P" for Priya). */
internal fun initialOf(name: String): String =
    name.trim().firstOrNull()?.uppercaseChar()?.toString().orEmpty()
