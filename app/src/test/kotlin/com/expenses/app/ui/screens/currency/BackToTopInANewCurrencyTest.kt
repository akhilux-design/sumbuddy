package com.expenses.app.ui.screens.currency

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import com.expenses.app.data.model.Expense
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Home's list goes back to its top in a currency just opened (1.0.0 part G, step S16; build/keep/v1.0.0/spec-G.md b4
 * step 3, b5): [BackToTopInANewCurrency], as Home's route uses it.
 */
@RunWith(RobolectricTestRunner::class)
class BackToTopInANewCurrencyTest {
    @get:Rule
    val compose = createComposeRule()

    /** spec-G.md b4 step 3, b5: Home's list starts at its top in a currency just opened, and only then. */
    @Test fun theListGoesBackToItsTopInANewCurrencyOnly() {
        var currency by mutableStateOf(Expense.INR)
        lateinit var list: LazyListState
        compose.setContent {
            list = rememberLazyListState()
            BackToTopInANewCurrency(currency = currency, listState = list)
            LazyColumn(state = list) { items(100) { BasicText("Row $it") } }
        }
        compose.runOnIdle { runBlocking { list.scrollToItem(40) } }
        compose.waitForIdle()
        assertEquals(40, list.firstVisibleItemIndex)

        // Another reason to compose again (the same currency) keeps the place.
        compose.runOnIdle { currency = Expense.INR }
        compose.waitForIdle()
        assertEquals(40, list.firstVisibleItemIndex)

        compose.runOnIdle { currency = "USD" }
        compose.waitForIdle()
        assertEquals(0, list.firstVisibleItemIndex)

        compose.runOnIdle { runBlocking { list.scrollToItem(25) } }
        compose.runOnIdle { currency = Expense.INR }
        compose.waitForIdle()
        assertEquals(0, list.firstVisibleItemIndex)
    }

    /** A rotation (the screen's state saved and restored) is not a new currency: the list keeps its place. */
    @Test fun aRotationKeepsThePlace() {
        val restoration = StateRestorationTester(compose)
        lateinit var list: LazyListState
        restoration.setContent {
            list = rememberLazyListState()
            BackToTopInANewCurrency(currency = "USD", listState = list)
            LazyColumn(state = list) { items(100) { BasicText("Row $it") } }
        }
        compose.runOnIdle { runBlocking { list.scrollToItem(30) } }
        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        assertEquals(30, list.firstVisibleItemIndex)
    }

    /**
     * The switch is made on You while Home is away (its screen saved, as the tab bar keeps it): when Home comes back in
     * the new currency it starts at its top, though its place in the old one was kept.
     */
    @Test fun aSwitchMadeWhileTheListWasAwayTakesItToItsTop() {
        var currency by mutableStateOf(Expense.INR)
        var shown by mutableStateOf(true)
        lateinit var list: LazyListState
        compose.setContent {
            val saved = rememberSaveableStateHolder()
            if (shown) {
                saved.SaveableStateProvider("home") {
                    list = rememberLazyListState()
                    BackToTopInANewCurrency(currency = currency, listState = list)
                    LazyColumn(state = list) { items(100) { BasicText("Row $it") } }
                }
            }
        }
        compose.runOnIdle { runBlocking { list.scrollToItem(30) } }
        compose.runOnIdle { shown = false }
        compose.waitForIdle()
        compose.runOnIdle { currency = "USD" }
        compose.waitForIdle()
        compose.runOnIdle { shown = true }
        compose.waitForIdle()
        assertEquals(0, list.firstVisibleItemIndex)

        // Away and back in the same currency: the place is kept.
        compose.runOnIdle { runBlocking { list.scrollToItem(20) } }
        compose.runOnIdle { shown = false }
        compose.waitForIdle()
        compose.runOnIdle { shown = true }
        compose.waitForIdle()
        assertEquals(20, list.firstVisibleItemIndex)
    }
}
