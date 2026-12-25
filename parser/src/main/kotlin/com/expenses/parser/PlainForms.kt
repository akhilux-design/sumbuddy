package com.expenses.parser

/**
 * The payment alerts known word for word (1.0.0). An alert is plain only when the whole notification, title and text, is
 * one of these forms: the names, the amount, the digits, the UPI ID and the reference are its only free parts, and it may
 * add lines of a short list that say nothing about money ([QUIET]). Then the form itself is the reading
 * ([ParsedPayment.plain]), and none of [NotificationParser]'s rules is asked.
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
        val title = Classifier.normalise(notification.title)
        val lines = Classifier.normalise(notification.text).split('\n')
        val form = FORMS.firstOrNull { it.app in notification.knownAs && it.title.matches(title) && it.line.matches(lines.first()) }
        val facts = form?.let { it.read(it.title.matchEntire(title)!!.groupValues, it.line.matchEntire(lines.first())!!.groupValues) } ?: return null
        val more = lines.drop(1).map { line -> QUIET.firstNotNullOfOrNull { it.matchEntire(line) } ?: return null }
        // "From your ... account" says where the person's money left from.
        val from = more.firstOrNull { it.value.startsWith(FROM) }?.groupValues
        val amount = Amounts.minorOf(facts.amount, MoneySigns.INR)
        val name = facts.name.takeIf(::isName)?.let(Parties::clean)
        if (amount == null || amount <= 0 || name == null || (from != null && form.direction == Direction.CREDIT)) return null
        // Two digits ("XX12") do not tell one account from another.
        val digits = (facts.digits ?: from?.get(2))?.takeIf { it.length > 2 }
        return ParsedPayment(
            direction = form.direction,
            amountMinor = amount,
            counterparty = name,
            vpa = facts.vpa,
            bank = (facts.bank ?: from?.get(1))?.let { Banks.fromText(it, Banks.PAYMENT_APPS) },
            instrumentType = if (digits != null) InstrumentType.BANK_ACCOUNT else InstrumentType.UNKNOWN,
            instrumentLast4 = digits,
            channel = form.channel,
            referenceId = more.firstOrNull { it.value.startsWith(REFERENCE) }?.groupValues?.get(1),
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

    /** One form of [app]: its whole title and the whole first line of its text, and where the free parts stand in them. */
    private class Form(
        val app: KnownApp,
        val direction: Direction,
        val channel: Channel,
        val title: Regex,
        val line: Regex,
        val read: (title: List<String>, line: List<String>) -> Facts,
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
        ) { _, line -> Facts(amount = line[1], name = line[2]) },
        Form(
            KnownApp.PHONEPE, Direction.CREDIT, Channel.UPI,
            Regex("Money received"), Regex("$NAME has sent Rs $NUMBER to your bank account $BANK-$DIGITS\\.?"),
        ) { _, line -> Facts(amount = line[2], name = line[1], bank = line[3], digits = line[4]) },
        Form(
            KnownApp.BHIM, Direction.CREDIT, Channel.UPI,
            Regex("Bharat Interface for Money"),
            Regex(
                "Received INR $NUMBER in your $BANK account ?\\($DIGITS\\) from $NAME \\($UPI_ID\\)\\." +
                    " For further details, please check the transaction history on your BHIM app\\.?",
            ),
        ) { _, line -> Facts(amount = line[1], name = line[4], bank = line[2], digits = line[3], vpa = line[5]) },
    )

    private const val REFERENCE = "UPI "
    private const val FROM = "From "

    /** The lines a plain alert may add. The words of a note are the payer's own and say nothing of the payment. */
    private val QUIET = listOf(
        Regex("Tap to view(?: details)?\\.?"),
        Regex("${REFERENCE}Ref(?:erence)?\\.?(?: (?:No|ID|Number)\\.?)? ?:? ?(\\d{8,20})\\.?"),
        Regex("${FROM}your $BANK [Aa]ccount $DIGITS\\.?"),
        Regex("(?:Note|Message): [^\\n]{1,200}"),
    )

    /** One word of a name as the apps print it: in capitals, in a script that has none, or a number ("Rahul", "7", "&"). */
    private val NAME_WORD = Regex("[\\p{Lu}\\p{Lt}\\p{Lo}\\p{N}&(][\\p{L}\\p{M}\\p{N}.,'’&/()-]*")

    /** Words of a sentence or of money: a "name" that holds one may be a sentence with no name in it. */
    private val NOT_IN_A_NAME = Regex(
        "\\b(?:rs|inr|rupees?|paid|pay|sent|received|you|your|has|have|had|did|does|do|is|was|were|will|would|if|when|once|until|till|unless" +
            "|after|before|whether|nobody|someone|somebody|not|never|yet|reminder|request(?:ed)?|pending|failed|declined|cancelled)\\b",
        RegexOption.IGNORE_CASE,
    )

    private fun isName(name: String): Boolean = name.split(' ').all(NAME_WORD::matches) && !NOT_IN_A_NAME.containsMatchIn(name)
}
