package com.expenses.parser

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/**
 * Turns a notification of a listed app (an email app, a payment app or a bank app) into a [ParseResult] (1.0.0,
 * build/keep/v1.0.0/spec.md b3). Pure Kotlin, no Android classes, no I/O, no logging of the text. Holds no mutable
 * state, so one instance can be shared between threads.
 *
 * It reads amounts, payees, accounts and cards, channels, dates and the skip reasons as [SmsParser] does, with these
 * differences:
 *
 * - **No sender gate.** [SmsParser]'s gate only knows SMS headers. An email instead is read only when its title (the
 *   sender's name) or its text names a bank ([Banks.fromText]); otherwise it is `Skipped(NOT_FINANCIAL)`. A payment
 *   app ([Banks.PAYMENT_APPS]) is not a bank here either: a shop's receipt or a friend's email naming one is skipped.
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
 *   summary or an offer in another line beside a finished payment takes nothing from it.
 * - **Direction:** money in for "paid you" ("Rahul Menon paid you ₹200.00"), "received" and "credited to your"; money
 *   out for "paid", "sent", "debited", "spent" and "payment of ... successful", besides every SMS word.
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
        val title = Classifier.normalise(cut(notification.title, TITLE_LIMIT))
        val paragraphs = PARAGRAPH_BREAK.split(cut(notification.text, TEXT_LIMIT)).map(Classifier::normalise).filter { it.isNotEmpty() }
        if (title.isEmpty() && paragraphs.isEmpty()) return ParseResult.Skipped(SkipReason.NOT_FINANCIAL)
        val whole = (listOf(title) + paragraphs).filter { it.isNotEmpty() }.joinToString("\n")

        // An email is read only when it is a bank's alert; nothing of any other email goes further. A payment app it names
        // (a shop's receipt "paid using Paytm UPI", a friend's "Send via PhonePe") is not a bank.
        val namedBank = Banks.fromText(whole, Banks.PAYMENT_APPS)
        if (notification.kind == AppKind.EMAIL && namedBank == null) return ParseResult.Skipped(SkipReason.NOT_FINANCIAL)
        if (HIDDEN.containsMatchIn(whole)) return ParseResult.Unreadable(HINT_HIDDEN)

        val alert = withoutUnfinished(alertOf(title, paragraphs))
        val skipText = Classifier.withoutSafetyFooters(alert)
        val completed = Classifier.completedAction(skipText) ?: paymentDone(skipText)
        Classifier.earlySkip(skipText, completed)?.let { return ParseResult.Skipped(it) }
        if (notDone(skipText)) return ParseResult.Skipped(SkipReason.FAILED)
        if (isOffer(skipText)) return ParseResult.Skipped(SkipReason.PROMOTION)
        if (isRecap(skipText)) return ParseResult.Skipped(SkipReason.NOT_FINANCIAL)
        if (notification.kind == AppKind.PAYMENT_APP && isSomeoneElsesPayment(skipText)) return ParseResult.Skipped(SkipReason.NOT_FINANCIAL)
        if (completed?.strong != true && PENDING.containsMatchIn(skipText)) return ParseResult.Skipped(SkipReason.REQUEST)
        if (Classifier.isSelfTransfer(skipText)) return ParseResult.Skipped(SkipReason.SELF_TRANSFER)
        val bank = namedBank ?: notification.bankHint
        if (CardBills.read(alert, bank, zone) != null) return ParseResult.Skipped(SkipReason.BALANCE_INFO)
        if (Classifier.isUpcoming(skipText, completed)) return ParseResult.Skipped(SkipReason.UPCOMING)

        val direction = direction(alert)
        val read = when {
            direction == null ->
                ParseResult.Skipped(if (Classifier.mentionsBalance(alert)) SkipReason.BALANCE_INFO else SkipReason.NOT_FINANCIAL)
            else -> {
                val amount = Amounts.payment(alert, Amounts.all(alert))
                when {
                    amount == null -> ParseResult.Unreadable(HINT_AMOUNT)
                    direction != Direction.DEBIT && isWon(alert, amount) -> ParseResult.Skipped(SkipReason.REWARD_POINTS)
                    else -> ParseResult.Payment(payment(notification, whole, alert, direction, amount, bank))
                }
            }
        }
        // Points are not money (RealMoney), as for SMS: money in whose amount is labelled as points, unless a bank sent
        // it, or a notification that was not a payment and moves only points.
        val points = if (read is ParseResult.Payment) {
            read.payment.direction == Direction.CREDIT && !fromBank(notification, title) && RealMoney.amountIsPoints(alert)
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
        val read = Instruments.read(whole, bank, direction)
        // "Payment of ₹12,345 towards your HDFC Bank Credit Card XX4521 successful" (CRED, a bank app): the card is the
        // one paid, not the one paid with, and the account the money left is not printed.
        val paysCard = read.last4.takeIf {
            direction == Direction.DEBIT && read.type == InstrumentType.CREDIT_CARD && CARD_BILL_PAYMENT.containsMatchIn(whole)
        }
        val instrument = if (paysCard != null) Instrument(InstrumentType.UNKNOWN, null) else read
        val paidFrom = if (paysCard != null) notification.bankHint else bank
        // A card bill paid is not paid by card: the card words of the text name the card paid.
        val channelRead = Channels.read(whole, instrument.type).let { if (paysCard != null && it == Channel.CARD) Channel.UNKNOWN else it }
        val channel = if (channelRead == Channel.UNKNOWN && notification.kind == AppKind.PAYMENT_APP) Channel.UPI else channelRead
        val vpa = Parties.vpa(whole, direction)
        val counterparty = if (channel == Channel.ATM || paysCard != null) null else counterparty(whole, direction)
        val payeeRead = counterparty != null || vpa != null || paysCard != null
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
            paysCardLast4 = paysCard ?: Instruments.paidCard(whole, instrument, direction),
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
     */
    private fun direction(text: String): Direction? {
        val sides = Classifier.sides(text)
        val moneyOut = listOfNotNull(sides.debit, Classifier.firstDone(MONEY_OUT, text)?.range?.first, paymentSuccessful(text)?.range?.first).minOrNull()
        val moneyIn = listOfNotNull(
            sides.credit,
            Classifier.firstDone(PAID_YOU, text)?.range?.first,
            if (BILLER_WORDS.containsMatchIn(text)) null else Classifier.firstDone(RECEIVED, text)?.range?.first,
        ).minOrNull()
        return when {
            moneyOut == null && moneyIn == null -> null
            moneyIn == null -> Direction.DEBIT
            moneyOut == null -> Direction.CREDIT
            moneyIn <= moneyOut -> Direction.CREDIT
            else -> Direction.DEBIT
        }
    }

    /**
     * A finished payment in the words of an app or an email ("Payment of ₹500 to Swiggy successful", "Rahul Menon paid
     * you", "has been used for a transaction of INR 180.00"), when no SMS word is tied to an amount. A finished payment
     * is not an offer because it mentions one.
     */
    private fun paymentDone(text: String): Classifier.Completed? =
        (Classifier.firstDone(PAID_YOU, text) ?: paymentSuccessful(text) ?: Classifier.firstDone(USED_FOR, text))
            ?.let { Classifier.Completed(it.range.first, "paid") }

    /**
     * The first "Payment of ₹500 to Swiggy successful", or null. Not when its sentence only speaks of one: "once your payment
     * is successful", "Get your recharge done", or asks: "Was your payment successful?".
     */
    private fun paymentSuccessful(text: String): MatchResult? = PAYMENT_SUCCESSFUL.findAll(text).firstOrNull {
        Classifier.isDone(text, it.range.first) && !SPEAKS_OF_ONE.containsMatchIn(sentenceBefore(text, it.range.first)) &&
            SENTENCE_END.find(text, it.range.last + 1)?.value != "?"
    }

    /**
     * True when the alert says that the payment did not happen ([NOT_DONE]). Left out are words that ask or advise ("If you
     * haven't made this payment, call", "Didn't make this payment?", "Never pay anyone to receive money") and those about the
     * person's profile ("Your KYC is not completed"): none of them says anything of the payment.
     */
    private fun notDone(text: String): Boolean = NOT_DONE.findAll(text).any { match ->
        val end = SENTENCE_END.find(text, match.range.last + 1)
        val said = sentenceBefore(text, match.range.first) + match.value
        end?.value != "?" && !ADVICE.containsMatchIn(said) && !TIP.containsMatchIn(said)
    }

    /**
     * [text] without the words that say when a payment would be finished, or that it is under way: "We'll tell you when it's
     * done", "was stopped before it completed", "is being processed". What is left says whether one was made.
     */
    private fun withoutUnfinished(text: String): String = text.replace(WOULD_BE_DONE, "").replace(UNDER_WAY, "")

    /** What [text] says before [at] in the same sentence or line. */
    private fun sentenceBefore(text: String, at: Int): String {
        val before = text.substring(0, at)
        return before.substring(SENTENCE_END.findAll(before).lastOrNull()?.let { it.range.last + 1 } ?: 0)
    }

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
        val end = SENTENCE_END.find(text, amount.end)?.range?.first ?: text.length
        val start = amount.start - sentenceBefore(text, amount.start).length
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
     * True when a line says that someone other than the person paid ("Rahul Menon paid ₹900 for Dinner", a group's news; "I
     * paid ₹500 to the driver", a friend's words). The line starts with a name in capitals, or "I" or "We", with no word of
     * what was paid ("Electricity Bill paid ₹1,200", "Netflix paid ₹199"), and does not say it was the person's own account
     * ("from HDFC Bank"). A line after the payment itself says nothing of it.
     */
    private fun isSomeoneElsesPayment(text: String): Boolean {
        val amountAt = Amounts.payment(text, Amounts.all(text))?.start ?: Int.MAX_VALUE
        return OTHER_PAID.findAll(text).any { match ->
            val name = match.groupValues[1]
            val rest = text.substring(match.range.last + 1).substringBefore('\n')
            match.range.first <= amountAt && !NOT_A_PERSON.containsMatchIn(name) && Banks.fromText(name) == null &&
                OWN_ACCOUNT.findAll(rest).none { it.groupValues[1].isEmpty() || Banks.fromText(it.groupValues[1], Banks.PAYMENT_APPS) != null }
        }
    }

    /** Cashback or a reward won: the amount itself is the cashback ("You won ₹25 cashback", "Cashback of ₹25 credited"). */
    private fun isWon(text: String, amount: Amount): Boolean =
        WON_BEFORE.containsMatchIn(text.substring(maxOf(0, amount.start - WON_REACH), amount.start)) ||
            WON_AFTER.containsMatchIn(text.substring(amount.end, minOf(text.length, amount.end + WON_REACH)))

    /**
     * The payee: who "paid you", the name after a UPI address ("to VPA rahul@okaxis RAHUL MENON on"), ICICI's "Info:
     * SWIGGY" ([infoName]), then the SMS rules. A month name ("on Nov 16") is not one.
     */
    private fun counterparty(text: String, direction: Direction): String? {
        val name = (if (direction == Direction.CREDIT) PAYER.find(text)?.groupValues?.get(1)?.let(Parties::clean) else null)
            ?: VPA_NAME.find(text)?.groupValues?.get(1)?.let(Parties::clean)
            ?: infoName(text, direction)
            ?: Parties.counterparty(text, direction)
        return name?.replace(NAME_TAIL, "")?.takeUnless { it.isEmpty() || MONTH.matches(it) }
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

    /** The SMS rule of the app (`SmsIngestPipeline.occurredAt`), with the post time in place of the SMS time. */
    private fun occurredAt(text: String, postedAtMillis: Long): Long {
        val printed = Dates.first(text)?.dateTime ?: return postedAtMillis
        val dateOnly = printed.toLocalTime() == LocalTime.MIDNIGHT
        val postedDay = Instant.ofEpochMilli(postedAtMillis).atZone(zone).toLocalDate()
        return if (dateOnly && printed.toLocalDate() == postedDay) postedAtMillis else Dates.toMillis(printed, zone)
    }

    private fun fromBank(notification: AppNotification, title: String): Boolean =
        notification.kind == AppKind.BANK_APP ||
            (notification.kind == AppKind.EMAIL && Banks.fromText(title, Banks.PAYMENT_APPS) != null)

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
         * nor a finished payment (spec.md b3).
         */
        private val PAYMENT_TO_YOU = "(?:\\bpaid\\s+you\\b|\\b(?:sent|transferred)\\s+you\\s+(?:$AMOUNT|money\\b))"
        private val PAID_YOU = rx(PAYMENT_TO_YOU)

        /**
         * Money in: "received" tied to the person or the amount: "You received ₹200", "Received ₹200 from", "₹200
         * received", "received from Rahul". Not "Swiggy received your payment" nor "your payment was received".
         */
        private val RECEIVED = rx(
            "\\byou(?:'ve|\\s+have)?\\s+received\\b|\\breceived\\s+(?:an?\\s+)?(?:(?:payment|amount|money)\\s+(?:of\\s+)?)?$AMOUNT" +
                "|$AMOUNT\\s(?:has been\\s|was\\s|is\\s)?received\\b|\\breceived\\s+from\\b",
        )

        /** A biller or a shop saying it received the person's money, which is not money in (as for SMS). */
        private val BILLER_WORDS = rx("\\b(?:premium|policy|bill(?!\\s*pay)|invoice|consumer|order)\\b")

        /**
         * "Payment of ₹500 to Swiggy successful", "Recharge successful": no money-in word, no "not" or "cancelled" and nothing
         * that says it is still under way ("almost", "processing", "scheduled") between the two, and a finished state at the
         * end: "done" and "complete" end the words ("Payment complete", "Payment done 🎉") or go on with how it was paid ("done by
         * UPI"), so "get it done in seconds" and "complete it before 6 PM" are not one (W14 review, BW14a-4 and 8).
         */
        private val PAYMENT_SUCCESSFUL = rx(
            "\\b(?:payment|transaction|txn|recharge)\\b" +
                "(?:(?!\\b(?:received|credited|refund(?:ed)?|failed|cancel\\w*" +
                "|(?-i:not|cannot|unable|almost|nearly|processing|in\\sprogress|pending|scheduled|initiated|requested|stopped|interrupted|paused))\\b|n['’]t\\b)[^\\n]){0,80}?" +
                "(?:\\bsuccessful(?:ly)?\\b|(?<!\\b(?:be|get)\\s)\\bcompleted\\b" +
                "|(?<!\\b(?:be|get|it|to)\\s)\\b(?:done|complete)\\b(?=\\s?(?:[^\\p{L}\\p{M}\\p{N}\\s?'’%]|\\n|$" +
                "|(?:to|for|via|using|with|on|at|from|through|thru|towards|against|Rs|INR)\\b|of\\s+$AMOUNT" +
                "|by\\s+(?!\\d|to(?:day|night|morrow)\\b|the\\b|end\\b|(?:mid)?night\\b|noon\\b|\\w+day\\b))))",
        )

        /** Words before "payment ... successful" in its sentence that make it a wish or a condition. */
        private val SPEAKS_OF_ONE = rx("\\b(?:if|once|when|until|unless|after)\\b|\\bget\\s+(?:[\\p{L}']+\\s+){0,3}$")

        /** Money out besides the SMS words: "paid" and "sent" (not to you), "debited", "spent" (and [paymentSuccessful]). */
        private val MONEY_OUT = rx("\\b(?:paid|sent)\\b(?!\\s+you\\b)|\\bdebited\\b|\\bspent\\b")

        /** A sentence or line ends here: "!", "?", a line break, or a full stop before a space or the end ("₹1.50" goes on). */
        private val SENTENCE_END = Regex("[!?\\n]|\\.(?!\\S)")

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

        /** What was spent over a time, not one payment: "across 42 payments", "You paid ₹24,310 in November", "₹24,310 spent this month". */
        private val TOTAL = rx(
            "\\b(?:across|over|in)\\s+\\d+\\s+(?:upi\\s+)?(?:payments|transactions|txns)\\b" +
                "|\\byou(?:['’]ve|\\s+have)?\\s+(?:spent|paid|sent|received)\\s+(?:a\\s+total\\s+of\\s+)?$AMOUNT\\s+$OVER_A_TIME" +
                "|$AMOUNT\\s+(?:spent|paid|sent|received)\\s+$OVER_A_TIME|\\btotal\\s+(?:spent|spends?|spending|expenses?)\\b",
        )

        /** A summary of many payments: "Your November summary", "Get monthly summary on iMobile". */
        private val SUMMARY = rx(
            "\\b(?:daily|weekly|monthly|yearly|annual|spends?|spending|expenses?|$MONTH_NAME)\\s+(?:spends?\\s+|spending\\s+|expenses?\\s+)?(?:summary|recap|report|round-?up)\\b",
        )

        /**
         * Where the money went or came from: "to Swiggy", "at SWIGGY", "from Rahul Menon" (group 1, read only when it is no
         * bank), a UPI ID, or the digits of an account ("XX4521").
         */
        private val OTHER_SIDE = Regex(
            "\\b(?:[Tt]o|[Aa]t|[Ff]rom|[Tt]owards|TO|AT|FROM)\\s(?:VPA\\s)?(\\p{Lu}[^\\n,.;:]{0,40})|\\w@\\w|(?:[Xx*•]\\s?|\\b[Ee]nding\\s(?:in\\s|with\\s)?)\\d{3,}",
        )

        /** A line that says who paid, when it is not "You": "Rahul Menon paid ₹900 for Dinner", "I paid ₹500 to". */
        private val OTHER_PAID = Regex(
            "(?:^|\\n)(I|We|\\p{Lu}[\\p{L}\\p{M}.'’-]*(?: \\p{Lu}[\\p{L}\\p{M}.'’-]*){0,3}) (?:(?:has|have|just) ){0,2}(?:paid|sent) (?!you\\b)",
        )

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

        /** A payment towards a credit card's bill ("towards your HDFC Bank Credit Card", "credit card bill"). */
        private val CARD_BILL_PAYMENT = rx(
            "\\btowards\\s+(?:the\\s+|your\\s+)?(?:\\p{L}+\\s+){0,4}credit\\s?card\\b|\\bcredit\\s?card\\s+(?:bill|dues?|payment)\\b" +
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
