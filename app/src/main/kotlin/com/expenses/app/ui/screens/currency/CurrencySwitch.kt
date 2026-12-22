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
import kotlinx.coroutines.flow.distinctUntilChanged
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
     * Collects [open] for as long as it runs (the app's scope, `ExpensesApplication`); [homeView] is the app's side of
     * the toggle (`AppContainer.homeView`). Nothing else is written, and no notification is touched.
     */
    suspend fun keepHomeOnMeOutsideRupees(open: Flow<OpenCurrency>, homeView: MutableStateFlow<HomeView>) {
        open.map { it.isRupees }.distinctUntilChanged().collect { rupees ->
            if (!rupees) homeView.value = HomeView.Me
        }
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
