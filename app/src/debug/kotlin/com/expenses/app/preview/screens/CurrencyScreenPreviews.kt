package com.expenses.app.preview.screens

import androidx.compose.runtime.Composable
import com.expenses.app.data.model.Expense
import com.expenses.app.preview.PreviewEntry
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.screens.currency.AddCurrencyScreen
import com.expenses.app.ui.screens.currency.AddCurrencyUiState
import com.expenses.app.ui.screens.currency.CurrencyCatalog
import com.expenses.app.ui.screens.currency.CurrencyDeleteAsk
import com.expenses.app.ui.screens.currency.CurrencySheetItem
import com.expenses.app.ui.screens.currency.CurrencySheetUiState
import com.expenses.app.ui.screens.currency.KeepApartAsk
import com.expenses.app.ui.screens.currency.addCurrencyList
import com.expenses.app.ui.screens.you.YouSamples
import com.expenses.app.ui.screens.you.YouScreen
import com.expenses.app.ui.screens.you.YouUiState
import com.expenses.app.ui.shell.MainScaffold
import java.time.YearMonth

/**
 * The currency screens (1.0.0 part G1, design/spec/README.md G 180 to G 193), one entry per state they draw, named after
 * the design's number: You with its CURRENCY section, "you-g180-you-rupees-only", "you-g181-you-us-dollars-open" and
 * "you-g193-you-at-the-largest-text" (S16); the Currency sheet over You, as You hosts it, G 182 to G 187; Add a currency,
 * G 188 to G 192. "currency-g187-after-delete" is the line after deleting, and "currency-g183-income-only" both rows of
 * G 183 in a month with income and nothing spent, which the design does not draw.
 */
val currencyScreenPreviews: List<PreviewEntry> = listOf(
    PreviewEntry(name = "you-g180-you-rupees-only", fullScreen = true) { You(YouSamples.default) },
    PreviewEntry(name = "you-g181-you-us-dollars-open", fullScreen = true) { You(YouSamples.default.copy(currency = "USD")) },
    // G 193: G 181 at Android's largest font size, 200%.
    PreviewEntry(name = "you-g193-you-at-the-largest-text", fullScreen = true) {
        FontScale(LARGEST_FONT_SCALE) { You(YouSamples.default.copy(currency = "USD")) }
    },
    sheet("currency-g182-currency-sheet-rupees-only", CurrencySheetSamples.rupeesOnly),
    sheet("currency-g183-currency-sheet-two-rupees-open", CurrencySheetSamples.two),
    sheet("currency-g183-income-only", CurrencySheetSamples.incomeOnly),
    sheet("currency-g184-currency-sheet-us-dollars-open", CurrencySheetSamples.dollarsOpen),
    sheet("currency-g185-currency-sheet-four", CurrencySheetSamples.four),
    sheet("currency-g186-currency-removed-undo", CurrencySheetSamples.removed),
    sheet("currency-g187-delete-a-currency-that-holds-data", CurrencySheetSamples.deleting),
    sheet("currency-g187-after-delete", CurrencySheetSamples.deleted),
    add("currency-g188-add-a-currency") { AddCurrencySamples.browse() },
    add("currency-g189-add-a-currency-searching") { AddCurrencySamples.searching() },
    add("currency-g190-add-a-currency-nothing-found") { AddCurrencySamples.nothingFound() },
    add("currency-g191-keep-apart") { AddCurrencySamples.browse().copy(asking = KeepApartAsk("USD", moving = 0)) },
    add("currency-g192-keep-apart-card-payments-move") {
        AddCurrencySamples.browse().copy(asking = KeepApartAsk("USD", moving = 3))
    },
)

/** The Currency sheet in [state] over You. */
private fun sheet(name: String, state: CurrencySheetUiState) = PreviewEntry(name = name, fullScreen = true) {
    SheetOverYou(state)
}

/** Add a currency in the state [state] makes. */
private fun add(name: String, state: () -> AddCurrencyUiState) = PreviewEntry(name = name, fullScreen = true) {
    AddCurrencyScreen(state = state(), onEvent = {}, onBack = {})
}

/** The Currency sheet in [state] over You, as You hosts it; You names the sheet's open currency (G 184: US dollar). */
@Composable
private fun SheetOverYou(state: CurrencySheetUiState) {
    MainScaffold(active = MainTab.You, onSelect = {}) { padding ->
        YouScreen(
            state = YouSamples.default.copy(currency = state.open, currencySheetOpen = true),
            contentPadding = padding,
            currencySheet = state,
        )
    }
}

/** You at its top in [state], inside the main scaffold. */
@Composable
private fun You(state: YouUiState) {
    MainScaffold(active = MainTab.You, onSelect = {}) { padding ->
        YouScreen(state = state, contentPadding = padding)
    }
}

/** The design's sample (spec-G.md (d)): November 2026; ₹18,240 in rupees, $412.50 in US dollars, €86 in euros. */
private object CurrencySheetSamples {
    private val november = YearMonth.of(2026, 11)
    private val rupees = CurrencySheetItem.Currency(Expense.INR, 1_824_000, selected = true, removable = false)
    private val dollars = CurrencySheetItem.Currency("USD", 41_250, selected = false, removable = true)

    val rupeesOnly = CurrencySheetUiState(november, Expense.INR, listOf(rupees))
    val two = CurrencySheetUiState(november, Expense.INR, listOf(rupees, dollars))
    val incomeOnly = CurrencySheetUiState(
        november,
        Expense.INR,
        listOf(rupees.copy(monthTotalMinor = 0, hasIncome = true), dollars.copy(monthTotalMinor = 0, hasIncome = true)),
    )
    val dollarsOpen = CurrencySheetUiState(
        november,
        "USD",
        listOf(rupees.copy(selected = false), dollars.copy(selected = true, removable = false)),
    )
    val four = CurrencySheetUiState(
        november,
        Expense.INR,
        listOf(
            rupees,
            dollars,
            CurrencySheetItem.Currency("AED", 0, selected = false, removable = true),
            CurrencySheetItem.Currency("EUR", 8_600, selected = false, removable = true),
        ),
    )
    val removed = four.copy(items = four.items.map { if (it.code == "AED") CurrencySheetItem.Removed("AED") else it })
    val deleting = two.copy(deleting = CurrencyDeleteAsk("USD", typed = 6, loans = 1, fromPhone = 3, income = 1))
    val deleted = two.copy(items = listOf(rupees, CurrencySheetItem.Deleted("USD")))
}

/** Add a currency with rupees added (G 188), and UAE dirhams too while searching (G 189). */
private object AddCurrencySamples {
    private val all by lazy { CurrencyCatalog.entries(CurrencyCatalog.currentCodes()) }

    fun browse() = AddCurrencyUiState(query = "", list = addCurrencyList(all, setOf(Expense.INR), "", region = null))

    fun searching() = AddCurrencyUiState(query = "dir", list = addCurrencyList(all, setOf(Expense.INR, "AED"), "dir", region = null))

    fun nothingFound() = AddCurrencyUiState(query = "xyz", list = addCurrencyList(all, setOf(Expense.INR), "xyz", region = null))
}
