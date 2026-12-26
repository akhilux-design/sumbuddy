package com.expenses.app.ui.shell

import androidx.test.core.app.ApplicationProvider
import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import com.expenses.app.BuildConfig
import com.expenses.app.MainActivity
import com.expenses.app.quickadd.QuickAdd
import com.expenses.app.quickadd.QuickAddTileService
import com.expenses.app.ui.nav.AppLink
import com.expenses.app.ui.nav.PayLinks
import com.expenses.app.ui.screens.settle.upiIntent
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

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

    /**
     * W14 review, BW14-33: a notification tapped while the camera or the photo picker shows over the app comes to the open
     * activity and closes them; without clear top Android started a second one, whose Back led into the camera.
     */
    @Test fun aNotificationComesToTheOpenActivity() {
        val flags = MainActivity.openLinkIntent(context, AppLink.Group("g1")).flags
        for (flag in listOf(Intent.FLAG_ACTIVITY_NEW_TASK, Intent.FLAG_ACTIVITY_CLEAR_TOP, Intent.FLAG_ACTIVITY_SINGLE_TOP)) {
            assertTrue(flags and flag != 0)
        }
    }

    /** So the UPI app a payment opened in stays open then: it is in a task of its own. */
    @Test fun theUpiAppIsNotOverTheAppInItsTask() {
        assertTrue(upiIntent("upi://pay?pa=a@b").flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }

    /**
     * And every Pay by UPI opens a new payment: the same friend and amount give the same link, and without this Android
     * only brought back the page the UPI app had left open, with what became of the payment before.
     */
    @Test fun everyPayByUpiOpensANewPayment() {
        assertTrue(upiIntent("upi://pay?pa=a@b").flags and Intent.FLAG_ACTIVITY_MULTIPLE_TASK != 0)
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
        assertTrue(quickAdd.flags and Intent.FLAG_ACTIVITY_CLEAR_TOP != 0)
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

    /**
     * A friend's pay link waits while onboarding runs; a quick add (the shortcut or the tile) or a notification tap in
     * the meantime would be dropped, so it must not replace the pay link: Join group still opens when onboarding is done.
     */
    @Test fun aQuickAddDuringOnboardingKeepsTheWaitingPayLink() {
        val join = AppLink.Join(token)
        var waiting: AppLink? = MainActivity.linkAfter(waiting = null, incoming = join)
        assertEquals(LinkAction.Wait, linkAction(waiting!!, onboardingDone = false))

        waiting = MainActivity.linkAfter(waiting, AppLink.AddExpense)
        assertEquals(join, waiting)
        assertEquals(LinkAction.Wait, linkAction(waiting, onboardingDone = false))
        waiting = MainActivity.linkAfter(waiting, AppLink.Payment(7))
        assertEquals(join, waiting)

        // Onboarding done: Join group opens.
        assertEquals(LinkAction.Open, linkAction(waiting, onboardingDone = true))
    }

    /** A newer pay link replaces the older one; with no pay link waiting the newest link wins, as before. */
    @Test fun otherwiseTheNewestLinkWins() {
        val newer = AppLink.Join("Zr4Tq8Wn2Lp6Xc9Vb3Mk7Hy5")
        assertEquals(newer, MainActivity.linkAfter(AppLink.Join(token), newer))
        assertEquals(AppLink.AddExpense, MainActivity.linkAfter(null, AppLink.AddExpense))
        assertEquals(AppLink.AddExpense, MainActivity.linkAfter(AppLink.Group("g"), AppLink.AddExpense))
        assertEquals(AppLink.Join(token), MainActivity.linkAfter(AppLink.Payment(7), AppLink.Join(token)))
    }

    /**
     * The activity itself: started from a pay link, then the launcher shortcut while onboarding still runs (single top,
     * so it arrives in onNewIntent). The link it keeps, and saves across recreation, is still the pay link.
     */
    @Config(application = Application::class)
    @Test fun theActivityKeepsThePayLinkWhenQuickAddArrives() {
        val payLink = Intent(Intent.ACTION_VIEW, Uri.parse("https://${BuildConfig.LINK_HOST}/pay/$token"))
            .setClass(context, MainActivity::class.java)
        val activity = Robolectric.buildActivity(MainActivity::class.java, payLink).create()

        activity.newIntent(QuickAdd.addExpenseIntent(context))

        val saved = Bundle()
        activity.saveInstanceState(saved)
        val kept = saved.getString("waiting_link")!!
        assertEquals(AppLink.Join(token), Json.decodeFromString(AppLink.serializer(), kept))
    }

    /** Quick Settings finds the tile "Add expense"; only the system may bind it. */
    @Test fun theTileIsOfferedToQuickSettings() {
        val services = context.packageManager.queryIntentServices(
            Intent("android.service.quicksettings.action.QS_TILE").setPackage(context.packageName), 0,
        )
        val tile = services.single { it.serviceInfo.name == QuickAddTileService::class.java.name }.serviceInfo
        assertEquals("android.permission.BIND_QUICK_SETTINGS_TILE", tile.permission)
        assertTrue(tile.exported)
        assertEquals("Add expense", context.getString(tile.labelRes))
    }
}
