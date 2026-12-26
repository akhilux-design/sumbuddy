package com.expenses.app.sms

import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CategoryChoice
import com.expenses.app.data.category.CategoryGuesser
import com.expenses.app.data.income.IncomeAsk
import com.expenses.app.data.income.MoneyInRead
import com.expenses.app.data.income.MoneyInSource
import com.expenses.app.data.income.OwnAccount
import com.expenses.app.data.model.Account
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.CardBill
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.model.ReadNotification
import com.expenses.app.data.model.ReadOutcome
import com.expenses.app.data.model.ReadSms
import com.expenses.app.data.model.ReviewItem
import com.expenses.app.data.model.SmsKey
import com.expenses.app.data.repository.AccountRepository
import com.expenses.app.data.repository.CardBillRepository
import com.expenses.app.data.repository.ExpenseRepository
import com.expenses.app.data.repository.ReadNotificationRepository
import com.expenses.app.data.repository.ReadSmsRepository
import com.expenses.app.data.repository.ReviewRepository
import com.expenses.app.data.repository.TransactionRunner
import com.expenses.app.ingest.InboxSms
import com.expenses.app.ingest.IngestPipeline
import com.expenses.app.ingest.IngestResult
import com.expenses.app.ingest.NotificationIngest
import com.expenses.app.ingest.NotificationPost
import com.expenses.app.ingest.SmsTimes
import com.expenses.app.notify.PaymentApps
import com.expenses.app.notify.PostKeys
import com.expenses.parser.AppKind
import com.expenses.parser.Channel
import com.expenses.parser.Confidence
import com.expenses.parser.Direction
import com.expenses.parser.Duplicates
import com.expenses.parser.InstrumentType
import com.expenses.parser.Keep
import com.expenses.parser.MoneyInKind
import com.expenses.parser.NotificationParser
import com.expenses.parser.ParseResult
import com.expenses.parser.ParsedCardBill
import com.expenses.parser.ParsedPayment
import com.expenses.parser.ReadPayment
import com.expenses.parser.Reporter
import com.expenses.parser.SmsMessage
import com.expenses.parser.SmsParser
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.util.Collections
import java.util.IdentityHashMap
import kotlin.math.absoluteValue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * The [IngestPipeline] of the app: parses SMS with [SmsParser] and stores what they give, following the contract on
 * [IngestPipeline] and in `docs/architecture.md`.
 *
 * One [ingest] call is one Room transaction: every write of the batch and the [ReadSms] row of every message are
 * stored together or not at all, so a message is handled exactly once even when the app is stopped half way or two
 * readers run at the same time (the already-read check is repeated inside the transaction).
 *
 * Decisions this class makes:
 * - A debit is stored DETECTED and waits for Add, Split or Ignore. A credit (refund, cashback, salary, money
 *   received) is stored ADDED so it is listed for the record; the month rule never counts credits as spending.
 * - Payments of an account the person switched off are stored DETECTED like any other, but without their SMS text,
 *   and they are left out of [IngestResult.detected], so no notification is posted for them. Switching the account
 *   back on shows them again.
 * - A message is named by its provider id, arrival time and sender together ([SmsKey]), because the SMS provider
 *   reuses the id of a deleted newest message and renumbers messages after a restore.
 * - An account is made only when the SMS names a bank or prints last digits; an SMS that names neither gives a
 *   payment with no account.
 * - Only payments read by the phone (SMS and, from 1.0.0, payment notifications) are compared for duplicates, with
 *   [Duplicates.compare]; an expense typed in by hand is never merged.
 *
 * From 1.0.0 it also reads payment notifications ([ingestNotification], [NotificationIngest]): a notification payment is a
 * row like an SMS payment with the app in `notificationApp` and no SMS id or text, and a later bank SMS for the same
 * payment rewrites it into an SMS payment.
 *
 * What may act by itself (1.0.0): only an SMS, and an alert that is one of the known forms, word for word
 * ([ParsedPayment.plain]). Every other notification payment is stored as [ReadOutcome.PAYMENT_UNSURE]: it is listed,
 * waits and is asked about, and settles, splits or counts nothing ([IngestResult.actsAlone]). When a sure report of the
 * same payment comes later, the bank's SMS or a plain alert ([takenOverBy]), it stands for the stored row and may do what the
 * first could not, once, and never when that or another row of the payment acted, was added or was answered meanwhile
 * ([hooksMayLook], [stillPlainMoneyIn]).
 * A sure report that may be a payment stored before, when nothing tells ([seenBefore]), waits or asks too
 * ([IngestResult.again]).
 *
 * Income (1.0.0): money in gets an income category when it is stored, Just me,
 * only when every guard of [IncomeAsk.countsAs] holds: read from a bank's own SMS or a plain alert (never an email),
 * in rupees or an added currency, not into a card or wallet, not hinted as a refund, a
 * reversal, cashback or a loan, not the bank's copy of an income typed by hand, and then by the person's payer rule or
 * the message's salary words. W10 review: salary words count nothing from the person's own account ([firstName]), nor
 * a second time within 3 days; a payer rule counts nothing a friend's recorded settle-up already is. The parser's hint
 * is read here and never stored. Money in that Home may ask about is given back in [IngestResult.incomeAsks]; only the
 * live readers put it on the question list.
 *
 * @param notificationParser reads payment notifications ([ingestNotification]).
 * @param readNotifications which payment notifications were read: [ingestNotification] reads each post once by it, and a
 * bank's SMS that rewrites a notification's payment knows by it what the notification said ([namedBy]). Null only in
 * tests that read no notification.
 * @param parser the SMS parser.
 * @param transactions runs one batch as one transaction.
 * @param expenses where payments are stored.
 * @param accounts where accounts are found or made.
 * @param cardBills where card bills are stored.
 * @param reviews where Needs review items are stored.
 * @param readSms which messages were read.
 * @param clock "now", for the time each message was read.
 * @param parsing the dispatcher that parsing runs on, never the main thread.
 * @param parserZone the time zone [parser] reads printed dates in, used to turn a due date back into a date.
 * @param added the currencies the person added, read at each insert of money in; rupees alone when not given.
 * @param firstName the person's first name from their profile, or null, read at each insert of money in: a payer whose
 * name holds it looks like their own account ([OwnAccount]).
 */
class SmsIngestPipeline(
    private val parser: SmsParser,
    private val transactions: TransactionRunner,
    private val expenses: ExpenseRepository,
    private val accounts: AccountRepository,
    private val cardBills: CardBillRepository,
    private val reviews: ReviewRepository,
    private val readSms: ReadSmsRepository,
    private val clock: Clock,
    private val parsing: CoroutineDispatcher,
    private val parserZone: ZoneId = PARSER_ZONE,
    private val notificationParser: NotificationParser = NotificationParser(parserZone),
    private val readNotifications: ReadNotificationRepository? = null,
    private val added: suspend () -> Set<String> = { setOf(Expense.INR) },
    private val firstName: suspend () -> String? = { null },
) : IngestPipeline, NotificationIngest {

    /**
     * Stores what [messages] give and returns what was new. [IngestResult.detected] holds the new DETECTED debits of
     * tracked accounts (and of payments with no account), oldest first: each needs a "payment detected"
     * notification.
     */
    override suspend fun ingest(messages: List<InboxSms>): IngestResult {
        if (messages.isEmpty()) return IngestResult()
        val unique = messages.distinctBy { it.key }
        val readBefore = readSms.alreadyRead(unique.map { it.key })
        val fresh = unique.filterNot { it.key in readBefore }
            .sortedWith(compareBy<InboxSms>({ it.message.receivedAtMillis }, { it.providerId }))
        val parsed = withContext(parsing) { fresh.map { Parsed(it, parser.parse(it.message)) } }
        return transactions.run { store(parsed, alreadyRead = messages.size - fresh.size) }
    }

    /**
     * Reads one payment notification and stores what it gives (1.0.0), in one transaction. The text
     * is parsed on [parsing] and not kept past [NotificationParser.parse]: only what it read and the post's hashed keys
     * ([PostKeys]) go on. [IngestResult.detected] holds the payment when it waits and its account is tracked or unknown.
     */
    override suspend fun ingestNotification(post: NotificationPost): IngestResult {
        val read = checkNotNull(readNotifications) { "This pipeline reads no payment notifications" }
        val result = withContext(parsing) { notificationParser.parse(post.notification) }
        val facts = PostKeys.factsKey(result)
        val row = ReadNotification(
            packageName = post.packageName,
            postKey = PostKeys.postKey(post.notificationKey, post.whenMillis, facts, (result as? ParseResult.Payment)?.payment?.plain == true),
            slotKey = PostKeys.slotKey(post.notificationKey),
            factsKey = facts,
            postedAt = post.postedAt,
            readAt = clock.instant(),
            // Set below, by what the post gives.
            outcome = ReadOutcome.SKIPPED,
        )
        return transactions.run {
            // Read before: the same post key, or the very same post (its slot and post time) read when the parser read its
            // text otherwise, as after an update that changed the parser (the listener reads the shade on every connect).
            if (read.wasRead(row.packageName, row.postKey) || read.wasReadAt(row.packageName, row.slotKey, row.postedAt)) {
                return@run IngestResult(alreadyRead = 1)
            }
            val (outcome, stored) = storeNotification(row, result)
            read.record(row.copy(outcome = outcome))
            stored
        }
    }

    /** What one post not read before gives: its outcome and what it stored. */
    private suspend fun storeNotification(row: ReadNotification, result: ParseResult): Pair<ReadOutcome, IngestResult> {
        val read = checkNotNull(readNotifications)
        // The same alert again: the app posted it anew or updated it, with the same facts, at most 10 minutes later. A
        // post that read nothing (facts null) is counted once: its repost is only skipped.
        val repost = read.repostOf(row.packageName, row.slotKey, row.factsKey, row.postedAt.minus(REPOST_WINDOW))
        // An app may put its alert up and complete it a moment later: the title, then "Tap to view." under it. One that is
        // plain only now says more than the post before it did.
        val completed = repost != null && repost.outcome != ReadOutcome.PAYMENT && (result as? ParseResult.Payment)?.payment?.plain == true
        if (repost != null && !completed) {
            return if (row.factsKey != null) {
                ReadOutcome.DUPLICATE to IngestResult(duplicates = 1)
            } else {
                ReadOutcome.SKIPPED to IngestResult(skipped = 1)
            }
        }
        return when (result) {
            is ParseResult.Payment -> storeNotificationPayment(row, result.payment, completes = repost?.postedAt)
            // Counted, nothing else: a Needs review item would keep the text.
            is ParseResult.Unreadable -> ReadOutcome.UNREADABLE to IngestResult()
            // Card bills are not read from notifications in 1.0; the parser skips them already.
            is ParseResult.CardBill, is ParseResult.Skipped -> ReadOutcome.SKIPPED to IngestResult(skipped = 1)
        }
    }

    /**
     * Stores a payment read from a notification: a copy of a stored payment ([Duplicates.compare], the notification as the
     * later report) is a DUPLICATE, which may take the stored one over ([takenOverBy]); otherwise a new row with the app in
     * `notificationApp`, no SMS id and no text, and an account only when the phone already knows it. A payment that is not
     * plain is stored all the same, as one that may only ask ([ReadOutcome.PAYMENT_UNSURE]).
     *
     * @param completes when the app posted the same alert before it was plain, or null: this one is no new payment, and takes
     * over the one that post gave.
     */
    private suspend fun storeNotificationPayment(
        row: ReadNotification,
        payment: ParsedPayment,
        completes: Instant? = null,
    ): Pair<ReadOutcome, IngestResult> {
        val incoming = ReadPayment(Reporter.App(row.packageName), row.postedAt.toEpochMilli(), payment)
        val type = AccountType.from(payment.instrumentType)
        val account = if (payment.bank == null && payment.instrumentLast4 == null) {
            null
        } else {
            accounts.find(payment.bank, type, payment.instrumentLast4)
        }
        // The stored report is the earlier one and a notification is never the bank's SMS: any pair that is one payment
        // keeps the stored row. One that could only ask so far is this app's from now on when the alert is plain.
        val seen = seenBefore(incoming, completes)
        val copies = seen.copies.filter { (_, keep) -> keep != Keep.BOTH }.map { it.first }
        if (copies.isNotEmpty() || completes != null) {
            val unsure = takenOverBy(row, payment, copies)
                ?: return ReadOutcome.DUPLICATE to (nameSmsRow(row, payment, copies, seen) ?: IngestResult(duplicates = 1))
            val rewritten = versionOf(unsure, payment, row.postedAt, account).copy(
                paidWith = PaidWith.from(payment.channel).takeIf { it != PaidWith.OTHER } ?: unsure.paidWith,
                smsSender = row.packageName,
                lowConfidence = unsure.lowConfidence && payment.confidence == Confidence.LOW,
                notificationApp = row.packageName,
            )
            val taken = takeOver(unsure, rewritten, payment, sourceOf(row.packageName), account, seen, others = copies - unsure)
            return ReadOutcome.DUPLICATE to resultOf(taken, taken.row.saidBy(payment), seen)
        }
        val paysCard = payment.paysCardLast4.takeIf { payment.direction == Direction.DEBIT }
        val happenedAt = occurredAt(payment, row.postedAt.toEpochMilli())
        // Money in may count as income by itself, only when its alert is plain (IncomeAsk.countsAs).
        val moneyIn = moneyInRead(payment, sourceOf(row.packageName), account?.type ?: type, happenedAt).takeIf { mayCountBeside(seen) }
        val income = moneyIn?.let(IncomeAsk::countsAs)
        val guess = when {
            paysCardBill(payment) -> CategoryChoice(Category.CARD_BILL)
            income != null -> CategoryChoice(income)
            else -> expenses.guessChoice(payment.counterparty, payment.vpa)
        }
        val expense = Expense(
            amountMinor = payment.amountMinor,
            currency = payment.currency,
            direction = payment.direction,
            counterparty = payment.counterparty ?: paysCard?.let { cardPayee(it) },
            counterpartyVpa = payment.vpa,
            category = guess.category,
            customCategoryId = guess.customId,
            occurredAt = happenedAt,
            scope = scopeFor(payment),
            source = ExpenseSource.SMS,
            status = if (payment.direction == Direction.DEBIT) ExpenseStatus.DETECTED else ExpenseStatus.ADDED,
            paidWith = PaidWith.from(payment.channel),
            accountId = account?.id,
            referenceId = payment.referenceId,
            smsId = null,
            smsSender = row.packageName,
            smsReceivedAt = row.postedAt,
            originalMessage = null,
            lowConfidence = payment.confidence == Confidence.LOW,
            paysCardLast4 = paysCard,
            notificationApp = row.packageName,
        )
        val stored = expense.copy(id = expenses.insert(expense))
        val plain = if (payment.plain) setOf(stored.id) else emptySet()
        val result = when {
            stored.direction == Direction.CREDIT -> IngestResult(
                plain = plain,
                credits = listOf(stored),
                incomeAsks = listOf(stored).filter { moneyIn != null && seen.maybe.isEmpty() && mayAsk(moneyIn, row.postedAt, account) },
                again = seen.again(stored),
            )
            // A switched-off account's payment is kept out of the waiting list, as an SMS payment is.
            account?.tracked != false -> IngestResult(detected = listOf(stored), plain = plain, again = seen.again(stored))
            else -> IngestResult()
        }
        return (if (payment.plain) ReadOutcome.PAYMENT else ReadOutcome.PAYMENT_UNSURE) to result
    }

    /**
     * The plain alert [payment] in [row] names what a stored SMS did not: "credited ... from VPA 9876543210@ybl", then "Rahul Menon paid
     * you" a minute later. The row stays the SMS's and gets the name, and the hooks and the income rules look at it again as they
     * would at the alert: the question about it may name the wrong friend. Null when the one of [copies] it most likely is
     * needs no name: its SMS names someone or the card it pays, the person changed it or decided on it, or an alert named somebody else.
     */
    private suspend fun nameSmsRow(row: ReadNotification, payment: ParsedPayment, copies: List<Expense>, seen: SeenBefore): IngestResult? {
        if (!payment.plain) return null
        val nameless = bestToRewrite(copies, payment, row.postedAt)
            ?.takeIf { it.notificationApp == null && it.paysCardLast4 == null && isOpen(it) } ?: return null
        val unnamed = when (namedBy(nameless)) {
            NamedBy.NOBODY -> true
            NamedBy.AN_ALERT -> samePayee(nameless, payment)
            NamedBy.ITS_REPORT, NamedBy.THE_PERSON -> false
        }
        if (!unnamed || editedByPerson(nameless)) return null
        val waits = nameless.direction == Direction.DEBIT && nameless.status == ExpenseStatus.DETECTED
        val vpa = nameless.counterpartyVpa ?: payment.vpa
        val named = (if (waits) guessedAgain(nameless, payment.counterparty, vpa) else nameless)
            .copy(counterparty = payment.counterparty, counterpartyVpa = vpa)
        val account = nameless.accountId?.let { accounts.get(it) }
        val taken = takeOver(nameless, named, payment, sourceOf(row.packageName), account, seen, others = copies - nameless, names = true)
        // As the alert says it, so the app is the alert's: the hooks trust its name no more than that ([CreditMatching.match]).
        return resultOf(taken, taken.row.copy(notificationApp = row.packageName), seen)
    }

    /** What the plain alert that left [taken] gives; [said] is the payment as that alert says it ([IngestResult.takenOver]). */
    private fun resultOf(taken: Takeover, said: Expense, seen: SeenBefore): IngestResult = IngestResult(
        duplicates = 1,
        incomeAsks = listOf(taken.row).filter { taken.mayAsk },
        takenOver = listOf(said).filter { taken.hooksMayLook },
        renamed = if (taken.renamed) setOf(said.id) else emptySet(),
        plain = setOf(said.id),
        again = seen.again(said),
    )

    /**
     * The stored row as [payment], the report it was just given, says it ([IngestResult.takenOver]): the payer's name and UPI ID that report
     * prints, and none that only the report before it named. The UPI ID of a payment made stays, for it can only keep the payment
     * from a friend's Pay by UPI.
     */
    private fun Expense.saidBy(payment: ParsedPayment): Expense =
        copy(counterparty = payment.counterparty, counterpartyVpa = payment.vpa ?: counterpartyVpa.takeIf { direction == Direction.DEBIT })

    private suspend fun store(parsed: List<Parsed>, alreadyRead: Int): IngestResult {
        // Another reader may have stored some of these between the check above and this transaction.
        val readMeanwhile = readSms.alreadyRead(parsed.map { it.sms.key })
        val todo = parsed.filterNot { it.sms.key in readMeanwhile }
        val batch = Batch(clock.instant(), alreadyRead = alreadyRead + readMeanwhile.size)

        val readPayments = IdentityHashMap<Parsed, ReadPayment>()
        for (item in todo) {
            val result = item.result
            if (result is ParseResult.Payment) readPayments[item] = ReadPayment(item.sms.message, result.payment)
        }
        val kept: MutableSet<ReadPayment> = Collections.newSetFromMap(IdentityHashMap())
        kept += Duplicates.keepBankCopies(todo.mapNotNull { readPayments[it] })

        for (item in todo) {
            when (val result = item.result) {
                is ParseResult.Payment ->
                    if (readPayments.getValue(item) in kept) {
                        storePayment(item.sms, result.payment, batch)
                    } else {
                        batch.duplicate(item.sms)
                    }
                is ParseResult.CardBill -> storeCardBill(item.sms, result.bill, batch)
                is ParseResult.Unreadable -> storeReviewItem(item.sms, result.hint, batch)
                is ParseResult.Skipped -> batch.skipped(item.sms)
            }
        }
        readSms.markRead(batch.read)
        return batch.result()
    }

    private suspend fun storePayment(sms: InboxSms, payment: ParsedPayment, batch: Batch) {
        val message = sms.message
        val receivedAt = Instant.ofEpochMilli(message.receivedAtMillis)
        val incoming = ReadPayment(message, payment)
        val seen = seenBefore(incoming)

        // Duplicates.compare decides, as for the messages of one batch: the bank's SMS wins, and two bank SMS are one
        // payment only when they print the same reference. An alert that may only ask is never kept instead of an SMS,
        // whoever sent it: the app does not know every bank's header, and what the SMS says would never be done.
        // A stored SMS row from the same sender at the same moment is this very message read again under a new provider id
        // (after an SMS restore or a new default SMS app).
        val (older, others) = seen.copies.partition { (stored, keep) -> keep == Keep.SECOND || (keep == Keep.FIRST && couldOnlyAsk(stored)) }
        val isCopy = others.any { (stored, keep) ->
            keep == Keep.FIRST ||
                (stored.notificationApp == null && stored.smsSender == message.sender && stored.smsReceivedAt == receivedAt)
        }
        if (isCopy) {
            batch.duplicate(sms)
            return
        }

        val account = accountFor(payment.bank, AccountType.from(payment.instrumentType), payment.instrumentLast4, batch)
        // The person switched this account off: the row is kept so the message is not offered again, without its text.
        val keptText = message.body.takeIf { account?.tracked != false }
        // A stored report that is not a bank's SMS (another SMS, or a payment notification): the bank's SMS rewrites it,
        // the one that is most likely this payment when several are (two teas from one app are two rows).
        val reports = older.map { it.first }
        val replaced = bestToRewrite(reports, payment, receivedAt)
        if (replaced != null) {
            val rewritten = smsVersionOf(replaced, sms, payment, receivedAt, account, byBank = incoming.reporter == Reporter.BankSms)
            val taken = takeOver(replaced, rewritten, payment, sourceOf(message, payment), account, seen, others = reports - replaced)
            batch.stored(sms, ReadOutcome.PAYMENT)
            batch.again += seen.again(taken.row)
            if (taken.mayAsk) batch.incomeAsks += taken.row
            if (taken.hooksMayLook) batch.takenOver += taken.row.saidBy(payment)
            if (taken.renamed) batch.renamed += taken.row.id
            return
        }

        // A debit that names the credit card it pays is a Card bill payment: not spending, and it may close that card's
        // bill (docs/card-bills.md D27). With no payee printed, it is named after the card when the card is known.
        val paysCard = payment.paysCardLast4.takeIf { payment.direction == Direction.DEBIT }
        val happenedAt = occurredAt(payment, message.receivedAtMillis)
        // 1.0.0 part I (spec-I.md b3): money in may count as income by itself, by a payer rule or the bank's salary words.
        val moneyIn = moneyInRead(payment, sourceOf(message, payment), account?.type ?: AccountType.from(payment.instrumentType), happenedAt)
            .takeIf { mayCountBeside(seen) }
        val income = moneyIn?.let(IncomeAsk::countsAs)
        // The person's "always this category" may give one of their own categories (Other, with its id).
        val guess = when {
            paysCard != null -> CategoryChoice(Category.CARD_BILL)
            income != null -> CategoryChoice(income)
            else -> expenses.guessChoice(payment.counterparty, payment.vpa)
        }
        val expense = Expense(
            amountMinor = payment.amountMinor,
            currency = payment.currency,
            direction = payment.direction,
            counterparty = payment.counterparty ?: paysCard?.let { cardPayee(it) },
            counterpartyVpa = payment.vpa,
            category = guess.category,
            customCategoryId = guess.customId,
            occurredAt = happenedAt,
            scope = scopeFor(payment),
            source = ExpenseSource.SMS,
            status = if (payment.direction == Direction.DEBIT) ExpenseStatus.DETECTED else ExpenseStatus.ADDED,
            paidWith = PaidWith.from(payment.channel),
            accountId = account?.id,
            referenceId = payment.referenceId,
            smsId = sms.providerId,
            smsSender = message.sender,
            smsReceivedAt = receivedAt,
            originalMessage = keptText,
            lowConfidence = payment.confidence == Confidence.LOW,
            paysCardLast4 = paysCard,
        )
        val stored = expense.copy(id = expenses.insert(expense))
        batch.stored(sms, ReadOutcome.PAYMENT)
        batch.again += seen.again(stored)
        when {
            stored.direction == Direction.CREDIT -> {
                batch.credits += stored
                if (moneyIn != null && seen.maybe.isEmpty() && mayAsk(moneyIn, receivedAt, account)) batch.incomeAsks += stored
            }
            account?.tracked != false -> batch.detected += stored
        }
    }

    /**
     * The stored payment that the plain alert [payment] in [row] takes over, of its stored [copies], or null. Once the bank
     * SMS are cut most payments get no SMS, so the row of an email or of an alert nobody knows word for word would only ask
     * for good while the app's known alert, which may act, was dropped as a copy.
     *
     * Only when every copy could only ask so far ([couldOnlyAsk]), and of these the one it most likely is
     * ([bestToRewrite]). It must still wait, or be money in, and not name another payee: then it stays as it was.
     */
    private suspend fun takenOverBy(row: ReadNotification, payment: ParsedPayment, copies: List<Expense>): Expense? {
        if (!payment.plain || copies.any { !couldOnlyAsk(it) }) return null
        val unsure = bestToRewrite(copies, payment, row.postedAt) ?: return null
        return unsure.takeIf { isOpen(it) && (!namesAnotherPayee(it, payment) || namedBy(it) == NamedBy.THE_PERSON) }
    }

    /** Whether [stored] is money in, or a payment that still waits. */
    private fun isOpen(stored: Expense): Boolean = stored.direction == Direction.CREDIT || stored.status == ExpenseStatus.DETECTED

    /**
     * Whether the report the payment [stored] was read from could settle, split and count nothing by itself: an email, or an
     * alert that is not plain. Its read notification remembers it ([ReadOutcome.PAYMENT_UNSURE]). False for every SMS,
     * and for a row a plain alert took over.
     */
    private suspend fun couldOnlyAsk(stored: Expense): Boolean {
        val app = stored.notificationApp ?: return false
        val postedAt = stored.smsReceivedAt ?: return false
        return readNotifications?.isUnsureAt(app, postedAt) == true
    }

    /**
     * Whether money in may count as income by itself beside what was [seenBefore]: not beside money that counted already
     * and came from another payer minutes ago (one payer can go by two names), and beside money it may be again only when
     * that could still count itself ([stillPlainMoneyIn]).
     */
    private suspend fun mayCountBeside(seen: SeenBefore): Boolean =
        seen.otherPayers.none { it.category.isIncome } && seen.maybe.all { stillPlainMoneyIn(it) }

    /** Whether [stored] and [payment] both name a payee and it is not the same one ([samePayee]). */
    private fun namesAnotherPayee(stored: Expense, payment: ParsedPayment): Boolean {
        val bothNamed = stored.counterparty != null && payment.counterparty != null
        val bothIds = stored.counterpartyVpa != null && payment.vpa != null
        return (bothNamed || bothIds) && !samePayee(stored, payment)
    }

    /**
     * What a report that took a stored row over left ([takeOver]).
     *
     * @param row the row as it is stored now.
     * @param mayAsk whether Home may ask "Is this income?" about it.
     * @param hooksMayLook whether the hooks look at it ([IngestResult.takenOver]).
     * @param renamed whether it has another payer than before, not just another spelling ([IngestResult.renamed]).
     */
    private class Takeover(val row: Expense, val mayAsk: Boolean, val hooksMayLook: Boolean, val renamed: Boolean)

    /**
     * Puts [rewritten] in the place of [stored], the same payment from an earlier report that could do less by itself.
     *
     * The later report may count money in that its first could not ([couldOnlyAsk]), or put it before Home's question. An
     * income category it has stays, and so do the marks of what the person said of it ("Not income", "No, something else"): one more
     * report may come, also after the bank's SMS.
     *
     * @param source what [payment] was read from.
     * @param names whether [payment] is an alert that only names what the SMS in [stored] did not ([nameSmsRow]).
     * @param seen what else was stored before that this may be: money in it may be again is not asked about, and counts only
     * as a new payment would ([mayCountBeside]).
     * @param others the other rows of this very payment. An email at 9:00 and an alert at 9:16 are two rows, for nothing told that they
     * are one payment, and the SMS of 9:21 stands for both. When one of them acted, was added or was answered, the payment is dealt
     * with: this row only says what the later report says ([hooksMayLook], [stillPlainMoneyIn]).
     */
    private suspend fun takeOver(
        stored: Expense,
        rewritten: Expense,
        payment: ParsedPayment,
        source: MoneyInSource,
        account: Account?,
        seen: SeenBefore,
        others: List<Expense>,
        names: Boolean = false,
    ): Takeover {
        val moneyIn = moneyInRead(
            payment, source, account?.type ?: AccountType.from(payment.instrumentType), rewritten.occurredAt, stored = rewritten,
        ).takeIf { (others + stored).all { stillPlainMoneyIn(it) } && mayCountBeside(seen) }
        // Read before the row and its marks change: what its first report could not do by itself, this one may.
        val hooksMayLook = hooksMayLook(stored, rewritten, account, others, names)
        val income = moneyIn?.let(IncomeAsk::countsAs)
        val counted = if (income == null) rewritten else rewritten.withChoice(CategoryChoice(income)).copy(scope = ExpenseScope.ME)
        expenses.update(counted)
        val mayAsk = moneyIn != null && income == null && seen.maybe.isEmpty() && mayAsk(moneyIn, counted.smsReceivedAt ?: counted.occurredAt, account)
        val renamed = counted.counterparty != stored.counterparty && !PayeeNames.same(counted.counterparty, stored.counterparty)
        return Takeover(counted, mayAsk, hooksMayLook, renamed)
    }

    /**
     * What the income rules ask about money in just read (1.0.0 part I, spec-I.md b3), or null for a payment: where it
     * was read from, the type of its account, whether its currency is added, the person's payer rule for its payer,
     * whether an income of its amount was typed by hand, or a salary of it counted, within 3 days of [happenedAt], whether
     * its payer looks like the person's own account, and whether a friend's settle-up of it is recorded already.
     *
     * @param stored the stored row [payment] rewrites, as it will be stored, or null for new money in. Its payer may be one the bank's
     * SMS does not print. A rule that this payer's money never counts holds then too, but none counts it: only the payer
     * [payment] itself names does, for the name may come from an email.
     */
    private suspend fun moneyInRead(
        payment: ParsedPayment,
        source: MoneyInSource,
        accountType: AccountType?,
        happenedAt: Instant,
        stored: Expense? = null,
    ): MoneyInRead? {
        if (payment.direction != Direction.CREDIT) return null
        val vpa = if (stored == null) payment.vpa else stored.counterpartyVpa
        // The payer as the bank names it, and as the stored row does: a "From" the person typed stays (bankVersionOf).
        val payers = listOf(payment.counterparty, if (stored == null) payment.counterparty else stored.counterparty).distinct()
        val never = stored != null && expenses.incomeRuleOf(stored, readPayer = payment.counterparty) == Category.OTHER
        val rule = if (never) Category.OTHER else expenses.incomeRuleFor(payment.counterparty, payment.vpa)
        val byRule = rule?.isIncome == true
        return MoneyInRead(
            parsed = payment,
            source = source,
            accountType = accountType,
            currencyAdded = payment.currency == Expense.INR || payment.currency in added(),
            payerRule = rule,
            typedTwin = expenses.typedIncomeNear(payment.amountMinor, payment.currency, happenedAt) != null,
            salaryTwin = !byRule && payment.moneyIn == MoneyInKind.SALARY &&
                expenses.hasSalaryNear(payment.amountMinor, payment.currency, happenedAt),
            ownAccount = firstName().let { mine -> payers.any { OwnAccount.looksLike(it, vpa, mine) } },
            settledUp = byRule && payment.currency == Expense.INR &&
                payers.any { expenses.settledAlready(payment.amountMinor, it, vpa, happenedAt, except = stored?.id) },
        )
    }

    /**
     * Whether the stored row [stored], about to be rewritten by a later report ([takeOver]), is money in the income rule
     * may still decide: listed (ADDED), not income already, linked to neither a borrowed loan nor a repayment, and not one the person
     * changed ([editedByPerson]). Nor is it when it was income and is not any more, when the person
     * said never to count its payer, or when it may be a friend paying back:
     * - "Not income" or a settle-up took it out of income ([ExpenseRepository.wasTakenOut]; W10 review, BW10-1).
     * - Its payer, as it is stored, has the rule "never by itself", whatever name the SMS prints (BW10-2).
     * - Its first report was a plain alert, so it could follow the payer rule itself, and did not count.
     * - A settle-up was matched from a message like it ([ExpenseRepository.mayHaveSettledUp]).
     */
    private suspend fun stillPlainMoneyIn(stored: Expense): Boolean {
        if (stored.direction != Direction.CREDIT || stored.status != ExpenseStatus.ADDED || stored.category.isIncome) return false
        val rule = expenses.incomeRuleOf(stored)
        return !editedByPerson(stored) &&
            expenses.incomeRefusal(stored.id, added() + stored.currency) == null &&
            !expenses.wasTakenOut(stored.id) &&
            rule != Category.OTHER && !(rule?.isIncome == true && stored.notificationApp != null && !couldOnlyAsk(stored)) &&
            !expenses.mayHaveSettledUp(stored)
    }

    /**
     * Whether the hooks look at the stored row [stored] once a later report made it [rewritten] ([IngestResult.takenOver]),
     * so a report that could only ask and came first takes nothing away from the bank's SMS or a plain alert: its first report could
     * not split it ([couldOnlyAsk]), or an alert names it now ([names]), or a payment names another payee than before, or one at last.
     * Of money in any alert may have asked only, also a plain one: it settles by the friend's whole name alone ([CreditMatching.match]).
     *
     * Never into an account switched off, when it or one of the [others] was dealt with already ([isDecided]), or when a settle-up matched
     * from a message may be this money in ([ExpenseRepository.mayHaveSettledUp]). Any other row was looked at when it was first read.
     */
    private suspend fun hooksMayLook(stored: Expense, rewritten: Expense, account: Account?, others: List<Expense>, names: Boolean): Boolean {
        val into = account ?: stored.accountId?.let { accounts.get(it) }
        if (into?.tracked == false || (others + stored).any { isDecided(it) }) return false
        return when (stored.direction) {
            Direction.DEBIT -> names || ruleKey(stored) != ruleKey(rewritten) || couldOnlyAsk(stored)
            Direction.CREDIT -> (names || stored.notificationApp != null) && !expenses.mayHaveSettledUp(rewritten)
        }
    }

    /**
     * Whether the app or the person dealt with the stored payment [stored], so no later report of it settles or splits anything:
     * - A payment that no longer waits, or that was split before, by hand or by a rule, and waits again because the person undid that
     *   ([ExpenseRepository.wasSplit]).
     * - Money in that is not listed any more, that counts as income, that a loan uses, or that the person said no to.
     * - One the person changed is theirs ([editedByPerson]).
     */
    private suspend fun isDecided(stored: Expense): Boolean = editedByPerson(stored) || when (stored.direction) {
        Direction.DEBIT -> stored.status != ExpenseStatus.DETECTED || expenses.wasSplit(stored.id)
        Direction.CREDIT -> stored.status != ExpenseStatus.ADDED || stored.category.isIncome ||
            expenses.isMoneyInOfALoan(stored.id) || expenses.saidNotPaidBack(stored.id)
    }

    /**
     * Whether the person said what the payment [stored] is: they changed its payee, its category or, of one that waits, who
     * it is shared with, or gave it a note. What they saved with "Do this every time" is what the app guesses from then on, so
     * that they edited it is remembered too ([ExpenseRepository.wasEdited]).
     */
    private suspend fun editedByPerson(stored: Expense): Boolean =
        stored.note != null || expenses.wasEdited(stored.id) || namedBy(stored) == NamedBy.THE_PERSON ||
            (stored.categoryChoice != expenses.guessChoice(stored.counterparty, stored.counterpartyVpa) && stored.category != Category.CARD_BILL) ||
            (stored.direction == Direction.DEBIT && stored.currency == Expense.INR &&
                stored.scope != expenses.guessScope(stored.counterparty, stored.counterpartyVpa))

    /** The key a rule for the payee of [payment] is kept under ("Do this every time"), or null when it names nobody. */
    private fun ruleKey(payment: Expense): String? = payment.counterparty?.let(CategoryGuesser::merchantKey)?.takeIf { it.isNotEmpty() }

    /**
     * Whether Home may ask about the money in [read], which arrived at [arrivedAt] into [account] ([IncomeAsk.asks]). The
     * readers that are live decide whether it goes on the question list; a history scan never asks. A switched-off
     * account's money in is hidden, so it is never asked about.
     */
    private fun mayAsk(read: MoneyInRead, arrivedAt: Instant, account: Account?): Boolean =
        account?.tracked != false && IncomeAsk.asks(read, live = true, arrivedAt = arrivedAt, now = clock.instant())

    /**
     * Where the SMS [message] that gave [payment] counts as read from: a bank's own SMS only when the sender is a bank
     * ([SmsParser.isFromBank]), the bank is named and the reading is not of low confidence; anything else (an HR team's
     * message that says "salary") never counts or asks by itself.
     */
    private fun sourceOf(message: SmsMessage, payment: ParsedPayment): MoneyInSource =
        if (payment.bank != null && payment.confidence != Confidence.LOW && parser.isFromBank(message)) {
            MoneyInSource.BANK_SMS
        } else {
            MoneyInSource.OTHER_SMS
        }

    /** Where a notification of the listed app [packageName] counts as read from; an app not listed never counts. */
    private fun sourceOf(packageName: String): MoneyInSource = when (PaymentApps.of(packageName)?.kind) {
        AppKind.PAYMENT_APP -> MoneyInSource.PAYMENT_APP
        AppKind.BANK_APP -> MoneyInSource.BANK_APP
        AppKind.EMAIL -> MoneyInSource.EMAIL
        null -> MoneyInSource.OTHER_SMS
    }

    /**
     * Of the stored [candidates] a later report ([payment], arrived at [receivedAt]) may rewrite, the one it is: never one
     * whose UPI reference is another than the report's ([Duplicates.areTwoUpiPayments]: two payments; an id only the app or
     * the shop knows says nothing); then the one with the same reference, then the same payee (its UPI ID or its name), then
     * one whose name has a word of it, then the nearest in time, then the oldest. Null when none is left: the report is of
     * a new payment.
     */
    private fun bestToRewrite(candidates: List<Expense>, payment: ParsedPayment, receivedAt: Instant): Expense? {
        val reference = payment.referenceId
        return candidates
            .filterNot { stored -> Duplicates.areTwoUpiPayments(stored.referenceId, reference, receivedAt.toEpochMilli()) }
            .minWithOrNull(
                compareBy<Expense>(
                    { if (reference != null && it.referenceId == reference) 0 else 1 },
                    { if (samePayee(it, payment)) 0 else 1 },
                    { if (sharesAWord(it, payment)) 0 else 1 },
                    { Duration.between(it.smsReceivedAt ?: it.occurredAt, receivedAt).abs() },
                    { it.id },
                ),
            )
    }

    /** Whether [stored] and [payment] name the same payee: the same UPI ID, or the same name ([PayeeNames.same]). */
    private fun samePayee(stored: Expense, payment: ParsedPayment): Boolean {
        val vpa = payment.vpa?.trim()?.takeIf { it.isNotEmpty() }
        if (vpa != null && stored.counterpartyVpa?.trim().equals(vpa, ignoreCase = true)) return true
        return PayeeNames.same(stored.counterparty, payment.counterparty)
    }

    /** Whether the names and UPI IDs of [stored] and [payment] have a word in common: "Menon", or "rahul" in "rahul@okhdfc". */
    private fun sharesAWord(stored: Expense, payment: ParsedPayment): Boolean =
        PayeeNames.shareAWord(listOf(stored.counterparty, stored.counterpartyVpa), listOf(payment.counterparty, payment.vpa))

    /**
     * What the payments stored before are to a report just read ([seenBefore]).
     *
     * @param copies those the report could repeat, each with what [Duplicates.compare] says of the pair, the stored one as
     * the earlier report. [Keep.BOTH] pairs of SMS stay in: two bank SMS with no reference are two payments by the rules,
     * yet the very same message read again under a new id ([storePayment]).
     * @param maybe those nothing tells from it, nor it from them. It is stored as a payment of its own and does nothing by
     * itself ([IngestResult.again]).
     * @param otherPayers money in of the same amount that somebody else sent.
     */
    private class SeenBefore(
        val copies: List<Pair<Expense, Keep>>,
        val maybe: List<Expense>,
        val otherPayers: List<Expense>,
    ) {
        /** [IngestResult.again] for the row [stored] of the report. */
        fun again(stored: Expense): Map<Long, List<Long>> =
            if (maybe.isEmpty()) emptyMap() else mapOf(stored.id to maybe.map { it.id })
    }

    /**
     * The payments read by the phone, stored before, that [incoming] could repeat, or may ([SeenBefore]). Two SMS are told
     * apart by [Duplicates.compare] alone, as before 1.0.0. An alert beside another report is held to more:
     * - Two UPI references that are not the same are two payments.
     * - Within 15 minutes it is a copy, unless an app's alert says that somebody else sent the money
     *   ([fromAnotherPayer]), or the person ignored an alert that may only ask and a sure report comes now: that alert may
     *   have been of a payment that did not go through, and this is the one that did.
     * - Further apart, up to [SEEN_WINDOW], it may be the same payment, when its payee does not tell the two apart. So may a
     *   plain alert be that of the same app's alert minutes before it that could only ask.
     * - The bank's email that the mail app posts twice is one payment ([isSameEmail]).
     *
     * @param completes when the alert [incoming] completes was posted, or null: the payment of that post is always a copy.
     */
    private suspend fun seenBefore(incoming: ReadPayment, completes: Instant? = null): SeenBefore {
        val payment = incoming.payment
        val copies = ArrayList<Pair<Expense, Keep>>()
        val maybe = ArrayList<Expense>()
        val otherPayers = ArrayList<Expense>()
        val stored = expenses.findPossibleCopies(
            direction = payment.direction,
            amountMinor = payment.amountMinor,
            currency = payment.currency,
            receivedAt = Instant.ofEpochMilli(incoming.atMillis),
            referenceId = payment.referenceId,
            window = SEEN_WINDOW,
        ).filter { it.source == ExpenseSource.SMS }
        for (row in stored) {
            val earlier = readPaymentOf(row)
            val keep = Duplicates.compare(earlier, incoming)
            when {
                earlier.reporter !is Reporter.App && incoming.reporter !is Reporter.App -> copies += row to keep
                completes != null && earlier.reporter == incoming.reporter && row.smsReceivedAt == completes -> copies += row to Keep.FIRST
                Duplicates.areTwoUpiPayments(row.referenceId, payment.referenceId, incoming.atMillis) -> Unit
                isSameEmail(row, incoming) -> copies += row to Keep.FIRST
                // Two alerts of one app are two payments, but a plain one may say that the payment of the one minutes before
                // it was made. Any other two this far apart may be one.
                keep == Keep.BOTH -> {
                    val minutesBefore = (incoming.atMillis - earlier.atMillis).absoluteValue <= Duplicates.DEFAULT_WINDOW_MILLIS
                    val mayBeOne = earlier.reporter != incoming.reporter || (payment.plain && minutesBefore && couldOnlyAsk(row))
                    if (mayBeOne && !tellsApart(row, payment)) maybe += row
                }
                payment.plain && row.status == ExpenseStatus.IGNORED && couldOnlyAsk(row) -> if (!tellsApart(row, payment)) maybe += row
                fromAnotherPayer(row, incoming) -> if (tellsApart(row, payment)) otherPayers += row else maybe += row
                else -> copies += row to keep
            }
        }
        return SeenBefore(copies, maybe, otherPayers)
    }

    /**
     * Whether [incoming] is an email that says word for word what the same mail app's email minutes before it said, from which [stored] was
     * read: Gmail posts one email under two keys at times. Two payments of one amount to one shop have an email each too, with the
     * time each was made or its reference. Never for a payment app, whose two alerts of two teas are the same.
     */
    private suspend fun isSameEmail(stored: Expense, incoming: ReadPayment): Boolean {
        val app = (incoming.reporter as? Reporter.App)?.packageName ?: return false
        val before = stored.smsReceivedAt ?: return false
        if (stored.notificationApp != app || PaymentApps.of(app)?.kind != AppKind.EMAIL) return false
        val now = Instant.ofEpochMilli(incoming.atMillis)
        if (Duration.between(before, now).abs().toMillis() > Duplicates.DEFAULT_WINDOW_MILLIS) return false
        val payment = incoming.payment
        // The time each prints, or neither: then it is the time each arrived, which says nothing.
        val happened = occurredAt(payment, incoming.atMillis)
        val sameTime = happened == stored.occurredAt || (happened == now && stored.occurredAt == before)
        val facts = PostKeys.factsKey(payment.direction, payment.amountMinor, payment.currency, payment.referenceId, payment.counterparty ?: payment.vpa)
        return sameTime && facts in readNotifications?.paymentFactsAt(app, before).orEmpty()
    }

    /**
     * Whether the payees of [stored] and [payment] say that they are two payments: both are named, and the names have not a
     * word in common. A payee the person typed says nothing of what the report said; one an alert gave to an SMS that names nobody
     * does ([namedBy]).
     */
    private suspend fun tellsApart(stored: Expense, payment: ParsedPayment): Boolean =
        namesAnotherPayee(stored, payment) && !sharesAWord(stored, payment) && namedBy(stored) != NamedBy.THE_PERSON

    /**
     * Whether [incoming] is an app's alert of money somebody else sent than the one [stored] names: two friends often pay
     * the same amount within minutes. Only a plain alert says that beside any report, and any payment app's alert beside
     * another payment app's: a bank writes the name of the account where an app may show another.
     */
    private suspend fun fromAnotherPayer(stored: Expense, incoming: ReadPayment): Boolean {
        val app = (incoming.reporter as? Reporter.App)?.packageName ?: return false
        if (incoming.payment.direction != Direction.CREDIT || !namesAnotherPayee(stored, incoming.payment)) return false
        val twoPaymentApps = listOf(app, stored.notificationApp).all { PaymentApps.of(it)?.kind == AppKind.PAYMENT_APP }
        return (incoming.payment.plain || twoPaymentApps) && namedBy(stored) != NamedBy.THE_PERSON
    }

    /**
     * A stored payment as the report it was read from: a payment notification's app ([Expense.notificationApp]), else a
     * bank SMS or another SMS by its sender ([ExpenseRepository.isBankSms]), at the time it arrived, with what [Duplicates.compare] reads.
     */
    private fun readPaymentOf(stored: Expense): ReadPayment {
        val app = stored.notificationApp
        val reporter = when {
            app != null -> Reporter.App(app)
            ExpenseRepository.isBankSms(stored) -> Reporter.BankSms
            else -> Reporter.OtherSms
        }
        val payment = ParsedPayment(
            direction = stored.direction,
            amountMinor = stored.amountMinor,
            currency = stored.currency,
            counterparty = stored.counterparty,
            vpa = stored.counterpartyVpa,
            bank = null,
            instrumentType = InstrumentType.UNKNOWN,
            instrumentLast4 = null,
            channel = Channel.UNKNOWN,
            referenceId = stored.referenceId,
            balanceMinor = null,
            occurredAtMillis = stored.occurredAt.toEpochMilli(),
            confidence = if (stored.lowConfidence) Confidence.LOW else Confidence.HIGH,
        )
        return ReadPayment(reporter, (stored.smsReceivedAt ?: stored.occurredAt).toEpochMilli(), payment)
    }

    /**
     * Who a payment is shared with when it is stored: "Do this every time" with Family makes a debit wait with Family
     * pre-selected (Add still needs a tap). Family is rupees only: a payment in another currency, from an SMS or a
     * notification, is always Just me (1.0.0, spec-G.md b1, R12).
     */
    private suspend fun scopeFor(payment: ParsedPayment): ExpenseScope =
        if (payment.direction == Direction.DEBIT && payment.currency == Expense.INR) {
            expenses.guessScope(payment.counterparty, payment.vpa)
        } else {
            ExpenseScope.ME
        }

    /**
     * The stored copy [stored] (from a sender that is not a bank) rewritten with the fields of the bank's SMS, or an alert's
     * with those of any SMS ([versionOf]). A payment notification's row becomes an SMS payment in every way: its app is
     * cleared (1.0.0). How it was paid stays when an SMS that is not the bank's ([byBank] false) does not say it.
     */
    private suspend fun smsVersionOf(
        stored: Expense,
        sms: InboxSms,
        payment: ParsedPayment,
        receivedAt: Instant,
        account: Account?,
        byBank: Boolean,
    ): Expense = versionOf(stored, payment, receivedAt, account).copy(
        paidWith = PaidWith.from(payment.channel).takeIf { byBank || it != PaidWith.OTHER } ?: stored.paidWith,
        smsId = sms.providerId,
        smsSender = sms.message.sender,
        originalMessage = sms.message.body.takeIf { stored.status != ExpenseStatus.IGNORED && account?.tracked != false },
        lowConfidence = payment.confidence == Confidence.LOW,
        notificationApp = null,
    )

    /**
     * The stored copy [stored] with what a later report of it says ([payment], arrived at [receivedAt] into [account]). The
     * id, the person's decision (status), note, scope and share stay as they were, and so does the category, with two
     * exceptions, both only for a copy that still has the category the app guessed for it (not one the person chose):
     * - When the report says the debit pays a credit card and the copy is not added yet, it becomes a Card bill payment, as a
     *   new row from that report would (docs/card-bills.md D27).
     * - When the report names the payee of a payment that still waits, its category and who it is shared with are guessed
     *   again, as for a new row ([guessedAgain]; W14 review, BW14-5).
     *
     * With no payee from either report, it is named after the card, as a new row
     * is. A payee the person changed on it, or took off, stays as they left it ([namedBy]; W14 review, BW14a-1):
     * the UPI ID, reference and account still come from the report. The payer an alert that may only ask gave goes when the report
     * prints somebody else's UPI ID ([PayeeNames.isAnothersId]). An income category stays as any category does (1.0.0
     * part I); [takeOver] applies the income rule to a row that has none. Whose report it is, how it was paid and how sure
     * it is are the caller's to set.
     */
    private suspend fun versionOf(stored: Expense, payment: ParsedPayment, receivedAt: Instant, account: Account?): Expense {
        val paysCard = payment.paysCardLast4.takeIf { payment.direction == Direction.DEBIT }
        // A payment the person added or set aside (lent, paying back, moved; plan-1.0.md 1.4) never becomes a card bill.
        val guessed = stored.categoryChoice == expenses.guessChoice(stored.counterparty, stored.counterpartyVpa)
        val becomesCardBill = paysCardBill(payment) && stored.category != Category.CARD_BILL && guessed &&
            stored.status != ExpenseStatus.ADDED && stored.status !in ExpenseRepository.SET_ASIDE
        val changed = namedBy(stored) == NamedBy.THE_PERSON
        val before = stored.counterparty.takeUnless {
            stored.direction == Direction.CREDIT && PayeeNames.isAnothersId(payment.vpa, it) && couldOnlyAsk(stored)
        }
        val payee = if (changed) stored.counterparty else payment.counterparty ?: before ?: paysCard?.let { cardPayee(it) }
        val vpa = payment.vpa ?: stored.counterpartyVpa
        val told = when {
            becomesCardBill -> stored.withChoice(CategoryChoice(Category.CARD_BILL))
            guessed && !changed && stored.direction == Direction.DEBIT && stored.status == ExpenseStatus.DETECTED ->
                guessedAgain(stored, payee, vpa)
            else -> stored
        }
        return told.copy(
            counterparty = payee,
            counterpartyVpa = vpa,
            occurredAt = occurredAt(payment, receivedAt.toEpochMilli()),
            accountId = account?.id ?: stored.accountId,
            referenceId = payment.referenceId ?: stored.referenceId,
            smsReceivedAt = receivedAt,
            paysCardLast4 = paysCard ?: stored.paysCardLast4,
        )
    }

    /** Whether the debit [payment] pays a credit card's bill ([ParsedPayment.paysCardBill]), with the card's digits or without. */
    private fun paysCardBill(payment: ParsedPayment): Boolean = payment.paysCardBill && payment.direction == Direction.DEBIT

    /**
     * The waiting payment [stored] with the category guessed for [payee] and [vpa], which a later report of it says, and with who
     * a payment to them is shared with ("Do this every time") when it still has what the app guessed. An app's alert often
     * names nobody, so the row would stay Other for good while the bank's SMS says "SWIGGY". A payee the app knows no
     * category for changes nothing.
     */
    private suspend fun guessedAgain(stored: Expense, payee: String?, vpa: String?): Expense {
        if (payee == stored.counterparty && vpa == stored.counterpartyVpa) return stored
        val choice = expenses.guessChoice(payee, vpa).takeUnless { it == CategoryChoice(Category.OTHER) } ?: stored.categoryChoice
        // Family is rupees only (scopeFor).
        val scopeGuessed = stored.currency == Expense.INR && stored.scope == expenses.guessScope(stored.counterparty, stored.counterpartyVpa)
        return stored.withChoice(choice).copy(scope = if (scopeGuessed) expenses.guessScope(payee, vpa) else stored.scope)
    }

    /** Who gave a stored payment the payer or payee it has now ([namedBy]). */
    private enum class NamedBy {
        /** It has none. */
        NOBODY,

        /** The SMS or the alert the row is from. */
        ITS_REPORT,

        /** Another alert of the same payment: the SMS the row is from names nobody. */
        AN_ALERT,

        /** The person typed it, or took it off. */
        THE_PERSON,
    }

    /**
     * Who gave the payment [stored] the payer or payee it has now. What its report said is known: an SMS is read again from its kept
     * text, and of an alert, whose text is not kept, the hash of what it said is ([PostKeys.factsKey]), so what the row says now is
     * hashed the same way. A name on an SMS that names nobody is an alert's when one said it minutes from the SMS, else the person
     * typed it.
     *
     * A payment named after the card it pays has no name of its own, and one whose report cannot be read again (a switched-off
     * account's SMS keeps no text) is taken as its report left it.
     */
    private suspend fun namedBy(stored: Expense): NamedBy {
        val namedAfterCard = stored.paysCardLast4 != null && stored.counterparty?.endsWith(cardDigits(stored.paysCardLast4)) == true
        val payee = stored.counterparty.takeUnless { namedAfterCard }
        val asRead = if (payee == null) NamedBy.NOBODY else NamedBy.ITS_REPORT
        val receivedAt = stored.smsReceivedAt ?: return asRead
        // A row taken over may have the reference of its other report, which this one did not print.
        val saysNow = listOf(stored.referenceId, null).distinct().map { reference ->
            PostKeys.factsKey(stored.direction, stored.amountMinor, stored.currency, reference, payee ?: stored.counterpartyVpa)
        }
        val app = stored.notificationApp
        if (app != null) {
            val said = readNotifications?.paymentFactsAt(app, receivedAt).orEmpty()
            return if (said.isEmpty() || saysNow.any { it in said }) asRead else NamedBy.THE_PERSON
        }
        val sender = stored.smsSender ?: return asRead
        val text = stored.originalMessage ?: return asRead
        val report = parser.readIgnoringSkips(SmsMessage(sender, text, receivedAt.toEpochMilli())) ?: return asRead
        if (report.counterparty == payee) return asRead
        val near = Duration.ofMillis(Duplicates.DEFAULT_WINDOW_MILLIS)
        val anAlertSaidIt = report.counterparty == null &&
            readNotifications?.wasSaidBetween(saysNow, receivedAt.minus(near), receivedAt.plus(near)) == true
        return if (anAlertSaidIt) NamedBy.AN_ALERT else NamedBy.THE_PERSON
    }

    /** "HDFC Millennia ••2217": the known credit card with these digits, by the person's name for it or its bank. */
    private suspend fun cardPayee(last4: String): String? =
        accounts.findCreditCard(last4)?.let { card -> (card.displayName ?: card.bank)?.let { it + cardDigits(last4) } }

    /** How a payee named after a card ends ([cardPayee]). */
    private fun cardDigits(last4: String?): String = " ••$last4"

    private suspend fun storeCardBill(sms: InboxSms, bill: ParsedCardBill, batch: Batch) {
        val account = accountFor(bill.bank, AccountType.CREDIT_CARD, bill.cardLast4, batch)
        val cardBill = CardBill(
            accountId = account?.id,
            bank = bill.bank,
            cardLast4 = bill.cardLast4,
            totalDueMinor = bill.totalDueMinor,
            minimumDueMinor = bill.minimumDueMinor,
            dueDate = bill.dueDateMillis?.let { Instant.ofEpochMilli(it).atZone(parserZone).toLocalDate() },
            receivedAt = Instant.ofEpochMilli(sms.message.receivedAtMillis),
            smsId = sms.providerId,
        )
        batch.cardBills += cardBill.copy(id = cardBills.upsert(cardBill))
        batch.stored(sms, ReadOutcome.CARD_BILL)
    }

    private suspend fun storeReviewItem(sms: InboxSms, hint: String?, batch: Batch) {
        val item = ReviewItem(
            smsId = sms.providerId,
            sender = sms.message.sender,
            body = sms.message.body,
            receivedAt = Instant.ofEpochMilli(sms.message.receivedAtMillis),
            hint = hint,
        )
        batch.reviewItems += item.copy(id = reviews.add(item))
        batch.stored(sms, ReadOutcome.REVIEW)
    }

    /** The account for a payment or bill, made when it is new. Null when the SMS names neither a bank nor digits. */
    private suspend fun accountFor(bank: String?, type: AccountType, last4: String?, batch: Batch): Account? {
        if (bank == null && last4 == null) return null
        val found = accounts.findOrCreate(bank, type, last4)
        if (found.isNew) batch.newAccounts += found.account
        return found.account
    }

    /**
     * When the payment happened: the date and time the SMS or notification prints, else the time it arrived
     * ([receivedAtMillis]). Most bank SMS print only a date, which the parser reads as midnight; on the day the SMS
     * arrived its arrival time is the better guess.
     */
    private fun occurredAt(payment: ParsedPayment, receivedAtMillis: Long): Instant {
        val received = Instant.ofEpochMilli(receivedAtMillis)
        val printed = payment.occurredAtMillis?.let(Instant::ofEpochMilli) ?: return received
        val printedLocal = printed.atZone(parserZone)
        val dateOnly = printedLocal.toLocalTime() == LocalTime.MIDNIGHT
        return if (dateOnly && printedLocal.toLocalDate() == received.atZone(parserZone).toLocalDate()) received else printed
    }

    /** One message and what the parser made of it. */
    private class Parsed(val sms: InboxSms, val result: ParseResult)

    /** What one batch stored, gathered while it runs. */
    private class Batch(private val readAt: Instant, private val alreadyRead: Int) {
        val detected = ArrayList<Expense>()
        val credits = ArrayList<Expense>()
        val incomeAsks = ArrayList<Expense>()
        val takenOver = ArrayList<Expense>()
        val renamed = HashSet<Long>()
        val again = HashMap<Long, List<Long>>()
        val newAccounts = ArrayList<Account>()
        val cardBills = ArrayList<CardBill>()
        val reviewItems = ArrayList<ReviewItem>()
        val read = ArrayList<ReadSms>()
        private val firstRead = ArrayList<SmsTimes>()
        private var duplicates = 0
        private var skipped = 0

        fun stored(sms: InboxSms, outcome: ReadOutcome) {
            val receivedAt = Instant.ofEpochMilli(sms.message.receivedAtMillis)
            read += ReadSms(
                smsId = sms.providerId,
                receivedAt = receivedAt,
                sender = sms.message.sender,
                readAt = readAt,
                outcome = outcome,
            )
            firstRead += SmsTimes(receivedAt, sms.sentAt)
        }

        fun duplicate(sms: InboxSms) {
            duplicates++
            stored(sms, ReadOutcome.DUPLICATE)
        }

        fun skipped(sms: InboxSms) {
            skipped++
            stored(sms, ReadOutcome.SKIPPED)
        }

        fun result(): IngestResult = IngestResult(
            detected = detected.toList(),
            credits = credits.toList(),
            incomeAsks = incomeAsks.toList(),
            takenOver = takenOver.toList(),
            renamed = renamed.toSet(),
            again = again.toMap(),
            newAccounts = newAccounts.toList(),
            cardBills = cardBills.toList(),
            reviewItems = reviewItems.toList(),
            duplicates = duplicates,
            skipped = skipped,
            alreadyRead = alreadyRead,
            // Exactly the messages this call marks read: a message another reader marked meanwhile is not among them.
            firstRead = firstRead.toList(),
        )
    }

    /** Defaults of the pipeline. */
    companion object {
        /** The time zone `SmsParser()` reads printed dates in by default: India. */
        val PARSER_ZONE: ZoneId = ZoneId.of("Asia/Kolkata")

        /** How long after a post the same alert posted again with the same facts is that post, not a new one (spec.md b5). */
        val REPOST_WINDOW: Duration = Duration.ofMinutes(10)

        /**
         * How far apart an alert and another report may be of one payment, when nothing tells ([IngestResult.again]). An SMS
         * held up by the network, or an alert that waited for the phone to be online again, comes the same day.
         */
        val SEEN_WINDOW: Duration = Duration.ofHours(12)
    }
}

/** The key that names [InboxSms] among every message ever read (see [SmsKey]). */
private val InboxSms.key: SmsKey
    get() = SmsKey(providerId, Instant.ofEpochMilli(message.receivedAtMillis), message.sender)

/** The sum of two results, for a scan that ingests the inbox one page at a time. Lists keep their order. */
operator fun IngestResult.plus(other: IngestResult): IngestResult = IngestResult(
    detected = detected + other.detected,
    credits = credits + other.credits,
    incomeAsks = incomeAsks + other.incomeAsks,
    takenOver = takenOver + other.takenOver,
    renamed = renamed + other.renamed,
    newAccounts = newAccounts + other.newAccounts,
    cardBills = cardBills + other.cardBills,
    reviewItems = reviewItems + other.reviewItems,
    duplicates = duplicates + other.duplicates,
    skipped = skipped + other.skipped,
    alreadyRead = alreadyRead + other.alreadyRead,
    firstRead = firstRead + other.firstRead,
    plain = plain + other.plain,
    again = again + other.again,
)
