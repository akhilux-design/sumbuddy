package com.expenses.app.ui.shell

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.expenses.app.BuildConfig
import com.expenses.app.MainActivity
import com.expenses.app.quickadd.QuickAdd
import com.expenses.app.quickadd.QuickAddTileService
import com.expenses.app.ui.nav.AppLink
import com.expenses.app.ui.nav.PayLinks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * How links from notifications and friends reach the app: each notification link stays its own intent, and a pay
 * link opened before onboarding is done waits for it.
 */
@RunWith(RobolectricTestRunner::class)
class LinkDeliveryTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val token = "q7Lm2XvR9tKp4WcZ8bNf3hYd"

    @Test fun aPayLinkOnTheLinkHostOrTheOldOneReachesTheApp() {
        // The manifest's App Link filter names both hosts (app.linkHost and the host links had before), so a link
        // sent before the host changed still opens the app; nothing else on those hosts does, and no other host.
        fun opens(url: String) = context.packageManager.queryIntentActivities(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE).setPackage(context.packageName), 0,
        ).map { it.activityInfo.name }
        val hosts = setOf(BuildConfig.LINK_HOST, BuildConfig.OLD_LINK_HOST)
        assertTrue(BuildConfig.LINK_HOST.isNotEmpty() && BuildConfig.OLD_LINK_HOST.isNotEmpty())
        for (host in hosts) {
            assertEquals(host, listOf(MainActivity::class.java.name), opens("https://$host/pay/$token"))
            assertEquals(host, emptyList<String>(), opens("http://$host/pay/$token"))
            assertEquals(host, emptyList<String>(), opens("https://$host/"))
            assertEquals(host, emptyList<String>(), opens("https://$host/other/$token"))
            assertEquals(host, token, PayLinks.tokenOf("https", host, "/pay/$token", hosts))
        }
        assertEquals(emptyList<String>(), opens("https://evil.example/pay/$token"))
        assertEquals(emptyList<String>(), opens("https://${BuildConfig.LINK_HOST}.evil.example/pay/$token"))
    }

    @Test fun differentLinksNeverShareAnIntent() {
        val links = listOf(
            AppLink.Payment(7), AppLink.Payment(7, split = true), AppLink.Payment(8), AppLink.Group("g1"), AppLink.Group("g2"),
            AppLink.MoneyReceived(7), AppLink.AllSquare("g1", "m1", 120_000), AppLink.Join(token),
        )
        val intents = links.map { MainActivity.openLinkIntent(context, it) }
        for (i in intents.indices) {
            for (j in intents.indices) {
                assertEquals("${links[i]} vs ${links[j]}", i == j, intents[i].filterEquals(intents[j]))
            }
        }
        // The same link twice is the same intent, so its notification updates in place.
        assertTrue(MainActivity.openLinkIntent(context, AppLink.Group("g1")).filterEquals(intents[3]))
    }

    @Test fun theIntentDataHoldsNoTokenOrId() {
        val data = MainActivity.openLinkIntent(context, AppLink.Join(token)).data!!
        assertFalse(data.toString().contains(token))
        // What the system's log of started activities prints: the scheme and this part, never the fragment.
        assertEquals("app-link", data.scheme)
        assertEquals("open", data.schemeSpecificPart)
        val group = MainActivity.openLinkIntent(context, AppLink.Group("b0000000-0000-4000-8000-000000000001")).data!!
        assertFalse(group.toString().contains("b0000000"))
    }

    @Test fun aPayLinkWaitsForOnboardingAndOtherLinksAreDropped() {
        assertEquals(LinkAction.Wait, linkAction(AppLink.Join(token), onboardingDone = false))
        assertEquals(LinkAction.Drop, linkAction(AppLink.Group("g"), onboardingDone = false))
        assertEquals(LinkAction.Drop, linkAction(AppLink.Payment(7, split = true), onboardingDone = false))
        assertEquals(LinkAction.Open, linkAction(AppLink.Join(token), onboardingDone = true))
        assertEquals(LinkAction.Open, linkAction(AppLink.Group("g"), onboardingDone = true))
    }

    /** Quick add (spec b7): the shortcut's and the tile's intent opens Add expense; a plain start and Recents open none. */
    @Test fun quickAddOpensAddExpenseOnce() {
        val quickAdd = QuickAdd.addExpenseIntent(context)
        assertEquals(AppLink.AddExpense, MainActivity.linkOf(quickAdd))
        assertEquals(MainActivity::class.java.name, quickAdd.component?.className)
        assertTrue(quickAdd.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertTrue(quickAdd.flags and Intent.FLAG_ACTIVITY_SINGLE_TOP != 0)
        // Recents brings back the task's first intent: its Add expense was already shown, so nothing opens again.
        assertNull(MainActivity.linkOf(Intent(quickAdd).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)))
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClass(context, MainActivity::class.java)
        assertNull(MainActivity.linkOf(launcher))
        assertNull(MainActivity.linkOf(null))
    }

    /** Edge case 21: before onboarding is done, quick add opens the app where it was (at its onboarding step). */
    @Test fun quickAddBeforeOnboardingOpensTheAppAsItWas() {
        assertEquals(LinkAction.Drop, linkAction(AppLink.AddExpense, onboardingDone = false))
        assertEquals(LinkAction.Open, linkAction(AppLink.AddExpense, onboardingDone = true))
    }

    /** Quick Settings finds the tile "Add payment"; only the system may bind it. */
    @Test fun theTileIsOfferedToQuickSettings() {
        val services = context.packageManager.queryIntentServices(
            Intent("android.service.quicksettings.action.QS_TILE").setPackage(context.packageName), 0,
        )
        val tile = services.single { it.serviceInfo.name == QuickAddTileService::class.java.name }.serviceInfo
        assertEquals("android.permission.BIND_QUICK_SETTINGS_TILE", tile.permission)
        assertTrue(tile.exported)
        assertEquals("Add payment", context.getString(tile.labelRes))
    }
}
