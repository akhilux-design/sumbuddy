package com.expenses.app.ui.screens.activity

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
 * Activity in the currency open now (1.0.0 part G, W9 review BW9-17): [ActivityInOpenCurrency] as the tab's route uses
 * it, behind state flows shared as ActivityViewModel shares them: the tab's state read while it is shown and for 5 s
 * after, then kept as it was; the open currency read all the time. A switch made on You more than 5 s after Activity
 * left never draws the rupee month again; the dollar one starts at its top.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ActivityInOpenCurrencyTest {
    @get:Rule
    val compose = createComposeRule()

    private val scheduler = TestCoroutineScheduler()
    private val scope = CoroutineScope(UnconfinedTestDispatcher(scheduler) + Job())

    /** The settings' open currency. */
    private val open = MutableStateFlow(Expense.INR)

    /** As `ActivityViewModel.state`: `WhileSubscribed(5_000)`, so it keeps its last value once the tab has been away 5 s. */
    private val activityState: StateFlow<ActivityUiState?> = open.map { ActivitySamples.default.copy(currency = it) }
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), null)

    /** As `ActivityViewModel.openCurrencyNow`: read for as long as the ViewModel lives. */
    private val openNow: StateFlow<String?> = open.stateIn(scope, SharingStarted.Eagerly, null)

    /** The currency of every Activity drawn, in order. */
    private val drawn = mutableListOf<String>()

    @After fun tearDown() = scope.cancel()

    private fun activity(shown: () -> Boolean, list: (LazyListState) -> Unit) {
        compose.setContent {
            val saved = rememberSaveableStateHolder()
            if (shown()) {
                saved.SaveableStateProvider("activity") {
                    val state by activityState.collectAsState()
                    val openCurrency by openNow.collectAsState()
                    val listState = rememberLazyListState()
                    list(listState)
                    ActivityInOpenCurrency(state = state, openCurrency = openCurrency, listState = listState) { tab ->
                        SideEffect { drawn += tab.currency }
                        LazyColumn(state = listState) {
                            items(if (tab.currency == Expense.INR) 100 else 10) { BasicText("${tab.currency} row $it") }
                        }
                    }
                }
            }
        }
    }

    @Test fun aSwitchMadeLongAfterActivityLeftNeverDrawsTheOldCurrency() {
        var shown by mutableStateOf(true)
        lateinit var list: LazyListState
        activity(shown = { shown }, list = { list = it })
        compose.runOnIdle { runBlocking { list.scrollToItem(30) } }
        compose.runOnIdle { shown = false }
        compose.waitForIdle()
        scheduler.advanceTimeBy(6_000)
        open.value = "USD"
        scheduler.runCurrent()
        // What the tab gets first when it comes back: the rupee state, kept from before.
        assertEquals(Expense.INR, activityState.value?.currency)

        drawn.clear()
        compose.runOnIdle { shown = true }
        compose.waitForIdle()

        assertFalse(drawn.contains(Expense.INR))
        assertTrue(drawn.contains("USD"))
        assertEquals(0, list.firstVisibleItemIndex)
    }

    @Test fun aStateIsReadForAnotherCurrencyOnlyWhenItsCurrencyIsNotTheOpenOne() {
        val dollars = ActivitySamples.default.copy(currency = "USD")
        assertTrue(dollars.readForAnotherCurrency(Expense.INR))
        assertFalse(dollars.readForAnotherCurrency("USD"))
        assertFalse(dollars.readForAnotherCurrency(null))
    }
}
