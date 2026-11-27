package com.expenses.app.sms

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import com.expenses.app.data.category.Category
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

/** "Payment detected" offers Split only for a payment that is spending: a card bill payment is never split. */
@RunWith(RobolectricTestRunner::class)
class PaymentNotificationsSplitTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val manager = app.getSystemService(NotificationManager::class.java)

    @Before fun allow() = shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    private fun payment(id: Long, payee: String, category: Category) = Expense(
        id = id,
        amountMinor = 2_430_000,
        direction = Direction.DEBIT,
        counterparty = payee,
        category = category,
        occurredAt = nov(18),
        source = ExpenseSource.SMS,
        status = ExpenseStatus.DETECTED,
        smsReceivedAt = nov(18),
    )

    @Test fun aSpendingPaymentOffersAddSplitAndIgnore() {
        PaymentNotifications.show(app, payment(1, "Swiggy", Category.FOOD), account = null)

        val actions = shadowOf(manager).activeNotifications.single().notification.actions.map { it.title.toString() }
        assertEquals(listOf("Add", "Split", "Ignore"), actions)
    }

    @Test fun aCardBillPaymentOffersAddAndIgnoreOnly() {
        PaymentNotifications.show(app, payment(2, "HDFC Millennia ••2217", Category.CARD_BILL), account = null)

        val actions = shadowOf(manager).activeNotifications.single().notification.actions.map { it.title.toString() }
        assertEquals(listOf("Add", "Ignore"), actions)
    }
}
