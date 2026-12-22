package com.expenses.app.ui.screens.currency

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.data.repository.CurrencyRepository
import com.expenses.app.data.repository.CurrencyUse
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * A currency on Add a currency (G 188, G 189).
 *
 * @param code the ISO 4217 code.
 * @param name its name, "US dollar".
 * @param added it is already added: the Tag "ADDED", and a tap opens nothing (spec-G.md b3).
 */
data class AddCurrencyRow(val code: String, val name: String, val added: Boolean)

/** What Add a currency lists under its search field. */
sealed interface AddCurrencyList {
    /** Nothing typed (G 188): SUGGESTED, then ALL CURRENCIES A to Z. */
    data class Browse(val suggested: List<AddCurrencyRow>, val all: List<AddCurrencyRow>) : AddCurrencyList

    /** What the search finds (G 189), A to Z, with no section labels. */
    data class Found(val rows: List<AddCurrencyRow>) : AddCurrencyList

    /** The search finds nothing (G 190): "No currency matches “xyz”". */
    data class NoMatch(val query: String) : AddCurrencyList
}

/**
 * "Keep US dollars apart?" (G 191, G 192).
 *
 * @param code the currency to add.
 * @param moving payments read from the phone in it that move there when it is added; above zero adds G 192's line.
 */
data class KeepApartAsk(val code: String, val moving: Int)

/**
 * What Add a currency shows.
 *
 * @param query what is typed in the search field.
 * @param list what is listed under it.
 * @param asking "Keep US dollars apart?" while it is open, else null.
 */
data class AddCurrencyUiState(val query: String, val list: AddCurrencyList, val asking: KeepApartAsk? = null)

/** What the person does on Add a currency. */
sealed interface AddCurrencyEvent {
    /** The search field changed. */
    data class Search(val query: String) : AddCurrencyEvent

    /** A tap on a currency that is not added: "Keep US dollars apart?" (b4). */
    data class Choose(val code: String) : AddCurrencyEvent

    /** "Add US dollars". */
    data object ConfirmAdd : AddCurrencyEvent

    /** "Cancel", Back or the scrim: back to the list. */
    data object CancelAdd : AddCurrencyEvent
}

/** What the screen's host does once. */
sealed interface AddCurrencyEffect {
    /**
     * The currency was added and opened (b4 step 3): the host plays `haptic/confirm`, closes this screen and the sheet
     * and opens Home.
     */
    data class Added(val code: String) : AddCurrencyEffect
}

/**
 * Add a currency (1.0.0 part G1, build/keep/v1.0.0/spec-G.md b3, b4; design/spec/v1.0.0 G 188 to G 192): every current
 * currency but rupees, SUGGESTED first, searchable by name, code and country; a tap asks "Keep US dollars apart?", and
 * "Add US dollars" adds it and opens it.
 *
 * Reachable only through its route ([com.expenses.app.ui.nav.AddCurrency]) until S16 (W8) opens it from the Currency
 * sheet.
 *
 * @param currencies the added currencies and what each holds.
 * @param savedState keeps what is typed.
 * @param catalog every currency that can be added, by code ([CurrencyCatalog.currentCodes]); read once, off the main
 * thread.
 * @param regionCurrency the phone's region currency, first in SUGGESTED when it is not rupees.
 * @param background where [catalog] is read and named.
 */
class AddCurrencyViewModel(
    private val currencies: CurrencyRepository,
    private val savedState: SavedStateHandle,
    catalog: () -> Set<String> = { CurrencyCatalog.currentCodes() },
    private val regionCurrency: String? = null,
    background: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val query = savedState.getStateFlow(QUERY_KEY, "")
    private val asking = MutableStateFlow<KeepApartAsk?>(null)
    private val effects = Channel<AddCurrencyEffect>(Channel.BUFFERED)

    /** What the host does once ([AddCurrencyEffect]). */
    val effect: Flow<AddCurrencyEffect> = effects.receiveAsFlow()

    /** Every currency that can be added, A to Z by name. */
    private val entries: Flow<List<CurrencyEntry>> = flow { emit(CurrencyCatalog.entries(catalog())) }.flowOn(background)

    /** What the screen shows; null until the currencies are read. */
    val state: StateFlow<AddCurrencyUiState?> =
        combine(entries, currencies.open.map { it.added }, query, asking) { all, added, typed, ask ->
            AddCurrencyUiState(query = typed, list = addCurrencyList(all, added, typed, regionCurrency), asking = ask)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    /** Handles what the person did. */
    fun onEvent(event: AddCurrencyEvent) {
        when (event) {
            is AddCurrencyEvent.Search -> savedState[QUERY_KEY] = event.query
            is AddCurrencyEvent.Choose -> choose(event.code)
            AddCurrencyEvent.ConfirmAdd -> confirm()
            AddCurrencyEvent.CancelAdd -> asking.value = null
        }
    }

    private fun choose(code: String) {
        viewModelScope.launch {
            if (code in currencies.open.first().added) return@launch
            val use = currencies.observeUse().first()[code] ?: CurrencyUse.None
            asking.value = KeepApartAsk(code, moving = use.fromPhone)
        }
    }

    private fun confirm() {
        val ask = asking.value ?: return
        asking.value = null
        viewModelScope.launch {
            if (currencies.add(ask.code)) effects.send(AddCurrencyEffect.Added(ask.code))
        }
    }

    private companion object {
        const val QUERY_KEY = "query"
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

/**
 * What Add a currency lists for [typed] among [all] (every currency that can be added, A to Z), with the [added] ones
 * tagged (spec-G.md b3): nothing typed, SUGGESTED ([CurrencyCatalog.suggested], [region] first) then the rest; else
 * what the search finds, or "No currency matches".
 */
internal fun addCurrencyList(all: List<CurrencyEntry>, added: Set<String>, typed: String, region: String?): AddCurrencyList {
    fun row(entry: CurrencyEntry) = AddCurrencyRow(entry.code, entry.name, added = entry.code in added)
    if (typed.isBlank()) {
        val byCode = all.associateBy { it.code }
        val suggested = CurrencyCatalog.suggested(region, byCode.keys, added)
        return AddCurrencyList.Browse(
            suggested = suggested.mapNotNull { byCode[it] }.map(::row),
            all = all.filter { it.code !in suggested }.map(::row),
        )
    }
    val found = CurrencySearch.search(all, typed)
    return if (found.isEmpty()) AddCurrencyList.NoMatch(typed.trim()) else AddCurrencyList.Found(found.map(::row))
}
