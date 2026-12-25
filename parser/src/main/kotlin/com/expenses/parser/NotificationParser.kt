package com.expenses.parser

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Turns a notification of a listed app (an email app, a payment app or a bank app) into a [ParseResult] (1.0.0,
 * build/keep/v1.0.0/spec.md b3). Pure Kotlin, no Android classes, no I/O, no logging of the text. Holds no mutable
 * state, so one instance can be shared between threads.
 *
 * It reads amounts, payees, accounts and cards, channels, dates and the skip reasons as [SmsParser] does, with these
 * differences:
 *
 * - **No sender gate.** [SmsParser]'s gate only knows SMS headers. An email instead is read only when a bank sent it: its
 *   title (the sender's name, or an address) names one ([Banks.fromEmailSender]); otherwise it is `Skipped(NOT_FINANCIAL)`.
 *   What its text names says nothing (W14 review, BW14-25), and a payment app ([Banks.PAYMENT_APPS]) is not a bank here.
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
 * - **Only the person's own finished payment is read** (W14 review, BW14a-3, 4 and 8): an alert that says the payment did
 *   not happen in any words ("wasn't successful", "couldn't be completed", "didn't go through", [notDone]) is `FAILED`; an
 *   offer ("Get ₹500 credited", "Pay ₹100 or more", [isOffer]) is `PROMOTION`; and what someone else paid ("Rahul Menon
 *   paid ₹900 for Dinner"), a recap of many payments ("You spent ₹24,310 across 42 payments", [isRecap]) or a payment
 *   still under way ("is being processed. We'll tell you when it's done", [withoutUnfinished]) is `NOT_FINANCIAL`. A tip, a
 *   summary or an offer in another line beside a finished payment takes nothing from it ([finishedPart]). A question
 *   ("Has Rahul paid you?", [withoutAsked]), a reminder of the last time ([isReminder]) and what is due ([isDue]) are none.
 * - **Direction:** money in for "paid you" ("Rahul Menon paid you ₹200.00"), "received" and "credited to your"; money
 *   out for "paid", "sent", "debited", "spent" and "payment of ... successful", besides every SMS word. Money that someone
 *   else received ([reached]) is money out; money sent to the person's own account ([toYou]) is money in.
 * - **No amount: `Unreadable`.** An amount in another currency is read (spec-G.md b8). So is a notification whose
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
        val shownTitle = Classifier.normalise(cut(notification.title, TITLE_LIMIT))
        // An email is read only when a bank sent it; nothing of any other email goes further. What its text names says nothing:
        // a shop's receipt ("paid using HDFC Bank Credit Card") and a friend's words name a bank too (W14, BW14-25).
        val sender = if (notification.kind == AppKind.EMAIL) Banks.fromEmailSender(shownTitle) else null
        if (notification.kind == AppKind.EMAIL && sender == null) return ParseResult.Skipped(SkipReason.NOT_FINANCIAL)
        // A sender shown by its address ("alerts@axisbank.com") is no UPI address.
        val title = if (sender != null && '@' in shownTitle) sender else shownTitle
        val paragraphs = PARAGRAPH_BREAK.split(cut(notification.text, TEXT_LIMIT)).map(Classifier::normalise).filter { it.isNotEmpty() }
        if (title.isEmpty() && paragraphs.isEmpty()) return ParseResult.Skipped(SkipReason.NOT_FINANCIAL)
        val whole = (listOf(title) + paragraphs).filter { it.isNotEmpty() }.joinToString("\n")

        val namedBank = Banks.fromText(whole, Banks.PAYMENT_APPS) ?: sender
        if (HIDDEN.containsMatchIn(whole)) return ParseResult.Unreadable(HINT_HIDDEN)

        val asIs = alertOf(title, paragraphs)
        val alert = withoutUnfinished(alertOf(withoutAsked(title), paragraphs.map(::withoutAsked).filter { it.isNotEmpty() }))
        val skipText = Classifier.withoutSafetyFooters(alert)
        val completed = Classifier.completedAction(skipText) ?: paymentDone(skipText)
        // What the alert says of a finished payment decides these; what another line says of another one does not.
        val said = finishedPart(skipText) ?: skipText
        val early = Classifier.earlySkip(skipText, completed)
        if (early != null && (said === skipText || early == SkipReason.OTP)) return ParseResult.Skipped(early)
        if (said !== skipText) Classifier.earlySkip(said, completed)?.let { return ParseResult.Skipped(it) }
        if (notDone(said)) return ParseResult.Skipped(SkipReason.FAILED)
        if (isOffer(skipText) || Classifier.isEmiOffer(Classifier.withoutSafetyFooters(asIs))) return ParseResult.Skipped(SkipReason.PROMOTION)
        if (isRecap(skipText)) return ParseResult.Skipped(SkipReason.NOT_FINANCIAL)
        if (notification.kind == AppKind.PAYMENT_APP && isSomeoneElsesPayment(skipText)) return ParseResult.Skipped(SkipReason.NOT_FINANCIAL)
        if (completed?.strong != true && PENDING.containsMatchIn(said)) return ParseResult.Skipped(SkipReason.REQUEST)
        if (Classifier.isSelfTransfer(said) || isOwnTransfer(skipText)) return ParseResult.Skipped(SkipReason.SELF_TRANSFER)
        val bank = namedBank ?: notification.bankHint
        if (CardBills.read(alert, bank, zone) != null) return ParseResult.Skipped(SkipReason.BALANCE_INFO)
        if (Classifier.isUpcoming(skipText, completed) || isDue(skipText)) return ParseResult.Skipped(SkipReason.UPCOMING)

        val direction = direction(alert, notification.kind)
        val read = when {
            direction == null ->
                ParseResult.Skipped(if (Classifier.mentionsBalance(alert)) SkipReason.BALANCE_INFO else SkipReason.NOT_FINANCIAL)
            else -> {
                val amount = Amounts.payment(alert, Amounts.all(alert))
                when {
                    // The only amounts were in a question ("Need ₹5,00,000? Get it credited"): there is nothing to look at.
                    amount == null && Amounts.spans(asIs).any() -> ParseResult.Skipped(SkipReason.NOT_FINANCIAL)
                    amount == null -> ParseResult.Unreadable(HINT_AMOUNT)
                    direction == Direction.DEBIT && isReminder(alert, amount, notification.postedAtMillis) ->
                        ParseResult.Skipped(SkipReason.NOT_FINANCIAL)
                    direction != Direction.DEBIT && isWon(alert, amount) -> ParseResult.Skipped(SkipReason.REWARD_POINTS)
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
        val paysBill = direction == Direction.DEBIT && CARD_BILL_PAYMENT.containsMatchIn(alert.substring(Sentences.around(alert, amount.start)))
        val paysCard = read.last4.takeIf {
            direction == Direction.DEBIT && read.type == InstrumentType.CREDIT_CARD && (paysBill || CARD_BILL_PAYMENT.containsMatchIn(alert))
        }
        val ofTheCardPaid = paysCard != null || (paysBill && read.last4 == null)
        val instrument = if (ofTheCardPaid) Instrument(InstrumentType.UNKNOWN, null) else read
        val paidFrom = if (ofTheCardPaid) notification.bankHint else bank
        // A card bill paid is not paid by card: the card words of the text name the card paid.
        val channelRead = Channels.read(withoutPrompts(told), instrument.type).let { if (ofTheCardPaid && it == Channel.CARD) Channel.UNKNOWN else it }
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
            balanceMinor = Amounts.balance(Amounts.all(whole)),
            occurredAtMillis = occurredAt(whole, notification.postedAtMillis),
            confidence = if (payeeRead || (paidFrom != null && instrument.last4 != null)) Confidence.HIGH else Confidence.LOW,
            paysCardLast4 = card,
            paysCardBill = card != null || paysBill,
            moneyIn = Classifier.moneyIn(alert, direction),
        )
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
     * tie it is money in: "paid" of "Rahul Menon paid you" is also an SMS debit word.
     *
     * Three kinds of words say something else than the SMS rules read in them, so they are blanked first: money that reached
     * someone else ([reached]), "transferred to your account" ([toYou], which is money in) and "paying" ([PAYING], under way).
     */
    private fun direction(alert: String, kind: AppKind): Direction? {
        val reached = reached(alert, kind)
        val toYou = toYou(alert)
        val text = blank(alert, reached.map { it.at } + toYou + PAYING.findAll(alert).map { it.range })
        val sides = Classifier.sides(text)
        val moneyOut = listOfNotNull(
            sides.debit,
            Classifier.firstDone(MONEY_OUT, text)?.range?.first,
            paymentSuccessful(alert)?.range?.first,
            cardUsed(text)?.range?.first,
            reached.firstOrNull { it.isPayment }?.at?.first,
        ).minOrNull()
        val moneyIn = listOfNotNull(sides.credit, paidYou(text)?.range?.first, received(text), toYou.firstOrNull()?.first).minOrNull()
        return when {
            moneyOut == null && moneyIn == null -> null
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
     * Where [text] says that the other side got the person's money, which is no money in (W14, BW14-2):
     * - "₹1,200 received by Rahul", "Rahul Menon has received ₹500 from you" or "received your payment" is the payer's own
     *   confirmation: money out, to that name. Not "received by you", "by UPI" or "by HDFC Bank", nor "received by Suresh Stores
     *   from Rahul", which a shop's owner is told.
     * - "₹20,000 credited to Suresh Kumar's bank account" tells that an earlier payment arrived, and that one had its own
     *   alert: neither money in nor a payment. A payment app's "We have received your payment" is the same.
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
        return (by + has + credited).sortedBy { it.at.first }.toList()
    }

    /** True for the name of a person or a shop: not "you", "we", a way to pay ("UPI", "bank transfer") or a bank. */
    private fun isSomeone(name: String): Boolean = !NO_ONE.containsMatchIn(name) && Banks.fromText(name) == null

    /**
     * Where [text] says that money was sent to the person or to their account ("₹500 transferred to your bank account", "sent
     * to you"), which the SMS rules read as money out. Not to an account of theirs with someone ("your Airtel account").
     */
    private fun toYou(text: String): List<IntRange> = TO_YOU.findAll(text)
        .filter { Classifier.isDone(text, it.range.first) && (OWN_WORDS.matches(it.groupValues[1]) || Banks.fromText(it.groupValues[1]) != null) }
        .map { it.range }.toList()

    /**
     * True when the money moved between the person's own accounts: to their account from another one of theirs or their
     * wallet, or because they sent it there themselves ("You transferred ₹500 to your bank account").
     */
    private fun isOwnTransfer(text: String): Boolean {
        if (OWN_ACCOUNTS.containsMatchIn(text)) return true
        return toYou(text).any { match ->
            val line = text.substring(Sentences.around(text, match.first))
            FROM_YOURS.containsMatchIn(line) || YOU_SENT.containsMatchIn(line)
        }
    }

    /**
     * Where "received" is money in ([RECEIVED]). A biller's word ("Premium of ₹8,214 received", "Payment received for order
     * 123") makes it the person's own payment, but not in the note of money a friend sent ("₹450 received from Rahul Menon", then
     * "Note: food order"): what says who sent it, or that the person got it, counts more (W14, BW14-7).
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
        (paidYou(text) ?: paymentSuccessful(text) ?: Classifier.firstDone(USED_FOR, text) ?: cardUsed(text))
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
            Sentences.end(text, at.last + 1)?.value != "?"

    /**
     * [text] without its sentences that ask about a payment ("Has Rahul paid you ₹1,200 yet?", "Salary credited?", "₹12,000
     * spent at CROMA?") and without what is to come of a friend's ("We will tell you when Rahul has paid you ₹1,200"): none of
     * them says that money moved (W14, BW14-1). A payment that ends in a question about something else ("Not you?", "Say
     * thanks?") stays, as does one that prints an account's digits or a date.
     */
    private fun withoutAsked(text: String): String = Sentences.without(text) { words, end ->
        when {
            HAS_PAID_YOU.containsMatchIn(words) -> true
            end != "?" -> false
            STARTS_ASKING.containsMatchIn(words) -> true
            SIDE_QUESTION.containsMatchIn(words) || ACCOUNT_DIGITS.containsMatchIn(words) || Dates.first(words) != null -> false
            else -> true
        }
    }.replace(WOULD_HAVE_PAID_YOU, "").trim()

    /**
     * The part of [text] about a finished payment: up to the end of its sentence, and the next one when it goes on about it ("It
     * is pending", "Status: failed"). Null when no payment is finished, or its sentence does not hold the amount that would be
     * read and the other side. What stands after it is another matter: cashback that is pending, a friend's request, a mandate, an
     * earlier payment that failed (W14, BW14-4).
     */
    private fun finishedPart(text: String): String? {
        val amount = Amounts.payment(text, Amounts.all(text)) ?: return null
        val at = Sentences.around(text, amount.start)
        val sentence = text.substring(at)
        if ((Classifier.completedAction(sentence) ?: paymentDone(sentence)) == null || !namesOtherSide(sentence)) return null
        val rest = text.substring(at.last + 1)
        val next = GOES_ON.find(rest) ?: return text.substring(0, at.last + 1)
        return text.substring(0, at.last + 1 + (Sentences.end(rest, next.range.last + 1)?.range?.first ?: rest.length))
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
     * Menon", a group's news; "I paid ₹500 to the driver", a friend's words). The line starts with a name in capitals, or "I" or
     * "We", with no word of what was paid ("Electricity Bill paid ₹1,200", "Netflix paid ₹199"), and does not say it was the
     * person's own account ("from HDFC Bank"), nor that the money came to them. A line after the payment itself says nothing
     * of it.
     */
    private fun isSomeoneElsesPayment(text: String): Boolean {
        val amount = Amounts.payment(text, Amounts.all(text))
        val ownAccount = { rest: String ->
            OWN_ACCOUNT.findAll(rest).any { it.groupValues[1].isEmpty() || Banks.fromText(it.groupValues[1], Banks.PAYMENT_APPS) != null }
        }
        return OTHER_PAID.findAll(text).any { match ->
            val name = match.groupValues[1]
            val rest = text.substring(match.range.last + 1).substringBefore('\n')
            match.range.first <= (amount?.start ?: Int.MAX_VALUE) && !NOT_A_PERSON.containsMatchIn(name) && Banks.fromText(name) == null &&
                !ownAccount(rest) && toYou(match.value + rest).isEmpty()
        } || PAID_BY.findAll(text).any { match ->
            val rest = text.substring(match.range.last + 1).substringBefore('\n')
            match.range.first == amount?.start && isSomeone(match.groupValues[1]) && !NOT_A_PERSON.containsMatchIn(match.groupValues[1]) && !ownAccount(rest)
        }
    }

    /** True when the amount that would be read is one still to pay ("₹1,240 due 28 Dec"), and its sentence says nothing finished of it. */
    private fun isDue(text: String): Boolean {
        val amount = Amounts.payment(text, Amounts.all(text)) ?: return false
        if (!DUE_AFTER.containsMatchIn(text.substring(amount.end))) return false
        return Classifier.firstDone(FINISHED, text.substring(Sentences.around(text, amount.start))) == null
    }

    /**
     * True when a line before the payment asks to pay ("Pay your Airtel bill again", "Time to pay rent") and the payment's own
     * sentence prints a day more than [REMINDER_DAYS] days before the alert came: it tells of the last time (W14, BW14-10).
     */
    private fun isReminder(alert: String, amount: Amount, postedAtMillis: Long): Boolean {
        val at = Sentences.around(alert, amount.start)
        if (!ASKS_TO_PAY.containsMatchIn(alert.substring(0, at.first))) return false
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
     * rather than a piece of a sentence (W14, BW14-24).
     */
    private fun counterparty(whole: String, alert: String, amount: Amount, direction: Direction, kind: AppKind): String? {
        val said = if (direction == Direction.CREDIT) payer(alert) ?: payer(whole) else reached(alert, kind).firstNotNullOfOrNull { it.name }
        val sentence = alert.substring(Sentences.around(alert, amount.start))
        val name = said?.let(Parties::clean)
            ?: VPA_NAME.find(whole)?.groupValues?.get(1)?.let(Parties::clean)
            ?: infoName(whole, direction)
            ?: Parties.counterparty(withoutPrompts(sentence), direction, NOT_A_PAYEE, wide = false)?.takeIf { Banks.fromText(it) == null }
            ?: Parties.counterparty(withoutPrompts(alert), direction, NOT_A_PAYEE)
            ?: Parties.counterparty(withoutPrompts(whole), direction, NOT_A_PAYEE)
        return name?.replace(NAME_TAIL, "")?.let(Parties::clean)?.takeUnless { MONTH.matches(it) }
    }

    /** Who "paid you ₹200" or "transferred ₹500 to your account", at the start of a line that says so. */
    private fun payer(text: String): String? =
        (PAYER.findAll(text) + PAYER_TO_YOU.findAll(text).filter { toYou(it.value).isNotEmpty() })
            .firstOrNull { isSaid(text, it.groups[1]!!.range.last + 1..it.range.last) && !HAS_PAID_YOU.containsMatchIn(it.value.trimStart()) }
            ?.groupValues?.get(1)

    /**
     * [text] without what tells the person to do something ("Tap to view details", "To check your limit, log in to NetBanking")
     * and without an email's opening words ("This is to inform you that"). The name of a bank's narration ends at its full
     * stop ("UPI/P2M/635512341234/DECATHLON. If this was not you").
     */
    private fun withoutPrompts(text: String): String {
        val kept = Sentences.without(text.replace(OPENING, " ")) { words, _ -> PROMPT.containsMatchIn(words) && Amounts.spans(words).none() }
        val narration = NARRATION.find(kept) ?: return kept
        val stop = Sentences.end(kept, narration.range.last + 1)?.takeIf { it.value == "." } ?: return kept
        return kept.replaceRange(stop.range, "\n")
    }

    /**
     * The name an "Info:" line gives. For a payment it is the payee ("Info: SWIGGY"). For money in it is often what the
     * money is for ("by NEFT from ACME TECHNOLOGIES. Info: SALARY NOV 2026", W10 review, BW10-15), so a payer printed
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

        /** "Payment pending" and the like: not paid yet, as a request is. */
        private val PENDING = rx("\\bpending\\b")

        /** An amount as printed, sign or code first ("Rs 200", "$12.50") or a foreign code after ("12.50 USD"). */
        private val AMOUNT = "(?:(?<![A-Za-z])${MoneySigns.TOKEN}\\.?\\s?:?\\s?\\d[\\d,]{0,15}(?:\\.\\d{1,3})?" +
            "|\\d[\\d,]{0,15}(?:\\.\\d{1,3})?\\s?${MoneySigns.CODE})"

        /**
         * Money in: "Rahul Menon paid you", "Priya Nair sent you ₹50", "sent you money". "Sent you" and "transferred you"
         * count only with the money right after them, so "sent you a reminder" or "sent you a message" is not money in
         * nor a finished payment (spec.md b3). On one line: "Rent paid" above "You paid ₹12,000" is no money in.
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

        /** A sentence after a finished payment that goes on about it: "It is pending", "Status: failed", "The amount will be reversed". */
        private val GOES_ON = rx(
            "^[.!?\\n\\s]*(?:(?:it|this|that)(?:['’]s\\b|\\s+(?:is|was|has|will|may|might|could|couldn|did|didn|needs?|won)\\b)|status\\b" +
                "|(?:(?:the|this|your|upi)\\s+){0,2}(?:payment|transaction|txn|transfer|amount|money)\\b(?!\\s+(?:to|of|for|request)\\b))",
        )

        /** A name of up to four words, each after the first in capitals. */
        private const val WHO = "(\\p{L}[\\p{L}\\p{M}.'’&-]*(?:[ \\t](?-i:\\p{Lu})[\\p{L}\\p{M}.'’&-]*){0,3})"

        /** "₹1,200 received by Rahul" (group 1, [reached]). */
        private val RECEIVED_BY = rx("$AMOUNT\\s(?:(?:has\\sbeen|was|is)\\s)?(?:successfully\\s)?received\\s+by\\s+$WHO")

        /** After "received by" someone: the money came to the person's account or from another name, so it is not their payment. */
        private val RECEIVED_FOR_YOU = rx("\\b(?:in|into|to)\\s+your\\b|\\bto\\s+you\\b|\\bfrom\\s+(?!your?\\b)")

        /** "Rahul Menon has received ₹500 from you", "Swiggy received your payment" (group 1 the name, at the start of a sentence). */
        private val HAS_RECEIVED = rx(
            "(?<![^\\s.!?:][ \\t]?)\\b(\\p{L}[\\p{L}\\p{M}.'’&-]*(?:[ \\t][\\p{L}\\p{M}.'’&-]+){0,4}?)[ \\t]+(?:(?:has|have|just)\\s+){0,2}received\\s+" +
                "(?:your\\s+(?:$AMOUNT|payment\\b|money\\b|transfer\\b)|(?:(?:an?|the)\\s+)?(?:(?:payment|amount|money)\\s+(?:of\\s+)?)?$AMOUNT\\s+from\\s+you\\b)",
        )

        /** "Credited to Suresh Kumar's bank account" (group 1), "credited to the beneficiary": it reached someone else. */
        private val CREDITED_TO_OTHER = rx(
            "\\bcredited\\s+(?:to|in|into)\\s+(?:(?:the\\s+|your\\s+)?(?:beneficiary|payee)\\b" +
                "|(\\p{L}[^\\n.,;:]{1,40}?)['’]s\\s+(?:\\p{L}+\\s+){0,2}(?:account|acct|a/c|wallet)\\b)",
        )

        /** Not the name of someone the money can reach: the person, the biller itself, or a way to pay. */
        private val NO_ONE = rx(
            "^(?:you|your|we|our|us|i|me|my|the|a|an|it|they|he|she|this|that|upi|neft|imps|rtgs|nach|ach|ecs|cash|cheque|check|card|debit|credit" +
                "|bank|net|mobile|internet|phone|transfer|wallet|qr|scan\\w*|google|gpay|phonepe|paytm|bhim|cred|amazon\\s+pay|email|sms|mistake|auto\\s?pay|payments?" +
                "|money|amount)\\b",
        )
        private val WE = rx("we")

        /** Someone the money reached who is not named: "the merchant", "your landlord". Not "your account". */
        private val UNNAMED = rx("^(?:(?:the|your)\\s+)?(?:merchant|seller|beneficiary|payee|recipient|receiver|shop|store)\\b|^your\\s+(?!.*\\b(?:account|a/c|acct|bank|wallet|card|upi)\\b)\\p{L}")

        /**
         * "₹500 transferred to your bank account", "sent ₹500 to your account", "paid to you". Group 1 is what stands between "your"
         * and "account": only [OWN_WORDS] or a bank make it the person's own.
         */
        private val TO_YOU = rx(
            "(?:$AMOUNT\\s+(?:(?:has|have)\\s+been\\s+|was\\s+|is\\s+)?(?:successfully\\s+)?)?\\b(?:paid|sent|transferred)\\s+(?:back\\s+|successfully\\s+)?" +
                "(?:$AMOUNT\\s+)?(?:back\\s+)?to\\s+(?:you\\b|your\\s+((?:\\p{L}+\\s+){0,4})(?:account|acct|a/c)\\b)",
        )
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

        /** "Paying ₹1,200 to Rahul Menon...": under way, or asked about. "Thanks for paying" is a finished one. */
        private val PAYING = rx("(?<!\\bthanks\\sfor\\s)(?<!\\bthank\\syou\\sfor\\s)\\bpaying\\b")

        /**
         * Money in: "received" tied to the person or the amount: "You received ₹200", "Received ₹200 from", "₹200
         * received", "received from Rahul". Not "Swiggy received your payment" nor "your payment was received".
         */
        private val RECEIVED = rx(
            "\\byou(?:'ve|\\s+have)?\\s+received\\b|\\breceived\\s+(?:an?\\s+)?(?:(?:payment|amount|money)\\s+(?:of\\s+)?)?$AMOUNT" +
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
         * UPI"), so "get it done in seconds" and "complete it before 6 PM" are not one (W14 review, BW14a-4 and 8).
         */
        private val PAYMENT_SUCCESSFUL = rx(
            "\\b(?:payment|transaction|txn|recharge|(?:fund|money|bank|imps|neft|rtgs|upi)s?\\s+transfer|transfer(?=\\s+of\\b))\\b" +
                "(?:(?!\\b(?:received|credited|refund(?:ed)?|failed|cancel\\w*" +
                "|(?-i:not|cannot|unable|almost|nearly|processing|in\\sprogress|pending|scheduled|initiated|requested|stopped|interrupted|paused))\\b|n['’]t\\b)[^\\n]){0,80}?" +
                "(?:(?<!\\bbe\\s)\\bsuccessful(?:ly)?\\b|(?<!\\b(?:be|get)\\s)\\bcompleted\\b" +
                "|(?<!\\b(?:be|get|it|to)\\s)\\b(?:done|complete)\\b(?=\\s?(?:[^\\p{L}\\p{M}\\p{N}\\s?'’%]|\\n|$" +
                "|(?:to|for|via|using|with|on|at|from|through|thru|towards|against|Rs|INR)\\b|of\\s+$AMOUNT" +
                "|by\\s+(?!\\d|to(?:day|night|morrow)\\b|the\\b|end\\b|(?:mid)?night\\b|noon\\b|\\w+day\\b))))" +
                // A line of its own that says how it went: "Paying ₹1,200 to Rahul Menon", then "Successful".
                "|\\b(?:payment|paying|transaction|txn|recharge|transfer)\\b[^\\n]{0,80}\\n(?:status\\s?[:-]\\s?)?(?:successful|success|completed)\\s?[.!]?(?=\\n|$)",
        )

        /** Words before "payment ... successful" or "paid you" in its sentence that make it a wish or a condition. */
        private val SPEAKS_OF_ONE = rx("\\b(?:if|once|when|until|till|unless|after|whether|as\\s+soon\\s+as)\\b|\\bwho\\s+(?:has\\s+)?$|\\bget\\s+(?:[\\p{L}']+\\s+){0,3}$")

        /**
         * Money out besides the SMS words: "paid" and "sent" (not to you), "debited", "spent", and "transferred" beside the money
         * ("You transferred ₹5,000 to", "₹5,000 has been transferred from", "Money transferred!"; W14, BW14-26). And
         * [paymentSuccessful] and [cardUsed].
         */
        private val MONEY_OUT = rx(
            "\\b(?:paid|sent)\\b(?!\\s+you\\b)|\\bdebited\\b|\\bspent\\b|\\btransferred\\s+(?:successfully\\s+)?$AMOUNT\\s+(?:to|from|via|by|using)\\b" +
                "|(?:$AMOUNT|\\b(?:money|funds?|amount))\\s+(?:(?:has|have)\\s+been\\s+|was\\s+|is\\s+)?(?:successfully\\s+)?transferred\\b(?!\\s+(?:to\\s+)?you\\b)",
        )

        /**
         * A bank's email of a card payment in words of its own (W14, BW14-6): "Thank you for using your card ending 4521 for ₹1,299
         * at", "The transaction on your card for ₹500 at ZOMATO is Approved", "You have made a payment of ₹450 to". Each with
         * its amount in the same sentence.
         */
        private val CARD_USED = rx(
            "\\bthank(?:s|\\s+you)\\s+for\\s+using\\s+(?:your|the)\\b$WITHIN{0,80}?\\bcard\\b$WITHIN{0,60}?\\bfor\\s+$AMOUNT\\s+(?:at|on|towards|in)\\b" +
                "|\\b(?:transaction|txn|purchase|payment)\\b$WITHIN{0,120}?$AMOUNT$WITHIN{0,120}?\\b(?:is|was|has\\s+been)\\s+(?:successfully\\s+)?approved\\b" +
                "|\\byou(?:['’]ve|\\s+have)?\\s+(?:successfully\\s+)?made\\s+an?\\s+(?:\\p{L}+\\s+){0,2}(?:payment|purchase|transaction)\\s+of\\s+$AMOUNT\\s+(?:to|towards|at|for|using|from|on|via)\\b",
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
         * completed", "not completed", "didn't go through", "no money was debited", "haven't paid" (spec.md b3).
         */
        private val NOT_DONE = rx(
            "(?:\\b(?:not|cannot|never|unable\\s+to|(?:was|is|has|have|could|did)nt)|n['’]t)\\s+(?:(?:be|been|yet|get)\\s+){0,2}" +
                "(?:successful(?:ly)?|complete(?:d)?|process(?:ed)?|go\\s+through|gone\\s+through|sent|send|paid|pay|debited|made|make|done|transfer(?:red)?" +
                "|approved|authori[sz]ed)\\b(?!\\s+by\\s+(?:you|u|me)\\b)" +
                "|\\bno\\s+(?:money|amount)\\s+(?:was|has\\s+been|is)\\s+(?:debited|deducted|sent|charged)\\b",
        )

        /** Words in the same sentence that take [NOT_DONE] away from the payment ([notDone]). */
        private val ADVICE = rx("\\b(?:if|in\\s+case|unless|kyc|profile|verification|registration|set-?\\s?up)\\b")

        /** A safety tip, up to the end of [NOT_DONE]'s words: "Never pay", "Do not send", "You should not make". */
        private val TIP = rx("\\b(?:never|(?:do|need|must|should)(?:\\s+not|n['’]?t))\\s+(?:pay|send|make|transfer|process|complete)$")

        /**
         * An amount to get, or to pay first: "get ₹500", "win up to ₹1,000", "pay ₹100 or more", "spend at least ₹200", "pay ₹500
         * and get", "₹5,00,000 credited to your account in 10 minutes".
         */
        private val OFFERED = rx(
            "\\b(?:get|earn|win|avail|claim|grab|enjoy)\\s+(?:(?:up\\s?to|a|an|flat|extra|assured|instant|cashback|rewards?|of|worth)\\s+){0,4}$AMOUNT" +
                "|\\b(?:pay|spend|send|recharge)\\s+(?:for\\s+|with\\s+)?$AMOUNT\\s+(?:or\\s+(?:more|above)|and\\s+above|&\\s?above)\\b" +
                "|\\b(?:pay|spend|send)\\s+(?:at\\s?least|a\\s+minimum\\s+of|minimum|min\\.?)\\s+$AMOUNT" +
                "|\\b(?:pay|spend|send|recharge|add|load|invest|deposit|shop|order)\\s+(?:(?:for|with|your|a|any|bills?|rent|of)\\s+){0,4}$AMOUNT" +
                "(?=[^.!?\\n]{0,40}(?:,|\\s(?:and|to|&))\\s?(?:get|earn|win|receive|unlock)\\b)" +
                "|$AMOUNT\\s+credited(?:\\s+(?:to|in|into)\\s+your\\s+(?:bank\\s+)?(?:account|a/c|wallet))?" +
                "(?=\\s+(?:with)?in\\s+(?:just\\s+)?(?:\\d+|a\\s+few)\\s?(?:sec|min|hour|hr)|\\s+on\\s+(?:your\\s+)?(?:first|next|every|each)\\b" +
                "|[.!,]?\\s+(?:(?:check|see)\\s+(?:your\\s+)?eligibility|apply\\s+now)\\b)",
        )

        private const val MONTH_NAME =
            "(?:jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sept?(?:ember)?|oct(?:ober)?" +
                "|nov(?:ember)?|dec(?:ember)?)"

        /** A time a total is over: "this month", "in the last 30 days", "in November" (not "in March Cafe"). */
        private const val OVER_A_TIME =
            "(?:so\\s+far\\b|(?:in\\s+)?(?:this|last|the\\s+(?:last|past))\\s+(?:\\d+\\s+)?(?:days|week|month|year)|in\\s+$MONTH_NAME\\b(?!\\s(?-i:\\p{Lu}\\p{Ll})))"

        /**
         * What was spent over a time, or before, not one payment now: "across 42 payments", "to 214 people", "You paid ₹24,310 in
         * November", "You paid ₹12,000 to Suresh Kumar last month", "Last month you paid", "₹24,310 spent this month".
         */
        private val TOTAL = rx(
            "\\b(?:across|over|in)\\s+\\d+\\s+(?:upi\\s+)?(?:payments|transactions|txns)\\b" +
                "|\\byou(?:['’]ve|\\s+have)?\\s+(?:spent|paid|sent|received)\\s+(?:a\\s+total\\s+of\\s+)?$AMOUNT\\s+$OVER_A_TIME" +
                "|\\b(?:spent|paid|sent|received)\\s+$AMOUNT\\s+(?:to|at|from|on)\\s+(?:(?!\\bfor\\b)[^\\n.!?]){1,60}?\\s$OVER_A_TIME" +
                "|\\b(?:last|this|past)\\s+(?:week|month|year),?\\s+you(?:['’]ve|\\s+have)?\\s+(?:already\\s+)?(?:spent|paid|sent|received)\\b" +
                "|$AMOUNT\\s+(?:to|at|with|across|from)\\s+\\d+\\s+(?:people|persons|payees|contacts|friends|merchants|shops|places)\\b" +
                "|$AMOUNT\\s+(?:spent|paid|sent|received)\\s+$OVER_A_TIME|\\btotal\\s+(?:spent|spends?|spending|expenses?)\\b",
        )

        /** A summary of many payments: "Your November summary", "Get monthly summary on iMobile", "Your 2026 rewind". */
        private val SUMMARY = rx(
            "\\b(?:daily|weekly|monthly|yearly|annual|spends?|spending|expenses?|$MONTH_NAME)\\s+(?:spends?\\s+|spending\\s+|expenses?\\s+)?(?:summary|recap|report|round-?up)\\b" +
                "|\\b(?:your|20\\d\\d)\\s+(?:\\w+\\s+){0,2}(?:rewind|recap|wrapped)\\b|\\byear\\s+in\\s+review\\b",
        )

        /** Right after an amount: it is still to be paid. */
        private val DUE_AFTER = rx("^\\s?(?:/-)?\\s?(?:is\\s+|was\\s+)?(?:now\\s+)?(?:over)?due\\b")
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

        /** A line that says who paid, when it is not "You": "Rahul Menon paid ₹900 for Dinner", "I paid ₹500 to". */
        private val OTHER_PAID = Regex(
            "(?:^|\\n)(I|We|\\p{Lu}[\\p{L}\\p{M}.'’-]*(?: \\p{Lu}[\\p{L}\\p{M}.'’-]*){0,3}) (?:(?:has|have|just) ){0,2}(?:paid|sent|transferred) (?!you\\b)",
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

        /** A payment towards a credit card's bill ("towards your HDFC Bank Credit Card", "paid to HDFC Bank Credit Card", "credit card bill"). */
        private val CARD_BILL_PAYMENT = rx(
            "\\b(?:towards|paid\\s+to)\\s+(?:the\\s+|your\\s+)?(?:(?!(?:using|with|via|from|by|through|on|at|for)\\b)\\p{L}+\\s+){0,4}credit\\s?card\\b|\\bcredit\\s?card\\s+(?:bill|dues?|payment)\\b" +
                "|\\bcard\\s+bill\\b",
        )

        /** Words right before the amount that make it a win: "won ₹25", "cashback of ₹25", "earned a reward of ₹10". */
        private val WON_BEFORE = rx("\\b(?:won|unlocked|earned|cashback|rewards?)[ \\t]+(?:(?:a|an|of|worth|cashback|reward)[ \\t]+){0,3}$")

        /** Words right after the amount that make it a win: "₹25 cashback", "₹10 reward", "₹5 scratch card". */
        private val WON_AFTER = rx("^(?: ?/-)? ?(?:cashback|rewards?|scratch ?card)\\b")
        private const val WON_REACH = 40

        /**
         * Who paid, at the start of a line: "Rahul Menon paid you ₹200.00". The name and "paid you" stand on one line: in a
         * chat the sender is the title and "Paid you ₹1,200" is what they wrote, which names nobody (W14 review, BW14a-3).
         */
        private val PAYER = rx("(?:^|\\n)(\\p{L}[\\p{L}\\p{M}.'’ -]{0,58}?)[ \\t]+(?:has[ \\t]+)?$PAYMENT_TO_YOU")

        /** The same for "Rahul Menon transferred ₹500 to your account" ([toYou]). */
        private val PAYER_TO_YOU = rx("(?:^|\\n)(\\p{L}[\\p{L}\\p{M}.'’ -]{0,58}?)[ \\t]+(?:has[ \\t]+)?(?:paid|sent|transferred)\\s+$AMOUNT\\s+to\\s+you[^\\n]*")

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
        private val NARRATION = rx("\\b(?:UPI|NEFT|IMPS|RTGS)/")

        /** HDFC's email: the name printed after the UPI address, "to VPA rahul.menon@okaxis RAHUL MENON on 16-11-26". */
        private val VPA_NAME = rx("\\bVPA\\s+[A-Za-z0-9._-]+@[A-Za-z][A-Za-z0-9]+\\s+(\\p{L}[\\p{L}\\p{M}.'’ -]{1,40}?)\\s+on\\b")

        /** ICICI's payee line: "Info: SWIGGY." Only a plain name ends the line or sentence; narrations are left to the SMS rules. */
        private val INFO = rx("\\bInfo\\s?[:\\-]\\s?(\\p{L}[\\p{L}\\p{M}0-9&'’ -]{1,40}?)\\s?(?:[.,;\\n]|$)")

        /** "Your UPI transaction reference number is 632011112222." */
        private val REFERENCE_IS = rx("\\breference\\s+(?:number|no\\.?|id)\\s+(?:is\\s+)?[:#]?\\s?([A-Z0-9]{6,25})(?![A-Za-z0-9])")
        private val DIGITS4 = Regex("(?:\\D*\\d){4}")

        /**
         * Words after a payee that are not part of its name: "Payment of ₹500 to Swiggy successful", "Paid to Rahul
         * Menon ₹40" (the rupee sign is read as "Rs").
         */
        private val NAME_TAIL = rx("\\s+(?:successful(?:ly)?|done|completed?|Rs\\.?|INR|Rupees)$")

        private val MONTH = rx("$MONTH_NAME\\.?")
    }
}
