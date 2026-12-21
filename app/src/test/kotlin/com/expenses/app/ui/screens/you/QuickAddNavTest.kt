package com.expenses.app.ui.screens.you

import android.app.Application
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.nav.Activity
import com.expenses.app.ui.nav.AddExpense
import com.expenses.app.ui.nav.AppLink
import com.expenses.app.ui.nav.Groups
import com.expenses.app.ui.nav.Home
import com.expenses.app.ui.nav.MainGraph
import com.expenses.app.ui.nav.You
import com.expenses.app.ui.nav.openLink
import com.expenses.app.ui.nav.openTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Quick add (spec b7): the tile and the shortcut open Add expense above Home (B 33), from whichever tab was open, so
 * Back gives Home; a second tap while Add expense is on top keeps it as it is (edge case 19). Same graph shape as
 * `AppNavHost`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class QuickAddNavTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var nav: NavHostController

    private fun showGraph() {
        compose.setContent {
            nav = rememberNavController()
            NavHost(nav, startDestination = MainGraph) {
                navigation<MainGraph>(startDestination = Home) {
                    composable<Home> {}
                    composable<Groups> {}
                    composable<Activity> {}
                    composable<You> {}
                }
                composable<AddExpense> {}
            }
        }
    }

    @Test fun quickAddOpensAddExpenseAboveHome() {
        showGraph()
        compose.runOnIdle { nav.openTab(MainTab.You) }

        compose.runOnIdle { nav.openLink(AppLink.AddExpense) }
        compose.runOnIdle {
            assertTrue("Add expense opens", nav.currentDestination!!.hasRoute<AddExpense>())
            assertTrue("Home is below it", nav.previousBackStackEntry!!.destination.hasRoute<Home>())
        }

        compose.runOnIdle { nav.popBackStack() }
        compose.runOnIdle { assertTrue("Back gives Home", nav.currentDestination!!.hasRoute<Home>()) }
    }

    @Test fun aSecondTapKeepsTheOpenAddExpense() {
        showGraph()
        compose.runOnIdle { nav.openLink(AppLink.AddExpense) }
        val first = compose.runOnIdle { nav.currentBackStackEntry!!.id }

        compose.runOnIdle { nav.openLink(AppLink.AddExpense) }
        compose.runOnIdle {
            assertEquals("the same Add expense, with what was typed", first, nav.currentBackStackEntry!!.id)
            assertTrue(nav.previousBackStackEntry!!.destination.hasRoute<Home>())
        }
    }
}
