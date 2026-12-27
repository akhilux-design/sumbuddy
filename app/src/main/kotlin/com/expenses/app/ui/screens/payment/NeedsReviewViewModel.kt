package com.expenses.app.ui.screens.payment

import android.database.sqlite.SQLiteConstraintException
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.model.ReviewItem
import com.expenses.app.data.repository.ExpenseRepository
import com.expenses.app.data.repository.ReviewRepository
import com.expenses.app.data.repository.TransactionRunner
import com.expenses.app.ui.screens.currency.KeepApartAsk
import com.expenses.app.ui.state.keepForm
import com.expenses.parser.Direction
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What Needs review (design 02-everyday/19-needs-review) shows. */
sealed interface NeedsReviewUiState {
    /** The messages are being read. */
    data object Loading : NeedsReviewUiState

    /**
     * The open messages, newest first, with the form of the one being checked.
     *
     * @param items every message that still needs a decision; empty when all are sorted.
     * @param form the form of the open message, or null when there is none.
     * @param today today's date, to write dates as "14 Nov".
     * @param added what was added last, shown as a short confirmation, or null.
     */
    @Immutable
    data class Shown(
        val items: List<ReviewEntry>,
        val form: ReviewForm?,
        val today: LocalDate,
        val added: ReviewAdded?,
    ) : NeedsReviewUiState
}

/**
 * One message the parser could not read for sure. Its text stays on this phone and is cleared once it is sorted.
 *
 * @param id the review item's id.
 * @param sender who sent it, for example "VM-HDFCBK".
 * @param body the message text.
 * @param date the day it arrived.
 * @param amountMinor the amount found in the text, in minor units of [currency], or null when there is none.
 * @param currency 1.0.0 part G (S18, spec-G.md b8): the currency the text names first: rupees, another currency's code,
 * or [UNKNOWN_MESSAGE_CURRENCY] for a sign the app cannot name ("¥").
 */
@Immutable
data class ReviewEntry(
    val id: Long,
    val sender: String,
    val body: String,
    val date: LocalDate,
    val amountMinor: Long?,
    val currency: String = Expense.INR,
)

/**
 * The form of the message being checked.
 *
 * @param itemId the review item it belongs to.
 * @param amountText the amount field as typed; filled with the amount found in the text.
 * @param payee the "Paid to" field as typed.
 * @param amountError true after Save with an amount that is empty, zero or not a number.
 * @param saving true while the expense is stored; the buttons ignore more taps.
 * @param refusedSubmits how many times Save was refused for the amount on this screen; each one shakes the amount
 * and plays the reject haptic. It only grows, so switching messages never looks like a new refusal.
 * @param messageCurrency 1.0.0 part G (S18, spec-G.md b8, G 228): the message's currency when it is not rupees (a
 * code, or [UNKNOWN_MESSAGE_CURRENCY]): a line names it; null for rupees.
 * @param currency the currency the amount is written in (its mark) and Save stores the payment in: the message's,
 * rupees for a sign the app cannot name. Save waits while it is not added ([canSave]).
 * @param canSave false while the message's currency is not added: "Add US dollars" takes Save's place.
 * @param addingCurrency "Keep US dollars apart?" while it is asked (b4), or null.
 */
@Immutable
data class ReviewForm(
    val itemId: Long,
    val amountText: String,
    val payee: String,
    val amountError: Boolean,
    val saving: Boolean,
    val refusedSubmits: Int = 0,
    val messageCurrency: String? = null,
    val currency: String = Expense.INR,
    val canSave: Boolean = true,
    val addingCurrency: KeepApartAsk? = null,
)

/** What saving a checked message did. */
enum class ReviewOutcome {
    /** A payment out was added to the month. */
    Spend,

    /** Money in was listed; it never counts as spending. */
    MoneyIn,

    /** The same payment was already stored from another SMS, so nothing was added again. */
    AlreadyCounted,
}

/**
 * What was just saved from a message, for the line "Added ₹1,200 to November.".
 *
 * @param amountMinor the amount, in paise.
 * @param month the month it falls in.
 * @param outcome whether it was added as spending, listed as money in, or already stored.
 * @param currency 1.0.0 part G (S18): the currency it was stored in.
 */
@Immutable
data class ReviewAdded(
    val amountMinor: Long,
    val month: YearMonth,
    val outcome: ReviewOutcome = ReviewOutcome.Spend,
    val currency: String = Expense.INR,
)

/** Everything the person can do on Needs review. */
sealed interface NeedsReviewEvent {
    /** A folded message was tapped: open its form. */
    data class Open(val itemId: Long) : NeedsReviewEvent

    /** The amount field changed to [text]. */
    data class AmountChanged(val text: String) : NeedsReviewEvent

    /** The "Paid to" field changed to [text]. */
    data class PayeeChanged(val text: String) : NeedsReviewEvent

    /** "Save": add the open message as an expense. */
    data object Save : NeedsReviewEvent

    /** "Skip": the open message is left out, as neither spending nor money in. */
    data object Skip : NeedsReviewEvent

    /** The back button. */
    data object Back : NeedsReviewEvent

    /** 1.0.0 part G (S18, G 228): "Add US dollars" in Save's place: ask "Keep US dollars apart?" first (b4). */
    data object AddCurrency : NeedsReviewEvent

    /** 1.0.0 part G (S18): "Add US dollars" in the question: it is added (and opened); the amount reads "$" now. */
    data object ConfirmAddCurrency : NeedsReviewEvent

    /** 1.0.0 part G (S18): "Cancel" in the question, or it was dismissed. */
    data object DismissAddCurrency : NeedsReviewEvent
}

/**
 * Needs review: messages that look like payments but could not be read for sure. The person types the amount to
 * add one as an expense (it counts at once, with the message kept as its original message), or marks it as not a
 * spend. Either way the item is resolved and its text cleared from the review list.
 *
 * @param reviews the open messages.
 * @param expenses where an added message is stored and its category guessed.
 * @param transactions keeps storing the expense and resolving the message together.
 * @param clock for today's date and the time zone.
 * @param savedState where the open form is kept while Android stops the app in the background.
 * @param currencies 1.0.0 part G (S18): the added currencies, rupees among them.
 * @param addCurrency adds a currency and opens it (`CurrencyRepository.add`).
 * @param fromPhoneIn how many payments in a currency were read from the phone, for "Keep US dollars apart?" (G 192).
 *
 * A message in another currency (1.0.0 part G, S18; spec-G.md b8, G 228, edge case 20) says so under its text. In a
 * currency the person added, the amount takes its mark and Save stores the payment in it; in one not added, "Add US
 * dollars" takes Save's place; a sign the app cannot name ("¥") is saved in rupees as before.
 */
class NeedsReviewViewModel(
    private val reviews: ReviewRepository,
    private val expenses: ExpenseRepository,
    private val transactions: TransactionRunner,
    private val clock: Clock,
    savedState: SavedStateHandle,
    currencies: Flow<Set<String>> = flowOf(setOf(Expense.INR)),
    private val addCurrency: suspend (String) -> Boolean = { false },
    private val fromPhoneIn: suspend (String) -> Int = { 0 },
) : ViewModel() {
    /** What the screen adds to the stored messages. */
    private data class Local(
        val openId: Long? = null,
        val amountText: String? = null,
        val payee: String = "",
        val amountError: Boolean = false,
        val saving: Boolean = false,
        val added: ReviewAdded? = null,
        val refusedSubmits: Int = 0,
        val addingCurrency: KeepApartAsk? = null,
    )

    /** The last Save or Skip, until the message after it has been open for a moment ([takeOpen]). */
    private var taking: Job? = null

    /** A tapped message, until it has been open for a moment ([open]). */
    private var opening: Job? = null

    /** Save and Skip do nothing yet: the open message has only just come under the finger. */
    private val waits: Boolean get() = taking?.isActive == true || opening?.isActive == true

    private val local = MutableStateFlow(
        Local(
            openId = savedState[OPEN_KEY],
            amountText = savedState[AMOUNT_KEY],
            payee = savedState[PAYEE_KEY] ?: "",
        ),
    )

    init {
        savedState.keepForm(viewModelScope, local) {
            set(OPEN_KEY, it.openId)
            set(AMOUNT_KEY, it.amountText)
            set(PAYEE_KEY, it.payee)
        }
    }

    /** The messages as last read, to find the open one when saving. */
    private var lastItems: List<ReviewItem> = emptyList()

    /** 1.0.0 part G (S18): the added currencies, rupees among them. */
    private val added: Flow<Set<String>> = currencies.map { it + Expense.INR }.distinctUntilChanged()

    /** The screen's state. */
    val state: StateFlow<NeedsReviewUiState> = combine(reviews.observeOpen(), local, added) { items, local, added ->
        lastItems = items
        val entries = items.map { it.toEntry() }
        val open = entries.firstOrNull { it.id == local.openId } ?: entries.firstOrNull()
        NeedsReviewUiState.Shown(
            items = entries,
            form = open?.let { entry ->
                val same = entry.id == local.openId
                // The amount is read in the message's currency, rupees for a sign the app cannot name (b8); Save
                // waits until that currency is added, so what was typed is read the same before and after.
                val other = entry.currency.takeIf { it != Expense.INR }
                val canSave = other == null || other == UNKNOWN_MESSAGE_CURRENCY || other in added
                val currency = other?.takeIf { it != UNKNOWN_MESSAGE_CURRENCY } ?: Expense.INR
                val found = entry.amountMinor?.takeIf { entry.currency == currency }
                ReviewForm(
                    itemId = entry.id,
                    amountText = local.amountText.takeIf { same } ?: found?.let { amountFieldText(it, currency) }.orEmpty(),
                    payee = if (same) local.payee else "",
                    amountError = same && local.amountError,
                    saving = same && local.saving,
                    refusedSubmits = local.refusedSubmits,
                    messageCurrency = other,
                    currency = currency,
                    canSave = canSave,
                    addingCurrency = local.addingCurrency?.takeIf { it.code == other },
                )
            },
            today = LocalDate.now(clock),
            added = local.added,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), NeedsReviewUiState.Loading)

    /** Handles what the person did. Back is handled by the caller and ignored here. */
    fun onEvent(event: NeedsReviewEvent) {
        when (event) {
            is NeedsReviewEvent.Open -> open(event.itemId)
            is NeedsReviewEvent.AmountChanged -> editOpen { it.copy(amountText = event.text, amountError = false) }
            is NeedsReviewEvent.PayeeChanged -> editOpen { it.copy(payee = event.text) }
            NeedsReviewEvent.Save -> save()
            NeedsReviewEvent.Skip -> skip()
            NeedsReviewEvent.Back -> Unit
            NeedsReviewEvent.AddCurrency -> askAddCurrency()
            NeedsReviewEvent.ConfirmAddCurrency -> confirmAddCurrency()
            NeedsReviewEvent.DismissAddCurrency -> local.update { it.copy(addingCurrency = null) }
        }
    }

    /**
     * Opens the tapped message [itemId]. The one above it folds, so its Save and Skip come where the message was tapped: they
     * wait as after a Save or Skip ([takeOpen]), or the second tap of a double tap took a message nobody has read.
     */
    private fun open(itemId: Long) {
        if (local.value.saving) return
        local.update { it.copy(openId = itemId).cleared() }
        opening?.cancel()
        opening = viewModelScope.launch { delay(TAKE_AFTER_MILLIS) }
    }

    /** "Add US dollars" (G 228): "Keep US dollars apart?" first, with the payments read from the phone that move. */
    private fun askAddCurrency() {
        val form = (state.value as? NeedsReviewUiState.Shown)?.form ?: return
        val code = form.messageCurrency?.takeIf { !form.canSave } ?: return
        viewModelScope.launch {
            val moving = fromPhoneIn(code)
            local.update { it.copy(addingCurrency = KeepApartAsk(code, moving)) }
        }
    }

    /** "Add US dollars" in the question: the currency is added (b4); back on this screen the amount reads "$". */
    private fun confirmAddCurrency() {
        val ask = local.value.addingCurrency ?: return
        local.update { it.copy(addingCurrency = null) }
        viewModelScope.launch { addCurrency(ask.code) }
    }

    /** Changes the open form, first pinning which message it belongs to (the first one when none was tapped). */
    private fun editOpen(change: (Local) -> Local) {
        val form = (state.value as? NeedsReviewUiState.Shown)?.form ?: return
        local.update { current ->
            val pinned = if (current.openId == form.itemId) {
                current
            } else {
                current.copy(openId = form.itemId).cleared().copy(amountText = form.amountText)
            }
            change(pinned)
        }
    }

    private fun save() {
        val form = (state.value as? NeedsReviewUiState.Shown)?.form ?: return
        if (form.saving || !form.canSave || waits) return
        val item = lastItems.firstOrNull { it.id == form.itemId } ?: return
        val currency = form.currency
        val amount = parseAmountMinor(form.amountText, currency)
        if (amount == null) {
            editOpen { it.copy(amountError = true, refusedSubmits = it.refusedSubmits + 1) }
            return
        }
        editOpen { it.copy(saving = true) }
        takeOpen(form) {
            val month = YearMonth.from(item.receivedAt.atZone(clock.zone))
            val direction = if (isMoneyInMessage(item.body)) Direction.CREDIT else Direction.DEBIT
            // The same rule as for SMS read automatically: a payment already stored from another message within 15
            // minutes, with the same amount and direction, is that payment, so it is not counted twice.
            val copies = expenses.findPossibleCopies(direction, amount, currency, item.receivedAt, referenceId = null)
            if (copies.any { it.source == ExpenseSource.SMS }) {
                reviews.resolve(item.id)
                local.update { Local(added = ReviewAdded(amount, month, ReviewOutcome.AlreadyCounted, currency)) }
                return@takeOpen
            }
            val payee = form.payee.trim().ifEmpty { null }
            // The person's "always this category" may give one of their own categories (Other, with its id).
            val category = expenses.guessChoice(payee)
            val expense = Expense(
                amountMinor = amount,
                direction = direction,
                counterparty = payee,
                category = category.category,
                customCategoryId = category.customId,
                occurredAt = item.receivedAt,
                source = ExpenseSource.SMS,
                status = ExpenseStatus.ADDED,
                paidWith = PaidWith.OTHER,
                smsId = item.smsId,
                smsSender = item.sender,
                smsReceivedAt = item.receivedAt,
                originalMessage = item.body,
                // 1.0.0 part G (S18, b8): in the message's currency when it is added.
                currency = currency,
            )
            try {
                transactions.run {
                    expenses.insert(expense)
                    reviews.resolve(item.id)
                }
            } catch (alreadyStored: SQLiteConstraintException) {
                // This message is already an expense (added another way), so only the review item is closed.
                reviews.resolve(item.id)
            }
            val outcome = if (direction == Direction.CREDIT) ReviewOutcome.MoneyIn else ReviewOutcome.Spend
            local.update { Local(added = ReviewAdded(amount, month, outcome, currency)) }
        }
    }

    /** Leaves the open message out. */
    private fun skip() {
        val form = (state.value as? NeedsReviewUiState.Shown)?.form ?: return
        if (form.saving || waits) return
        takeOpen(form) {
            reviews.resolve(form.itemId)
            local.update { Local() }
        }
    }

    /**
     * Takes the open message, [form]'s, off the list with [take]. The next one opens in its place, so Save and Skip do
     * nothing until that one has been on screen for a moment: a second tap was meant for the message before, the amount of
     * the next is often filled in already, and nothing on this screen brings a message back.
     */
    private fun takeOpen(form: ReviewForm, take: suspend () -> Unit) {
        taking = viewModelScope.launch {
            take()
            state.first { (it as? NeedsReviewUiState.Shown)?.form?.itemId != form.itemId }
            delay(TAKE_AFTER_MILLIS)
        }
    }

    private fun Local.cleared(): Local = copy(amountText = null, payee = "", amountError = false, added = null)

    private fun ReviewItem.toEntry(): ReviewEntry {
        val money = messageMoney(body)
        return ReviewEntry(
            id = id,
            sender = sender,
            body = body,
            date = receivedAt.atZone(clock.zone).toLocalDate(),
            amountMinor = money.amountMinor,
            currency = money.currency,
        )
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L

        /** How long a message is open before Save or Skip takes it: longer than a double tap, as Undo waits on Expense added. */
        const val TAKE_AFTER_MILLIS = 800L
        const val OPEN_KEY = "open_id"
        const val AMOUNT_KEY = "amount"
        const val PAYEE_KEY = "payee"
    }
}
