package com.expenses.app.ui.screens.currency

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.ui.screens.home.HomeView
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * What switching the open currency does beyond the screens that read it (1.0.0 part G, step S16; build/keep/v1.0.0/
 * spec-G.md b4 step 3, b5, R5). The switch itself is [com.expenses.app.data.repository.CurrencyRepository.open] (a row of
 * the Currency sheet) or [com.expenses.app.data.repository.CurrencyRepository.add] ("Add US dollars"); every screen that
 * lists or totals money reads the open currency and follows it.
 */
object CurrencySwitch {
    /**
     * Keeps Home on its Me side while a currency other than rupees is open (R5): Family is rupees only (spec-G.md
     * decision 7), so opening another currency puts the Me / Family side on Me, and coming back to rupees keeps Me.
     * Collects [open] and [homeView] for as long as it runs (the app's scope, `ExpensesApplication`); [homeView] is the
     * app's side of the toggle (`AppContainer.homeView`). Nothing else is written, and no notification is touched.
     *
     * 1.0.0 part G5 (S17; questions.md CL-6): app-wide, so whatever puts Home on Family while another currency is open
     * (`openFamilyMonth`: "Meera joined Home", Set up Family, Family settings) is put back on Me; Home never shows rupee
     * Family figures under another currency. A link that opens rupees and Family together (spec-G.md edge case 10) writes
     * the currency first; its Family can be seen here before the new currency is, so the currency is read once more
     * before Family is undone. Since the W9 review (BW9-15) the family screens that finish (Set up Family, Join Family,
     * Leave Family, a family's Group page) do the same (`openFamilyMonthInRupees`): they switch to rupees, with the bar,
     * and Home shows Family. This stays the guard for anything else that puts Home on Family.
     */
    suspend fun keepHomeOnMeOutsideRupees(open: Flow<OpenCurrency>, homeView: MutableStateFlow<HomeView>) {
        combine(open.map { it.isRupees }.distinctUntilChanged(), homeView) { rupees, view -> rupees to view }
            .collect { (rupees, view) ->
                if (!rupees && view == HomeView.Family && !open.first().isRupees) homeView.value = HomeView.Me
            }
    }

    /**
     * Ends the switched bar ([SwitchedByLink], G 199) on any other switch (spec-G.md b5): collects [open] for as long as
     * it runs (the app's scope) and tells [bar] each currency opened.
     */
    suspend fun endSwitchedBarOnAnotherSwitch(open: Flow<OpenCurrency>, bar: SwitchedByLink) {
        open.map { it.code }.distinctUntilChanged().collect(bar::onOpen)
    }
}

/**
 * Takes [listState] back to the top of its list when [currency] is not the one the list was last shown in (spec-G.md
 * b4 step 3: after "Add US dollars" Home opens at its top; b5: after a switch on You, Home starts at its top in the
 * currency now open). The currency the list was shown in is kept with the screen's saved state, so the rule holds when
 * the tab comes back after a switch made on another tab, and a rotation does not scroll.
 *
 * @param currency the currency the list shows now.
 * @param listState the list's scroll position.
 */
@Composable
fun BackToTopInANewCurrency(currency: String, listState: LazyListState) {
    var shownIn by rememberSaveable { mutableStateOf(currency) }
    LaunchedEffect(currency) {
        if (currency != shownIn) {
            listState.scrollToItem(0)
            shownIn = currency
        }
    }
}
