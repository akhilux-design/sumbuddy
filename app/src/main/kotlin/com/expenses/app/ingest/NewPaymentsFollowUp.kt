package com.expenses.app.ingest

import com.expenses.app.data.model.Account
import com.expenses.app.data.model.Expense
import java.time.Duration
import java.time.Instant

/**
 * What runs right after new payments were stored, by either reader: `IncomingSmsWorker` after an SMS read, and the
 * payment notification listener after [NotificationIngest.ingestNotification] (1.0.0, part A;
 * build/keep/v1.0.0/spec.md b5). In this order:
 *
 * 1. The [hooks] (settle up, automatic split, lend): a payment one of them handled gets no "Payment detected", and a
 *    payment one hook handled is not given to the next ([runNewPaymentsHooks]). A failing hook never stops the others.
 * 2. A new card bill, or money in that may pay one: the card bill reminders are planned again.
 * 3. "Payment detected" for each new waiting debit of a tracked account or of no account, at most [NOTIFY_WINDOW] old
 *    (an old payment caught up after a long time posts nothing). A switched-off account's payments are never in
 *    [IngestResult.detected].
 *
 * @param hooks the hooks, in the order they run.
 * @param planCardBillReminders plans the card bill reminders again; never throws.
 * @param account the stored account with an id, or null.
 * @param notify posts "Payment detected" for a payment and its account (null when it has none).
 */
class NewPaymentsFollowUp(
    private val hooks: List<NewPaymentsHook>,
    private val planCardBillReminders: suspend () -> Unit,
    private val account: suspend (id: Long) -> Account?,
    private val notify: (expense: Expense, account: Account?) -> Unit,
) {
    /** Runs the three steps for what was stored at [now]. */
    suspend fun run(result: IngestResult, now: Instant) {
        val handled = runNewPaymentsHooks(hooks, result)

        if (result.cardBills.isNotEmpty() || result.credits.isNotEmpty()) planCardBillReminders()

        val notifyFrom = now.minus(NOTIFY_WINDOW)
        for (expense in result.detected) {
            if (expense.id in handled) continue
            if ((expense.smsReceivedAt ?: expense.occurredAt) < notifyFrom) continue
            notify(expense, expense.accountId?.let { account(it) })
        }
    }

    /** The follow-up's limits. */
    companion object {
        /** How old a new payment may be and still get "Payment detected". */
        val NOTIFY_WINDOW: Duration = Duration.ofDays(1)
    }
}
