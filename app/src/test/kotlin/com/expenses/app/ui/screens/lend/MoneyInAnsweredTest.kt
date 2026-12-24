package com.expenses.app.ui.screens.lend

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import com.expenses.app.groups.sync.GroupNotifications
import com.expenses.app.lend.LendNotifications
import com.expenses.app.lend.RepaidNotice
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Money in a loan took is asked about no more, by the lending question or by the group's (W14 review, BW14a-2, BW14a-14). */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class MoneyInAnsweredTest {
    private val app: Application = RuntimeEnvironment.getApplication()

    /** The titles in the shade, without the summary that heads the groups' bundle. */
    private fun shown(): List<String> = shadowOf(app.getSystemService(NotificationManager::class.java)).activeNotifications
        .map { it.notification }
        .filter { it.flags and Notification.FLAG_GROUP_SUMMARY == 0 }
        .map { it.extras.getCharSequence(Notification.EXTRA_TITLE).toString() }

    @Test fun bothQuestionsAboutTheMoneyInGo() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        GroupNotifications(app).postAskRepaid(7, "Rahul", 120_000)
        LendNotifications.post(app, 7, RepaidNotice.SameAmount(120_000, "Rahul"))
        GroupNotifications(app).postAskRepaid(8, "Priya", 40_000)
        assertEquals(3, shown().size)

        moneyInAnswered(app, creditId = 7)

        // The question about other money stays.
        assertEquals(listOf("Was this Priya paying you back?"), shown())
    }
}
