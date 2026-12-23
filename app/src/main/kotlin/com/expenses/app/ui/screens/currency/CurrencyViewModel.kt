package com.expenses.app.ui.screens.currency

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.repository.CurrencyRepository
import com.expenses.app.data.repository.CurrencyUse
import com.expenses.app.data.repository.DeleteOutcome
import com.expenses.app.data.repository.RemoveOutcome
import com.expenses.app.ui.time.UNDO_BAR_MILLIS
import java.time.YearMonth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One line of the Currency sheet (design/spec/v1.0.0 G 182 to G 186), in the sheet's order. */
sealed interface CurrencySheetItem {
    /** The currency's ISO 4217 code. */
    val code: String

    /**
     * An added currency: its row.
     *
     * @param monthTotalMinor what the person spent in it this month (their share of added payments in it, as its spent
     * card says), in its minor units; 0 shows "Nothing in November".
     * @param selected it is the open currency: the tick, read as selected.
     * @param removable it offers Remove: not rupees and not the open currency (spec-G.md b6).
     * @param hasIncome the month has income in it (1.0.0 part I): with nothing spent the row then says "Nothing spent in
     * November", never that the month has nothing (W11 review, BW11-7).
     */
    data class Currency(
        override val code: String,
        val monthTotalMinor: Long,
        val selected: Boolean,
        val removable: Boolean,
        val hasIncome: Boolean = false,
    ) : CurrencySheetItem

    /** A currency just removed: the in-place line "UAE dirham removed" with Undo (G 186), for a while. */
    data class Removed(override val code: String) : CurrencySheetItem

    /** A currency just deleted with what it held: the line "US dollars deleted", with no Undo (b6), for a while. */
    data class Deleted(override val code: String) : CurrencySheetItem
}

/**
 * "Delete US dollars?" (G 187): the currency that holds data and what deleting it does, by count. The counts are read
 * again while the dialog shows (W8 review, BW8-4), so they are always what it holds now.
 *
 * @param code the currency.
 * @param typed payments typed in it (money out): deleted.
 * @param loans its loans: deleted, as Delete loan does.
 * @param fromPhone payments read from the phone in it: kept, back under rupees, not counted.
 * @param income income typed in it (1.0.0 part I, spec-I.md G 187): deleted, and counted apart from [typed].
 */
data class CurrencyDeleteAsk(val code: String, val typed: Int, val loans: Int, val fromPhone: Int, val income: Int = 0)

/**
 * What the Currency sheet shows (G 182 to G 187).
 *
 * @param month the month the subtitles total ("in November").
 * @param open the open currency's code: its row has the tick, and the caption says how to remove it (G 184).
 * @param items the rows and in-place lines, rupees first, then the suggested order, then A to Z
 * ([CurrencyCatalog.sheetOrder]), with "Add a currency" after them.
 * @param deleting "Delete US dollars?" while it is open, else null.
 */
data class CurrencySheetUiState(
    val month: YearMonth,
    val open: String,
    val items: List<CurrencySheetItem>,
    val deleting: CurrencyDeleteAsk? = null,
)

/**
 * This sheet with [code] as the open currency: its row ticked and without Remove, every other row as
 * [CurrencyViewModel] shows it with [code] open; the totals and the lines stay. You draws the leaving sheet this way
 * with the open currency it reads from the settings, so while the sheet leaves the tick moves to the currency just
 * chosen, as the Theme sheet's tick does (W8 review, BW8-2).
 */
fun CurrencySheetUiState.openOn(code: String): CurrencySheetUiState {
    if (code == open) return this
    return copy(
        open = code,
        items = items.map { item ->
            if (item is CurrencySheetItem.Currency) {
                item.copy(selected = item.code == code, removable = item.code != Expense.INR && item.code != code)
            } else {
                item
            }
        },
    )
}

/** What the person does on the Currency sheet. */
sealed interface CurrencySheetEvent {
    /** A tap on a currency's row: opens it and closes the sheet (spec-G.md b5); on the open one, only closes it. */
    data class Choose(val code: String) : CurrencySheetEvent

    /** "Remove" on a row (b6): removed at once with Undo when it holds nothing, else "Delete US dollars?" first. */
    data class Remove(val code: String) : CurrencySheetEvent

    /** "Undo" on a removed line (G 186): the currency is back, with the same rows. */
    data class Undo(val code: String) : CurrencySheetEvent

    /**
     * "Delete US dollars" in G 187, on the dialog that showed [shown]: the currency is deleted only while it holds what
     * [shown] says; otherwise the dialog asks again with the counts as they are now (W8 review, BW8-4).
     */
    data class ConfirmDelete(val shown: CurrencyDeleteAsk) : CurrencySheetEvent

    /** "Cancel", Back or the scrim in G 187: nothing changes. */
    data object CancelDelete : CurrencySheetEvent

    /** "Add a currency": the host opens Add a currency and keeps the sheet under it. */
    data object AddCurrency : CurrencySheetEvent

    /** The sheet closes (Back, the scrim, a drag): the host hides it; the lines go. */
    data object Close : CurrencySheetEvent
}

/** What the Currency sheet's host does once. */
sealed interface CurrencySheetEffect {
    /** A currency was chosen (b5): close the sheet and stay where it was opened. */
    data object Close : CurrencySheetEffect
}

/**
 * The Currency sheet (1.0.0 part G1, build/keep/v1.0.0/spec-G.md b5, b6; design/spec/v1.0.0 G 182 to G 187): the added
 * currencies with this month's total, the open one ticked; choosing one opens it; Remove takes off one that holds
 * nothing at once, with Undo, and asks before deleting one that holds data.
 *
 * You hosts it (S16): its CURRENCY row opens the sheet, [CurrencySheetEvent.AddCurrency] opens Add a currency with the
 * sheet kept under it, and [CurrencySheetEvent.Close] and [CurrencySheetEffect.Close] close it.
 *
 * @param currencies the added currencies, the open one and what each holds.
 * @param month the current month, as it changes ([com.expenses.app.ui.time.minuteTicks] and `months`).
 * @param undoTimeout how long a removed or deleted line stays, in milliseconds, read at each one
 * ([com.expenses.app.ui.time.undoBarMillis]); null keeps it until the sheet closes (TalkBack, so Undo can be reached).
 * @param sleep waits that long; tests replace it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CurrencyViewModel(
    private val currencies: CurrencyRepository,
    month: Flow<YearMonth>,
    private val undoTimeout: () -> Long? = { UNDO_BAR_MILLIS },
    private val sleep: suspend (Long) -> Unit = { delay(it) },
) : ViewModel() {
    private val lines = MutableStateFlow<Map<String, CurrencySheetItem>>(emptyMap())

    /** The currency "Delete US dollars?" is open for, or null; its counts are read while it is (W8 review, BW8-4). */
    private val deleting = MutableStateFlow<String?>(null)
    private val lineTimers = mutableMapOf<String, Job>()

    /** Counts the times the sheet closed, so a delete that ends after a close never opens its dialog again. */
    private var closes = 0

    /** The currencies a Remove is being written for: a second tap meanwhile does nothing (W4 review, BW4-8). */
    private val removing = mutableSetOf<String>()
    private val effects = Channel<CurrencySheetEffect>(Channel.BUFFERED)

    /** What the host does once ([CurrencySheetEffect]). */
    val effect: Flow<CurrencySheetEffect> = effects.receiveAsFlow()

    /** The open currency, the added ones and what each one's [month] holds: what was spent, and whether income came in. */
    private val totals: Flow<Totals> = combine(currencies.open, month.distinctUntilChanged()) { open, shown -> open to shown }
        .flatMapLatest { (open, shown) ->
            val codes = open.added.toList()
            val spent = combine(codes.map { code -> currencies.observeMonthTotal(shown, code, open.added) }) { it.toList() }
            val income = combine(codes.map { code -> currencies.observeMonthIncome(shown, code, open.added) }) { it.toList() }
            combine(spent, income) { sums, incomes ->
                Totals(
                    shown, open, codes.zip(sums).toMap(),
                    withIncome = codes.zip(incomes).filter { (_, minor) -> minor > 0 }.mapTo(mutableSetOf()) { it.first },
                )
            }
        }

    /**
     * "Delete US dollars?" with what the currency holds now, read again whenever that changes while the dialog shows; null
     * while it does not show. Before the W8 review the counts were read once, at Remove, so a payment or a loan that
     * came while the dialog stayed up (the app away, or the person on another screen) was deleted unannounced (b6).
     */
    private val asking: Flow<CurrencyDeleteAsk?> = deleting.flatMapLatest { code ->
        if (code == null) {
            flowOf(null)
        } else {
            currencies.observeUse().map { all ->
                val use = all[code] ?: CurrencyUse.None
                CurrencyDeleteAsk(
                    code, typed = use.typed - use.typedIncome, loans = use.loans, fromPhone = use.fromPhone, income = use.typedIncome,
                )
            }
        }
    }.distinctUntilChanged()

    /**
     * What the sheet shows; null until it is read, and again until the first read of another currency opened while it was
     * closed (a link): it never opens with the tick on the currency before ([keptInItsCurrency]; W14, CL-14).
     */
    val state: StateFlow<CurrencySheetUiState?> = combine(totals, lines, asking) { shown, extra, asking ->
        val lineCodes = extra.keys.filter { it !in shown.open.added }
        val items = CurrencyCatalog.sheetOrder(shown.open.added + lineCodes).map { code ->
            extra[code]?.takeIf { code !in shown.open.added } ?: CurrencySheetItem.Currency(
                code = code,
                monthTotalMinor = shown.sums[code] ?: 0L,
                selected = code == shown.open.code,
                removable = code != Expense.INR && code != shown.open.code,
                hasIncome = code in shown.withIncome,
            )
        }
        CurrencySheetUiState(month = shown.month, open = shown.open.code, items = items, deleting = asking)
    }.stateIn(viewModelScope, keptInItsCurrency(currencies.open, STOP_TIMEOUT_MILLIS) { state.value?.open }, null)

    /** Handles what the person did; [CurrencySheetEvent.AddCurrency] is the host's. */
    fun onEvent(event: CurrencySheetEvent) {
        when (event) {
            is CurrencySheetEvent.Choose -> choose(event.code)
            is CurrencySheetEvent.Remove -> remove(event.code)
            is CurrencySheetEvent.Undo -> undo(event.code)
            is CurrencySheetEvent.ConfirmDelete -> confirmDelete(event.shown)
            CurrencySheetEvent.CancelDelete -> deleting.value = null
            CurrencySheetEvent.Close -> close()
            CurrencySheetEvent.AddCurrency -> Unit
        }
    }

    private fun choose(code: String) {
        viewModelScope.launch {
            currencies.open(code)
            effects.send(CurrencySheetEffect.Close)
        }
    }

    /**
     * Remove on [code]'s row. The row stays on screen a moment after the currency is removed or deleted (until the
     * settings and the totals are read again), so a second tap can come: while a Remove of [code] is being written, or
     * its removed or deleted line shows, it does nothing; before, its "not removable" answer took the first one's line
     * away, with its Undo (W4 review, BW4-8) or "US dollars deleted" (W8 review, BW8-1).
     */
    private fun remove(code: String) {
        val already = lines.value[code]
        if (code in removing || already is CurrencySheetItem.Removed || already is CurrencySheetItem.Deleted) return
        removing += code
        viewModelScope.launch {
            try {
                // The line is set first: it shows only once the currency is gone, in the same frame as the row goes.
                val line = CurrencySheetItem.Removed(code)
                lines.update { it + (code to line) }
                when (currencies.remove(code)) {
                    RemoveOutcome.Removed -> startLineTimer(line)
                    RemoveOutcome.HoldsData -> {
                        dropLine(line)
                        deleting.value = code
                    }
                    RemoveOutcome.Open, RemoveOutcome.NotRemovable -> dropLine(line)
                }
            } finally {
                removing -= code
            }
        }
    }

    private fun undo(code: String) {
        if (lines.value[code] !is CurrencySheetItem.Removed) return
        lineTimers.remove(code)?.cancel()
        viewModelScope.launch {
            currencies.putBack(code)
            // The line goes once the row is back, so the sheet never shows neither.
            state.first { shown -> shown?.items?.any { it is CurrencySheetItem.Currency && it.code == code } == true }
            lines.update { it - code }
        }
    }

    /**
     * "Delete US dollars" on the dialog that showed [shown]: the dialog closes and "US dollars deleted" shows once the
     * currency is gone. When it holds something the dialog did not say (W8 review, BW8-4), nothing is deleted and the
     * dialog shows again with the counts as they are; when it holds nothing any more, it is removed with Undo (G 186).
     */
    private fun confirmDelete(shown: CurrencyDeleteAsk) {
        if (deleting.value != shown.code) return
        deleting.value = null
        val code = shown.code
        val closedBefore = closes
        viewModelScope.launch {
            val line = CurrencySheetItem.Deleted(code)
            lines.update { it + (code to line) }
            val told = CurrencyUse(
                typed = shown.typed + shown.income, fromPhone = shown.fromPhone, loans = shown.loans, typedIncome = shown.income,
            )
            when (currencies.delete(code, told)) {
                DeleteOutcome.Deleted -> startLineTimer(line)
                DeleteOutcome.Removed -> {
                    val removed = CurrencySheetItem.Removed(code)
                    lines.update { current -> if (current[code] == line) current + (code to removed) else current }
                    startLineTimer(removed)
                }
                DeleteOutcome.Changed -> {
                    dropLine(line)
                    if (closes == closedBefore) deleting.value = code
                }
                DeleteOutcome.NotDeletable -> dropLine(line)
            }
        }
    }

    private fun close() {
        closes++
        lineTimers.values.forEach { it.cancel() }
        lineTimers.clear()
        lines.value = emptyMap()
        deleting.value = null
    }

    /** Ends [line] after [undoTimeout]; with no time limit it stays until the sheet closes. */
    private fun startLineTimer(line: CurrencySheetItem) {
        lineTimers.remove(line.code)?.cancel()
        val millis = undoTimeout() ?: return
        lineTimers[line.code] = viewModelScope.launch {
            sleep(millis)
            dropLine(line)
            lineTimers.remove(line.code)
        }
    }

    /** Takes [line] away, unless another line of the same currency took its place. */
    private fun dropLine(line: CurrencySheetItem) {
        lines.update { current -> if (current[line.code] == line) current - line.code else current }
    }

    /** One month's totals of every added currency, and the currencies that have income in it. */
    private data class Totals(val month: YearMonth, val open: OpenCurrency, val sums: Map<String, Long>, val withIncome: Set<String>)

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
