package com.expenses.app.notify

import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import com.expenses.app.R
import com.expenses.parser.AppKind
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Part A wired into the app (1.0.0, S8; build/keep/v1.0.0/spec.md b1, b2 and (e) "After the parts"): the listener's
 * manifest entry and `<queries>`, the rebind at app start, and the shell's test notifications, which only debug builds
 * read ("Test (debug build)"), never release builds.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class PaymentNotificationsWiringTest {
    private val main = File("src/main/AndroidManifest.xml").readText()
    private val debugManifest = File("src/debug/AndroidManifest.xml").readText()

    /** The release twin of the debug list: what a release build reads besides b1's apps. */
    private val releaseList = File("src/release/kotlin/com/expenses/app/notify/DebugPaymentApps.kt").readText()

    @Test fun theListenerIsDeclaredAsAndroidBindsIt() {
        val service = Regex("""<service\s+android:name="\.notify\.PaymentNotificationListener".*?</service>""", RegexOption.DOT_MATCHES_ALL)
            .find(main)?.value
        assertNotNull("the listener is in the manifest", service)
        service!!
        assertTrue(service.contains("""android:exported="true""""))
        assertTrue(service.contains("""android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE""""))
        assertTrue(service.contains("""<action android:name="android.service.notification.NotificationListenerService" />"""))
        assertTrue(service.contains("""android:name="android.service.notification.default_filter_types""""))
        assertTrue(service.contains("""android:value="alerting|silent""""))
        assertTrue(service.contains("""android:label="@string/paynotif_top_bar""""))
    }

    /** `<queries>` lists b1's apps exactly, so the app can tell which of them are on the phone (Android 11 and later). */
    @Test fun theQueriesListTheListedApps() {
        val queries = Regex("""<queries>(.*?)</queries>""", RegexOption.DOT_MATCHES_ALL).find(main)!!.groupValues[1]
        val packages = Regex("""<package android:name="([^"]+)" />""").findAll(queries).map { it.groupValues[1] }.toList()
        PaymentApps.ALL.forEach { assertTrue("${it.packageName} is in <queries>", it.packageName in packages) }
        assertEquals(13, PaymentApps.ALL.size)
    }

    @Test fun theShellIsReadInDebugBuildsOnly() {
        // Debug builds (these tests run against the debug sources): the shell is a listed payment app, after b1's.
        val test = PaymentApps.of("com.android.shell")
        assertNotNull(test)
        assertEquals(AppKind.PAYMENT_APP, test!!.kind)
        assertEquals("Test (debug build)", RuntimeEnvironment.getApplication().getString(test.name))
        assertEquals(PaymentApps.ALL + test, PaymentApps.LISTED)
        // b1's list, its settings screen's "Also reads" line and the manifest never name it.
        assertNull(PaymentApps.ALL.firstOrNull { it.packageName == "com.android.shell" })
        assertFalse(main.contains("com.android.shell"))
        assertTrue(debugManifest.contains("""<package android:name="com.android.shell" />"""))
        // Release builds: the list is empty and names no package.
        assertTrue(releaseList.contains("internal val debugPaymentApps: List<PaymentApp> = emptyList()"))
        assertFalse(releaseList.contains("com.android.shell"))
        assertFalse(releaseList.contains("PaymentApp("))
        // Its words are debug strings only.
        assertFalse(File("src/main/res/values").listFiles()!!.any { it.readText().contains("Test (debug build)") })
        assertEquals(R.string.paynotif_test_from, test.from)
    }

    @Test fun theShellCountsAsFoundOnlyWhileInstalled() {
        val packages = RuntimeEnvironment.getApplication().packageManager
        assertFalse("com.android.shell" in PaymentApps.found(packages).map { it.packageName })
        shadowOf(packages).installPackage(
            PackageInfo().apply {
                packageName = "com.android.shell"
                applicationInfo = ApplicationInfo().apply {
                    packageName = "com.android.shell"
                    enabled = true
                }
            },
        )
        assertEquals(listOf("com.android.shell"), PaymentApps.found(packages).map { it.packageName })
    }

    /** spec.md b2: every start asks Android to connect the listener again while the feature is on and access is given. */
    @Test fun theListenerIsReboundAtStartOnlyWhileOnWithAccess() {
        fun rebinds(on: Boolean, access: Boolean): Int {
            var asked = 0
            NotificationAccess.rebindAtStart(on = on, hasAccess = { access }, rebind = { asked++ })
            return asked
        }
        assertEquals(1, rebinds(on = true, access = true))
        assertEquals(0, rebinds(on = true, access = false))
        assertEquals(0, rebinds(on = false, access = true))
        assertEquals(0, rebinds(on = false, access = false))
    }

    /** The rebind runs in the app's start, after the other start-up work. */
    @Test fun theAppAsksForTheRebindAtStart() {
        val application = File("src/main/kotlin/com/expenses/app/ExpensesApplication.kt").readText()
        assertTrue(application.contains("NotificationAccess.rebindAtStart("))
        assertTrue(application.contains("paymentNotificationsOn"))
    }
}
