package com.expenses.parser

/** Sender check, text normalisation, early skips and the direction of money. */
internal object Classifier {
    private val BUSINESS_SENDER = Regex("^(?:[A-Za-z]{2}-)?(?=[A-Za-z0-9]*[A-Za-z])[A-Za-z0-9]{3,9}(?:-[STPGstpg])?$")

    /** True for DLT business headers such as "VM-HDFCBK" or "JD-SBIINB-S"; false for phone numbers and short codes. */
    fun isBusinessSender(sender: String): Boolean = BUSINESS_SENDER.matches(sender.trim())

    /** Invisible format characters (zero-width space and joiners, BOM, soft hyphen). */
    private val FORMAT_CHARS = Regex("\\p{Cf}+")
    private val LINE_BREAKS = Regex("\\r\\n|[\\r\\u0085\\u2028\\u2029]")
    /** Every Unicode space separator (thin, hair, figure, ideographic, no-break...) plus tab, VT and FF. */
    private val SPACES = Regex("[\\t\\u000B\\f\\p{Zs}]+")
    private val LINE_RUNS = Regex(" ?\\n[\\n ]*")
    /** The Hindi rupee abbreviation, only when an ASCII amount follows ("रु.500"), so words such as "रुपये" stay intact. */
    private val HINDI_RUPEE = Regex("(?:रु|रू)\\.?\\s?(?=\\d)")

    /** One line per original line (blank lines dropped), single spaces, the rupee sign written as "Rs". */
    fun normalise(body: String): String =
        body.replace(FORMAT_CHARS, "")
            .replace(LINE_BREAKS, "\n")
            .replace("₹", " Rs ")
            .replace("₨", " Rs ")
            .let { if (it.contains('र')) it.replace(HINDI_RUPEE, " Rs ") else it }
            .replace(SPACES, " ")
            .replace(LINE_RUNS, "\n")
            .trim()

    private fun rx(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

    /** An amount as printed, used to tie an action word to money. */
    private val AMT = "(?<![A-Za-z])${Amounts.TOKEN}\\.?\\s?:?\\s?\\d[\\d,]{0,15}(?:\\.\\d{1,3})?(?:/-)?"

    /**
     * Safety footers ("Never share your OTP with anyone", "Do not disclose ...") are removed before the skip checks,
     * so a footer word cannot turn a real payment into an OTP or promotion.
     */
    private val SAFETY_FOOTER = rx(
        "\\b(?:never|do\\s+not|don['’]?t|dont|pls\\s+do\\s+not|please\\s+do\\s+not)\\s+(?:ever\\s+)?" +
            "(?:share|disclose|reveal|tell|give|forward)\\b[^.!\\n]{0,120}",
    )

    fun withoutSafetyFooters(text: String): String = text.replace(SAFETY_FOOTER, " ")

    private const val CODE_WORD =
        "(?:otp|one[ -]?time[ -]?pass(?:word|code)|(?:verification|authentication|auth|secure|security|3d\\s?secure|confirmation)\\s+code|passcode)"

    /** Names of a code that banks also print in the footer of a payment ("we never ask for your One Time PIN"). */
    private const val PIN_WORD = "(?:one[ -]?time[ -]?pin|safe\\s?key\\s+code)"

    /** Any character inside one sentence: a full stop counts as the end only when a space or line break follows ("Rs.300" stays). */
    private const val GAP = "(?:[^.\\n]|\\.(?=\\S))"

    private val OTP = rx(
        "\\b$CODE_WORD\\b\\s?(?:\\(\\s?otp\\s?\\)\\s?)?(?:is|:|-|for|of)(?![a-z])" +
            "|\\b\\d{4,8}\\s(?:is\\s)?(?:the\\s|your\\s){0,2}$CODE_WORD\\b" +
            "|\\botp\\s?[-:]?\\s?(?:is\\s?)?\\d{4,8}\\b" +
            "|\\b$CODE_WORD\\b[^.\\n]{0,30}\\bis\\s?:?\\s?\\d{4,8}\\b" +
            "|\\bis\\s+your\\s+$CODE_WORD\\b",
    )

    /**
     * A one-time code in words 0.4.0 did not know ([PIN_WORD]), or far from its number ("OTP to authorise transaction of USD
     * 20.00 at STEAM on ICICI Bank Card XX9012 is 482913"). It counts only with the code itself beside it, and never in a
     * message that says money was debited or spent: there the words are a footer's ([earlySkip]).
     */
    private val OTHER_OTP = rx(
        "\\b$PIN_WORD\\b\\s?[-:]?\\s?(?:is\\s?:?\\s?)?\\d{4,8}\\b|\\b\\d{4,8}\\sis\\s(?:the\\s|your\\s){0,2}$PIN_WORD\\b" +
            "|\\b(?:$CODE_WORD|$PIN_WORD)\\b\\s?(?:\\(\\s?otp\\s?\\)\\s?)?(?:to|for)\\b$GAP{0,160}\\bis\\s?:?\\s?\\d{4,8}\\b",
    )

    private val PROMOTION = rx(
        "\\bpre-?\\s?approved\\b|\\bT\\s?&\\s?C\\b|\\boffers?\\b|\\bapply now\\b|\\buse code\\b|\\bflat\\b.{0,20}\\boff\\b" +
            "|\\b\\d{1,2}\\s?%\\s?(?:instant\\s)?(?:off|discount|cashback)\\b|\\bconvert\\b.{0,80}\\bemis?\\b" +
            "|\\b(?:get|win|earn)\\b.{0,25}\\b(?:cashback|rewards?|prizes?|scratch card)\\b|\\bmissed call\\b|\\bcoupon\\b" +
            "|\\b(?:instant|personal|pre-?approved|quick)\\s+(?:personal\\s+)?loan\\b|\\bloan\\s+of\\s+up\\s?to\\b" +
            "|\\brefer(?:\\s+a)?\\s+friends?\\b|\\breferral\\b|\\bhurry\\b|\\blimited period\\b|\\bknow more\\b|\\bclick here\\b",
    )

    private val FAILED = rx(
        "(?<!reversal of )(?<!refund of )(?<!refund for )(?<!\\bfor )(?<!against )(?<!towards )\\bfailed\\b" +
            "|\\bdeclined\\b|\\bunsuccessful\\b|\\bnot successful\\b|\\bcould not be (?:completed|processed)\\b" +
            "|\\bnot (?:been )?processed\\b|\\brejected\\b|\\btimed?[ -]?out\\b|\\bwill be reversed\\b" +
            "|\\b(?:has been|is|was) reversed\\b(?!\\s+(?:to|in|into|back)\\b)",
    )

    private val REQUEST = rx(
        "\\bcollect request\\b|\\b(?:payment|money)\\s+request\\b|\\bhas requested\\b|\\bis requesting\\b" +
            "|\\brequest(?:ed|s|ing)?\\s+(?:for\\s+|of\\s+)?(?:Rs|INR)\\b" +
            "|\\b(?:mandate|autopay|e-?mandate|standing instruction)\\b.{0,80}\\b(?:created|set\\s?up|registered|activated)\\b" +
            "|\\bUMN\\b",
    )

    private val UPCOMING = rx(
        "\\b(?:will|shall|would|to|can|could|may|might)\\s+(?:be|get)\\s+(?:auto-?)?" +
            "(?:debited|deducted|charged|paid|credited|refunded|transferred|added|disbursed|deposited|processed|sent)\\b" +
            "|\\bupcoming\\b|\\bis due\\b|\\bdue (?:on|date|by)\\b|\\b(?:is|has been|are) scheduled\\b|\\bscheduled (?:for|on)\\b" +
            "|\\bpayable by\\b|\\bpre-?debit\\b|\\breminder\\b",
    )

    /**
     * Substrings that every match of a skip pattern contains. A pattern runs only when one of them is in the lower-cased
     * text, which keeps ordinary payments from paying for every skip regex.
     */
    private class Gated(val regex: Regex, vararg val hints: String) {
        fun find(lower: String, text: String): MatchResult? = if (hints.any { lower.contains(it) }) regex.find(text) else null
        fun matches(lower: String, text: String): Boolean = find(lower, text) != null
    }

    private val OTP_GATE = Gated(OTP, "otp", "pass", "code")
    private val OTHER_OTP_GATE = Gated(OTHER_OTP, "otp", "pass", "code", "pin")
    private val PROMOTION_GATE = Gated(
        PROMOTION, "approved", "t&c", "t & c", "offer", "apply now", "use code", "flat", "%", "convert", "get", "win", "earn",
        "missed call", "coupon", "loan", "refer", "hurry", "limited period", "know more", "click here",
    )
    private val FAILED_GATE = Gated(FAILED, "fail", "declin", "success", "could not", "process", "reject", "time", "reversed")
    private val REQUEST_GATE = Gated(REQUEST, "request", "mandate", "autopay", "standing", "umn")
    private val UPCOMING_GATE = Gated(UPCOMING, "be ", "get ", "upcoming", "due", "schedul", "payable", "debit", "reminder")

    private const val LITE = "\\bupi\\s?lite\\b"
    private const val TOP_UP = "(?:top[- ]?ups?|topped[- ]up|auto[- ]?top[- ]?up|load(?:ed|ing)?|add(?:ed|ing)?\\s+money|added|recharged?)"

    /**
     * Money moved between the user's own places, which is not spending: a UPI Lite top-up (in either word order,
     * including auto top-up), the UPI Lite balance going back to the bank, and money loaded into the user's own
     * wallet. A spend paid from UPI Lite or a wallet has no top-up word and is still read as a payment.
     */
    private val SELF_TRANSFER = rx(
        "$LITE$GAP{0,40}\\b$TOP_UP\\b|\\b$TOP_UP\\b$GAP{0,40}$LITE" +
            "|\\b(?:from|of)\\s+(?:your\\s+)?$LITE(?:\\s+(?:account|balance|wallet))?$GAP{0,60}\\b(?:credited|transferred|moved|returned)\\b" +
            "|$LITE$GAP{0,40}\\b(?:disabled|deactivated|closed)\\b" +
            "|(?<!cashback\\s)(?<!refund\\s)\\b(?:added|loaded|topped[- ]up)\\s+(?:to|in|into)\\s+(?:your\\s+)?(?:[A-Za-z]+\\s){0,2}wallet\\b" +
            "|\\bwallet\\s+(?:top[- ]?up|load|recharge)\\b|\\b(?:add|load)\\s+money\\s+(?:to|in|into)\\s+(?:your\\s+)?(?:[A-Za-z]+\\s){0,2}wallet\\b",
    )
    private val SELF_TRANSFER_GATE = Gated(SELF_TRANSFER, "lite", "wallet")
    /** Cashback, refunds and rewards that land in a wallet are real income, not a top-up. */
    private val WALLET_INCOME = rx("\\b(?:cashback|refund(?:ed)?|reward|reversal|reversed)\\b")

    /**
     * A payment made with UPI Lite ("Paid Rs 20 via UPI Lite", "Rs 50 spent from your UPI Lite"). It is spending even
     * when the message also invites the user to top up ("Top up your UPI Lite now").
     */
    private val SPEND_WITH_LITE = rx(
        "\\b(?:via|using|through|with)\\s+(?:your\\s+)?$LITE" +
            "|\\b(?:paid|spent|sent|debited)\\b$GAP{0,60}\\bfrom\\s+(?:your\\s+)?$LITE(?!$GAP{0,40}\\b(?:to|into)\\s+(?:your\\s+)?(?:bank|a/c|account)\\b)",
    )

    /** True when the message moves money between the user's own accounts or wallets (see [SkipReason.SELF_TRANSFER]). */
    fun isSelfTransfer(text: String): Boolean {
        val lower = text.lowercase()
        if (!SELF_TRANSFER_GATE.matches(lower, text)) return false
        if (lower.contains("lite")) return !SPEND_WITH_LITE.containsMatchIn(text)
        return !WALLET_INCOME.containsMatchIn(text)
    }

    /**
     * A biller or merchant confirming the user's payment: "Payment of Rs 599 received for mobile 98XXXXXX10",
     * "Recharge of Rs 299 successful", "We have received premium of Rs 8,214", "Thank you for your payment of Rs 1,450".
     * Checked only for senders that are not banks, so a bank's "payment received towards your credit card" is kept.
     */
    private val BILLER_CONFIRMATION = rx(
        "\\b(?:payment|premium|recharge|amount|bill(?:\\s+payment)?)\\s+(?:of\\s+)?(?:Rs|INR)$GAP{0,60}\\b(?:received|successful|is\\s+successful|was\\s+successful|done|confirmed)\\b" +
            "|\\b(?:received|recd\\.?)\\s+(?:your\\s+|the\\s+)?(?:payment|premium|bill\\s+payment)\\b" +
            "|\\bthank(?:s| you) for (?:your |the |making (?:the |a )?)?(?:payment|recharge|bill payment)\\b" +
            "|\\b(?:payment|recharge|transaction)\\s+(?:is\\s+|was\\s+|has been\\s+)?successful\\b",
    )
    private val BILLER_RECEIPT_GATE = Gated(BILLER_CONFIRMATION, "received", "recd", "successful", "thank", "done", "confirmed")

    /** True when a non-bank sender confirms it received the user's payment (see [SkipReason.BILLER_RECEIPT]). */
    fun isBillerReceipt(text: String): Boolean = BILLER_RECEIPT_GATE.matches(text.lowercase(), text)

    private val BALANCE_INFO = rx("\\bbal\\b|balance|\\bstatement\\b|\\bstmt\\b|e-statement|\\bsummary\\b|\\bvaluation\\b")

    /** Words just before an action that make it hypothetical, negated or still to come ("will be debited", "if debited"). */
    private val NOT_DONE_BEFORE = rx("\\b(?:be|get|not|not been|if|already)\\s$")
    private const val NOT_DONE_REACH = 12

    /** True when no word just before [at] makes the action there hypothetical, negated or still to come. */
    fun isDone(text: String, at: Int): Boolean =
        !NOT_DONE_BEFORE.containsMatchIn(text.substring(maxOf(0, at - NOT_DONE_REACH), at))

    /** The first match of [regex] that is not hypothetical or negated. */
    fun firstDone(regex: Regex, text: String): MatchResult? = regex.findAll(text).firstOrNull { isDone(text, it.range.first) }

    /** Completed action words, with the shared word boundary factored out so most positions fail at once. */
    private const val PAST =
        "\\b(debited|credited|spent|withdrawn|deducted|paid|sent|received|refunded|reversed|transferred|added|deposited|disbursed|used)\\b"
    /** The word that ties an amount printed after it: "debited by Rs 450", "Paid Rs 20", "used for INR 3,450". */
    private val PAST_BEFORE_AMOUNT = rx("$PAST\\s+(?:with\\s+|by\\s+|for\\s+|of\\s+)?(?:an?\\s+amount\\s+of\\s+)?$")
    private val PAST_WORD = rx(PAST)
    /** How far after an amount its action word may be ("EMI of Rs 12,345 for Home Loan A/c XX8890 debited"). */
    private const val AFTER_REACH = 60
    private const val BEFORE_REACH = 40
    private val SENTENCE_END = Regex("[!?\\n]|\\.(?!\\S)")
    private val HINDI_PAST = Regex("डेबिट|जमा")
    /** Bank words strong enough to override a request or mandate mention. */
    private val STRONG = setOf("debited", "credited", "spent", "withdrawn", "deducted")

    /** A completed payment action tied to an amount: where it starts and the action word. */
    class Completed(val start: Int, val word: String) {
        /** A bank word strong enough to override a request or mandate mention ("debited", "credited"). */
        val strong: Boolean get() = word in STRONG
    }

    /**
     * Words before an amount that make it a rate, not money that moved: "on every $1 spent", "per Rs 150 spent", "for each
     * USD 1 spent", "10 points / $1 spent", "when $50 spent" (W14 review, BW14a-11).
     */
    private val RATE_BEFORE = rx("\\b(?:every|each|per|when|if|once)\\s$|(?:points?|pts|miles|coins?|%)\\s?/\\s?$")
    private val ON_BEFORE = rx("\\bon\\s$")

    /** "$10 off on $100 spent", "5% cashback on Rs 1,000 spent": the amount to spend for a reward. */
    private val REWARD_ON_BEFORE = rx("\\b(?:off|cashback|discount)\\son\\s$")
    private const val RATE_REACH = 16

    /** "On $500 spent you save Rs 1,475": what a spend would give. */
    private val SPENT_WOULD_GIVE = rx("^\\s?spent,?\\s(?:you\\s)?(?:save|earn|get|win)\\b")

    private fun isRate(text: String, amount: IntRange): Boolean {
        val before = text.substring(maxOf(0, amount.first - RATE_REACH), amount.first)
        return RATE_BEFORE.containsMatchIn(before) || REWARD_ON_BEFORE.containsMatchIn(before) ||
            (ON_BEFORE.containsMatchIn(before) && SPENT_WOULD_GIVE.containsMatchIn(text.substring(amount.last + 1)))
    }

    /** What stands before or after an amount to get or to spend first: "get Rs 250", "up to Rs 750", "Rs 100 off", "Rs 50 cashback". */
    private val OFFERED_BEFORE = rx(
        "\\b(?:get|earn|win|save|avail|flat|extra|up ?to|worth|spend|shop|min(?:imum|\\.)?|above|over|below) (?:(?:a|an|for|up ?to|flat|extra|instant) ){0,2}$" +
            "|\\b(?:cash ?-?back|discount|rewards?|vouchers?|coupons?) (?:of|worth) (?:up ?to )?$",
    )
    private val OFFERED_AFTER = rx("^(?: ?/-)? ?(?:(?:instant|extra|flat) )?(?:off|cash ?-?back|discount|rewards?|vouchers?|coupons?|points|or more|and above)\\b")

    /** True when [amount] is a rate ([isRate]) or one of an offer: to get, or to spend first. Not "Rs 50 cashback credited". */
    fun isOffered(text: String, amount: Amount): Boolean {
        val at = amount.start until amount.end
        if (isRate(text, at)) return true
        val offered = OFFERED_AFTER.containsMatchIn(text.substring(amount.end)) ||
            OFFERED_BEFORE.containsMatchIn(text.substring(maxOf(0, amount.start - BEFORE_REACH), amount.start))
        return offered && completedBeside(text, listOf(at), Amounts.spans(text).filter { isRate(text, it) }.toList()) == null
    }

    /** True when every amount [text] prints is an offer's, so "spent" beside a rate is no payment's word. */
    private fun printsOnlyOffers(text: String): Boolean =
        Amounts.all(text).filter { it.kind == AmountKind.PLAIN }.all { isOffered(text, it) }

    /** "Get $10 off on every $100 spent", "Rs 100 off on Rs 1,000 spent", and no other amount. */
    private fun isRewardForSpending(text: String): Boolean = Amounts.spans(text).any { isRate(text, it) } && printsOnlyOffers(text)

    /**
     * The first completed action tied to an amount ("Rs.450 debited", "Paid Rs 20"), or null. The word beside a rate ([isRate]) is
     * the last to count, and not at all in a message with no other amount than an offer's: "spent" of "$10 off on every $100
     * spent" is no payment. After a payment ("Purchase of Rs.450.00 at SWIGGY ... 2 points for every Rs.100 spent") it counts, as
     * it did before 1.0.0: the purchase's own words are not all in [PAST]. So does "debited by 320.0", an amount with no sign.
     */
    fun completedAction(text: String): Completed? {
        HINDI_PAST.find(text)?.let { return Completed(it.range.first, "debited") }
        val amounts = Amounts.spans(text).toList()
        val rates = amounts.filter { isRate(text, it) }
        completedBeside(text, amounts, rates)?.let { return it }
        Amounts.printedBare(text)?.let { return Completed(it.range.first, it.groupValues[1].lowercase()) }
        return if (rates.isEmpty() || printsOnlyOffers(text)) null else completedBeside(text, amounts, emptyList())
    }

    /** The first completed action tied to one of [amounts] but [rates]. A word after a rate is the rate's own. */
    private fun completedBeside(text: String, amounts: List<IntRange>, rates: List<IntRange>): Completed? {
        for (amount in amounts) {
            if (amount in rates) continue
            val before = text.substring(maxOf(0, amount.first - BEFORE_REACH), amount.first)
            PAST_BEFORE_AMOUNT.find(before)?.let { m ->
                val at = amount.first - before.length + m.range.first
                if (isDone(text, at)) return Completed(at, m.groupValues[1].lowercase())
            }
            val next = rates.firstOrNull { it.first > amount.last }?.first ?: text.length
            var after = text.substring(amount.last + 1, minOf(next, amount.last + 1 + AFTER_REACH))
            SENTENCE_END.find(after)?.let { after = after.substring(0, it.range.first) }
            for (m in PAST_WORD.findAll(after)) {
                if (isDone(text, amount.last + 1 + m.range.first)) return Completed(amount.first, m.groupValues[1].lowercase())
            }
        }
        return null
    }

    /**
     * Money that left under a mandate, too far from its amount for [completedAction]: "Trxn. of Rs.649.00 at NETFLIX against E-mandate
     * registered by you at merchant has been debited to your SBI Credit Card ending 7788".
     */
    private val WAS_DEBITED = rx("\\bagainst\\se-?mandate\\b[^.\\n]{0,80}\\bhas\\sbeen\\s(?:successfully\\s)?debited\\b")

    /**
     * The skip that applies before any card bill or payment is read, or null. [text] has its safety footers removed;
     * [completed] is [completedAction] of it. A completed payment is not a promotion because it mentions an offer,
     * and a strong bank word ("debited") outweighs a mandate or request mention.
     */
    fun earlySkip(text: String, completed: Completed?): SkipReason? {
        val lower = text.lowercase()
        val strong = completed?.strong == true
        return when {
            OTP_GATE.matches(lower, text) || (completed == null && OTHER_OTP_GATE.matches(lower, text)) -> SkipReason.OTP
            completed == null && (PROMOTION_GATE.matches(lower, text) || isRewardForSpending(text)) -> SkipReason.PROMOTION
            FAILED_GATE.matches(lower, text) -> SkipReason.FAILED
            !strong && REQUEST_GATE.matches(lower, text) && !WAS_DEBITED.containsMatchIn(text) -> SkipReason.REQUEST
            else -> null
        }
    }

    /**
     * True when the message is about money still to move. An upcoming phrase that comes after a completed action
     * ("EMI of Rs X debited ... Next EMI is due on ...") does not make the completed payment upcoming.
     */
    fun isUpcoming(text: String, completed: Completed?): Boolean {
        val upcoming = UPCOMING_GATE.find(text.lowercase(), text) ?: return false
        if (completed == null) return true
        return upcoming.range.first < completed.start
    }

    fun mentionsBalance(text: String): Boolean = BALANCE_INFO.containsMatchIn(text)

    private val DEBIT = rx(
        "\\b(?:debit(?:ed\\b|(?=\\s{0,2}(?:INR|Rs)\\b))|spent\\b|paid\\b|paying\\s+(?:Rs|INR)\\b|withdrawn\\b|withdrawal of\\b" +
            "|deducted\\b|has a debit\\b|purchase\\b|used for\\b|Dr\\.?\\s+from\\b|transferred to\\b|sent\\s+(?:Rs|INR)\\b" +
            "|(?<![^\\n])txn\\s+(?:Rs|INR)\\b)|डेबिट",
    )
    /** "Rs.500.00 sent to x@ybl": "sent" after the amount. Runs only when the text says "sent". */
    private val SENT_AFTER_AMOUNT = rx("$AMT\\s(?:has been\\s|was\\s|is\\s)?sent\\b")

    /** An amount in another currency, sign or code first or code after ("$45.00", "USD 12.50", "45,00 EUR"). */
    private val FOREIGN_AMT = "(?:(?<![A-Za-z])${MoneySigns.FOREIGN_TOKEN}\\.?\\s?:?\\s?\\d[\\d,]{0,15}(?:\\.\\d{1,3})?" +
        "|(?<![\\d.,A-Za-z])\\d[\\d,]{0,15}(?:\\.\\d{1,3})?\\s?${MoneySigns.CODE}(?![A-Za-z]))"

    /**
     * Debit words of banks abroad, read only with an amount in another currency: "was charged $45.00", "A transaction
     * of EUR 45,00", "USD 30.00 charged" (spec-G.md b8). A message whose amount is in rupees reads as before 1.0.0 ("Rs 412.00
     * charged to your Simpl account" is not a payment, [foreignDebit]). Runs only when the text says "charged" or "transaction".
     */
    private val FOREIGN_DEBIT = rx(
        "\\b(?:charged|transaction\\s+of)\\s+(?:an?\\s+amount\\s+of\\s+)?$FOREIGN_AMT" +
            "|$FOREIGN_AMT\\s(?:has been\\s|was\\s|is\\s)?charged\\b",
    )

    private val CREDIT = rx(
        "\\b(?:credited|refunded|deposited|disbursed|added to|credit ho|has a credit|refund|reversal|reversed\\s+(?:to|in|into|back)" +
            "|Cr\\.?\\s+to)\\b|क्रेडिट|जमा",
    )

    /**
     * Money back or in after a foreign debit word, in the same sentence: "Transaction of USD 100.00 credited", "USD
     * 50.00 charged ... has been refunded", "A transaction of USD 25.00 ... has been reversed", "received".
     */
    private val FOREIGN_MONEY_BACK = rx("${CREDIT.pattern}|\\b(?:received|reversed)\\b")

    /**
     * A sentence ends at "!", "?", a line break, or a full stop followed by a space and a new word in capitals ("on
     * 10-Dec-26. Call ..."), not one inside an amount or "Rs. 500" or "A/c no. 12", nor in a shop's name ("DR. MARTENS",
     * "ST. REGIS", "J. CREW").
     */
    private val FOREIGN_SENTENCE_END =
        Regex("[!?\\n]|(?<!\\b(?:DR|Dr|ST|St|MR|Mr|MRS|Mrs|MS|Ms|JR|Jr|SR|Sr|[A-Z]))\\.(?=\\s+(?!(?:Rs|INR)\\b)[A-Z])")

    /**
     * How a sentence after the one of a "transaction of USD 20.00 ..." starts when it goes on about it: "It was not
     * permitted", "Status: Not permitted", "Transaction was cancelled", or the refusal itself ("Not permitted.").
     */
    private val FOREIGN_GOES_ON = rx(
        "^[.!\\n]?\\s*(?:(?:it|this|that|status|(?:(?:the|this|your)\\s)?(?:transaction|txn|payment))\\b(?!\\s(?:of|for)\\s)" +
            "|(?=(?:not|cancell?ed|blocked|stopped|refused|denied|disallowed|on\\shold|pending)\\b))",
    )

    /** "Not permitted", "wasn't approved", "could not be authorised", "did not go through"; never "not authorised by you". */
    private const val NOT_LET_THROUGH =
        "(?:\\b(?:not|cannot|unable\\sto)|n['’]t)\\s(?:(?:be|been|yet)\\s){0,2}" +
            "(?:permit(?:ted)?|allow(?:ed)?|approved?|authori[sz]ed?|process(?:ed)?|completed?|accept(?:ed)?|honou?r(?:ed)?|go\\sthrough|gone\\sthrough)" +
            "\\b(?!\\sby\\syou\\b)"

    /**
     * What a sentence says after "transaction of USD 20.00 ..." when the money did not leave, or not yet (W14 review,
     * BW14a-6): "was not permitted", "has been cancelled", "is blocked", "is on hold", "needs your approval".
     */
    private val FOREIGN_NOT_SPENT_AFTER = rx(
        "$NOT_LET_THROUGH|\\b(?:cancell?ed|blocked|stopped|refused|denied|disallowed|disputed?|on\\shold|pending|awaits|awaiting)\\b" +
            "|\\b(?:needs|requires)\\s(?:your\\s)?(?:approval|confirmation|authori[sz]ation)\\b",
    )

    /** The same before it: "Approve transaction of USD 49.00", "Did you attempt a", "Your dispute for", "We have blocked a". */
    private val FOREIGN_NOT_SPENT_BEFORE = rx(
        "$NOT_LET_THROUGH|\\b(?:approve|authori[sz]e|attempt(?:ed)?|did\\syou|to\\scomplete|(?<!\\bwe\\s)(?<!\\bto\\s)confirm|verify|disputed?|cancel(?:l?ed)?" +
            "|blocked|stopped|refused|denied)\\b",
    )

    /** Where a sentence turns to what to do next, which says nothing of the payment: "if not authorised by you, call", "to block". */
    private val FOREIGN_ADVICE = rx("\\b(?:if|in\\scase|not\\s(?:you|done|made|authori[sz]ed)\\sby|to\\s(?:block|dispute|report|cancel|stop)|(?:can|may)\\sbe)\\b")
    private val NEGATED_BEFORE = Regex("n['’]t\\s$")

    /** A word for a one-time code of any name, and a number that can be one: not a card's or account's digits, a year or an amount. */
    private val ANY_CODE_WORD = rx("(?<!\\bwithout\\s)(?<!\\bwithout\\san\\s)(?<!\\bno\\s)\\b(?:$CODE_WORD|$PIN_WORD|code|pin(?=\\s?(?:is\\s|[:-]\\s?)?\\d{4,8}\\b)|(?<=\\d\\sis\\syour\\s)pin)\\b")
    private val CODE_NUMBER = rx(
        "(?<![\\w.,/:*#-])(?<!\\b(?:ending|ends|card|acct|account|a/c|block)\\s)(?<!\\b(?:ending|ends)\\s(?:in|with)\\s)(?!20\\d\\d\\b)" +
            "(?<!${MoneySigns.FOREIGN_TOKEN}\\s)(?<!\\b(?:Rs|INR)\\s)\\d{4,8}(?![\\w/-])(?![.,:]\\d)",
    )

    /** True when [text] holds a one-time code beside a foreign amount, in words [OTP] does not know: never read as a payment. */
    private fun holdsCode(text: String): Boolean {
        val receipt = if (FOREIGN_DONE.containsMatchIn(text)) RECEIPT_CODE else APPROVAL_CODE
        val rest = receipt.replace(text, " ")
        return ANY_CODE_WORD.containsMatchIn(rest) && CODE_NUMBER.containsMatchIn(rest)
    }

    /** A payment that went through: "approved. Auth code 482913", "was charged $45.00 at NETFLIX. Confirmation code 482913". */
    private val FOREIGN_DONE = rx("\\b(?:approved|successful(?:ly)?|completed|(?:has\\sbeen|was)\\scharged)\\b")

    /**
     * The code a finished payment is known by, on its receipt: an approval or merchant code, and once it went through
     * ([FOREIGN_DONE]) an auth or confirmation code. It stands alone after the sentence that says so, unlike one to type
     * in ("Auth code 482913 for your transaction").
     */
    private fun receiptCode(words: String) =
        rx("(?<=[.;,]\\s)(?:$words)\\scode\\s?[:#-]?\\s?\\d{4,8}(?=\\s?(?:[.;,]|\\n|$))")
    private val APPROVAL_CODE = receiptCode("appr(?:oval)?|merchant")
    private val RECEIPT_CODE = receiptCode("appr(?:oval)?|merchant|auth(?:ori[sz]ation)?|confirmation")

    /** After the amount: it is a threshold ("USD 50 or more", "USD 50 and above"), not one that was paid. */
    private val THRESHOLD_AFTER = rx("^\\s?(?:(?:or|and|&)\\s?(?:more|above|higher|over)\\b|\\+)")

    /** After "USD 5 charged": when a fee would be ("only if", "when", "on balance below USD 100"). Not "if not you". */
    private val FEE_CONDITION = rx("^\\s(?:(?:only\\s)?(?:if|when|unless|for\\severy|per)\\b(?!\\snot\\b)|on\\s$GAP{0,40}?\\b(?:below|under|above|over)\\s$FOREIGN_AMT)")

    /** A sentence of a tariff: "will attract 3.5% markup", "will be charged". */
    private val WOULD_COST = rx("\\b(?:will|shall|would|may)\\s(?:attract|incur|be\\s(?:charged|levied))\\b")

    /**
     * Where the foreign debit word ([FOREIGN_DEBIT]) of the amount that is read starts, or null. Beside another amount such a word
     * says nothing of the payment: "Your transaction of USD 49.99 at STEAM was charged twice. We have credited Rs.4,150.00" is money
     * in, by the rupees' own word. Left out are:
     * - a threshold, a fee that would be charged or a tariff ([THRESHOLD_AFTER], [FEE_CONDITION], [WOULD_COST]; W14, BW14-8);
     * - one followed in its sentence by money coming back or in ([FOREIGN_MONEY_BACK], not hypothetical or negated): those
     *   words only name the amount, so a foreign refund, reversal or credit reads as money in, as before 1.0.0;
     * - a "transaction of" whose sentence says it did not happen, or is still to be approved ([foreignNotSpent]), or the next
     *   sentence does ([refusedNext]), as before 1.0.0 too: "transaction of" names an amount, it does not say that money left;
     * - every one of a message that holds a one-time code ([holdsCode]).
     */
    private fun foreignDebit(text: String): Int? = FOREIGN_DEBIT.findAll(text).firstOrNull { match ->
        val at = match.range.first
        if (Amounts.payment(text, Amounts.all(text))?.start !in match.range) return@firstOrNull false
        if (!isDone(text, at) || NEGATED_BEFORE.containsMatchIn(text.substring(maxOf(0, at - NOT_DONE_REACH), at))) return@firstOrNull false
        val after = match.range.last + 1
        val end = FOREIGN_SENTENCE_END.find(text, after)?.range?.first ?: text.length
        val rest = text.substring(after, end)
        if (THRESHOLD_AFTER.containsMatchIn(rest) || WOULD_COST.containsMatchIn(rest)) return@firstOrNull false
        if (match.value.endsWith("charged", ignoreCase = true) && FEE_CONDITION.containsMatchIn(rest)) return@firstOrNull false
        if (FOREIGN_MONEY_BACK.findAll(rest).any { isDone(text, after + it.range.first) }) return@firstOrNull false
        !match.value.startsWith("transaction", ignoreCase = true) || !(foreignNotSpent(text, at, rest) || refusedNext(text, end))
    }?.range?.first?.takeUnless { holdsCode(text) }

    /** Whether the sentence of the "transaction of" at [at], with [rest] after its amount, says that no money left. */
    private fun foreignNotSpent(text: String, at: Int, rest: String): Boolean {
        val before = text.substring(0, at)
        val start = FOREIGN_SENTENCE_END.findAll(before).lastOrNull()?.let { it.range.last + 1 } ?: 0
        val said = FOREIGN_ADVICE.find(rest)?.let { rest.substring(0, it.range.first) } ?: rest
        return FOREIGN_NOT_SPENT_BEFORE.containsMatchIn(before.substring(start)) || FOREIGN_NOT_SPENT_AFTER.containsMatchIn(said)
    }

    /**
     * Whether the sentence after the one that ends at [end] goes on about the same transaction ([FOREIGN_GOES_ON]) and says
     * that no money left: "It was not permitted as international usage is off." A question says nothing ("Not authorised?").
     */
    private fun refusedNext(text: String, end: Int): Boolean {
        val rest = text.substring(end)
        val from = FOREIGN_GOES_ON.find(rest)?.range?.last?.plus(1) ?: return false
        val stop = FOREIGN_SENTENCE_END.find(rest, maxOf(from, 1))
        if (stop?.value == "?") return false
        val next = rest.substring(0, stop?.range?.first ?: rest.length)
        val said = FOREIGN_ADVICE.find(next)?.let { next.substring(0, it.range.first) } ?: next
        return FOREIGN_NOT_SPENT_AFTER.containsMatchIn(said)
    }

    /** "Received" is money in only when tied to an amount: "Received Rs.750", "Rs.25 Cashback received", "received your payment of INR". */
    private val RECEIVED = rx(
        "\\breceived\\s+(?:an?\\s+)?(?:your\\s+)?(?:(?:payment|amount|money|credit|cashback)\\s+(?:of\\s+)?)?(?:Rs|INR)\\b" +
            "|$AMT\\s(?:[A-Za-z]+\\s)?(?:has been\\s|is\\s|was\\s)?received\\b",
    )
    /** A biller or insurer saying it received the user's money: that is the user's spend, not income. */
    private val BILLER_RECEIPT = rx("\\b(?:premium|policy|bill(?!\\s*pay)|invoice|consumer|order)\\b")

    /** Where the earliest debit and credit words start (each not hypothetical or negated), or null when there is none. */
    data class Sides(val debit: Int?, val credit: Int?)

    /** The earliest debit and credit words of [text] (see [direction]). */
    fun sides(text: String): Sides {
        val lower = text.lowercase()
        val debit = listOfNotNull(
            firstDone(DEBIT, text)?.range?.first,
            if (lower.contains("sent")) firstDone(SENT_AFTER_AMOUNT, text)?.range?.first else null,
            if (lower.contains("charged") || lower.contains("transaction")) foreignDebit(text) else null,
        ).minOrNull()
        val credit = listOfNotNull(
            firstDone(CREDIT, text)?.range?.first,
            if (lower.contains("received")) {
                firstDone(RECEIVED, text)?.takeUnless { BILLER_RECEIPT.containsMatchIn(text) }?.range?.first
            } else {
                null
            },
        ).minOrNull()
        return Sides(debit, credit)
    }

    // ---- a purchase offered as EMIs ----

    private const val EMI = "[A-Za-z]*EMIs?\\b"
    private const val MONTHS = "jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec"

    /**
     * A sentence that tells the person to turn an amount into EMIs: "Convert your Rs 12,000 spent at CROMA into EMIs", "Turn
     * your Rs 12,000 purchase into easy EMIs", "Pay Rs 12,000 spent at CROMA in easy EMIs". It starts with that word, after a
     * greeting at most.
     */
    private val TO_EMI = rx(
        "^\\s*(?:dear\\s[^,\\n]{1,40},\\s?|(?:hi|hello)\\b[^,\\n]{0,40},\\s?)?(?:now\\s|please\\s|just\\s)?" +
            "(?:(?:convert|turn|split|change)\\b$GAP{0,60}?$AMT$GAP{0,120}?\\b(?:into|to|in|as|with|via)\\b" +
            "|pay\\s$AMT\\sspent\\b$GAP{0,120}?\\b(?:in|with|via)\\b)$GAP{0,30}?\\b$EMI",
    )

    /**
     * "Your purchase of Rs 12,000 at CROMA has been converted to EMI" (group 1), "... is eligible for SmartEMI": it speaks of a
     * purchase that had its own message. Only with "your": "Purchase of Rs.12,000 at CROMA is successful & eligible for EMI" is that
     * message.
     */
    private val YOUR_PURCHASE = rx(
        "\\byour\\s(?:[A-Za-z]+\\s){0,2}(?:purchase|spend|transaction|txn|payment)s?\\sof\\s$AMT$GAP{0,140}?" +
            "\\b(?:(converted\\s(?:in)?to)|eligible\\sfor)\\b$GAP{0,30}?\\b$EMI",
    )

    /** "Rs 12,000 spent at CROMA?", then "Convert it to EMI": a question that names no card and no day. */
    private val EMI_AFTER = rx("^\\?\\s?(?:convert|turn|split|change|pay)\\b[^.!?\\n]{0,40}?\\b$EMI")

    /** A day in the forms [Dates] does not read: "16-Nov", "16th Nov 2026", "Nov 16". */
    private val DAY = rx(
        "\\b(?:\\d{1,2}(?:st|nd|rd|th)?[\\s-]?(?:$MONTHS)[a-z]*|(?:$MONTHS)[a-z]*\\s\\d{1,2}(?:st|nd|rd|th)?)\\b",
    )

    private val WENT_THROUGH = rx("\\b(?:successful(?:ly)?|approved)\\b")

    /** Money left an account in the amount's sentence: "Auto Pay of Rs 2,500 debited from A/c XX4521 to BAJAJ FINANCE EMI" is an EMI paid. */
    private val TAKEN = rx("\\b(?:debited|deducted|withdrawn|auto-?\\s?pay|from\\s(?:your\\s)?(?:a/c|acct?|account))\\b")

    /**
     * True for a bank's offer to turn a purchase into EMIs, which comes hours or days after the purchase and is none of its own.
     * It is one only when its sentence starts with "Convert" or "Turn" ([TO_EMI]), speaks of "your purchase of" the amount that is
     * read ([YOUR_PURCHASE]; with its day or "successful" it is the purchase itself, unless it was converted), or asks ([EMI_AFTER]). Whatever else
     * a message says of EMIs, "Rs 12,000 spent on ICICI Bank Card XX4521 at CROMA, eligible for EMI" and "INR 2,100 paid by Card
     * XX4521 as EMI 1 of 6" are payments. Never when that sentence says that money was taken ([TAKEN]).
     */
    fun isEmiOffer(text: String): Boolean {
        if (!text.contains("emi", ignoreCase = true)) return false
        val amount = Amounts.payment(text, Amounts.all(text)) ?: return false
        val at = Sentences.around(text, amount.start)
        val sentence = text.substring(at)
        if (TAKEN.containsMatchIn(sentence)) return false
        if (TO_EMI.containsMatchIn(sentence)) return true
        val itself = Dates.first(sentence) != null || DAY.containsMatchIn(sentence) || WENT_THROUGH.containsMatchIn(sentence)
        val yours = YOUR_PURCHASE.findAll(sentence).firstOrNull { amount.start - at.first in it.range }
        if (yours != null && (!itself || yours.groups[1] != null)) return true
        return !itself && !ACCOUNT_DIGITS.containsMatchIn(text) && EMI_AFTER.containsMatchIn(text.substring(at.last + 1))
    }

    /** Direction from the earliest action word that is not hypothetical or negated, or null when the text has none. */
    fun direction(text: String): Direction? {
        val (debit, credit) = sides(text)
        return when {
            debit == null && credit == null -> null
            credit == null -> Direction.DEBIT
            debit == null -> Direction.CREDIT
            debit <= credit -> Direction.DEBIT
            else -> Direction.CREDIT
        }
    }

    // ---- what kind of money in (1.0.0, part I: spec-I.md b2, b3) ----

    /**
     * A salary advance in the banks' word orders (W9 review, BW9-5): "salary advance", "SALARY ADV", "Salary Adv.",
     * "SALARY-ADVANCE", "Advance Salary", "Adv. Salary", "SAL ADV". "Adv" must end there, so a payslip's "salary advice"
     * is not one.
     */
    private const val SALARY_ADVANCE =
        "\\bsal(?:ary|\\.)?[\\s\\-]+adv(?:ance)?\\b|\\badv(?:ance)?\\.?[\\s\\-]+salary\\b"

    /**
     * The words of each kind that is never income by itself, first match wins. A salary advance is a loan paid out, so
     * it is LOAN, as "disbursed" is.
     */
    private val NOT_INCOME_KINDS = listOf(
        MoneyInKind.REVERSAL to rx("\\brevers(?:al|ed)\\b"),
        MoneyInKind.REFUND to rx("\\brefund(?:s|ed)?\\b"),
        MoneyInKind.CASHBACK to rx("\\bcash\\s?-?back\\b"),
        MoneyInKind.LOAN to rx("\\bdisburs(?:ed|al|ement)\\b|$SALARY_ADVANCE|\\bloans?\\b"),
        MoneyInKind.INTEREST to rx("\\bint\\.?\\s?pd\\b|\\binterest\\b"),
    )

    /**
     * A salary word as a whole word, so "SALARY OCT 2026", "SLRY NOV26" and "ACME PAYROLL" count, and "SALARY_NOV" too.
     * A salary or payroll account is the account's kind, not the payment's, however the bank names it (W9 review,
     * BW9-4): "Salary A/c", "Salary Account", "Salary Acc", "Salary-A/c", "Salary Savings A/c", "SALARY SB A/C" and "Salary
     * Savings XX7788" (a savings account with its number, no account word) are never a salary word.
     */
    private val SALARY = rx(
        "(?<![A-Za-z])(?:salary|salaries|slry|payroll)(?![A-Za-z])" +
            "(?![\\s\\-]*(?:savings?\\b|sb\\b|(?:current\\s+)?(?:a/c|account|acct|acc|ac)\\b))",
    )

    /**
     * Money that reached someone else's account: "credited to the beneficiary account", "to beneficiary A/c XX1234". A
     * salary there is one the person paid (W14 review, BW14a-7).
     */
    private val TO_BENEFICIARY =
        rx("\\bto\\s(?:the\\s|your\\s)?(?:beneficiary|payee)\\b|\\b(?:beneficiary|payee)(?:['’]s)?\\s(?:bank\\s)?(?:account|acct|a/c)\\b")

    /** "Credited to RAMESH K A/c XX8812": an account named after someone (group 1), not "to your A/c" or "to HDFC Bank A/c". */
    private val TO_SOMEONES_ACCOUNT = rx("\\bcredited\\s(?:to|in|into)\\s([^\\n.,;:]{2,40}?)(?:['’]s)?\\s(?:a/c|acct?|account)\\b")

    /** Words that name the person's own account there: "your", "the", "salary", "savings", "linked". */
    private val OWN_ACCOUNT_WORD =
        rx("\\b(?:you|your|the|a|an|my|this|salary|payroll|savings?|sb|current|bank|linked|registered|primary|nre|nro|ppf|loan|card|wallet|a/c|acct?|account)\\b")

    /** Money offered, not received: "get Rs 5,000 credited to your A/c", "win Rs 500 credited". */
    private val OFFERED_CREDIT = rx("\\b(?:get|earn|win|avail|claim|enjoy)\\b$GAP{0,40}?$AMT$GAP{0,40}?\\bcredited\\b")

    /** The digits of an account, as a bank prints them ("A/c XX1234", "**4521", "ending 4821"): an advert has none. */
    private val ACCOUNT_DIGITS = rx("[x*•]\\s?\\d{3,}|\\bending\\s(?:in\\s|with\\s)?\\d{3,}|\\b(?:a/c|acct|account)\\s?(?:no\\.?\\s?)?\\d{3,}")

    /**
     * What the money in of [text] says it is ([MoneyInKind]), or null for a debit and for money in that says nothing of
     * it. A salary word counts only when no word of another kind is in the message, so a refund of tax cut from a
     * salary, a salary advance or interest paid into a salary account is never SALARY. Nor is a salary the person paid to
     * someone ([TO_BENEFICIARY], [TO_SOMEONES_ACCOUNT]) or an advert for salary accounts ([OFFERED_CREDIT], or an offer that
     * names no account): SALARY is counted as income without asking, so it must be the person's own, and the amount read must
     * be the salary's ([isSalarysAmount]).
     */
    fun moneyIn(text: String, direction: Direction): MoneyInKind? {
        if (direction != Direction.CREDIT) return null
        NOT_INCOME_KINDS.firstOrNull { (_, words) -> words.containsMatchIn(text) }?.let { return it.first }
        return if (saysSalary(text) && !isSomeoneElsesOrOffered(text) && isSalarysAmount(text)) MoneyInKind.SALARY else null
    }

    /**
     * Whether the amount that is read is the salary's: an advert may open with it ("Your salary is credited! Make it grow: open
     * an FD of Rs 10,000", "Salary credited? Pay Rs 999 for"). The salary word stands in the amount's sentence, or that
     * sentence says that money came, or is nothing but the amount ("Your salary has been credited! Amount: Rs 50,000."), or the
     * message prints the account's digits. Never when the salary is in a question, or when the words before the amount tell the
     * person to do something with it.
     */
    private fun isSalarysAmount(text: String): Boolean {
        val amount = Amounts.payment(text, Amounts.all(text)) ?: return false
        val at = Sentences.around(text, amount.start)
        val sentence = text.substring(at)
        if (TO_DO_BEFORE.containsMatchIn(text.substring(at.first, amount.start))) return false
        val salaries = SALARY.findAll(text).toList()
        if (salaries.all { Sentences.end(text, it.range.last + 1)?.value == "?" }) return false
        return salaries.any { it.range.first in at } || MONEY_CAME.containsMatchIn(sentence) || AMOUNT_ALONE.matches(sentence) ||
            ACCOUNT_DIGITS.containsMatchIn(text)
    }

    /** A sentence that is only the amount, its label and who paid it: "Amount: Rs 50,000", "INR 85,000 - ACME CORP". */
    private val AMOUNT_ALONE = Regex("\\s*(?i:(?:amount|amt)\\s?[:-]?\\s?)?(?i:$AMT)(?:\\s?[-–]\\s?\\p{Lu}[\\p{Lu}\\d &.'-]*)?\\s*")

    /** What an advert asks the person to do, before its amount: "Invest", "open an FD of", "Start a SIP from", "Pay". Not "pay for Nov of". */
    private val TO_DO_BEFORE = rx(
        "(?:^|[:;,!–-]\\s?|\\b(?:and|to|now|please|or)\\s)\\W*(?:invest|open|start|book|buy|shop|spend|upgrade|apply|activate|save|deposit|pay(?!\\s(?:of|for|slip|roll|day|date)\\b))\\b",
    )
    private val MONEY_CAME = rx("\\b(?:credited|received|deposited)\\b|\\bin\\s(?:to\\s)?your\\s(?:[A-Za-z]+\\s){0,3}(?:a/c|acct?|account)\\b")

    private fun isSomeoneElsesOrOffered(text: String): Boolean =
        TO_BENEFICIARY.containsMatchIn(text) ||
            TO_SOMEONES_ACCOUNT.findAll(text).any { !OWN_ACCOUNT_WORD.containsMatchIn(it.groupValues[1]) && Banks.fromText(it.groupValues[1]) == null } ||
            OFFERED_CREDIT.containsMatchIn(text) ||
            (PROMOTION_GATE.matches(text.lowercase(), text) && !ACCOUNT_DIGITS.containsMatchIn(text))

    /** Whether [text] holds a salary word ([SALARY]: never the name of a salary account). */
    fun saysSalary(text: String): Boolean = SALARY.containsMatchIn(text)
}
