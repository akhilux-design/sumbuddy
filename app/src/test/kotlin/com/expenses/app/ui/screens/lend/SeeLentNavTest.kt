package com.expenses.app.ui.screens.lend

import android.app.Application
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.lend.LoanDirection
import com.expenses.app.ui.nav.Home
import com.expenses.app.ui.nav.Lent
import com.expenses.app.ui.nav.LentPerson
import com.expenses.app.ui.nav.LoanAdded
import com.expenses.app.ui.nav.LoanRepaid
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * "See everything you lent and borrowed" on a result (W6 review, build/keep/v1.0.0/questions.md BW6-3, BS11-2): the
 * section opens on the side the result asks for, even when a Lent section on the other side is right under the result.
 * The Lent destination makes the real [LentViewModel] as `LentRoute` does, and records the side it shows.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class SeeLentNavTest {
    @get:Rule val compose = createComposeRule()

    private val test = TestDatabase()
    private lateinit var nav: NavHostController

    /** The side the Lent section on top shows. */
    private var shownSide: LoanDirection? = null

    @After fun tearDown() = test.close()

    private fun showGraph() {
        compose.setContent {
            nav = rememberNavController()
            NavHost(nav, startDestination = Home) {
                composable<Home> {}
                composable<Lent> {
                    val vm: LentViewModel = viewModel(
                        factory = viewModelFactory {
                            initializer {
                                val savedState = createSavedStateHandle()
                                LentViewModel(test.loans, test.clock, savedState, initialSide = savedState.toRoute<Lent>().side)
                            }
                        },
                    )
                    val side by vm.side.collectAsState()
                    shownSide = side
                }
                composable<LentPerson> {}
                composable<LoanAdded> {}
                composable<LoanRepaid> {}
            }
        }
    }

    @Test fun aBorrowedLoanOpensTheBorrowedSideOverALentSectionUnderIt() {
        showGraph()
        compose.runOnIdle { nav.navigate(Lent()) }
        val lent = compose.runOnIdle { nav.currentBackStackEntry!!.id }
        compose.runOnIdle { assertEquals(LoanDirection.LENT, shownSide) }
        // Add a loan > Borrowed > "Came into your bank?" > Mark as borrowed: the result sits right on the section.
        compose.runOnIdle { nav.navigate(LoanAdded(1)) }

        compose.runOnIdle { nav.seeLentInPlaceOf<LoanAdded>(LoanDirection.BORROWED) }
        compose.runOnIdle {
            assertEquals(LoanDirection.BORROWED, shownSide)
            assertTrue(nav.currentDestination!!.hasRoute<Lent>())
            assertNotEquals("a new section, not the one opened on Lent", lent, nav.currentBackStackEntry!!.id)
            assertTrue("Back goes where the old section went", nav.previousBackStackEntry!!.destination.hasRoute<Home>())
            assertEquals(1, nav.currentBackStack.value.count { it.destination.hasRoute<Lent>() })
        }
    }

    @Test fun aSectionTheResultIsNotRightOnStaysWhereItIs() {
        showGraph()
        compose.runOnIdle { nav.navigate(Lent()) }
        compose.runOnIdle { nav.navigate(LentPerson(4)) }
        compose.runOnIdle { nav.navigate(LoanRepaid(9)) }

        compose.runOnIdle { nav.seeLentInPlaceOf<LoanRepaid>(LoanDirection.BORROWED) }
        compose.runOnIdle {
            assertEquals(LoanDirection.BORROWED, shownSide)
            assertTrue(nav.previousBackStackEntry!!.destination.hasRoute<LentPerson>())
            assertEquals(2, nav.currentBackStack.value.count { it.destination.hasRoute<Lent>() })
        }
    }

    @Test fun withNoSectionUnderItTheResultIsReplaced() {
        showGraph()
        compose.runOnIdle { nav.navigate(LoanAdded(1)) }

        compose.runOnIdle { nav.seeLentInPlaceOf<LoanAdded>(LoanDirection.LENT) }
        compose.runOnIdle {
            assertEquals(LoanDirection.LENT, shownSide)
            assertTrue(nav.previousBackStackEntry!!.destination.hasRoute<Home>())
            assertEquals(0, nav.currentBackStack.value.count { it.destination.hasRoute<LoanAdded>() })
        }
    }
}
