package com.expenses.app.ingest

import com.expenses.app.data.model.Account
import com.expenses.app.data.model.CardBill
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ReviewItem
import com.expenses.parser.AppNotification
import com.expenses.parser.SmsMessage
import java.time.Instant

/**
 * One SMS from the phone's inbox with the id the SMS provider gave it.
 *
 * @param providerId the `_id` of the message in the SMS content provider; unique on this phone. It is the key for
 * exactly-once reading ([com.expenses.app.data.model.ReadSms]).
 * @param message sender, text and time of the message.
 * @param sentAt when the network's service centre stamped the message (the inbox's `date_sent`), or null when the SMS
 * app did not record it. It only tells which inbox message a new SMS broadcast was about ([SmsTimes]).
 */
data class InboxSms(val providerId: Long, val message: SmsMessage, val sentAt: Instant? = null)

/**
 * The two times of one inbox message, and nothing else of it.
 *
 * @param receivedAt when it arrived (the inbox's `date`), as in [SmsMessage.receivedAtMillis].
 * @param sentAt when the service centre stamped it ([InboxSms.sentAt]), or null when not recorded.
 */
data class SmsTimes(val receivedAt: Instant, val sentAt: Instant?)

/**
 * Reads SMS from the phone's inbox.
 *
 * Contract:
 * - Needs the READ_SMS permission; without it returns an empty list and never throws for that reason.
 * - Never logs, uploads or stores message text; it only returns it.
 * - Runs its I/O off the main thread itself, so it is safe to call from any coroutine.
 */
interface SmsInbox {
    /** Every inbox message received at or after [since], oldest first. */
    suspend fun read(since: Instant): List<InboxSms>
}

/**
 * Turns SMS into stored payments, accounts, card bills and review items.
 *
 * Contract for [ingest]:
 * - Exactly once: messages whose [InboxSms.providerId] is already in [com.expenses.app.data.repository.ReadSmsRepository]
 *   are ignored. Every other message is marked read with its outcome in the same transaction
 *   ([com.expenses.app.data.repository.TransactionRunner]) that stores what it gave.
 * - Each message is parsed with [com.expenses.parser.SmsParser]. `Skipped` results (OTPs, promotions, self transfers,
 *   biller receipts, personal messages) are never stored, only counted and marked read as SKIPPED.
 * - Payments are run through [com.expenses.parser.Duplicates.keepBankCopies] over all messages of the call, and
 *   then against payments already stored ([com.expenses.app.data.repository.ExpenseRepository.findPossibleCopies]),
 *   with the same rules: the bank's SMS wins; two bank SMS are one payment only with the same reference. A copy is
 *   marked read as DUPLICATE. When the stored copy came from a sender that is not a bank and a new bank SMS reports
 *   the same payment, the stored row is updated in place with the bank SMS's fields, keeping its id, status,
 *   category, note and scope, and the new message is marked read as PAYMENT. No new row is created. An alert that may
 *   only ask is updated so by any SMS, not just a bank's, unless the person ignored it (1.0.0).
 * - A DEBIT is stored with status DETECTED, never ADDED: the person decides with Add, Split or Ignore. A CREDIT is
 *   stored ADDED (it is listed but never counts as spending). The category comes from
 *   [com.expenses.app.data.repository.ExpenseRepository.guessCategory]; `occurredAt` is the date printed in the SMS,
 *   else the time it arrived; `smsReceivedAt`, `smsId`, `smsSender` and `originalMessage` are filled.
 * - The account comes from [com.expenses.app.data.repository.AccountRepository.findOrCreate]. Payments from an
 *   account the person switched off are still stored; screens hide them.
 * - `CardBill` results are stored with [com.expenses.app.data.repository.CardBillRepository.upsert].
 * - `Unreadable` results become open [ReviewItem]s with the message text.
 * - Never logs message text.
 */
interface IngestPipeline {
    /** Reads [messages] (in any order) and stores what they give. Returns what was new. */
    suspend fun ingest(messages: List<InboxSms>): IngestResult
}

/**
 * What one [IngestPipeline.ingest] or [NotificationIngest.ingestNotification] call stored.
 *
 * @param detected new DETECTED debits, oldest first; each needs a "payment detected" notification.
 * @param credits new credits stored as ADDED (refunds, cashback, money received).
 * @param incomeAsks 1.0.0: the new credits Home may ask "Is this income?" about,
 * among [credits]: a company's bank transfer of ₹1,000 or more that did not count by itself
 * ([com.expenses.app.data.income.IncomeAsk.asks]). Only the live readers put them on the question list
 * ([NewPaymentsFollowUp]); a history scan ignores them.
 * @param takenOver 1.0.0: payments stored before from a report that could not act by itself, which a sure report now stands
 * for: a debit that still waits, or money in, first read from an email or from an alert that is not plain, or a waiting
 * debit whose payee only the bank's SMS names. Also one whose SMS named nobody and a plain alert names now. They are not new, so
 * nothing announces them again: only the hooks that settle and split look at them ([NewPaymentsHook]). Each is as the sure report
 * says it: its payer or payee is the one that report prints, or none, while the row may go on showing the name an email gave it.
 * @param renamed 1.0.0: the ids of those of [takenOver] whose row has another payer than before: what the person was asked about it
 * may name the wrong friend, so it is asked again.
 * @param plain 1.0.0: the ids of the payments above that were read from a plain alert
 * ([com.expenses.parser.ParsedPayment.plain]). Ask [actsAlone], not this.
 * @param again 1.0.0: the payments above that may be ones stored before, by the ids of those. A bank's SMS and an app's
 * alert of one payment can come more than 15 minutes apart, or name its payer in two ways, and then nothing tells one
 * payment from two. It is listed as a payment of its own, and waits or is asked about ([actsAlone]).
 * @param newAccounts accounts seen for the first time.
 * @param cardBills card bills stored or updated.
 * @param reviewItems new Needs review items.
 * @param duplicates messages dropped as a second report of one payment, and an alert that took a stored payment over.
 * @param skipped messages that were not about a payment and were not stored.
 * @param alreadyRead messages ignored because they had been read before, by an earlier call or by another reader
 * while this call ran.
 * @param firstRead the times of the messages this call marked read itself: the messages it read for the first time,
 * whether or not they gave anything to store (an OTP counts), oldest first. Empty when it marked none read, so every
 * message was read before or by another reader meanwhile. `IncomingSmsWorker` uses it to tell that its SMS has
 * reached the inbox.
 */
data class IngestResult(
    val detected: List<Expense> = emptyList(),
    val credits: List<Expense> = emptyList(),
    val newAccounts: List<Account> = emptyList(),
    val cardBills: List<CardBill> = emptyList(),
    val reviewItems: List<ReviewItem> = emptyList(),
    val duplicates: Int = 0,
    val skipped: Int = 0,
    val alreadyRead: Int = 0,
    val firstRead: List<SmsTimes> = emptyList(),
    val incomeAsks: List<Expense> = emptyList(),
    val takenOver: List<Expense> = emptyList(),
    val renamed: Set<Long> = emptySet(),
    val plain: Set<Long> = emptySet(),
    val again: Map<Long, List<Long>> = emptyMap(),
) {
    /**
     * Whether [expense], one of the payments of this result, may do something by itself: settle a friend's balance or be
     * split by "Do this every time". An SMS may, as before 1.0.0, and a payment read from a notification only when its
     * alert is plain; neither may when it can be a payment that was stored before ([again]). Every other one waits or is
     * asked about.
     */
    fun actsAlone(expense: Expense): Boolean = isSure(expense) && expense.id !in again

    /**
     * Whether the report [expense] was read from says for sure that it happened: an SMS or a plain alert. That is enough
     * for a Pay by UPI the person started when the payment names the friend, for it can be settled only once.
     */
    fun isSure(expense: Expense): Boolean = expense.notificationApp == null || expense.id in plain
}

/**
 * One notification of a listed app, as the listener read it in memory (1.0.0).
 * It is handed straight to [NotificationIngest.ingestNotification] and never kept: not in WorkManager, an Intent,
 * saved state or a file. [toString] leaves out the key and the text, so a stray log line or crash report cannot carry
 * them.
 *
 * @param packageName the listed app that posted it.
 * @param notificationKey `StatusBarNotification.key`. Only its hashes are stored ([com.expenses.app.notify.PostKeys]):
 * it can hold a Gmail account name.
 * @param whenMillis the notification's own time (`Notification.when`), part of the key of this one post.
 * @param notification what the parser reads: the app's kind and bank, the title, the text and the post time
 * (`StatusBarNotification.postTime`).
 */
class NotificationPost(
    val packageName: String,
    val notificationKey: String,
    val whenMillis: Long,
    val notification: AppNotification,
) {
    /** When the app posted it. */
    val postedAt: Instant get() = Instant.ofEpochMilli(notification.postedAtMillis)

    override fun toString(): String = "NotificationPost($packageName, postedAt=$postedAt)"
}

/**
 * Turns a payment notification into a stored payment, or only remembers it was read (1.0.0).
 *
 * Contract for [ingestNotification], one transaction per notification:
 * - The same post read before ([com.expenses.app.data.repository.ReadNotificationRepository.wasRead]): nothing happens.
 * - The same alert posted again with the same facts at most 10 minutes later: DUPLICATE, nothing stored.
 * - A payment is compared with the stored payments read by the phone ([com.expenses.parser.Duplicates.compare]): a copy
 *   is DUPLICATE; otherwise a new row with the app's package in `notificationApp`, no SMS id and no text, and an
 *   account only when the phone already knows it (never made). A copy that is plain takes the row over when no report of
 *   it so far could act by itself (an email, an alert that is not plain): it is updated in place, as the bank's SMS
 *   would, and is in [IngestResult.takenOver] when the hooks may look at it. A plain copy also gives its payer or payee to a row
 *   whose SMS names nobody. A debit waits (DETECTED), a credit is
 *   ADDED. A payment in another currency is Just me. Money in an alert says another payer sent is no copy, and nor is a
 *   sure report of a payment whose alert the person ignored: what they ignored may not have gone through. A bank's email that the
 *   mail app posts twice, word for word and minutes apart, is one payment; two alerts of a payment app are two.
 * - Unreadable: only counted (UNREADABLE); no Needs review item, which would keep text. Skipped or a card bill:
 *   SKIPPED.
 * - Every post read leaves exactly one [com.expenses.app.data.model.ReadNotification] row: hashes and the outcome.
 * - Never logs, stores or sends the notification's text.
 */
fun interface NotificationIngest {
    /** Reads [post] and stores what it gives; returns what was new, as [IngestPipeline.ingest] does. */
    suspend fun ingestNotification(post: NotificationPost): IngestResult
}
