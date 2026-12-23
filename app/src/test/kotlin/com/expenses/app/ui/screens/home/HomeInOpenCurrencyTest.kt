package com.expenses.app.ui.screens.home

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import com.expenses.app.data.model.Expense
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Home in the currency open now (1.0.0 part G, S16 BS16-2; W8 review, BW8-5): [HomeInOpenCurrency] as Home's route uses
 * it, behind state flows shared as HomeViewModel shares them: Home's state read while Home is shown and for 5 s after,
 * then kept as it was; the open currency read all the time.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class HomeInOpenCurrencyTest {
    @get:Rule
    val compose = createComposeRule()

    private val scheduler = TestCoroutineScheduler()
    private val scope = CoroutineScope(UnconfinedTestDispatcher(scheduler) + Job())

    /** The settings' open currency. */
    private val open = MutableStateFlow(Expense.INR)

    /** As `HomeViewModel.state`: `WhileSubscribed(5_000)`, so it keeps its last value once Home has been away 5 s. */
    private val homeState: StateFlow<HomeUiState?> = open.map { HomeSamples.default.copy(currency = it) }
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), null)

    /** As `HomeViewModel.openCurrencyNow`: read for as long as the ViewModel lives. */
    private val openNow: StateFlow<String?> = open.stateIn(scope, SharingStarted.Eagerly, null)

    /** The currency of every Home drawn, in order. */
    private val drawn = mutableListOf<String>()

    @After fun tearDown() = scope.cancel()

    /** Home on a tab that can be left and come back to, its screen saved meanwhile (as the tab bar keeps it). */
    private fun home(shown: () -> Boolean, list: (LazyListState) -> Unit, state: StateFlow<HomeUiState?> = homeState) {
        val homeState = state
        compose.setContent {
            val saved = rememberSaveableStateHolder()
            if (shown()) {
                saved.SaveableStateProvider("home") {
                    val state by homeState.collectAsState()
                    val openCurrency by openNow.collectAsState()
                    val listState = rememberLazyListState()
                    list(listState)
                    HomeInOpenCurrency(state = state, openCurrency = openCurrency, listState = listState) { home ->
                        SideEffect { drawn += home.currency }
                        // The dollar Home is shorter: drawn at the rupee Home's place, it would lose that place.
                        LazyColumn(state = listState) {
                            items(if (home.currency == Expense.INR) 100 else 10) { BasicText("${home.currency} row $it") }
                        }
                    }
                }
            }
        }
    }

    /**
     * BS16-2: rupees, dollars, rupees while Home is away leaves Home where it was. The switch to dollars came while Home's
     * state was still read (within 5 s of leaving), the switch back after it stopped, so Home's kept state is the dollar
     * one; it is never drawn, and the list keeps its place. Before, Home drew the dollar Home and went to its top.
     */
    @Test fun aSwitchAndASwitchBackWhileHomeIsAwayKeepItsPlace() {
        var shown by mutableStateOf(true)
        lateinit var list: LazyListState
        home(shown = { shown }, list = { list = it })
        compose.runOnIdle { runBlocking { list.scrollToItem(30) } }
        compose.waitForIdle()
        assertEquals(30, list.firstVisibleItemIndex)

        compose.runOnIdle { shown = false }
        compose.waitForIdle()
        open.value = "USD"
        scheduler.runCurrent()
        scheduler.advanceTimeBy(6_000)
        open.value = Expense.INR
        scheduler.runCurrent()
        // What Home gets first when it comes back: the dollar state, kept from before.
        assertEquals("USD", homeState.value?.currency)
        assertEquals(Expense.INR, openNow.value)

        drawn.clear()
        compose.runOnIdle { shown = true }
        compose.waitForIdle()

        assertEquals(30, list.firstVisibleItemIndex)
        assertFalse(drawn.contains("USD"))
        assertTrue(drawn.contains(Expense.INR))
    }

    /** b5: one switch made more than 5 s after Home left: the rupee Home is not drawn again; the dollar one starts at its top. */
    @Test fun aSwitchMadeLongAfterHomeLeftStartsTheNewCurrencyAtItsTop() {
        var shown by mutableStateOf(true)
        lateinit var list: LazyListState
        home(shown = { shown }, list = { list = it })
        compose.runOnIdle { runBlocking { list.scrollToItem(30) } }
        compose.runOnIdle { shown = false }
        compose.waitForIdle()
        scheduler.advanceTimeBy(6_000)
        open.value = "USD"
        scheduler.runCurrent()
        assertEquals(Expense.INR, homeState.value?.currency)

        drawn.clear()
        compose.runOnIdle { shown = true }
        compose.waitForIdle()

        assertEquals(0, list.firstVisibleItemIndex)
        assertEquals(listOf("USD"), drawn.distinct())
    }

    /**
     * A state in another currency than the open one is read for another currency, Me side or Family side (W9 review,
     * BW9-16): the Family side is rupees, so with dollars open it is not what Home shows.
     */
    @Test fun aStateInAnotherCurrencyIsReadForAnotherCurrencyOnEitherSide() {
        val dollars = HomeSamples.default.copy(currency = "USD")
        assertTrue(dollars.readForAnotherCurrency(Expense.INR))
        assertFalse(dollars.readForAnotherCurrency("USD"))
        assertFalse(dollars.readForAnotherCurrency(null))
        val family = HomeSamples.default.copy(view = HomeView.Family, currency = Expense.INR)
        assertTrue(family.readForAnotherCurrency("USD"))
        assertFalse(family.readForAnotherCurrency(Expense.INR))
    }

    /**
     * W9 review (BW9-16): Home left on its Family side for more than 5 s, then US dollars opened on You (which puts Home
     * on Me, R5). Home's kept state is the rupee Family side: coming back, it is never drawn; the dollar Me side is.
     */
    @Test fun aFamilySideKeptFromRupeesIsNotDrawnInDollars() {
        val view = MutableStateFlow(HomeView.Family)
        val sided: StateFlow<HomeUiState?> = combine(open, view) { code, side ->
            if (side == HomeView.Family) {
                HomeSamples.default.copy(view = HomeView.Family, currency = Expense.INR)
            } else {
                HomeSamples.default.copy(currency = code)
            }
        }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), null)
        var shown by mutableStateOf(true)
        home(shown = { shown }, list = {}, state = sided)
        compose.waitForIdle()
        assertTrue(drawn.contains(Expense.INR))

        compose.runOnIdle { shown = false }
        compose.waitForIdle()
        scheduler.advanceTimeBy(6_000)
        open.value = "USD"
        view.value = HomeView.Me
        scheduler.runCurrent()
        assertEquals(HomeView.Family, sided.value?.view)

        drawn.clear()
        compose.runOnIdle { shown = true }
        compose.waitForIdle()

        assertFalse(drawn.contains(Expense.INR))
        assertEquals(listOf("USD"), drawn.distinct())
    }
}
