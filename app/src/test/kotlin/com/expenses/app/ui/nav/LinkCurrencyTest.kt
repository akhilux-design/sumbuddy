package com.expenses.app.ui.nav

import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.ui.screens.currency.CurrencySwitch
import com.expenses.app.ui.screens.currency.SwitchedBar
import com.expenses.app.ui.screens.currency.SwitchedBy
import com.expenses.app.ui.screens.currency.SwitchedByLink
import com.expenses.app.ui.screens.home.HomeView
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.0.0 part G (S18; build/keep/v1.0.0/spec-G.md b5 "From outside", R15): each link kind opens in its currency. A
 * payment's link opens the row's home currency (its own when added, else rupees); groups, balances, pay links, card
 * bills and Family open rupees; Quick add and App update change nothing. A change is told, for Home's bar (G 199).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LinkCurrencyTest {
    private val open = MutableStateFlow(OpenCurrency.of("USD", setOf(Expense.INR, "USD", "EUR")))
    private val rows = mapOf(1L to Expense.INR, 2L to "USD", 3L to "GBP", 4L to "EUR")
    private val told = mutableListOf<Triple<String, String, AppLink>>()
    private val links = LinkCurrency(
        open = open,
        openCurrency = { code -> open.value = open.value.copy(code = code) },
        rowCurrency = { rows[it] },
        onSwitched = { previous, shown, link -> told += Triple(previous, shown, link) },
    )

    @Test fun aRupeePaymentOpensRupeesAndSaysSo() = runTest {
        assertTrue(links.switchFor(AppLink.Payment(1)))
        assertEquals(Expense.INR, open.value.code)
        assertEquals(listOf(Triple("USD", Expense.INR, AppLink.Payment(1) as AppLink)), told)
    }

    @Test fun aPaymentInTheOpenCurrencyChangesNothing() = runTest {
        assertFalse(links.switchFor(AppLink.Payment(2)))
        assertEquals("USD", open.value.code)
        assertTrue(told.isEmpty())
    }

    @Test fun aPaymentInAnotherAddedCurrencyOpensIt() = runTest {
        assertTrue(links.switchFor(AppLink.Repaid(4)))
        assertEquals("EUR", open.value.code)
    }

    @Test fun aPaymentInACurrencyNotAddedOpensRupees() = runTest {
        assertTrue(links.switchFor(AppLink.MoneyReceived(3)))
        assertEquals(Expense.INR, open.value.code)
    }

    @Test fun groupsCardBillsAndFamilyAreInRupees() = runTest {
        val kinds = listOf(AppLink.Group("g1"), AppLink.AllSquare("g1", "m1", 100), AppLink.Join("t".repeat(24)), AppLink.CardBill(5), AppLink.Family)
        for (link in kinds) {
            open.value = open.value.copy(code = "USD")
            assertTrue("$link", links.switchFor(link))
            assertEquals(Expense.INR, open.value.code)
            assertEquals(Triple("USD", Expense.INR, link), told.last())
        }
    }

    @Test fun quickAddUpdatesAndAGonePaymentChangeNothing() = runTest {
        for (link in listOf(AppLink.AddExpense, AppLink.Update(), AppLink.Payment(99))) {
            assertFalse("$link", links.switchFor(link))
        }
        assertEquals("USD", open.value.code)
        assertTrue(told.isEmpty())
    }

    @Test fun inRupeesARupeeLinkChangesNothing() = runTest {
        open.value = open.value.copy(code = Expense.INR)
        assertFalse(links.switchFor(AppLink.Group("g1")))
        assertTrue(told.isEmpty())
    }

    /** BS18-6 with BS17-6: each link that can switch names its bar's body; Quick add and App update name none. */
    @Test fun eachLinkNamesWhatTheBarSays() {
        assertEquals(SwitchedBy.Payment, AppLink.Payment(1).switchedBy())
        assertEquals(SwitchedBy.Payment, AppLink.MoneyReceived(1).switchedBy())
        assertEquals(SwitchedBy.Payment, AppLink.Repaid(1).switchedBy())
        assertEquals(SwitchedBy.Groups, AppLink.Group("g1").switchedBy())
        assertEquals(SwitchedBy.Groups, AppLink.AllSquare("g1", "m1", 100).switchedBy())
        assertEquals(SwitchedBy.Groups, AppLink.Join("t".repeat(24)).switchedBy())
        assertEquals(SwitchedBy.CardBills, AppLink.CardBill(5).switchedBy())
        assertEquals(SwitchedBy.Family, AppLink.Family.switchedBy())
        assertNull(AppLink.Update().switchedBy())
        assertNull(AppLink.AddExpense.switchedBy())
    }

    /** As AppContainer wires them (W9 join): a link that switches sets Home's bar; one that does not leaves it. */
    @Test fun aSwitchSetsHomesBar() = runTest {
        val bar = SwitchedByLink()
        val wired = LinkCurrency(
            open = open,
            openCurrency = { code -> open.value = open.value.copy(code = code) },
            rowCurrency = { rows[it] },
            onSwitched = { previous, shown, link -> link.switchedBy()?.let { bar.switched(previous, shown, it) } },
        )
        wired.switchFor(AppLink.CardBill(5))
        assertEquals(SwitchedBar(shown = Expense.INR, previous = "USD", by = SwitchedBy.CardBills), bar.current.value)

        open.value = open.value.copy(code = "USD")
        bar.onOpen("USD")
        assertNull(bar.current.value)
        wired.switchFor(AppLink.AddExpense)
        assertNull(bar.current.value)
        wired.switchFor(AppLink.Payment(4))
        assertEquals(SwitchedBar(shown = "EUR", previous = "USD", by = SwitchedBy.Payment), bar.current.value)
    }

    /**
     * W9 review (BW9-15; spec-G.md decision 7, R5): Set up Family, Join Family, Leave Family and a family's Group page
     * open Home's Family side in rupees, as the Family link does: the currency is switched first with the bar ("Family is
     * in rupees."), so the guard that keeps Home on Me outside rupees leaves Family shown.
     */
    @Test fun familyFromInsideTheAppOpensInRupeesAndStaysOnFamily() = runTest {
        val homeView = MutableStateFlow(HomeView.Me)
        val bar = SwitchedByLink()
        val shown = LinkCurrency(
            open = open,
            openCurrency = { code -> open.value = open.value.copy(code = code) },
            rowCurrency = { rows[it] },
            onSwitched = { previous, now, link -> link.switchedBy()?.let { bar.switched(previous, now, it) } },
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { CurrencySwitch.keepHomeOnMeOutsideRupees(open, homeView) }

        shown.openFamily { homeView.value = HomeView.Family }
        assertEquals(Expense.INR, open.value.code)
        assertEquals(HomeView.Family, homeView.value)
        assertEquals(SwitchedBar(shown = Expense.INR, previous = "USD", by = SwitchedBy.Family), bar.current.value)
    }

    /** What happened before: Family put on Home with dollars open is put back on Me, with no sign of the family. */
    @Test fun familyWithoutTheSwitchIsPutBackOnMe() = runTest {
        val homeView = MutableStateFlow(HomeView.Me)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { CurrencySwitch.keepHomeOnMeOutsideRupees(open, homeView) }
        homeView.value = HomeView.Family
        assertEquals(HomeView.Me, homeView.value)
    }

    /** In rupees nothing switches and no bar shows. */
    @Test fun familyFromInsideTheAppInRupeesChangesNothing() = runTest {
        open.value = open.value.copy(code = Expense.INR)
        var family = false
        links.openFamily { family = true }
        assertTrue(family)
        assertTrue(told.isEmpty())
    }
}
