package com.expenses.app.cardbill

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.expenses.app.sms.appContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Mark as paid and Undo on the card bill reminder (v0.3.3 79 and 80, suggestion 4), without opening the app: the
 * bill is closed as marked by the person, or open again, and the reminder changes in place
 * ([CardBillReminders.markPaidFromReminder], [CardBillReminders.undoMarkPaidFromReminder]). A failure leaves the
 * notification as it is, so the button can be tapped again. Nothing is logged.
 *
 * Not exported: only the app's own notification ([CardBillNotifications]) reaches it.
 */
class CardBillActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val (action, billId) = actionOf(intent) ?: return
        val reminders = context.appContainer.cardBillReminders
        val pending = goAsync()
        context.appContainer.appScope.launch {
            try {
                when (action) {
                    ACTION_MARK_PAID -> reminders.markPaidFromReminder(billId)
                    else -> reminders.undoMarkPaidFromReminder(billId)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // The notification stays as it was: the button can be tapped again.
            } finally {
                pending.finish()
            }
        }
    }

    /** The intent actions and extra of the two buttons. */
    companion object {
        /** Marks the bill paid, as marked by the person (D28), and changes the reminder to "marked as paid". */
        const val ACTION_MARK_PAID: String = "com.expenses.app.cardbill.action.MARK_PAID"

        /** Opens the bill again and puts its reminder back. */
        const val ACTION_UNDO: String = "com.expenses.app.cardbill.action.UNDO_MARK_PAID"

        /** The bill's id, a Long. */
        const val EXTRA_BILL_ID: String = "com.expenses.app.cardbill.extra.BILL_ID"

        private const val NO_ID = -1L

        /** The action [intent] asks for and its bill, or null when it is neither button or names no bill. */
        internal fun actionOf(intent: Intent): Pair<String, Long>? {
            val action = intent.action?.takeIf { it == ACTION_MARK_PAID || it == ACTION_UNDO } ?: return null
            val billId = intent.getLongExtra(EXTRA_BILL_ID, NO_ID).takeIf { it != NO_ID } ?: return null
            return action to billId
        }
    }
}
