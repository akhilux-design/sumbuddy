package com.expenses.app.ui.screens.payment

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.CategoryRule
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.ui.screens.family.ClearedViewModels
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** "What was it for?" suggests "Dinner, auto, chemist": each of them, typed, gets its category by itself. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AddExpenseTypedWordsTest {
    private val env = GroupsTestEnv()
    private val viewModels = ClearedViewModels()
    private val main = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(main)

    @After fun tearDown() {
        viewModels.clear(main.scheduler)
        Dispatchers.resetMain()
        env.close()
    }

    /** The category the form has a moment after [text] was typed. */
    private suspend fun TestScope.typed(text: String): Category {
        val vm = viewModels.keep { AddExpenseViewModel(null, env.expenses, env.groups, env.clock, SavedStateHandle()) }
        backgroundScope.launch { vm.state.collect {} }
        vm.onEvent(AddExpenseEvent.WhatForChanged(text))
        testScheduler.runCurrent()
        withContext(Dispatchers.Default) { delay(200) } // the rule is looked up in the database, in real time
        testScheduler.runCurrent()
        return vm.state.first { it.whatFor == text }.category
    }

    @Test fun theHintsOwnExamplesGetTheirCategory() = runTest {
        assertEquals(Category.FOOD, typed("Dinner"))
        assertEquals(Category.TRAVEL, typed("auto"))
        assertEquals(Category.MEDICAL, typed("chemist"))
        assertEquals(Category.TRAVEL, typed("Auto to office"))
        assertEquals(Category.FOOD, typed("Beach shack dinner"))
    }

    /** What the person said of it comes first, also when they said Other; so does the name of a shop. */
    @Test fun thePersonsRuleAndAShopsNameComeFirst() = runTest {
        env.db.categoryRuleDao().upsert(CategoryRule("auto", Category.OTHER))
        env.db.categoryRuleDao().upsert(CategoryRule("dinner", Category.FUN))
        assertEquals(Category.OTHER, typed("Auto"))
        assertEquals(Category.FUN, typed("Dinner"))
        assertEquals(Category.GROCERIES, typed("Blinkit, for dinner"))
    }

    /** A payee is never read by these words: "Auto" in a company's name is no auto ride. */
    @Test fun aPayeeIsReadAsBefore() = runTest {
        assertEquals(Category.OTHER, env.expenses.guessCategory("Bajaj Auto"))
        assertEquals(Category.OTHER, env.expenses.guessCategory("Dinner Bell Traders"))
    }
}
