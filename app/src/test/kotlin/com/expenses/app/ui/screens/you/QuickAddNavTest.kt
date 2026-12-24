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
import com.expenses.app.ui.nav.ADD_REQUEST_KEY
import com.expenses.app.ui.nav.Activity
import com.expenses.app.ui.nav.AddExpense
import com.expenses.app.ui.nav.AddRequest
import com.expenses.app.ui.nav.AddTab
import com.expenses.app.ui.nav.AppLink
import com.expenses.app.ui.nav.Groups
import com.expenses.app.ui.nav.Home
import com.expenses.app.ui.nav.MainGraph
import com.expenses.app.ui.nav.You
import com.expenses.app.ui.nav.openAdd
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
 * Quick add (spec b7; 1.0.0 part J, spec-J.md R41): the tile and the shortcut open the Add tab over Home (B 33), from
 * whichever tab was open, asked for as from Home on Just me; a second tap while Add expense is on top, the tab or a page of
 * its own, keeps it as it is (edge case 19). Same graph shape as `AppNavHost`.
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
                    composable<AddTab> {}
                    composable<Activity> {}
                    composable<You> {}
                }
                composable<AddExpense> {}
            }
        }
    }

    /** What the Add tab was last opened with. */
    private fun request(): AddRequest? = AddRequest.decode(nav.getBackStackEntry<Home>().savedStateHandle[ADD_REQUEST_KEY])

    @Test fun quickAddOpensTheAddTabOverHome() {
        showGraph()
        compose.runOnIdle { nav.openTab(MainTab.You) }

        compose.runOnIdle { nav.openLink(AppLink.AddExpense) }
        compose.runOnIdle {
            assertTrue("the Add tab opens", nav.currentDestination!!.hasRoute<AddTab>())
            assertTrue("Home is below it", nav.previousBackStackEntry!!.destination.hasRoute<Home>())
            assertEquals("Back and Done lead to Home", AddRequest(number = 1, from = MainTab.Home), request())
        }
    }

    @Test fun aSecondTapKeepsTheOpenAddTab() {
        showGraph()
        compose.runOnIdle { nav.openAdd(MainTab.You) }
        val first = compose.runOnIdle { nav.currentBackStackEntry!!.id }

        compose.runOnIdle { nav.openLink(AppLink.AddExpense) }
        compose.runOnIdle {
            assertEquals("the same form, with what was typed", first, nav.currentBackStackEntry!!.id)
            assertTrue(nav.previousBackStackEntry!!.destination.hasRoute<Home>())
            assertEquals("no opening: the tab before stays You", AddRequest(number = 1, from = MainTab.You), request())
        }
    }

    /** A group's form, or Your month's, is on top: nothing happens (edge case 12). */
    @Test fun aPageFormOnTopStays() {
        showGraph()
        compose.runOnIdle { nav.navigate(AddExpense(income = true)) }
        val first = compose.runOnIdle { nav.currentBackStackEntry!!.id }

        compose.runOnIdle { nav.openLink(AppLink.AddExpense) }
        compose.runOnIdle {
            assertEquals(first, nav.currentBackStackEntry!!.id)
            assertEquals(null, request())
        }
    }
}
