package com.expenses.app.di

import android.app.Application
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.repository.nov
import com.expenses.app.ingest.InboxSms
import com.expenses.app.ingest.NotificationPost
import com.expenses.parser.AppKind
import com.expenses.parser.AppNotification
import com.expenses.parser.SmsMessage
import java.time.Duration
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The readers the app itself makes ([AppContainer.notificationIngest], [AppContainer.ingestPipeline]), not a test's own: a
 * rule that needs both must work with the ones the app wires (W14 review, second look). Every name and number is made up.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class AppContainerIngestTest {
    private val container = AppContainer(RuntimeEnvironment.getApplication())

    @After fun close() {
        container.database.close()
        container.appScope.cancel()
    }

    @Test fun aPayeeThePersonChangedStaysWhenTheBankSmsComes() = runTest {
        val postedAt = nov(16, 9, 12)
        val alert = AppNotification(AppKind.PAYMENT_APP, null, "Paid ₹700 to Ravi Kumar", "", postedAt.toEpochMilli())
        val id = container.notificationIngest
            .ingestNotification(NotificationPost(GPAY, "0|$GPAY|1|null|10042", postedAt.toEpochMilli(), alert)).detected.single().id
        assertTrue(
            container.expenses.editWaiting(id, "Vegetables", Category.GROCERIES, ExpenseScope.ME, note = "weekly", alwaysThisCategory = false),
        )

        val body = "Sent Rs.700.00\nFrom HDFC Bank A/C *4521\nTo RAVI KUMAR\nOn 16/11/26\nRef 632045671234\nNot You?"
        val sms = InboxSms(1, SmsMessage("VM-HDFCBK", body, postedAt.plus(Duration.ofMinutes(3)).toEpochMilli()))
        container.ingestPipeline.ingest(listOf(sms))

        val row = container.expenses.get(id)!!
        assertEquals("VM-HDFCBK", row.smsSender)
        assertEquals("Vegetables", row.counterparty)
        assertEquals("weekly", row.note)
    }

    private companion object {
        const val GPAY = "com.google.android.apps.nbu.paisa.user"
    }
}
