package com.expenses.parser

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Turns a notification of a listed app (an email app, a payment app or a bank app) into a [ParseResult] (1.0.0).
 * Pure Kotlin, no Android classes, no I/O, no logging of the text. Holds no mutable state, so one instance can be shared
 * between threads.
 *
 * **Plain or not.** An alert that is one of the known forms, word for word, is read by [PlainForms] alone and is the only one
 * that may settle, split or count something by itself ([ParsedPayment.plain]). Everything below reads the alerts nobody knows
 * for sure, and emails: what it takes for a payment is listed, and waits or is asked about. So its rules only decide
 * whether an alert is listed: a payment read as none is missed, and an advert, a failed, pending or someone else's payment
 * read as one costs a tap.
 *
 * It reads amounts, payees, accounts and cards, channels, dates and the skip reasons as [SmsParser] does, with these
 * differences:
 *
 * - **No sender gate.** [SmsParser]'s gate only knows SMS headers. An email instead is read only when a bank sent it: its
 *   title (the sender's name, or an address) names one ([Banks.fromEmailSender]); otherwise it is `Skipped(NOT_FINANCIAL)`.
 *   What its text names says nothing, and a payment app ([Banks.PAYMENT_APPS]) is not a bank here.
 * - **No biller rule.** "Payment successful" from a payment app is the payment itself, not a receipt of one.
 * - **The alert decides the skips.** The title and the paragraphs of the text up to the first that prints an amount
 *   (the whole text when none does) decide the skip reasons, the direction and the amount, so an email footer with
 *   "offers", "T&C" or "failed transactions" cannot turn a bank alert into something else. It also decides what a money
 *   in says it is ([ParsedPayment.moneyIn]), so a footer's loan offer or interest rates cannot change that either. The
 *   payee, account, card, reference and date are read from the whole notification.
 * - **Skipped as SMS are:** one-time codes, offers, failed or declined payments, requests and "pending", payments still
 *   to come, money moved between the person's own places, and balances. Also cashback or a reward won ("You won ₹25
 *   cashback"), as `REWARD_POINTS`. A card statement or due reminder is `Skipped(BALANCE_INFO)`: card bills are not
 *   read from notifications in 1.0.0.
 * - **Only the person's own finished payment is read:** an alert that says the payment did not happen in any words
 *   ("wasn't successful", "couldn't be completed", "didn't go through", [notDone]) is `FAILED`; an offer ("Get ₹500
 *   credited", "Pay ₹100 or more", [isOffer]) is `PROMOTION`; and what someone else paid ("Rahul Menon paid ₹900 for
 *   Dinner"), a recap of many payments ("You spent ₹24,310 across 42 payments", [isRecap]) or a payment still under way
 *   ("is being processed. We'll tell you when it's done", [withoutUnfinished]) is `NOT_FINANCIAL`. A question ("Has Rahul
 *   paid you?", [withoutAsked]), a reminder of the last time ([isReminder]) and what is due ([isDue]) are none.
 * - **"Failed", "pending" and "requested" count anywhere in the alert,** also in a line of their own below a payment that
 *   reads as done ("Status: Pending", "Payment is processing", "Reversed", "Cancelled by you"), unless the line clearly speaks of something else ([saidOfThePayment]): cashback, an
 *   earlier attempt, another payment with its own amount and name, a thing in a friend's note ("pending rent"), or what to do if a
 *   payment fails. So do they in a line the notification shows beside its text ([AppNotification.alsoShown], [notMade]), which is
 *   read for nothing else.
 * - **Direction:** money in for "paid you" ("Rahul Menon paid you ₹200.00"), "received" and "credited to your"; money
 *   out for "paid", "sent", "debited", "spent" and "payment of ... successful", besides every SMS word. Money that someone
 *   else received ([reached]) is money out; money sent to the person's own account ([toYou]) is money in.
 * - **No amount: `Unreadable`.** An amount in another currency is read. So is a notification whose
 *   content Android hid ("Sensitive notification content hidden"): it has no amount.
 * - **Bank:** the bank the text names, else a bank app's [AppNotification.bankHint]. A payment app named in the text
 *   ([Banks.PAYMENT_APPS]) is never the bank.
 * - **Channel:** UPI for a payment app's notification that prints no other way.
 * - **Confidence** is HIGH when the payee (a name or a UPI address), or a bank with the last digits, was read.
 * - **Time:** the printed date and time; a printed date alone that is the day it was posted, or no date, gives the post
 *   time. [ParsedPayment.occurredAtMillis] is always set.
 * - **Length:** the first [TITLE_LIMIT] characters of the title and [TEXT_LIMIT] of the text are read, cut at a space.
 *   An alert is far shorter; a long email or chat stays quick to read.
 *
 * @param zone time zone used to read dates printed in notifications.
 */
class NotificationParser(private val zone: ZoneId = ZoneId.of("Asia/Kolkata")) {

    fun parse(notification: AppNotification): ParseResult {
        PlainForms.read(notification)?.let { return ParseResult.Payment(it) }
        val shownTitle = Classifier.normalise(cut(notification.title, TITLE_LIMIT))
        // An email is read only when a bank sent it; nothing of any other email goes further. What its text names says nothing:
        // a shop's receipt ("paid using HDFC Bank Credit Card") and a friend's words name a bank too.
        val sender = if (notification.kind == AppKind.EMAIL) Banks.fromEmailSender(shownTitle) else null
        if (notification.kind == AppKind.EMAIL && sender == null) return ParseResult.Skipped(SkipReason.NOT_FINANCIAL)
        // A sender shown by its address ("alerts@axisbank.com") is no UPI address.
        val title = if (sender != null && '@' in shownTitle) sender else shownTitle
        val paragraphs = PARAGRAPH_BREAK.split(cut(notification.text, TEXT_LIMIT)).map(Classifier::normalise).filter { it.isNotEmpty() }
        if (title.isEmpty() && paragraphs.isEmpty()) return ParseResult.Skipped(SkipReason.NOT_FINANCIAL)
        val whole = (listOf(title) + paragraphs).filter { it.isNotEmpty() }.joinToString("\n")

        val namedBank = Banks.fromText(whole, Banks.PAYMENT_APPS) ?: sender
        if (HIDDEN.containsMatchIn(whole)) return ParseResult.Unreadable(HINT_HIDDEN)
        if (UPDATES.containsMatchIn(title)) return ParseResult.Skipped(SkipReason.NOT_FINANCIAL)

        val asIs = alertOf(title, paragraphs)
        val alert = withoutUnfinished(alertOf(withoutAsked(title), paragraphs.map(::withoutAsked).filter { it.isNotEmpty() }))
        val skipText = Classifier.withoutSafetyFooters(alert)
        val completed = Classifier.completedAction(skipText) ?: paymentDone(skipText)
        // "Failed", "pending" and "requested" count wherever they stand, but not in a line that speaks of something else.
        val said = saidOfThePayment(skipText)
        val early = Classifier.earlySkip(skipText, completed).takeIf { it == SkipReason.OTP } ?: Classifier.earlySkip(said.text, completed)
        if (early != null) return ParseResult.Skipped(early)
        val direction = direction(alert, notification.kind)
        if (notDone(said.text) || isUndone(said, skipText, whole, direction) || failedLater(paragraphs)) return ParseResult.Skipped(SkipReason.FAILED)
        notMade(notification.alsoShown, direction)?.let { return ParseResult.Skipped(it) }
        if (isOffer(skipText) || Classifier.isEmiOffer(Classifier.withoutSafetyFooters(asIs))) return ParseResult.Skipped(SkipReason.PROMOTION)
        if (isRecap(skipText)) return ParseResult.Skipped(SkipReason.NOT_FINANCIAL)
        if (notification.kind == AppKind.PAYMENT_APP && isSomeoneElsesPayment(skipText)) return ParseResult.Skipped(SkipReason.NOT_FINANCIAL)
        // "₹500 debited towards your pending bill" is paid: beside "debited" the word counts in the other lines only.
        if (PENDING.containsMatchIn(if (completed?.strong == true) said.besides else said.text)) return ParseResult.Skipped(SkipReason.REQUEST)
        if (Classifier.isSelfTransfer(said.upToIt) || TO_UPI_LITE.containsMatchIn(said.upToIt) || isOwnTransfer(skipText)) return ParseResult.Skipped(SkipReason.SELF_TRANSFER)
        val bank = namedBank ?: notification.bankHint
        if (CardBills.read(alert, bank, zone) != null) return ParseResult.Skipped(SkipReason.BALANCE_INFO)
        if (Classifier.isUpcoming(skipText, completed) || isDue(skipText)) return ParseResult.Skipped(SkipReason.UPCOMING)

        val read = when {
            direction == null ->
                ParseResult.Skipped(if (Classifier.mentionsBalance(alert)) SkipReason.BALANCE_INFO else SkipReason.NOT_FINANCIAL)
            else -> {
                val amount = Amounts.payment(alert, Amounts.all(alert))
                when {
                    // The only amounts were in a question ("Need ₹5,00,000? Get it credited"): there is nothing to look at.
                    amount == null && Amounts.spans(asIs).any() -> ParseResult.Skipped(SkipReason.NOT_FINANCIAL)
                    amount == null -> ParseResult.Unreadable(HINT_AMOUNT)
                    direction == Direction.DEBIT && isReminder(title, alert, amount, notification.postedAtMillis) ->
                        ParseResult.Skipped(SkipReason.NOT_FINANCIAL)
                    direction != Direction.DEBIT && isWon(alert, amount) -> ParseResult.Skipped(SkipReason.REWARD_POINTS)
                    POINTS_FOR.containsMatchIn(Sentences.before(alert, amount.start)) -> ParseResult.Skipped(SkipReason.REWARD_POINTS)
                    else -> ParseResult.Payment(payment(notification, whole, alert, direction, amount, bank))
                }
            }
        }
        // Points are not money (RealMoney), as for SMS: money in whose amount is labelled as points, unless a bank sent
        // it, or a notification that was not a payment and moves only points.
        val points = if (read is ParseResult.Payment) {
            read.payment.direction == Direction.CREDIT && !fromBank(notification) && RealMoney.amountIsPoints(alert)
        } else {
            RealMoney.onlyPointsMove(skipText)
        }
        return if (points) ParseResult.Skipped(SkipReason.REWARD_POINTS) else read
    }

    private fun payment(
        notification: AppNotification,
        whole: String,
        alert: String,
        direction: Direction,
        amount: Amount,
        bank: String?,
    ): ParsedPayment {
        val told = Sentences.without(whole) { words, _ -> WALLET_TIP.containsMatchIn(words) }
        val read = Instruments.read(told, bank, direction)
        // "Payment of ₹12,345 towards your HDFC Bank Credit Card XX4521 successful" (CRED, a bank app): the card is the
        // one paid, not the one paid with, and the account the money left is not printed. With no digits printed ("₹12,345
        // paid towards your HDFC credit card bill") it is a card's bill all the same, when the payment's own words say so.
        val paysBill = direction == Direction.DEBIT && isCardBillPayment(alert.substring(Sentences.around(alert, amount.start)))
        val paysCard = read.last4.takeIf {
            direction == Direction.DEBIT && read.type == InstrumentType.CREDIT_CARD && (paysBill || isCardBillPayment(alert))
        }
        val ofTheCardPaid = paysCard != null || (paysBill && read.last4 == null)
        val instrument = when {
            ofTheCardPaid -> Instrument(InstrumentType.UNKNOWN, null)
            // "We have received payment of INR 5,000 on your ICICI Bank Credit Card account": the card's bill, no money in an account.
            direction == Direction.CREDIT && PAYMENT_ON_CARD.containsMatchIn(alert) -> read.copy(type = InstrumentType.CREDIT_CARD)
            else -> read
        }
        val paidFrom = if (ofTheCardPaid) notification.bankHint else bank
        // A card bill paid is not paid by card: the card words of the text name the card paid.
        val channelRead = Channels.read(withoutPrompts(told).replace(REWARD_CARD, " "), instrument.type).let { if (ofTheCardPaid && it == Channel.CARD) Channel.UNKNOWN else it }
        val channel = if (channelRead == Channel.UNKNOWN && notification.kind == AppKind.PAYMENT_APP) Channel.UPI else channelRead
        val vpa = Parties.vpa(whole, direction)
        val counterparty = if (channel == Channel.ATM || ofTheCardPaid) null else counterparty(whole, alert, amount, direction, notification.kind)
        val payeeRead = counterparty != null || vpa != null || ofTheCardPaid
        val card = paysCard ?: Instruments.paidCard(whole, instrument, direction)
        return ParsedPayment(
            direction = direction,
            amountMinor = amount.minor,
            currency = amount.currency,
            counterparty = counterparty,
            vpa = vpa,
            bank = paidFrom,
            instrumentType = instrument.type,
            instrumentLast4 = instrument.last4,
            channel = channel,
            referenceId = Parties.reference(whole) ?: REFERENCE_IS.find(whole)?.groupValues?.get(1)?.takeIf { DIGITS4.containsMatchIn(it) },
            balanceMinor = Amounts.balance(Amounts.all(whole), amount.currency),
            occurredAtMillis = occurredAt(whole, notification.postedAtMillis),
            confidence = if (payeeRead || (paidFrom != null && instrument.last4 != null)) Confidence.HIGH else Confidence.LOW,
            paysCardLast4 = card,
            paysCardBill = card != null || paysBill,
            moneyIn = Classifier.moneyIn(alert, direction, channel),
        )
    }

    /** True when a line says that a credit card's bill was paid ([CARD_BILL_PAYMENT]); what stands before "credit card" is a bank or "your". */
    private fun isCardBillPayment(text: String): Boolean = CARD_BILL_PAYMENT.findAll(text).any { match ->
        val card = match.groupValues[1].trim()
        // "Swiggy HDFC Bank" names a shop before the bank: without its first word it still names the same one.
        card.isEmpty() || YOUR.containsMatchIn(card) || Banks.fromText(card).let { it != null && it != Banks.fromText(card.substringAfter(' ', "")) }
    }

    /** The first [limit] characters of [text], cut at the last space or line break so no word or amount is split. */
    private fun cut(text: String, limit: Int): String {
        if (text.length <= limit) return text
        val head = text.substring(0, limit)
        val lastSpace = head.indexOfLast { it.isWhitespace() }
        return if (lastSpace > 0) head.substring(0, lastSpace) else head
    }

    /**
     * The title and the paragraphs of the text up to and including the first one that prints an amount, or the title
     * and the whole text when no paragraph does.
     */
    private fun alertOf(title: String, paragraphs: List<String>): String {
        val first = paragraphs.indexOfFirst { Amounts.spans(it).any() }
        val kept = if (first < 0) paragraphs else paragraphs.subList(0, first + 1)
        return (listOf(title) + kept).filter { it.isNotEmpty() }.joinToString("\n")
    }

    /**
     * The direction from the earliest money word: the SMS words ([Classifier.sides]) and the notification words. On a
     * tie it is money in: "paid" of "Rahul Menon paid you" is also an SMS debit word. So is "you just got paid" ([GOT_PAID]).
     *
     * Three kinds of words say something else than the SMS rules read in them, so they are blanked first: money that reached
     * someone else ([reached]), "transferred to your account" and "transferred from Rahul" ([toYou], [fromSomeone]: money in) and
     * "paying" ([PAYING], under way). "Money transferred" alone does not say which way: it is money out when nothing else says.
     */
    private fun direction(alert: String, kind: AppKind): Direction? {
        val reached = reached(alert, kind)
        val toYou = (toYou(alert) + fromSomeone(alert)).sortedBy { it.at.first }
        val gotPaid = GOT_PAID.findAll(alert).map { it.range }.filter { isSaid(alert, it) }.toList()
        val text = blank(alert, reached.map { it.at } + toYou.map { it.at } + gotPaid + PAYING.findAll(alert).map { it.range })
        val sides = Classifier.sides(text)
        val moneyOut = listOfNotNull(
            sides.debit,
            Classifier.firstDone(MONEY_OUT, text)?.range?.first,
            paymentSuccessful(alert)?.range?.first,
            cardUsed(text)?.range?.first,
            reached.firstOrNull { it.isPayment }?.at?.first,
        ).minOrNull()
        val moneyIn = listOfNotNull(sides.credit, paidYou(text)?.range?.first, received(text), toYou.firstOrNull()?.at?.first, gotPaid.firstOrNull()?.first).minOrNull()
        return when {
            moneyOut == null && moneyIn == null -> Direction.DEBIT.takeIf { Classifier.firstDone(MONEY_TRANSFERRED, text) != null }
            moneyIn == null -> Direction.DEBIT
            moneyOut == null -> Direction.CREDIT
            moneyIn <= moneyOut -> Direction.CREDIT
            else -> Direction.DEBIT
        }
    }

    /** [text] with [parts] of it turned into spaces, so every other word stays where it is. */
    private fun blank(text: String, parts: List<IntRange>): String {
        if (parts.isEmpty()) return text
        val left = StringBuilder(text)
        for (part in parts) for (at in part) if (left[at] != '\n') left.setCharAt(at, ' ')
        return left.toString()
    }

    /**
     * The person's own money that reached someone else ([reached]): where the words stand, the name when it is printed, and
     * whether they are the payment itself.
     */
    private class Reached(val at: IntRange, val name: String?, val isPayment: Boolean)

    /**
     * Where [text] says that the other side got the person's money, which is no money in:
     * - "₹1,200 received by Rahul", "Rahul Menon has received ₹500 from you", "Refunded ₹450 to Rahul" or "received your payment" is
     *   the payer's own confirmation: money out, to that name. Not "received by you", "by UPI" or "by HDFC Bank", nor "received by
     *   Suresh Stores from Rahul", which a shop's owner is told.
     * - "₹20,000 credited to Suresh Kumar's bank account", "credited to SURESH KUMAR" or "to their account" tells that an earlier
     *   payment arrived, and that one had its own alert: neither money in nor a payment. A payment app's "We have received your
     *   payment" is the same.
     */
    private fun reached(text: String, kind: AppKind): List<Reached> {
        val by = RECEIVED_BY.findAll(text).filter { match ->
            val rest = text.substring(match.range.last + 1, Sentences.end(text, match.range.last + 1)?.range?.first ?: text.length)
            (isSomeone(match.groupValues[1]) || UNNAMED.containsMatchIn(match.groupValues[1])) && !RECEIVED_FOR_YOU.containsMatchIn(rest)
        }.map { match -> Reached(match.range, match.groupValues[1].takeUnless(UNNAMED::containsMatchIn), isPayment = true) }
        val has = HAS_RECEIVED.findAll(text).mapNotNull { match ->
            val name = match.groupValues[1]
            when {
                UNNAMED.containsMatchIn(name) -> Reached(match.range, null, isPayment = true)
                isSomeone(name) -> Reached(match.range, name, isPayment = true)
                kind == AppKind.PAYMENT_APP && WE.matches(name) -> Reached(match.range, null, isPayment = false)
                else -> null
            }
        }
        val credited = CREDITED_TO_OTHER.findAll(text).filter { it.groupValues[1].isEmpty() || isSomeone(it.groupValues[1]) }
            .map { match -> Reached(match.range, match.groupValues[1].takeIf { it.isNotEmpty() }, isPayment = false) }
        val named = CREDITED_TO_NAME.findAll(text).filter { isPerson(it.groupValues[1]) }.map { Reached(it.range, it.groupValues[1], isPayment = false) }
        val refunded = REFUNDED_TO.findAll(text).filter { isPerson(it.groupValues[1]) }.map { Reached(it.range, it.groupValues[1], isPayment = true) }
        return (by + has + credited + named + refunded).sortedBy { it.at.first }.toList()
    }

    /** True for the name of a person or a shop: not "you", "we", a way to pay ("UPI", "bank transfer") or a bank. */
    private fun isSomeone(name: String): Boolean = !NO_ONE.containsMatchIn(name) && Banks.fromText(name) == null

    /** The same, and no account of the person's own ("Savings A/c"). */
    private fun isPerson(name: String): Boolean = isSomeone(name) && !OWN_ACCOUNT_NAME.containsMatchIn(name)

    /** Money sent to the person: where the words stand, and who sent it when they say so. */
    private class ToYou(val at: IntRange, val from: String?)

    /**
     * Where [text] says that money was sent to the person or to their account ("₹500 transferred to your bank account", "sent
     * to you", "₹5,000 transferred by SURESH KUMAR to your A/c XX4521"), which the SMS rules read as money out. Not to an account
     * of theirs with someone ("your Airtel account").
     */
    private fun toYou(text: String): List<ToYou> = TO_YOU.findAll(text)
        .filter { match ->
            val (from, account) = match.destructured
            Classifier.isDone(text, match.range.first) && (from.isEmpty() || isSomeone(from)) &&
                (OWN_WORDS.matches(account) || Banks.fromText(account) != null)
        }
        .map { match -> ToYou(match.range, match.groupValues[1].takeIf { it.isNotEmpty() }) }.toList()

    /** Where [text] says that money came from someone and not to whom: "₹1,200 transferred from Rahul". Not "from Savings to Rahul". */
    private fun fromSomeone(text: String): List<ToYou> = FROM_SOMEONE.findAll(text)
        .filter { match ->
            val rest = text.substring(match.range.last + 1, Sentences.end(text, match.range.last + 1)?.range?.first ?: text.length)
            Classifier.isDone(text, match.range.first) && isSomeone(match.groupValues[1]) && !OWN_ACCOUNT_NAME.containsMatchIn(match.groupValues[1]) &&
                !TO_ANYONE.containsMatchIn(rest)
        }
        .map { ToYou(it.range, it.groupValues[1]) }.toList()

    /**
     * True when the money moved between the person's own accounts: to their account from another one of theirs or their
     * wallet, or because they sent it there themselves ("You transferred ₹500 to your bank account").
     */
    private fun isOwnTransfer(text: String): Boolean {
        if (OWN_ACCOUNTS.containsMatchIn(text)) return true
        return toYou(text).any { sent ->
            val line = text.substring(Sentences.around(text, sent.at.first))
            FROM_YOURS.containsMatchIn(line) || YOU_SENT.containsMatchIn(line)
        }
    }

    /**
     * Where "received" is money in ([RECEIVED]). A biller's word ("Premium of ₹8,214 received", "Payment received for order
     * 123") makes it the person's own payment, but not in the note of money a friend sent ("₹450 received from Rahul Menon", then
     * "Note: food order"): what says who sent it, or that the person got it, counts more.
     */
    private fun received(text: String): Int? {
        val match = Classifier.firstDone(RECEIVED, text)?.takeIf { isSaid(text, it.range) } ?: return null
        val payer = RECEIVED_FROM.find(text)?.takeIf { isSomeone(it.groupValues[1]) }
        val fromSomeone = payer != null && !BILLER_WORDS.containsMatchIn(Sentences.before(text, payer.range.first))
        val told = YOU_RECEIVED.containsMatchIn(match.value) || fromSomeone
        return match.range.first.takeIf { told || !BILLER_WORDS.containsMatchIn(text) }
    }

    /**
     * A finished payment in the words of an app or an email ("Payment of ₹500 to Swiggy successful", "Rahul Menon paid
     * you", "has been used for a transaction of INR 180.00"), when no SMS word is tied to an amount. A finished payment
     * is not an offer because it mentions one.
     */
    private fun paymentDone(text: String): Classifier.Completed? =
        (paidYou(text) ?: GOT_PAID.findAll(text).firstOrNull { isSaid(text, it.range) } ?: paymentSuccessful(text) ?: Classifier.firstDone(USED_FOR, text) ?: cardUsed(text))
            ?.let { Classifier.Completed(it.range.first, "paid") }

    /** The first "paid you" that says so: not "when Rahul has paid you", nor "Rahul paid you?". */
    private fun paidYou(text: String): MatchResult? = PAID_YOU.findAll(text).firstOrNull { isSaid(text, it.range) }

    /**
     * The first "Payment of ₹500 to Swiggy successful", or null. Not when its sentence only speaks of one: "once your payment
     * is successful", "Get your recharge done", or asks: "Was your payment successful?".
     */
    private fun paymentSuccessful(text: String): MatchResult? = PAYMENT_SUCCESSFUL.findAll(text).firstOrNull { isSaid(text, it.range) }

    /** A bank's email of a card payment or a transfer in words of its own ([CARD_USED]) that says so, or null. */
    private fun cardUsed(text: String): MatchResult? = CARD_USED.findAll(text).firstOrNull { isSaid(text, it.range) }

    /** True when the sentence says that what stands [at] happened, and does not only speak of it or ask. */
    private fun isSaid(text: String, at: IntRange): Boolean =
        Classifier.isDone(text, at.first) && !SPEAKS_OF_ONE.containsMatchIn(Sentences.before(text, at.first)) &&
            !asks(text.substring(Sentences.around(text, at.first)), Sentences.end(text, at.last + 1)?.value)

    /**
     * [text] without its sentences that ask about a payment ([asks]) and without what is to come of a friend's ("We will tell you
     * when Rahul has paid you ₹1,200"): none of them says that money moved.
     */
    private fun withoutAsked(text: String): String =
        Sentences.without(text) { words, end -> HAS_PAID_YOU.containsMatchIn(words) || asks(words, end) }.replace(WOULD_HAVE_PAID_YOU, "").trim()

    /**
     * True for a sentence that asks whether money moved, or offers something for it: "Has Rahul paid you ₹1,200 yet?", "Salary
     * credited?", "₹12,000 spent at CROMA?". Not for a payment that ends in a question mark of its own: a question about
     * something else ("Not you?", "Say thanks?"), a note or a name ("paid you ₹500 for pizza?", "₹500 paid to What's Cooking?"),
     * or one that prints an account's digits or a date.
     */
    private fun asks(words: String, end: String?): Boolean = when {
        end != "?" -> false
        STARTS_ASKING.containsMatchIn(words) -> true
        SIDE_QUESTION.containsMatchIn(words) || PAID_THEN_MORE.containsMatchIn(words) || ACCOUNT_DIGITS.containsMatchIn(words) -> false
        else -> Dates.first(words) == null
    }

    /**
     * What an alert says of its payment.
     *
     * @param text the alert without the sentences that speak of something else.
     * @param besides [text] without the sentence of the amount.
     * @param upToIt the alert up to the end of the amount's sentence when that is a finished payment, else all of it.
     */
    private class Said(val text: String, val besides: String, val upToIt: String)

    /**
     * What the alert [text] says of its payment. "Failed" or "pending" counts wherever it stands, in any words ("Failed - tap to
     * retry", "Bank server is down. Payment failed", "Declined by your bank"). Only when a sentence tells of a finished payment
     * with its amount and other side are the other ones left out that clearly speak of something else ([isAnotherMatter]).
     */
    private fun saidOfThePayment(text: String): Said {
        val amount = Amounts.payment(text, Amounts.all(text)) ?: return Said(text, text, text)
        val at = Sentences.around(text, amount.start)
        val sentence = text.substring(at)
        val besides = { all: String -> Sentences.without(all) { words, _ -> words == sentence } }
        if ((Classifier.completedAction(sentence) ?: paymentDone(sentence)) == null || !namesOtherSide(sentence)) return Said(text, besides(text), text)
        val said = Sentences.without(text) { words, _ -> words != sentence && isAnotherMatter(words, amount) }
        return Said(said, besides(said), text.substring(0, at.last + 1))
    }

    /**
     * True when a sentence beside a payment of [amount] clearly speaks of something else: cashback that is pending, a friend's
     * request, a mandate, an earlier attempt, failed payments in general, a payment of another amount to someone, or a note someone
     * wrote ("Note: rent balance, rest pending"). Not "the payment failed, no cashback".
     */
    private fun isAnotherMatter(words: String, amount: Amount): Boolean {
        if (OTHER_MATTER.containsMatchIn(words) || NOTE.containsMatchIn(words)) return true
        if (REWARD.containsMatchIn(words)) return !PAYMENT_FAILED.containsMatchIn(words)
        val amounts = Amounts.all(words)
        return amounts.isNotEmpty() && amounts.none { it.minor == amount.minor && it.currency == amount.currency } && namesOtherSide(words)
    }

    /**
     * True when a paragraph after the one with the amount opens with the payment's end: "Unfortunately the transaction failed",
     * "Status: Declined". An email's footer that speaks of failed payments ("In case of failed transactions") does not.
     */
    private fun failedLater(paragraphs: List<String>): Boolean {
        val alert = paragraphs.indexOfFirst { Amounts.spans(it).any() }
        return alert >= 0 && paragraphs.drop(alert + 1).any { FAILED_LATER.containsMatchIn(it) }
    }

    /**
     * What the lines an alert shows beside its text ([AppNotification.alsoShown]) say against its payment: that it failed, was
     * taken back or waits. Null when they say nothing of it, or speak of something else ([OTHER_MATTER]).
     */
    private fun notMade(alsoShown: String, direction: Direction?): SkipReason? {
        val lines = alsoShown.lines().map(Classifier::normalise).filter { it.isNotEmpty() }
        val said = Sentences.without(lines.joinToString("\n")) { words, _ -> OTHER_MATTER.containsMatchIn(words) || REWARD.containsMatchIn(words) }
        val early = Classifier.earlySkip(said, null)
        return when {
            early == SkipReason.FAILED || notDone(said) || isTakenBack(said, direction) || STATUS_FAILED.containsMatchIn(said) -> SkipReason.FAILED
            lines.any(FAILED_LATER::containsMatchIn) -> SkipReason.FAILED
            early == SkipReason.REQUEST || PENDING.containsMatchIn(said) -> SkipReason.REQUEST
            else -> null
        }
    }

    /**
     * True when the alert says that the payment did not happen ([NOT_DONE]). Left out are words that ask or advise ("If you
     * haven't made this payment, call", "Didn't make this payment?", "Never pay anyone to receive money") and those about the
     * person's profile ("Your KYC is not completed"): none of them says anything of the payment.
     */
    private fun notDone(text: String): Boolean = NOT_DONE.findAll(text).any { match ->
        val end = Sentences.end(text, match.range.last + 1)
        val said = Sentences.before(text, match.range.first) + match.value
        end?.value != "?" && !ADVICE.containsMatchIn(said) && !TIP.containsMatchIn(said)
    }

    /**
     * True when a line beside the payment says that it was taken back ([isTakenBack]), or, anywhere in the [whole] notification, that its
     * status is so ("Transaction Status: REVERSED"). Not when the amount's own sentence tells of money that came back ("₹320 refunded
     * by Blue Tokai").
     */
    private fun isUndone(said: Said, text: String, whole: String, direction: Direction?): Boolean {
        val amount = Amounts.payment(text, Amounts.all(text)) ?: return false
        if (CAME_BACK.containsMatchIn(text.substring(Sentences.around(text, amount.start)))) return false
        return STATUS_FAILED.containsMatchIn(whole) || isTakenBack(said.besides, direction)
    }

    /**
     * True when [text], what stands beside a payment, says that it was taken back: "Transaction reversed", "Money was returned to
     * Rahul", or a line that opens with the word, "Reversed", "Cancelled by you". "Refunded" and "Returned" alone undo a payment made,
     * not money in, which may be the refund itself. What would happen says nothing: "If it fails, the money is returned", "Money is
     * returned if the order is cancelled".
     */
    private fun isTakenBack(text: String, direction: Direction?): Boolean =
        (TAKEN_BACK.findAll(text) + OPENS_UNDONE.findAll(text) + if (direction == Direction.DEBIT) OPENS_REFUNDED.findAll(text) else emptySequence())
            .any { !ADVICE.containsMatchIn(Sentences.before(text, it.range.first)) && !ON_CONDITION.containsMatchIn(text.substring(it.range.last + 1)) }

    /**
     * [text] without the words that say when a payment would be finished, or that it is under way: "We'll tell you when it's
     * done", "was stopped before it completed", "is being processed". What is left says whether one was made.
     */
    private fun withoutUnfinished(text: String): String = text.replace(WOULD_BE_DONE, "").replace(UNDER_WAY, "")

    /**
     * True when the amount that would be read is a total over a time, not one payment: its sentence says so ([TOTAL]), or a
     * summary is announced before it ("Your November summary"). Such words beside a payment that says where the money went
     * or came from ("Paid ₹180 to Zepto", then "Check your December summary in the app") say nothing of it.
     */
    private fun isRecap(text: String): Boolean {
        val totals = TOTAL.findAll(text).map { it.range }.toList()
        val summary = SUMMARY.find(text)?.range
        val saidAt = (totals + listOfNotNull(summary)).minOfOrNull { it.first } ?: return false
        val amount = Amounts.payment(text, Amounts.all(text)) ?: return true
        val end = Sentences.end(text, amount.end)?.range?.first ?: text.length
        val start = amount.start - Sentences.before(text, amount.start).length
        if (totals.any { it.first < end && it.last >= start } || (summary != null && summary.first < amount.start)) return true
        return !namesOtherSide(text.substring(0, maxOf(end, saidAt)))
    }

    /** True when [text] says where the money went or came from: a name, a UPI ID, the digits of an account, or "paid you". */
    private fun namesOtherSide(text: String): Boolean =
        OTHER_SIDE.findAll(text).any { it.groupValues[1].isEmpty() || Banks.fromText(it.groupValues[1]) == null } || PAID_YOU.containsMatchIn(text)

    /**
     * True when every amount printed is one the person would get or would have to pay: "Get ₹5,00,000 credited to your account
     * in 10 minutes", "Pay ₹500 and get ₹50 credited". A payment that ends with an offer has its own amount first.
     */
    private fun isOffer(text: String): Boolean {
        val offered = OFFERED.findAll(text).map { it.range }.toList()
        if (offered.isEmpty()) return false
        return Amounts.spans(text).all { amount -> offered.any { amount.first in it } }
    }

    /**
     * True when a line says that someone other than the person paid ("Rahul Menon paid ₹900 for Dinner", "₹500 paid by Rahul
     * Menon", a group's news; "I paid ₹500 to the driver", a friend's words; "Your mother paid ₹900 to Big Bazaar"). The line starts with a name in capitals, or "I" or
     * "We", with no word of what was paid ("Electricity Bill paid ₹1,200", "Netflix paid ₹199"), and does not say it was the
     * person's own account ("from HDFC Bank"), nor that the money came to them. A line after the payment itself says nothing
     * of it. What someone marked as paid in a group moved no money at all.
     */
    private fun isSomeoneElsesPayment(text: String): Boolean {
        if (MARKED_AS_PAID.containsMatchIn(text) || RELATIVE_PAID.containsMatchIn(text)) return true
        val amount = Amounts.payment(text, Amounts.all(text))
        val toYou = toYou(text)
        val ownAccount = { rest: String ->
            OWN_ACCOUNT.findAll(rest).any { it.groupValues[1].isEmpty() || Banks.fromText(it.groupValues[1], Banks.PAYMENT_APPS) != null }
        }
        return OTHER_PAID.findAll(text).any { match ->
            val name = match.groupValues[1]
            val rest = text.substring(match.range.last + 1).substringBefore('\n')
            match.range.first <= (amount?.start ?: Int.MAX_VALUE) && !NOT_A_PERSON.containsMatchIn(name) && Banks.fromText(name) == null &&
                !ownAccount(rest) && toYou.none { it.at.first in match.range }
        } || PAID_BY.findAll(text).any { match ->
            val rest = text.substring(match.range.last + 1).substringBefore('\n')
            match.range.first == amount?.start && isSomeone(match.groupValues[1]) && !NOT_A_PERSON.containsMatchIn(match.groupValues[1]) &&
                !ownAccount(rest) && toYou(match.value + rest).isEmpty()
        }
    }

    /**
     * True when the amount that would be read is one still to pay ("₹1,240 due 28 Dec"), and its sentence says nothing finished of it, or
     * says that it will be taken ("₹436 will be auto debited").
     */
    private fun isDue(text: String): Boolean {
        val amount = Amounts.payment(text, Amounts.all(text)) ?: return false
        if (WILL_BE_TAKEN.containsMatchIn(text.substring(Sentences.around(text, amount.start)))) return true
        if (!DUE_AFTER.containsMatchIn(text.substring(amount.end))) return false
        return Classifier.firstDone(FINISHED, text.substring(Sentences.around(text, amount.start))) == null
    }

    /**
     * True when the title or a line before the payment asks to pay ("Pay your Airtel bill again", "Time to pay rent", "Pay ₹24,000 to
     * Suresh again?") and the payment's own sentence prints a day more than [REMINDER_DAYS] days before the alert came: it tells of the last time.
     */
    private fun isReminder(title: String, alert: String, amount: Amount, postedAtMillis: Long): Boolean {
        val at = Sentences.around(alert, amount.start)
        if (!ASKS_TO_PAY.containsMatchIn(title) && !ASKS_TO_PAY.containsMatchIn(alert.substring(0, at.first))) return false
        val posted = Instant.ofEpochMilli(postedAtMillis).atZone(zone).toLocalDate()
        val sentence = alert.substring(at)
        val paidOn = Dates.first(sentence)?.dateTime?.toLocalDate() ?: dayAndMonth(sentence, posted) ?: return false
        return ChronoUnit.DAYS.between(paidOn, posted) > REMINDER_DAYS
    }

    /** "On 20 Nov", "on Nov 20" with no year, which [Dates] does not read: the last one up to [posted]. */
    private fun dayAndMonth(text: String, posted: LocalDate): LocalDate? {
        val match = DAY_MONTH.find(text) ?: return null
        val (dayFirst, monthAfter, monthFirst, dayAfter) = match.destructured
        val month = MONTHS.indexOf((monthAfter + monthFirst).take(MONTH_LETTERS).lowercase()) + 1
        val date = runCatching { LocalDate.of(posted.year, month, (dayFirst + dayAfter).toInt()) }.getOrNull() ?: return null
        return if (date.isAfter(posted)) date.minusYears(1) else date
    }

    /** Cashback or a reward won: the amount itself is the cashback ("You won ₹25 cashback", "Cashback of ₹25 credited"). */
    private fun isWon(text: String, amount: Amount): Boolean =
        WON_BEFORE.containsMatchIn(text.substring(maxOf(0, amount.start - WON_REACH), amount.start)) ||
            WON_AFTER.containsMatchIn(text.substring(amount.end, minOf(text.length, amount.end + WON_REACH)))

    /**
     * The payee: who "paid you" or got the money, the name after a UPI address ("to VPA rahul@okaxis RAHUL MENON on"), ICICI's
     * "Info: SWIGGY" ([infoName]), then the SMS rules. A month name ("on Nov 16") is not one.
     *
     * The SMS rules are for one short message, where "to" stands before a name. An email or an alert has prose around the
     * payment ("This is to inform you that", "Tap to convert to EMI", "To check your limit, log in"), so they look at the
     * sentence of the amount first, then the alert, then the rest, each without such words ([withoutPrompts], [NOT_A_PAYEE]): no name
     * rather than a piece of a sentence.
     */
    private fun counterparty(whole: String, alert: String, amount: Amount, direction: Direction, kind: AppKind): String? {
        val said = if (direction == Direction.CREDIT) payer(alert) ?: payer(whole) else reached(alert, kind).firstNotNullOfOrNull { it.name }
        val sentence = alert.substring(Sentences.around(alert, amount.start))
        val name = said?.let(Parties::clean)
            ?: VPA_NAME.find(whole)?.groupValues?.get(1)?.let(Parties::clean)
            ?: LABELLED_NAME.find(whole)?.groupValues?.get(1)?.let(Parties::clean)
            ?: infoName(whole, direction)
            ?: Parties.counterparty(withoutPrompts(sentence), direction, NOT_A_PAYEE, wide = false)?.takeIf { Banks.fromText(it) == null }
            ?: Parties.counterparty(withoutBanks(withoutPrompts(alert), direction), direction, NOT_A_PAYEE)
            ?: Parties.counterparty(withoutPrompts(whole), direction, NOT_A_PAYEE)
        return name?.replace(NAME_TAIL, "")?.let(Parties::clean)?.takeUnless { MONTH.matches(it) }
    }

    /** [text] of money in without "from Axis Bank" ("Credit notification from Axis Bank"): the bank that writes, not who paid. */
    private fun withoutBanks(text: String, direction: Direction): String =
        if (direction == Direction.DEBIT) text else text.replace(FROM_WORDS) { if (Banks.fromText(it.groupValues[1]) != null) " " else it.value }

    /** Who "paid you ₹200" or "transferred ₹500 to your account", at the start of a line that says so, or after "by" and "from". */
    private fun payer(text: String): String? =
        (toYou(text) + fromSomeone(text)).firstNotNullOfOrNull { it.from }
            ?: GOT_PAID.findAll(text).firstNotNullOfOrNull { match -> (match.groupValues[1] + match.groupValues[2]).takeIf { it.isNotEmpty() && isSomeone(it) } }
            ?: SENT_UNDER_NAME.find(text)?.groupValues?.get(1)?.takeIf(::isSomeone)
            ?: (PAYER.findAll(text) + PAYER_TO_YOU.findAll(text).filter { toYou(it.value).isNotEmpty() })
            .firstOrNull { isSaid(text, it.groups[1]!!.range.last + 1..it.range.last) && Amounts.spans(it.groupValues[1]).none() && !HAS_PAID_YOU.containsMatchIn(it.value.trimStart()) }
            ?.groupValues?.get(1)

    /**
     * [text] without what tells the person to do something ("Tap to view details", "To check your limit, log in to NetBanking")
     * and without an email's opening words ("This is to inform you that"). "To beneficiary SURESH KUMAR a/c XX8812" is to the
     * name alone. The name of a bank's narration ends at its full
     * stop ("UPI/P2M/635512341234/DECATHLON. If this was not you").
     */
    private fun withoutPrompts(text: String): String {
        val named = text.replace(OPENING, " ").replace("IMPS/P2A/", "IMPS/")
            .replace(NAMED_ACCOUNT) { match -> if (isSomeone(match.groupValues[1])) "to ${match.groupValues[1]}" else match.value }
            .replace(FROM_OWN) { match -> if (OWN_ACCOUNT_NAME.containsMatchIn(match.groupValues[1]) || Banks.fromText(match.groupValues[1]) != null) "to " else match.value }
        val kept = Sentences.without(named) { words, _ -> PROMPT.containsMatchIn(words) && Amounts.spans(words).none() }
        val narration = NARRATION.find(kept) ?: return kept
        val stop = Sentences.end(kept, narration.range.last + 1)?.takeIf { it.value == "." } ?: return kept
        return kept.replaceRange(stop.range, "\n")
    }

    /**
     * The name an "Info:" line gives. For a payment it is the payee ("Info: SWIGGY"). For money in it is often what the
     * money is for ("by NEFT from ACME TECHNOLOGIES. Info: SALARY NOV 2026"), so a payer printed
     * before it wins, unless that is a bank's name ("Alert from ICICI Bank"), and an Info that says salary is never a
     * name: a payer named after the month would be another payer every month.
     */
    private fun infoName(text: String, direction: Direction): String? {
        val info = INFO.find(text) ?: return null
        val words = info.groupValues[1]
        if (direction != Direction.CREDIT) return Parties.clean(words)
        return Parties.counterparty(text.substring(0, info.range.first), direction)?.takeUnless { Banks.fromText(it) != null }
            ?: words.takeUnless(Classifier::saysSalary)?.let(Parties::clean)
    }

    /**
     * The SMS rule of the app (`SmsIngestPipeline.occurredAt`), with the post time in place of the SMS time. A date that says
     * when something else was or will be ("Mandate created on 1 Nov 2026", "valid till", "due on") is not the payment's.
     */
    private fun occurredAt(text: String, postedAtMillis: Long): Long {
        val printed = Dates.all(text).firstOrNull { !OTHER_DATE.containsMatchIn(Sentences.before(text, it.start)) }?.dateTime ?: return postedAtMillis
        val dateOnly = printed.toLocalTime() == LocalTime.MIDNIGHT
        val postedDay = Instant.ofEpochMilli(postedAtMillis).atZone(zone).toLocalDate()
        return if (dateOnly && printed.toLocalDate() == postedDay) postedAtMillis else Dates.toMillis(printed, zone)
    }

    /** An email that is read at all is a bank's. */
    private fun fromBank(notification: AppNotification): Boolean = notification.kind != AppKind.PAYMENT_APP

    companion object {
        /** Characters of the title read: an app's title or an email's sender and subject. */
        const val TITLE_LIMIT = 300

        /** Characters of the text read: an alert, or the start of an email. */
        const val TEXT_LIMIT = 3_000

        private fun rx(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

        /** A blank line: two line breaks with only spaces between them, or a paragraph separator. */
        private val PARAGRAPH_BREAK = Regex("(?:\\r\\n|[\\r\\n\\u0085\\u2028])[\\t\\u000B\\f\\p{Zs}]*(?:\\r\\n|[\\r\\n\\u0085\\u2028])|\\u2029")

        /** What Android 15 and later show a listener in place of content it hides. */
        private val HIDDEN = rx("\\bnotification\\s+content\\s+hidden\\b")
        private const val HINT_HIDDEN = "hidden"
        private const val HINT_AMOUNT = "amount"

        /**
         * "Payment pending" and the like: not paid yet, as a request is ("Payment is processing", "On hold", "Your bank is yet to
         * confirm", "Awaiting confirmation from Rahul's bank", "Refund initiated", "₹1,200 request sent to Rahul"). Not a shop ("paid to Pending Books") nor a fee ("₹5 processing fee").
         */
        private val PENDING = rx(
            "(?<!\\b(?:to|at)\\s)\\b(?:pending|on\\s+hold|in\\s+progress)\\b" +
                "|(?:\\b(?:is|are|still|payment|transaction|txn|transfer)\\s+|(?:^|\\n)\\W*)processing\\b(?!\\s+(?:fees?|charges?)\\b)" +
                "|\\byet\\s+to\\s+(?:be\\s+)?(?:confirm|complete|process|approve|credit|receive|reach)" +
                "|\\b(?:awaiting|waiting\\s+(?:for|on))\\b[^\\n.!?]{0,40}?\\b(?:confirm\\w*|approv\\w*|banks?|settle\\w*|clear\\w*|credit\\w*|response|status)\\b" +
                "|\\bawaited\\b|\\bchecking\\s+(?:the\\s+|its\\s+)?(?:payment\\s+|transaction\\s+)?status\\b|\\bunder\\s+clearing\\b|\\brefund\\b[^\\n.!?]{0,40}?\\binitiated\\b" +
                "|\\brequest\\s+(?:(?:has\\s+been|was|is)\\s+)?sent\\b",
        )

        /** What stands after "failed" or "pending" when they are said of the payment and not of some other thing ("pending rent"). */
        private const val OF_THE_PAYMENT =
            "(?:payments?|transactions?|txns?|transfers?|upi|imps|neft|status|banks?|server|network|technical|approv\\w*|confirm\\w*|verif\\w*|review" +
                "|clearance|settle\\w*|processing|credit\\w*|debit\\w*|money|amount|refund\\w*|request\\w*|action|attempts?|insufficient|wrong|incorrect|invalid" +
                "|reversed|returned|with|at|by|from|for|due|to|as|because|since|and|or|but|in|on|of|until|till|now|still|yet|you\\w*|we|our|the|this|it" +
                "|is|was|has|please|pls|kindly|tap|click|retry|try|again|after|before|no|not|if|when|while|so)"

        /** An amount as printed, sign or code first ("Rs 200", "$12.50") or a foreign code after ("12.50 USD"). */
        private val AMOUNT = "(?:(?<![A-Za-z])${MoneySigns.TOKEN}\\.?\\s?:?\\s?\\d[\\d,]{0,15}(?:\\.\\d{1,3})?" +
            "|\\d[\\d,]{0,15}(?:\\.\\d{1,3})?\\s?${MoneySigns.CODE})"

        /**
         * Money in: "Rahul Menon paid you", "Priya Nair sent you ₹50", "sent you money". "Sent you" and "transferred you"
         * count only with the money right after them, so "sent you a reminder" or "sent you a message" is not money in
         * nor a finished payment. On one line: "Rent paid" above "You paid ₹12,000" is no money in.
         */
        private val PAYMENT_TO_YOU = "(?:\\bpaid[ \\t]+you\\b|\\b(?:sent|transferred)[ \\t]+you\\s+(?:$AMOUNT|money\\b))"
        private val PAID_YOU = rx(PAYMENT_TO_YOU)

        /** Any character inside one sentence, "card no. XX7788" included. */
        private const val WITHIN = "(?:[^.!?\\n]|\\.(?=\\S)|(?<=\\bno)\\.)"

        /** "Has Rahul paid you", at the start of a sentence: a question also without its mark. */
        private val HAS_PAID_YOU = rx("^\\W*(?:has|have|did)(?:n['’]?t)?\\b[^\\n]*?$PAYMENT_TO_YOU")

        /** "When Rahul has paid you ₹1,200", up to the end of the sentence. */
        private val WOULD_HAVE_PAID_YOU =
            rx(" ?\\b(?:when|once|if|until|till|unless|whether|after|before|as\\s+soon\\s+as)\\b$WITHIN{0,60}?$PAYMENT_TO_YOU$WITHIN*")

        /** How a question starts. */
        private val STARTS_ASKING = rx(
            "^\\W*(?:has|have|did|do|does|was|were|is|are|can|could|will|would|how|why|where|when|what|which|who|still|want|need|ready|looking" +
                "|(?:has|have|did|do|does|was|were|is|are)n['’]?t)\\b",
        )

        /** A question after a payment that is about something else: "Not you?", "Didn't make this?", "Need help?", "Say thanks?". */
        private val SIDE_QUESTION = rx(
            "\\b(?:not|(?:did|was|is|has|have)n['’]?t)\\s+(?:you|u|me|done|made|make|do|by|initiated|authori[sz]ed?|recogni[sz]ed?|this|yours?)\\b" +
                "|\\b(?:was|is)\\s+(?:this|it|that)\\b|\\b(?:help|issues?|quer(?:y|ies)|problems?|questions?|disputed?|fraud|suspicious|unauthori[sz]ed)\\s*$" +
                "|\\b(?:thank|say|send|view|see|split|remind|rate|tell|want|like)\\s+(?:\\S+\\s*){1,5}$",
        )

        /** The digits of an account or card ("XX4521", "ending 4521"): a bank's alert, not a question. */
        private val ACCOUNT_DIGITS = rx("(?:[x*•]\\s?|\\bending\\s(?:in\\s|with\\s)?)\\d{3,}")

        /**
         * A payment told as done, and more words before the question mark: a note, a name or an offer ("Rahul Menon paid you ₹500
         * for pizza?", "₹500 paid to What's Cooking?", "₹500 paid to Swiggy – earn ₹50 back?").
         */
        private val PAID_THEN_MORE = rx("$PAYMENT_TO_YOU(?:\\s*$AMOUNT)?\\s+(?:for|via|from|[-–—|:])\\s*\\S|$AMOUNT\\s+(?:paid|sent)\\s+to\\s+(?!you\\b)\\S")

        /** What a sentence beside a finished payment is about when it is not that payment, whatever failed or is pending there. */
        private val OTHER_MATTER = rx(
            "\\brequest(?:s|ed|ing)?\\b|\\b(?:e-?)?mandates?\\b|\\bauto-?\\s?pay\\b|\\bkyc\\b|\\bdues\\b|\\bpending\\s+bills?\\b|\\bbills?\\s+(?:is|are)\\s+pending\\b" +
                "|\\b(?:earlier|previous(?:ly)?|another|other|older|last|first|yesterday)\\b|\\b\\d+\\s+(?:pending|failed)\\b" +
                // Of many payments, not of this one: "Failed payments are refunded in 3 days".
                "|\\b(?:pending|failed|declined|unsuccessful|rejected|cancell?ed)\\s+(?:payments|transactions|txns|transfers)\\b" +
                // "Pending rent", "failed movie plan": a note about a thing. "Pending with your bank" and "failed due to" are the payment.
                "|\\b(?:pending|failed)\\s+(?!$OF_THE_PAYMENT\\b)\\p{L}",
        )

        /** What someone wrote beside a payment, up to a word of the payment itself: "Note: rent balance, rest pending". */
        private val NOTE = rx(
            "^\\W*(?:note|message|remarks?|comment)\\s?[:-](?!.*\\b(?:payment|transaction|txn|transfer|upi|bank|money|amount|refund(?:ed)?|reversed)\\b)" +
                "(?!\\W*(?:failed|pending|declined|cancell?ed)\\W*$)",
        )

        /** The payment was taken back ([isTakenBack]). */
        private val TAKEN_BACK = rx(
            "(?:\\b(?:payment|transaction|txn|transfer|credit|debit|amount|money|funds?|it)|$AMOUNT)\\s+(?:(?:(?:has|have)\\s+been|was|were|is|got)\\s+)?" +
                "(?:reversed|returned|refunded|cancell?ed|sent\\s+back)\\b" +
                "|\\b(?:reversed|returned|refunded)\\s+(?:it|(?:the|your)\\s+(?:payment|transaction|amount|money|funds?))\\b|\\bdebited\\s+back\\b",
        )

        /** Where a line starts, and small words before the one that tells ("Now cancelled", "It was reversed"). */
        private const val LINE_OPENS = "(?:^|\\n)[^\\p{L}\\p{N}\\n]*(?:(?:now|then|later|since|it|this|was|is|has|been)\\s+){0,3}"

        /** Not before the name of a thing: "Returned items are refunded in 5 days". */
        private const val NO_THING_AFTER = "(?!\\s+(?!(?:to|by|on|in|at|from|back|due|as|because|since|and|but|successfully|unpaid|now|if|when|unless|once)\\b)\\p{L})"

        /** A line beside the payment that opens with its end: "Reversed", "Cancelled by you". */
        private val OPENS_UNDONE = rx("$LINE_OPENS(?:reversed|cancell?ed|reverted|withdrawn|expired|sent\\s+back)\\b$NO_THING_AFTER")

        /** The same of a payment made, and only of one: "Refunded to your account", "Refund processed". */
        private val OPENS_REFUNDED = rx("$LINE_OPENS(?:refunded|returned|refund\\s+(?:initiated|processed|issued|credited|completed?|successful|of\\s+$AMOUNT))\\b$NO_THING_AFTER")

        /** After "returned" or "refunded": only then ("if the order is cancelled"). */
        private val ON_CONDITION = rx("^(?:\\s+(?!and\\b|but\\b)\\p{L}+){0,4}?\\s+(?:if|when|in\\s+case|unless|once)\\b")

        /** "Transaction Status: REVERSED", also in the last line of an email's table. */
        private val STATUS_FAILED =
            rx("\\bstatus\\s?(?:[:=-]|is\\b|was\\b)\\s?(?:reversed|returned|refunded|cancell?ed|failed|failure|declined|rejected|unsuccessful)\\b")
        private val CAME_BACK = rx("\\b(?:refund(?:ed|s)?|reversed|reversal|returned|cash\\s?back)\\b")

        /** A card that pays nothing: "You earned a scratch card". */
        private val REWARD_CARD = rx("\\b(?:scratch|gift|reward)\\s?cards?\\b")

        private val REWARD = rx("\\b(?:cash\\s?back|rewards?|scratch|points|coins?|vouchers?|coupons?|offers?)\\b")
        private val PAYMENT_FAILED = rx("\\b(?:payment|transaction|txn|transfer)\\s+(?:has\\s+|was\\s+|is\\s+)?(?:failed|declined|unsuccessful|pending|not)\\b")

        /** How a later paragraph opens when it tells that the payment did not happen ([failedLater]). */
        private val FAILED_LATER = rx(
            "^\\W*(?:(?:unfortunately|however|but|sorry|we\\s+regret\\s+that)\\b\\W*)*(?:status\\s*[:-]?\\s*|(?:(?:the|this|your|upi)\\s+){0,3}" +
                "(?:payment|transaction|txn|transfer|it)\\s+)?(?:(?:has|was|is|could|did)\\s+)?" +
                "(?:failed|declined|unsuccessful|rejected|(?:not|n['’]t)\\s+(?:been\\s+|be\\s+|go\\s+)?(?:successful|completed|processed|through))\\b(?!\\s+(?:transactions|payments)\\b)",
        )

        /** A notification that sums up the ones before it, as PhonePe's "3 new completed transaction updates": each had its own alert. */
        private val UPDATES = rx("^\\W*\\d+\\s+(?:new\\s+)?(?:\\p{L}+\\s+){0,2}(?:updates|messages|notifications|alerts)\\b")

        /** A name of up to four words, each after the first in capitals. */
        private const val WHO = "(\\p{L}[\\p{L}\\p{M}.'’&-]*(?:[ \\t](?-i:\\p{Lu})[\\p{L}\\p{M}.'’&-]*){0,3})"

        /** "₹1,200 received by Rahul", "Money received by RAHUL MENON" (group 1, [reached]). */
        private val RECEIVED_BY =
            rx("(?:$AMOUNT|\\b(?:money|payment|amount))\\s(?:(?:has\\sbeen|was|is)\\s)?(?:successfully\\s)?received\\s+by\\s+$WHO")

        /** "Refunded ₹450 to Meera Pillai" (group 1): the person gave the money back. */
        private val REFUNDED_TO = rx("\\brefunded\\s+$AMOUNT\\s+to\\s+(?=(?-i:\\p{Lu}))(?>$WHO)(?!\\s?[\\dx*•/])")

        /** After "received by" someone: the money came to the person's account or from another name, so it is not their payment. */
        private val RECEIVED_FOR_YOU = rx("\\b(?:in|into|to)\\s+your\\b|\\bto\\s+you\\b|\\bfrom\\s+(?!your?\\b)")

        /** "Rahul Menon has received ₹500 from you", "Swiggy received your payment" (group 1 the name, at the start of a sentence). */
        private val HAS_RECEIVED = rx(
            "(?<![^\\s.!?:][ \\t]?)\\b(\\p{L}[\\p{L}\\p{M}.'’&-]*(?:[ \\t][\\p{L}\\p{M}.'’&-]+){0,4}?)[ \\t]+(?:(?:has|have|just)\\s+){0,2}received\\s+" +
                "(?:your\\s+(?:$AMOUNT|payment\\b|money\\b|transfer\\b)|(?:(?:an?|the)\\s+)?(?:(?:payment|amount|money)\\s+(?:of\\s+)?)?$AMOUNT\\s+from\\s+you\\b)",
        )

        /**
         * "Credited to Suresh Kumar's bank account" (group 1), "credited to the beneficiary": it reached someone else. Or "credited
         * to your Loan account": an instalment paid, which had its own alert. "To their account" is theirs too.
         */
        private val CREDITED_TO_OTHER = rx(
            "\\bcredited\\s+(?:to|in|into)\\s+(?:(?:the\\s+|your\\s+)?(?:beneficiary|payee|loan\\s+(?:account|a/c))\\b|(?:their|his|her)\\b" +
                "|(\\p{L}[^\\n.,;:]{1,40}?)['’]s\\s+(?:\\p{L}+\\s+){0,2}(?:account|acct|a/c|wallet)\\b)",
        )

        /** "Credited to MEERA PILLAI" (group 1, a whole name in capitals and no account's digits after it: not "Account XX4521"). */
        private val CREDITED_TO_NAME = rx("\\bcredited\\s+to\\s+(?=(?-i:\\p{Lu}))(?>$WHO)(?!\\s?[\\dx*•/])(?!['’]s\\b)")

        /** Not the name of someone the money can reach: the person, the biller itself, or a way to pay. */
        private val NO_ONE = rx(
            "^(?:you|your|we|our|us|i|me|my|the|a|an|it|they|he|she|this|that|upi|neft|imps|rtgs|nach|ach|ecs|cash|cheque|check|card|debit|credit" +
                "|mastercard|master|visa|rupay|amex|maestro|diners|bank|net|mobile|internet|phone|transfer|wallet|qr|scan\\w*|google|gpay|phonepe|paytm|bhim|cred|amazon\\s+pay|email|sms|mistake|auto\\s?pay|payments?" +
                "|money|amount)\\b",
        )
        private val WE = rx("we")

        /** Someone the money reached who is not named: "the merchant", "your landlord". Not "your account". */
        private val UNNAMED = rx("^(?:(?:the|your)\\s+)?(?:merchant|seller|beneficiary|payee|recipient|receiver|shop|store)\\b|^your\\s+(?!.*\\b(?:account|a/c|acct|bank|wallet|card|upi)\\b)\\p{L}")

        /**
         * "₹500 transferred to your bank account", "sent ₹500 to your account", "paid to you", "transferred by SURESH KUMAR to your
         * A/c", "Payment of ₹500 has been made to your A/c". Group 1 is who sent it, group 2 what stands between "your" and "account": only [OWN_WORDS] or a bank make it the
         * person's own.
         */
        private val TO_YOU = rx(
            "(?:$AMOUNT\\s+(?:(?:has|have)\\s+been\\s+|was\\s+|is\\s+)?(?:successfully\\s+)?)?\\b(?:paid|sent|transferred|made)\\s+(?:back\\s+|successfully\\s+)?" +
                "(?:$AMOUNT\\s+)?(?:back\\s+)?(?:(?:from|by)\\s+$WHO\\s+)?(?:to|into|in)\\s+(?:you\\b|your\\s+((?:\\p{L}+\\s+){0,4})(?:account|acct|a/c)\\b)",
        )

        /** "₹1,200 transferred from Rahul" (group 1, [fromSomeone]). */
        private val FROM_SOMEONE = rx("$AMOUNT\\s+(?:(?:has|have)\\s+been\\s+|was\\s+|is\\s+)?(?:successfully\\s+)?(?:sent|transferred)\\s+from\\s+$WHO")
        private val OWN_ACCOUNT_NAME = rx("\\b(?:savings?|current|salary|account|acct|a/c|wallet|card|bank|balance|upi)\\b")
        private val TO_ANYONE = rx("\\bto\\b")
        private val OWN_WORDS = rx("\\s*(?:(?:own|bank|linked|savings?|salary|primary|current|registered|other)\\s*)*")

        /** The other end is the person's own too: "from your HDFC Bank account", "from Paytm wallet"; or they sent it themselves. */
        private val FROM_YOURS = rx("\\bfrom\\s+(?:your\\b|(?:\\p{L}+\\s+){0,2}wallet\\b)")
        private val YOU_SENT = rx("\\byou(?:['’]ve|\\s+have)?\\s+(?:successfully\\s+|just\\s+)?(?:paid|sent|transferred)\\b")

        /** Money between the person's own accounts in one phrase: "to your own account", "from wallet to bank account". */
        private val OWN_ACCOUNTS = rx(
            "\\b(?:transferred|transfer|sent|moved)\\b$WITHIN{0,80}?\\b(?:to\\s+your\\s+own\\s+(?:\\p{L}+\\s+){0,2}(?:account|a/c)" +
                "|between\\s+(?:your|own)\\s+(?:\\p{L}+\\s+){0,2}accounts|from\\s+(?:your\\s+)?(?:\\p{L}+\\s+){0,2}wallet\\s+to\\s+(?:your\\s+)?bank\\s+(?:account|a/c)" +
                "|from\\s+your\\s+$WITHIN{0,40}?\\bto\\s+your\\s+(?:(?:bank|linked|savings?|salary|primary|current|registered|other|hdfc|icici|sbi|axis|kotak|yes|idfc|first)\\s+){0,4}(?:account|a/c))\\b",
        )

        /** "₹1,000 paid to UPI Lite", "Autopay of ₹1,000 to your UPI Lite": the person's own money on the phone. */
        private val TO_UPI_LITE = rx("\\b(?:paid|payment|auto-?\\s?pay|sent|transferred|debited|added|loaded)\\b$WITHIN{0,80}?\\b(?:to|into)\\s+(?:your\\s+)?UPI\\s?Lite\\b")

        /** "Paying ₹1,200 to Rahul Menon...": under way, or asked about. "Thanks for paying" is a finished one. */
        private val PAYING = rx("(?<!\\bthanks\\sfor\\s)(?<!\\bthank\\syou\\sfor\\s)\\bpaying\\b")

        /**
         * Money in: "received" tied to the person or the amount: "You received ₹200", "Received ₹200 from", "Money received 🎉" above
         * the amount, "₹200 received", "received from Rahul". Not "Swiggy received your payment" nor "your payment was received".
         */
        private val RECEIVED = rx(
            "\\byou(?:'ve|\\s+have)?\\s+received\\b|\\breceived[\\s:!\\p{So}\\p{Mn}]{1,10}(?:an?\\s+)?(?:(?:payment|amount|money)\\s+(?:of\\s+)?)?$AMOUNT" +
                "|$AMOUNT\\s(?:has been\\s|was\\s|is\\s)?received\\b|\\breceived\\s+from\\b",
        )

        /** "You received", which no biller's word makes something else, and who the money is from (group 1, [received]). */
        private val YOU_RECEIVED = rx("\\byou(?:['’]ve|\\s+have)?\\s+received\\b")
        private val RECEIVED_FROM = rx("(?:\\breceived(?:\\s+$AMOUNT)?\\s+from|\\nfrom)\\s+$WHO")

        /** A biller or a shop saying it received the person's money, which is not money in (as for SMS). */
        private val BILLER_WORDS = rx("\\b(?:premium|policy|bill(?!\\s*pay)|invoice|consumer|order)\\b")

        /**
         * "Payment of ₹500 to Swiggy successful", "Recharge successful": no money-in word, no "not" or "cancelled" and nothing
         * that says it is still under way ("almost", "processing", "scheduled") between the two, and a finished state at the
         * end: "done" and "complete" end the words ("Payment complete", "Payment done 🎉") or go on with how it was paid ("done by
         * UPI"), so "get it done in seconds" and "complete it before 6 PM" are not one. "Has been made" and "has been processed" are,
         * but "made to your account" is money in ([TO_YOU]).
         */
        private val PAYMENT_SUCCESSFUL = rx(
            "\\b(?:payment|transaction|txn|recharge|(?:fund|money|bank|imps|neft|rtgs|upi)s?\\s+transfer|(?:transfer|auto-?\\s?pay)(?=\\s+of\\b))\\b" +
                "(?:(?!\\b(?:received|credited|refund(?:ed)?|failed|cancel\\w*|set\\s?up|registered|created" +
                "|(?-i:not|cannot|unable|almost|nearly|processing|in\\sprogress|pending|scheduled|initiated|requested|stopped|interrupted|paused))\\b|n['’]t\\b)[^\\n]){0,80}?" +
                "(?:\\b(?:has\\s+been|was|is)\\s+(?:successfully\\s+)?(?:made|processed)\\b(?!\\s+(?:in)?to\\s+you)|\\b(?:is|was)\\s+(?:a\\s+)?success\\b" +
                "|(?<!\\bbe\\s)\\bsuccessful(?:ly)?\\b(?!\\s+(?:made|processed)\\b)|(?<!\\b(?:be|get)\\s)\\bcompleted\\b" +
                "|(?<!\\b(?:be|get|it|to)\\s)\\b(?:done|complete)\\b(?=\\s?(?:[^\\p{L}\\p{M}\\p{N}\\s?'’%]|\\n|$" +
                "|(?:to|for|via|using|with|on|at|from|through|thru|towards|against|Rs|INR)\\b|of\\s+$AMOUNT" +
                "|by\\s+(?!\\d|to(?:day|night|morrow)\\b|the\\b|end\\b|(?:mid)?night\\b|noon\\b|\\w+day\\b))))" +
                // A line of its own that says how it went: "Paying ₹1,200 to Rahul Menon", then "Successful", or "₹250.00 · Completed".
                "|\\b(?:payment|paying|transaction|txn|recharge|transfer)\\b[^\\n]{0,80}\\n(?:$AMOUNT[ \\t]*[^\\p{L}\\p{N}\\s][ \\t]*)?" +
                "(?:status\\s?[:-]\\s?)?(?:successful|success|completed)\\s?[.!]?(?=\\n|$)",
        )

        /** Words before "payment ... successful" or "paid you" in its sentence that make it a wish or a condition. */
        private val SPEAKS_OF_ONE = rx("\\b(?:if|once|when|until|till|unless|after|whether|as\\s+soon\\s+as)\\b|\\bwho\\s+(?:has\\s+)?$|\\bget\\s+(?:[\\p{L}']+\\s+){0,3}$|\\brequest\\s+(?:for|of)\\b")

        /**
         * Money out besides the SMS words: "paid" and "sent" (not to you), "debited", "spent", and "transferred" beside the money
         * ("You transferred ₹5,000 to", "₹5,000 has been transferred from"). And [paymentSuccessful], [cardUsed] and, when nothing says
         * that money came in, "Money transferred!" ([MONEY_TRANSFERRED]).
         */
        private val MONEY_OUT = rx(
            "\\b(?:paid|sent)\\b(?!\\s+you\\b)|\\bdebited\\b|\\bspent\\b|\\btransferred\\s+(?:successfully\\s+)?$AMOUNT\\s+(?:to|from|via|by|using)\\b" +
                "|$AMOUNT\\s+(?:(?:has|have)\\s+been\\s+|was\\s+|is\\s+)?(?:successfully\\s+)?transferred\\b(?!\\s+(?:to\\s+)?you\\b)",
        )
        private val MONEY_TRANSFERRED =
            rx("\\b(?:money|funds?|amount)\\s+(?:(?:has|have)\\s+been\\s+|was\\s+|is\\s+)?(?:successfully\\s+)?transferred\\b(?!\\s+(?:to\\s+)?you\\b)")

        /**
         * A bank's email of a card payment in words of its own: "Thank you for using your card ending 4521 for ₹1,299
         * at", "The transaction on your card for ₹500 at ZOMATO is Approved", "You have made a payment of ₹450 to". Each with
         * its amount in the same sentence, or in a table under it ("Thank you for using your card no. XX4521.", then "Transaction
         * Amount: INR 450").
         */
        private val CARD_USED = rx(
            "\\bthank(?:s|\\s+you)\\s+for\\s+using\\s+(?:your|the)\\b$WITHIN{0,80}?\\bcard\\b$WITHIN{0,60}?\\bfor\\s+$AMOUNT\\s+(?:at|on|towards|in)\\b" +
                "|\\b(?:transaction|txn|purchase|payment)\\b$WITHIN{0,120}?$AMOUNT$WITHIN{0,120}?\\b(?:is|was|has\\s+been)\\s+(?:successfully\\s+)?approved\\b" +
                "|\\byou(?:['’]ve|\\s+have)?\\s+(?:successfully\\s+)?(?:made|done)\\s+an?\\s+(?:\\p{L}+\\s+){0,2}(?:payment|purchase|transaction)\\s+of\\s+$AMOUNT\\s+(?:to|towards|at|for|using|from|on|via)\\b" +
                "|(?:\\bthank(?:s|\\s+you)\\s+for\\s+using\\s+(?:your|the)\\b$WITHIN{0,80}?\\bcard\\b" +
                "|\\bcard\\b$WITHIN{0,60}?\\b(?:was|has\\s+been)\\s+used\\s+(?:to\\s+make|for)\\s+an?\\s+(?:\\p{L}+\\s+)?(?:payment|purchase|transaction)\\b)" +
                "[^\\n]{0,60}\\n(?:[^\\n]{0,60}\\n){0,2}\\W*(?:transaction\\s+|txn\\s+)?amount\\s?:?\\s?$AMOUNT",
        )

        /** Money in: "you just got paid", and "₹1,200 from Rahul landed in your HDFC Bank account", "You got ₹1,200 from Rahul" (group 1 or 2 the name). */
        private val GOT_PAID = rx(
            "\\byou(?:['’]ve|\\s+have)?\\s+(?:just\\s+)?(?:got|been)\\s+paid\\b|\\byou(?:['’]ve)?\\s+(?:just\\s+)?got\\s+$AMOUNT\\s+from\\s+$WHO" +
                "|$AMOUNT\\s+from\\s+$WHO\\s+(?:(?:has|just)\\s+){0,2}(?:landed|arrived)\\s+in\\s+your\\b",
        )

        /**
         * "We'll tell you when it's done", "once your payment is completed", "stopped before it completed": when a payment would
         * be finished, not that it is, up to the end of the sentence. In lower case and before a small word only, so a shop
         * ("Once Upon a Time") stays.
         */
        private val WOULD_BE_DONE = Regex(
            " ?\\b(?:[Ww]hen|[Oo]nce|[Uu]ntil|till|[Uu]nless|[Bb]efore|[Aa]s soon as) (?:it|this|that|the|your|you|we|paid|sent|done|completed?" +
                "|successful|received|credited|debited|processed)\\b(?:[^.!?\\n]|\\.(?=\\S))*",
        )

        /** "Is being processed", "is being sent": under way. Not "being debited", which banks say of a payment made. */
        private val UNDER_WAY = rx(" ?\\bbeing\\s+(?:processed|sent|paid|made|transferred|credited|added)\\b")

        /**
         * The payment did not happen, in words the SMS rule of failures does not know: "wasn't successful", "couldn't be
         * completed", "not completed", "didn't go through", "no money was debited", "haven't paid", "couldn't be credited", "not received",
         * "has not confirmed", "did not accept", "could not reach Rahul's bank", a cheque "returned unpaid", but not
         * what the bank takes for one ("cheque returned charges", "charges apply for returned cheques").
         */
        private val NOT_DONE = rx(
            "(?:\\b(?:not|cannot|never|unable\\s+to|(?:was|is|has|have|could|did)nt)|n['’]t)\\s+(?:(?:be|been|yet|get)\\s+){0,2}" +
                "(?:successful(?:ly)?|complete(?:d)?|process(?:ed)?|go\\s+through|gone\\s+through|sent|send|paid|pay|debited|made|make|done|transfer(?:red)?" +
                "|approved|authori[sz]ed|credited|received|confirmed|refund(?:ed)?|accept(?:ed)?|reach(?:ed)?(?!\\s+you\\b))\\b(?!\\s+by\\s+(?:you|u|me)\\b)" +
                "|\\b(?:cheque|check|chq)\\b[^\\n]{0,80}?\\b(?:returned|bounced|dishonou?red)\\b(?!\\s(?:charges?|cheques?)\\b)|\\bsomething\\s+went\\s+wrong\\b" +
                "|\\bno\\s+(?:money|amount)\\s+(?:was|has\\s+been|is)\\s+(?:debited|deducted|sent|charged)\\b",
        )

        /** Words in the same sentence that take [NOT_DONE] away from the payment ([notDone]). */
        private val ADVICE = rx("\\b(?:if|in\\s+case|unless|kyc|profile|verification|registration|set-?\\s?up)\\b")

        /** A safety tip, up to the end of [NOT_DONE]'s words: "Never pay", "Do not send", "You should not make". */
        private val TIP = rx("\\b(?:never|(?:do|need|must|should)(?:\\s+not|n['’]?t))\\s+(?:pay|send|make|transfer|process|complete)$")

        /**
         * An amount to get, or to pay first: "get ₹500", "win up to ₹1,000", "pay ₹100 or more", "spend at least ₹200", "pay ₹500
         * and get", "loan of ₹2,00,000 approved", "₹5,00,000 credited to your account in 10 minutes", "credited in minutes".
         */
        private val OFFERED = rx(
            "\\b(?:get|earn|win|avail|claim|grab|enjoy)\\s+(?:(?:up\\s?to|a|an|flat|extra|assured|instant|cashback|rewards?|of|worth)\\s+){0,4}$AMOUNT" +
                "|\\b(?:pay|spend|send|recharge)\\s+(?:for\\s+|with\\s+)?$AMOUNT\\s+(?:or\\s+(?:more|above)|and\\s+above|&\\s?above)\\b" +
                "|\\b(?:pay|spend|send)\\s+(?:at\\s?least|a\\s+minimum\\s+of|minimum|min\\.?)\\s+$AMOUNT" +
                "|\\b(?:pay|spend|send|recharge|add|load|invest|deposit|shop|order)\\s+(?:(?:for|with|your|a|any|bills?|rent|of)\\s+){0,4}$AMOUNT" +
                "(?=[^.!?\\n]{0,40}(?:,|\\s(?:and|to|&))\\s?(?:get|earn|win|receive|unlock)\\b)" +
                "|\\bloan\\s+(?:of|up\\s?to)\\s+$AMOUNT\\s+(?:is\\s+|has\\s+been\\s+)?(?:approved|sanctioned|ready|available)\\b" +
                "|$AMOUNT\\s+credited(?:\\s+(?:to|in|into)\\s+your\\s+(?:bank\\s+)?(?:account|a/c|wallet))?" +
                "(?=\\s+(?:with)?in\\s+(?:just\\s+)?(?:(?:\\d+|a\\s+few)\\s?)?(?:sec|min|hour|hr)|\\s+on\\s+(?:your\\s+)?(?:first|next|every|each)\\b" +
                "|[.!,]?\\s+(?:(?:check|see)\\s+(?:your\\s+)?eligibility|apply\\s+now)\\b)",
        )

        private const val MONTH_NAME =
            "(?:jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sept?(?:ember)?|oct(?:ober)?" +
                "|nov(?:ember)?|dec(?:ember)?)"

        /** A time a total is over: "this month", "in the last 30 days", "since 1 Nov", "last time", "in November" (not "in March Cafe"; a line below is no such name). */
        private const val OVER_A_TIME =
            "(?:so\\s+far\\b|(?:in\\s+)?(?:this|last|the\\s+(?:last|past))\\s+(?:\\d+\\s+)?(?:days|week|month|year|time)|(?:in|during)\\s+$MONTH_NAME\\b(?![ \\t](?-i:\\p{Lu}\\p{Ll}))" +
                "|since\\s+(?:\\d{1,2}\\s+$MONTH_NAME|$MONTH_NAME|last\\s+\\p{L}+)\\b)"

        /**
         * What was spent over a time, or before, not one payment now: "across 42 payments", "to 214 people", "You paid ₹24,310 in
         * November", "You paid ₹12,000 to Suresh Kumar last month", "You've paid Swiggy ₹4,200 this month", "Last month you paid", "₹24,310
         * spent this month", "₹14,200 spent on card 9012 since 1 Nov", "total amount debited".
         */
        private val TOTAL = rx(
            "\\b(?:across|over|in)\\s+\\d+\\s+(?:upi\\s+)?(?:payments|transactions|txns)\\b" +
                "|\\byou(?:['’]ve|\\s+have)?\\s+(?:spent|paid|sent|received)\\s+(?:a\\s+total\\s+of\\s+|$WHO\\s+)?$AMOUNT\\s+$OVER_A_TIME" +
                "|\\b(?:spent|paid|sent|received)\\s+$AMOUNT\\s+(?:to|at|from|on)\\s+(?:(?!\\bfor\\b)[^\\n.!?]){1,60}?[ \\t]$OVER_A_TIME" +
                "|\\b(?:last|this|past)\\s+(?:week|month|year),?\\s+you(?:['’]ve|\\s+have)?\\s+(?:already\\s+)?(?:spent|paid|sent|received)\\b" +
                "|$AMOUNT\\s+(?:to|at|with|across|from)\\s+\\d+\\s+(?:people|persons|payees|contacts|friends|merchants|shops|places)\\b" +
                "|$AMOUNT\\s+(?:spent|paid|sent|received)\\s+(?:(?:on|at|to|from|via|using)\\s+(?:(?!\\bfor\\b)[^\\n.!?]){1,40}?[ \\t])?$OVER_A_TIME" +
                "|\\btotal\\s+(?:spent|spends?|spending|expenses?|(?:amount\\s+)?(?:debited|credited|debits|credits))\\b",
        )

        /** A summary of many payments, or what is left of a limit: "Your November summary", "Your 2026 rewind", "₹1,00,000 daily limit". */
        private val SUMMARY = rx(
            "\\b(?:daily|weekly|monthly|yearly|annual|spends?|spending|expenses?|$MONTH_NAME)\\s+(?:spends?\\s+|spending\\s+|expenses?\\s+)?(?:summary|recap|report|round-?up|statement)\\b" +
                "|\\b(?:your|20\\d\\d)\\s+(?:\\w+\\s+){0,2}(?:rewind|recap|wrapped)\\b|\\byear\\s+in\\s+review\\b" +
                "|\\b(?:daily|weekly|monthly|upi|transfer|transaction|spend(?:ing)?)\\s+limit\\b",
        )

        /** Right after an amount: it is still to be paid. */
        private val DUE_AFTER = rx("^\\s?(?:/-)?\\s?(?:is\\s+|was\\s+)?(?:now\\s+)?(?:over)?due\\b")
        private val WILL_BE_TAKEN = rx("\\b(?:will|shall)\\s+be\\s+auto(?:matically)?[\\s-]?(?:debited|deducted|charged|paid)\\b")
        private val FINISHED = rx("\\b(?:paid|debited|deducted|credited|spent|sent|received|transferred|successful(?:ly)?|done|completed)\\b")

        /** A line that asks to pay, before the payment it tells of: "Time to pay rent", "Pay your Airtel bill again". */
        private val ASKS_TO_PAY =
            rx("(?:^|\\n)\\W*(?:(?:it['’]?s\\s+)?time\\s+to|don['’]?t\\s+forget\\s+to|remember\\s+to)?\\s*(?:pay|recharge|renew)\\b|\\bagain\\b")
        private const val REMINDER_DAYS = 3
        private val DAY_MONTH =
            rx("\\bon\\s+(?:(\\d{1,2})(?:st|nd|rd|th)?[\\s-]($MONTH_NAME)\\b|($MONTH_NAME)\\s(\\d{1,2})(?:st|nd|rd|th)?\\b)")
        private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
        private const val MONTH_LETTERS = 3

        /**
         * Where the money went or came from: "to Swiggy", "at SWIGGY", "from Rahul Menon" (group 1, read only when it is no
         * bank), a UPI ID, or the digits of an account ("XX4521").
         */
        private val OTHER_SIDE = Regex(
            "\\b(?:[Tt]o|[Aa]t|[Ff]rom|[Tt]owards|TO|AT|FROM)\\s(?:VPA\\s)?(\\p{Lu}[^\\n,.;:]{0,40})|\\w@\\w|(?:[Xx*•]\\s?|\\b[Ee]nding\\s(?:in\\s|with\\s)?)\\d{3,}",
        )

        /** A line that says who paid, when it is not "You": "Rahul Menon paid ₹900 for Dinner", "I paid ₹500 to", "Rahul paid" above "₹900 to Toit". */
        private val OTHER_PAID = Regex(
            "(?:^|\\n)(I|We|\\p{Lu}[\\p{L}\\p{M}.'’-]*(?: \\p{Lu}[\\p{L}\\p{M}.'’-]*){0,3}) (?:(?:has|have|just) ){0,2}(?:paid|sent|transferred)(?: (?!you\\b)|\\n(?=$AMOUNT to\\s))",
        )

        /** "Meera Pillai marked ₹450 as paid": a group's note, no money moved. */
        private val MARKED_AS_PAID = rx("\\bmarked\\b$WITHIN{1,60}?\\bas\\s+(?:paid|settled)\\b")

        /** "Your mother paid ₹900 to Big Bazaar": someone the person shares UPI with (UPI Circle). */
        private val RELATIVE_PAID = rx(
            "(?:^|\\n)\\W*your\\s+(?:mother|father|mom|mum|dad|brother|sister|son|daughter|wife|husband|partner|spouse|friend|flatmate|roommate|family\\s+member)\\s+" +
                "(?:(?:has|just)\\s+){0,2}(?:paid|sent|spent)\\s+$AMOUNT",
        )

        /** "₹500 paid by Rahul Menon" (group 1, a name in capitals). */
        private val PAID_BY = rx("$AMOUNT\\s(?:(?:has\\sbeen|was|is)\\s)?(?:paid|sent|transferred)\\s+by\\s+(?=(?-i:\\p{Lu}))$WHO")

        /** "From your account", "from HDFC Bank" (group 1), "from A/c XX4521": the money left the person's own account. */
        private val OWN_ACCOUNT = rx("\\bfrom\\s+(?:your\\b|(?:a/c|acct|account|card|wallet)\\b|(?!(?:my|his|her|their|our)\\b)([^\\n,.;]{2,40}))")

        /** Words that start such a line and are not a person: the payer "You", what was paid, how, or a well-known biller or shop. */
        private val NOT_A_PERSON = rx(
            "\\b(?:you|your|you['’]ve|money|amount|cash|funds?|payments?|transactions?|txn|transfer|bills?|recharge|premium|rent|emi|fees?|dues?|loan|tax" +
                "|fare|tickets?|booking|order|invoice|subscription|donation|insurance|fastag|autopay|mandate|upi|imps|neft|total|successfully|already" +
                "|electricity|gas|water|mobile|dth|broadband|postpaid|prepaid|card|paid|rs|inr|google|pay|phonepe|paytm|cred|bhim|amazon|app" +
                "|tolls?|challan|fines?|penalty|maintenance|society|sip|mutual|investment|deposit|instal?lments?|contribution|membership|charges?|gst" +
                "|school|college|tuition|hostel|parking|metro|bus|train|flight|taxi|cab|auto|hotel|fuel|petrol|diesel|grocer(?:y|ies)|food|milk|medicines?" +
                "|breakfast|lunch|dinner|snacks|coffee|tea|landline|telephone|internet|wi-?fi|fib(?:er|re)|cable|tv|cylinder|laundry|salary|wages|gift" +
                "|netflix|hotstar|jiohotstar|spotify|youtube|airtel|jio|vodafone|bsnl|lic|zerodha|groww|uber|rapido|swiggy|zomato|zepto|blinkit|bigbasket" +
                "|flipkart|myntra|irctc|bookmyshow|bescom|tneb|kseb|msedcl)\\b",
        )

        /** ICICI's email: "has been used for a transaction of INR 180.00". */
        private val USED_FOR = rx("\\b(?:used|spent|charged)\\s+(?:for|on|at)\\s+(?:an?\\s+)?(?:transaction|purchase|payment|txn)\\s+of\\s+$AMOUNT")

        /**
         * A payment towards a credit card's bill, on one line ("towards your HDFC Bank Credit Card", "paid to HDFC Bank Credit Card",
         * "credit card bill"). Group 1 is what stands before "credit card": a bank, or "your" card ([isCardBillPayment]), never a
         * shop ("₹450 paid to Swiggy" above "HDFC Bank Credit Card XX4521").
         */
        private val CARD_BILL_PAYMENT = rx(
            "\\b(?:towards|(?:paid|payment[ \\t]+of[ \\t]+$AMOUNT)[ \\t]+to)[ \\t]+((?:(?!(?:using|with|via|from|by|through|on|at|for)\\b)\\p{L}+[ \\t]+){0,5})credit[ \\t]?card\\b" +
                "|\\bcredit[ \\t]?card[ \\t]+(?:bill|dues?|payment)\\b|\\bcard[ \\t]+bill\\b",
        )
        private val YOUR = rx("^(?:the|your)\\b")
        private val PAYMENT_ON_CARD = rx(
            "\\b(?:received[ \\t]+(?:your[ \\t]+|a[ \\t]+)?payment|payment$WITHIN{0,40}?\\breceived)\\b$WITHIN{0,40}?\\b(?:on|for|towards)[ \\t]+(?:your|the)\\b$WITHIN{0,30}?\\bcredit[ \\t]?card\\b",
        )

        /** "To beneficiary SURESH KUMAR a/c XX8812", "to SURESH KUMAR A/c no. XX8812" (group 1 the name). */
        private val NAMED_ACCOUNT = rx(
            "\\bto\\s+(?:(?:the|your)\\s+)?(?:(?:beneficiary|payee)\\s+)?(\\p{L}[^\\n,;:]{1,40}?)\\s+(?:a/c|acct?|account)\\s?(?:no\\.?\\s?)?[x*•]{0,8}\\s?\\d{2,18}\\b",
        )

        /** Words right before the amount that make it a win: "won ₹25", "cashback of ₹25", "earned a reward of ₹10". */
        private val WON_BEFORE = rx("\\b(?:won|unlocked|earned|cashback|rewards?)[ \\t]+(?:(?:a|an|of|worth|cashback|reward)[ \\t]+){0,3}$")

        /** Words right after the amount that make it a win: "₹25 cashback", "₹10 reward", "₹5 scratch card". */
        private val WON_AFTER = rx("^(?: ?/-)? ?(?:cashback|rewards?|scratch ?card)\\b")
        private const val WON_REACH = 40

        /** Right before an amount that points were given for: "500 points on ₹25,000 spent", "500 points credited for your spend of ₹25,000". */
        private val POINTS_FOR = rx("\\bpoints?\\s+(?:(?:credited|added|earned)\\s+)?(?:on|for|against)\\s+(?:(?:your|a|the)\\s+)?(?:(?:spends?|purchases?|transactions?|payment)\\s+of\\s+)?$")

        /**
         * Who paid, at the start of a line: "Rahul Menon paid you ₹200.00". The name and "paid you" stand on one line: in a
         * chat the sender is the title and "Paid you ₹1,200" is what they wrote, which names nobody.
         */
        private val PAYER = rx("(?:^|\\n)(\\p{L}[\\p{L}\\p{M}\\d.'’ -]{0,58}?)[ \\t]+(?:\\([^)\\n]{3,60}\\)[ \\t]+)?(?:has[ \\t]+)?$PAYMENT_TO_YOU")

        /** The same for "Rahul Menon transferred ₹500 to your account" ([toYou]). */
        private val PAYER_TO_YOU = rx("(?:^|\\n)(\\p{L}[\\p{L}\\p{M}\\d.'’ -]{0,58}?)[ \\t]+(?:\\([^)\\n]{3,60}\\)[ \\t]+)?(?:has[ \\t]+)?(?:paid|sent|transferred)\\s+$AMOUNT\\s+to\\s+you[^\\n]*")

        /** PhonePe's "sent ₹500 to you." under the name of who sent it (group 1). */
        private val SENT_UNDER_NAME = rx("^(\\p{L}[\\p{L}\\p{M}\\d.'’ -]{1,58})\\nsent[ \\t]+$AMOUNT[ \\t]+to[ \\t]+you\\b")

        /** An email's opening words: "This is to inform you that", "We're writing to let you know that". */
        private val OPENING = rx(
            "\\b(?:this(?:\\s+(?:e-?mail|mail|message|alert|notification))?\\s+is|we(?:['’]re|\\s+are)\\s+(?:writing|pleased|happy|glad)|we(?:['’]d|\\s+would)\\s+like" +
                "|we\\s+(?:wish|want))\\s+to\\s+(?:inform|notify|tell|let|update|confirm|advise|intimate)(?:\\s+to)?(?:\\s+you)?(?:\\s+know)?(?:\\s+that)?\\b,?",
        )

        /** "Add money to wallet for faster payments": a tip, not how this payment was made. */
        private val WALLET_TIP = rx("^\\W*(?:add|load|top[ -]?up)\\b.*\\bwallet\\b")

        /** Words right before a date that is not the payment's. */
        private val OTHER_DATE = rx("\\b(?:created|valid|till|until|due|expir(?:es|y|ing)|next|renews?|before|upto|up\\sto)\\b[^.]{0,20}$")

        /** What a sentence that tells the person to do something starts with. */
        private const val DO = "(?:inform|notify|view|see|check|know|rate|convert|avail|manage|help|track|report|block|dispute|stop|cancel|update|activate" +
            "|unsubscribe|continue|complete|proceed|get|claim|redeem|earn|win|enjoy|learn|read|explore|find|download|set|change|review|repeat|pay|send|add" +
            "|verify|confirm|ensure|avoid|protect|secure|contact|chat|speak|talk|connect|reach|raise|register|login|log|sign|open|use|apply|make|save|share" +
            "|invite|thank|split|settle|remind|request|access|reset|opt|turn|enable|disable|receive|have|let|keep|give|take|do|be)"
        private val PROMPT = rx(
            "^\\W*(?:(?:please|kindly|just|now)\\s+)?(?:(?:tap|click|swipe|press|log\\s?in|visit|open|call|sms|reply|write|go\\s+to|download)\\b|to\\s+$DO\\b)",
        )

        /** Words in lower case after "to" or "on" that start no name: "to view details", "on its way". */
        private val NOT_A_PAYEE = Regex("^(?:$DO|its|our|their|his|her|which|every|each|all|any|time|behalf|hold)\\b")

        /** "From HDFC Bank to SURESH KUMAR", "from Savings to" (group 1 where from): the name comes after "to". */
        private val FROM_OWN = rx("\\bfrom\\s+(?!your\\b)(\\p{L}[^\\n,.;]{1,30}?)\\s+to\\s+(?=\\p{L})")
        private val FROM_WORDS = rx("\\bfrom[ \\t]+(\\p{L}+(?:[ \\t]+bank\\b)?)")
        private val NARRATION = rx("\\b(?:UPI|NEFT|IMPS|RTGS)/")

        /** HDFC's email: the name printed after the UPI address, "to VPA rahul.menon@okaxis RAHUL MENON on 16-11-26", in brackets since 2026. */
        private val VPA_NAME = rx("\\bVPA\\s+[A-Za-z0-9._-]+@[A-Za-z][A-Za-z0-9]+\\s+\\(?(\\p{L}[\\p{L}\\p{M}.'’ -]{1,40}?)\\)?\\s+on\\b")

        /**
         * The name after its label in a bank's email: "Sender: RAHUL MENON (VPA: ...", "Beneficiary Name SURESH KUMAR", "Merchant Name:
         * DECATHLON Axis Bank Credit Card No.". Words all in capitals, or up to the end of the line.
         */
        private val LABELLED_NAME = Regex(
            "\\b(?:[Ss]ender|[Ss]ent by|[Pp]ayee|[Mm]erchant(?: [Nn]ame|(?=\\s?:))|[Bb]eneficiary [Nn]ame)\\s?:?\\s+" +
                "(\\p{Lu}[\\p{Lu}\\d&.'’-]*(?![\\p{L}\\d])(?: [\\p{Lu}&][\\p{Lu}\\d&.'’-]*(?![\\p{L}\\d])){0,5}|\\p{Lu}[^\\n(,;:]{1,40}(?=\\n|$))",
        )

        /** ICICI's payee line: "Info: SWIGGY." Only a plain name ends the line or sentence; narrations are left to the SMS rules. */
        private val INFO = rx("\\bInfo\\s?[:\\-]\\s?(\\p{L}[\\p{L}\\p{M}0-9&'’ -]{1,40}?)\\s?(?:[.,;\\n]|$)")

        /** "Your UPI transaction reference number is 632011112222." */
        private val REFERENCE_IS = rx("\\breference\\s+(?:number|no\\.?|id)\\s+(?:is\\s+)?[:#]?\\s?([A-Z0-9]{6,25})(?![A-Za-z0-9])")
        private val DIGITS4 = Regex("(?:\\D*\\d){4}")

        /**
         * Words after a payee that are not part of its name: "Payment of ₹500 to Swiggy successful", "Paid to Rahul
         * Menon ₹40" (the rupee sign is read as "Rs").
         */
        private val NAME_TAIL = rx("\\s+(?:successful(?:ly)?|done|completed?|deposited|to|from|Rs\\.?|INR|Rupees)$")

        private val MONTH = rx("$MONTH_NAME\\.?")
    }
}
