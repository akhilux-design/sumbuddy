package com.expenses.parser

/**
 * The payment alerts known word for word (1.0.0). An alert is plain only when the whole notification, title and text, is
 * one of these forms: the names, the amount, the digits and the UPI ID are its only free parts. Then the form itself is the
 * reading ([ParsedPayment.plain]), and none of [NotificationParser]'s rules is asked. One line more, whatever it says and wherever
 * the notification shows it ([AppNotification.alsoShown]), and the alert is not plain: no source shows such a line, and it may say
 * that the payment failed ("Note: Payment failed").
 *
 * Each form is one that other open-source projects report as read off a real phone; none was checked on a phone for this
 * app yet, and an app may change its words at any time. A changed wording only stops being plain. Anything else that reads
 * as a payment is still listed, but does nothing by itself: a text nobody has reported may be an offer, a question or
 * someone else's payment that the rules read wrongly. So no form is widened by likeness ("Sent using PhonePe UPI" has no
 * source). To add one, get the exact title and text from a phone first.
 *
 * - **Google Pay**, money in: "Rahul Menon paid you ₹200.00", then "Tap to view.", "Payment from PhonePe" or "Sent using
 *   Paytm UPI". An autopay that ran: "Payment successful", then "Payment for Autopay of ₹149.00 to NETFLIX was successful.
 *   Tap to view." It posts nothing for an ordinary payment sent.
 * - **PhonePe**, money in: "Money received", then "RAHUL MENON has sent ₹300 to your bank account HDFC Bank-4521".
 * - **BHIM**, money in: "Bharat Interface for Money", then "Received INR 300 in your HDFC Bank account(XX4521) from RAHUL MENON
 *   (rahul@okaxis). For further details, please check the transaction history on your BHIM app."
 */
internal object PlainForms {
    /** An alert is short; a longer text is none of the forms. */
    private const val LIMIT = 600

    /** The payment [notification] tells of when it is plain, or null. */
    fun read(notification: AppNotification): ParsedPayment? {
        if (notification.knownAs.isEmpty() || notification.title.length + notification.text.length > LIMIT) return null
        if (notification.alsoShown.isNotBlank()) return null
        val title = Classifier.normalise(notification.title)
        val text = Classifier.normalise(notification.text)
        val form = FORMS.firstOrNull { it.app in notification.knownAs && it.title.matches(title) && it.text.matches(text) } ?: return null
        val facts = form.read(form.title.matchEntire(title)!!.groupValues, form.text.matchEntire(text)!!.groupValues)
        val amount = Amounts.minorOf(facts.amount, MoneySigns.INR)
        val name = facts.name.takeIf { isName(it) && (form.direction == Direction.DEBIT || isPayer(it)) }?.let(Parties::clean)
        if (amount == null || amount <= 0 || name == null) return null
        // Two digits ("XX12") do not tell one account from another.
        val digits = facts.digits?.takeIf { it.length > 2 }
        return ParsedPayment(
            direction = form.direction,
            amountMinor = amount,
            counterparty = name,
            vpa = facts.vpa,
            bank = facts.bank?.let { Banks.fromText(it, Banks.PAYMENT_APPS) },
            instrumentType = if (digits != null) InstrumentType.BANK_ACCOUNT else InstrumentType.UNKNOWN,
            instrumentLast4 = digits,
            channel = form.channel,
            referenceId = null,
            balanceMinor = null,
            occurredAtMillis = notification.postedAtMillis,
            confidence = Confidence.HIGH,
            plain = true,
        )
    }

    /** The free parts of a form, as printed. */
    private class Facts(
        val amount: String,
        val name: String,
        val bank: String? = null,
        val digits: String? = null,
        val vpa: String? = null,
    )

    /** One form of [app]: its whole title and its whole text, and where the free parts stand in them. */
    private class Form(
        val app: KnownApp,
        val direction: Direction,
        val channel: Channel,
        val title: Regex,
        val text: Regex,
        val read: (title: List<String>, text: List<String>) -> Facts,
    )

    /** The number of a rupee amount; [Classifier.normalise] writes "₹" as "Rs". */
    private const val NUMBER = "(\\d[\\d,]{0,12}(?:\\.\\d{1,2})?)"
    private const val NAME = "(\\S(?:[^\\n]{0,58}\\S)?)"

    /** The name of a bank: words in capitals and "of", and never a word more. */
    private const val BANK = "(\\p{Lu}[\\p{L}.&-]{0,24}(?: (?:of|[\\p{Lu}&][\\p{L}.&-]{0,24})){0,5}?)"
    private const val DIGITS = "(?:X{1,8}|\\*{1,8})?(\\d{2,4})"
    private const val UPI_ID = "([A-Za-z0-9._-]{2,64}@[A-Za-z][A-Za-z0-9.]{1,30})"

    private val FORMS = listOf(
        Form(
            KnownApp.GOOGLE_PAY, Direction.CREDIT, Channel.UPI,
            Regex("$NAME paid you Rs $NUMBER"), Regex("Tap to view\\.?|Payment from PhonePe|Sent using Paytm UPI"),
        ) { title, _ -> Facts(amount = title[2], name = title[1]) },
        Form(
            KnownApp.GOOGLE_PAY, Direction.DEBIT, Channel.AUTOPAY,
            Regex("Payment successful"), Regex("Payment for Autopay of Rs $NUMBER to $NAME was successful\\. Tap to view\\.?"),
        ) { _, text -> Facts(amount = text[1], name = text[2]) },
        Form(
            KnownApp.PHONEPE, Direction.CREDIT, Channel.UPI,
            Regex("Money received"), Regex("$NAME has sent Rs $NUMBER to your bank account $BANK-$DIGITS\\.?"),
        ) { _, text -> Facts(amount = text[2], name = text[1], bank = text[3], digits = text[4]) },
        Form(
            KnownApp.BHIM, Direction.CREDIT, Channel.UPI,
            Regex("Bharat Interface for Money"),
            Regex(
                "Received INR $NUMBER in your $BANK account ?\\($DIGITS\\) from $NAME \\($UPI_ID\\)\\." +
                    " For further details, please check the transaction history on your BHIM app\\.?",
            ),
        ) { _, text -> Facts(amount = text[1], name = text[4], bank = text[2], digits = text[3], vpa = text[5]) },
    )

    /**
     * One word of a name as the apps print it: in capitals, in a script that has none, or a number ("Rahul", "7", "&"). An apostrophe
     * stands after one letter ("D'Souza", "O'Brien") or before a last "s" ("Domino's"), so "Hasn't" is no name.
     */
    private val NAME_WORD = Regex(
        "(?:\\p{L}['’])?[\\p{Lu}\\p{Lt}\\p{Lo}\\p{N}&(][\\p{L}\\p{M}\\p{N}.,&/()-]*(?:['’][sS]\\)?)?",
    )

    /**
     * What a shop that was paid may be called and the one person who paid is not: a number first ("7 Eleven", but "3 Friends Rahul"),
     * two names in one ("Chai & Co", but "Rahul & Priya"), or a possessive ("Domino's", but "Rahul's Friend").
     */
    private val NOT_A_PAYER = Regex("^\\P{L}*\\p{N}|[&,]|['’][sS]\\b")

    /**
     * Words of a sentence or of money. A "name" that holds one may be a sentence in capitals that says that nothing was paid, or that
     * someone else paid, or some other time ("Remind Rahul", "Everyone Except Meera", "Last November Rahul"), so the alert asks. A real
     * name that holds one asks too, which costs a tap. "UPI Lite" and a wallet are the person's own money.
     *
     * No such list is ever whole ("Rahul Supposedly"), so nothing may be done because a name passes it: the app does by itself only what
     * the person said of that very name, by the friend's own name or by a rule for the payer or the payee.
     */
    private val NOT_IN_A_NAME = Regex(
        "\\b(?:rs|inr|rupees?|money|cash|cashback|amount|payments?|refund(?:ed)?|rewards?|offers?|upi|lite|wallet|autopay" +
            "|paid|pays?|sent|sends?|received|owes?|owed|wants?|wanted|has|have|had|hasnt|havent|did|didnt|does|doesnt|do|dont|is|isnt|was|wasnt|were|be|been" +
            "|will|wont|would|shall|should|could|couldnt|can|cannot|cant|must|might|may|not|never|no|yet|almost|nearly|hardly|barely|just|only|still|already|again" +
            "|nahi|nahin|nhi" +
            "|i|you|your|he|she|we|they|it|this|that|who|whoever|whom|whose|what|whatever|which|why|how|however|where|wherever|if|when|whenever|once|until|till" +
            "|unless|after|before|because|since|while|though|provided|providing" +
            "|although|whether|than|and|or|nor|but|except|excluding|besides|instead|without|with|from|for|to|by|in|on|at|then|so|as" +
            "|everyone|everybody|anyone|anybody|someone|somebody|nobody|none|all|both|either|neither|others?|friends?" +
            "|suppose|supposing|imagine|pretend|assume|assuming|say|says|said|tell|tells|told|ask|asks|asked|remind|remember|reminder|wait|waiting|check|see|let" +
            "|make|confirm|verify|maybe|perhaps|probably|hopefully|hope|promised?|refused?|forgot|tried|try|planned|expected|scheduled|upcoming|awaiting|awaited" +
            "|unpaid|due|overdue|pending|hold|delayed|blocked|stopped|bounced|expired|failed|failure|unsuccessful|declined?|denied|rejected?|cancell?ed|reversed|returned" +
            "|today|tonight|tomorrow|yesterday|soon|later|ago|last|next|previous(?:ly)?|earlier|now|never|always|often|sometimes?|someday|days?|weeks?|months?|years?" +
            "|january|february|march|april|june|july|august|september|october|november|december" +
            "|hi|hello|hey|dear|test|example|fake|request(?:ed)?)\\b",
        RegexOption.IGNORE_CASE,
    )

    private fun isName(name: String): Boolean = name.split(' ').all(NAME_WORD::matches) && !NOT_IN_A_NAME.containsMatchIn(name)

    /** True for a [name] of one person who paid ([NOT_A_PAYER]). */
    private fun isPayer(name: String): Boolean = !NOT_A_PAYER.containsMatchIn(name)
}
