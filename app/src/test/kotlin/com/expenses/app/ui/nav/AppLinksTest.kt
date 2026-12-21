package com.expenses.app.ui.nav

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Links from outside the app open the right screen, and only the exact pay link shape is read. */
class AppLinksTest {
    private val host = "sumbuddy.pages.dev"
    private val oldHost = "xpense-pay.pages.dev"
    private val hosts = setOf(host, oldHost)
    private val token = "q7Lm2XvR9tKp4WcZ8bNf3hYd"

    @Test fun onlyAnExactPayLinkGivesItsToken() {
        assertEquals(token, PayLinks.tokenOf("https", host, "/pay/$token", hosts))
        assertEquals(token, PayLinks.tokenOf("https", "SUMBUDDY.pages.dev", "/pay/$token", hosts))
        assertNull(PayLinks.tokenOf("http", host, "/pay/$token", hosts))
        assertNull(PayLinks.tokenOf("https", "evil.example", "/pay/$token", hosts))
        assertNull(PayLinks.tokenOf("https", host, "/pay/$token/more", hosts))
        assertNull(PayLinks.tokenOf("https", host, "/pay/short", hosts))
        assertNull(PayLinks.tokenOf("https", host, "/pay/q7Lm2XvR9tKp4WcZ8bNf3hY!", hosts))
        assertNull(PayLinks.tokenOf("https", host, "/join/$token", hosts))
        assertNull(PayLinks.tokenOf("https", host, null, hosts))
        assertNull(PayLinks.tokenOf("https", null, "/pay/$token", hosts))
    }

    @Test fun aLinkOnTheOldHostStillGivesItsToken() {
        // Links sent before the host changed (app.oldLinkHost.<link host>) keep opening Join group.
        assertEquals(token, PayLinks.tokenOf("https", oldHost, "/pay/$token", hosts))
        assertEquals(token, PayLinks.tokenOf("https", "Xpense-Pay.Pages.Dev", "/pay/$token", hosts))
        assertNull(PayLinks.tokenOf("http", oldHost, "/pay/$token", hosts))
        // A build with no old host gives the link host twice: the old host is then not read.
        assertNull(PayLinks.tokenOf("https", oldHost, "/pay/$token", setOf(host)))
        // Hosts that only look alike are not read, and an empty entry never matches.
        assertNull(PayLinks.tokenOf("https", "sumbuddy.pages.dev.evil.example", "/pay/$token", hosts))
        assertNull(PayLinks.tokenOf("https", "pay.sumbuddy.pages.dev", "/pay/$token", hosts))
        assertNull(PayLinks.tokenOf("https", "", "/pay/$token", setOf(host, "")))
    }

    @Test fun eachLinkOpensItsScreen() {
        assertEquals(AddToExpenses(7), AppLink.Payment(7).route())
        assertEquals(SplitPayment(7), AppLink.Payment(7, split = true).route())
        assertEquals(GroupPage("g"), AppLink.Group("g").route())
        assertEquals(PaymentMatch(9), AppLink.MoneyReceived(9).route())
        assertEquals(BalanceCleared("g", "m", 120_000), AppLink.AllSquare("g", "m", 120_000).route())
        assertEquals(JoinGroup(token), AppLink.Join(token).route())
        // The card bill reminder: its tap, and "Remind friends".
        assertEquals(CardBillView(3), AppLink.CardBill(3).route())
        assertEquals(CardBillView(3, remind = true), AppLink.CardBill(3, remind = true).route())
        // "Meera joined Home": Home, with the Family side chosen by openLink.
        assertEquals(Home, AppLink.Family.route())
        // Quick add (the launcher shortcut and the Quick Settings tile, spec b7): Add expense on its own (B 33).
        assertEquals(AddExpense(), AppLink.AddExpense.route())
    }

    @Test fun linksSurviveTheNotificationExtra() {
        val json = Json { ignoreUnknownKeys = true }
        val links = listOf(
            AppLink.Payment(7, split = true), AppLink.Group("g"), AppLink.AllSquare("g", "m", 5), AppLink.Join(token), AppLink.Family,
            AppLink.CardBill(3), AppLink.CardBill(3, remind = true), AppLink.AddExpense,
        )
        for (link in links) {
            assertEquals(link, json.decodeFromString(AppLink.serializer(), json.encodeToString(AppLink.serializer(), link)))
        }
    }

    @Test fun theFamilyRoutesCarryTheirArguments() {
        assertEquals(java.time.YearMonth.of(2026, 11), FamilyMonthView.of(java.time.YearMonth.of(2026, 11)).month)
        assertEquals(false, FamilySettings().sendLink)
        assertEquals(false, SignIn().forFamily)
    }

    @Test fun newGroupCarriesItsPeople() {
        assertEquals(listOf("u1", "+919000000001"), NewGroup.with(listOf("u1", "+919000000001")).peopleKeys)
        assertEquals(emptyList<String>(), NewGroup().peopleKeys)
    }
}
