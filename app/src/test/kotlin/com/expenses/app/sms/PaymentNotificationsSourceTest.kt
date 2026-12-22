package com.expenses.app.sms

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Account
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.repository.nov
import com.expenses.parser.Direction
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/**
 * "Payment detected" for 1.0.0 (build/keep/v1.0.0/spec.md b5, design/spec/v1.0.0 A 13; spec-G.md b8): each amount in
 * its own currency with no Split for one in another currency, and a payment read from a notification names its app.
 */
@RunWith(RobolectricTestRunner::class)
class PaymentNotificationsSourceTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val manager = app.getSystemService(NotificationManager::class.java)
    private val iciciCard = Account(id = 7, bank = "ICICI Bank", type = AccountType.CREDIT_CARD, last4 = "8890", firstSeenAt = nov(1))

    @Before fun allow() = shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    @Test fun aPaymentInAnotherCurrencyShowsItsMarkAndOffersNoSplit() {
        PaymentNotifications.show(app, payment(1, currency = "USD", amountMinor = 1_250, payee = "Blue Bottle Coffee"), account = null)

        val shown = shadowOf(manager).activeNotifications.single().notification
        assertEquals("Payment detected: \$12.50 at Blue Bottle Coffee", shown.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(listOf("Add", "Ignore"), shown.actions.map { it.title.toString() })
    }

    @Test fun aRupeePaymentStillOffersSplit() {
        PaymentNotifications.show(app, payment(2), account = null)

        val shown = shadowOf(manager).activeNotifications.single().notification
        assertEquals("Payment detected: ₹180 at Swiggy", shown.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(listOf("Add", "Split", "Ignore"), shown.actions.map { it.title.toString() })
    }

    @Test fun aNotificationPaymentNamesTheAccountAndTheApp() {
        PaymentNotifications.show(app, payment(3, notificationApp = "com.google.android.gm"), iciciCard)

        assertEquals("ICICI Bank card ••8890 · Gmail", text())
    }

    @Test fun aNotificationPaymentWithNoAccountSaysWhichApp() {
        PaymentNotifications.show(app, payment(4, notificationApp = "com.google.android.apps.nbu.paisa.user"), account = null)

        assertEquals("From a Google Pay notification", text())
    }

    @Test fun anSmsPaymentReadsAsBefore() {
        assertEquals("Read from a bank SMS", PaymentNotifications.sourceLine(app, payment(5), null))
        assertEquals("ICICI Bank card ••8890", PaymentNotifications.sourceLine(app, payment(5), iciciCard))
    }

    @Test fun theChannelSaysPaymentsComeFromNotificationsToo() {
        PaymentNotifications.createChannel(app)

        assertEquals(
            "A payment was read from a bank SMS or a payment notification and waits for you to add, split or ignore it.",
            manager.getNotificationChannel(PaymentNotifications.CHANNEL_ID).description,
        )
    }

    private fun text(): String =
        shadowOf(manager).activeNotifications.single().notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString()

    private fun payment(
        id: Long,
        currency: String = Expense.INR,
        amountMinor: Long = 18_000,
        payee: String = "Swiggy",
        notificationApp: String? = null,
    ) = Expense(
        id = id,
        amountMinor = amountMinor,
        currency = currency,
        direction = Direction.DEBIT,
        counterparty = payee,
        category = Category.FOOD,
        occurredAt = nov(16, 9, 12),
        source = ExpenseSource.SMS,
        status = ExpenseStatus.DETECTED,
        smsSender = notificationApp ?: "VM-HDFCBK",
        smsReceivedAt = nov(16, 9, 12),
        notificationApp = notificationApp,
    )
}
