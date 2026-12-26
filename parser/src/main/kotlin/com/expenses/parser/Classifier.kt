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
     * 20.00 at STEAM on ICICI Bank Card XX9012 is 482913"). It counts only with the code itself beside it, and only when it comes
     * before the amount: after it stands what a payment or a bill adds ("SafeKey code 482913 was used", [startsWithCode]).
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

    /** Words before an amount to spend for a reward: "for every Rs 150 spent", "per $1 spent", "5% cashback on Rs 1,000 spent", "10 points / $1 spent". */
    private val RATE_BEFORE = rx(
        "\\b(?:every|each|per)\\s$|\\b(?:off|cash\\s?-?back|discount)\\son\\s$" +
            "|(?:\\b(?:off|cash\\s?-?back|discount|rewards?|points?)|%)\\s(?:when|once|if)\\s$" +
            "|(?:\\b(?:points?|pts|miles|[a-z]*coins?)|%)\\s?/\\s?$",
    )
    private val ON_BEFORE = rx("\\bon\\s$")
    private const val RATE_REACH = 20
    private val SPENT_AFTER = rx("^\\s?(?:/-\\s?)?(?:you\\s)?spen[dt]\\b")

    /** "On $500 spent you save Rs 1,475": what a spend would give. */
    private val SPENT_WOULD_GIVE = rx("^\\s?spent,?\\s(?:you\\s)?(?:save|earn|get|win)\\b")

    /** True when [amount] is what one must spend for a reward: always with "spent" after it, so a shop's name before it changes nothing. */
    private fun isRate(text: String, amount: IntRange): Boolean {
        val before = text.substring(maxOf(0, amount.first - RATE_REACH), amount.first)
        val after = text.substring(amount.last + 1)
        return (RATE_BEFORE.containsMatchIn(before) && SPENT_AFTER.containsMatchIn(after)) ||
            (ON_BEFORE.containsMatchIn(before) && SPENT_WOULD_GIVE.containsMatchIn(after))
    }

    /** What stands before or after an amount to get: "get Rs 250", "up to Rs 750", "cashback of Rs 50", "Rs 100 off", "Rs 50 cashback". */
    private val OFFERED_BEFORE = rx(
        "\\b(?:get|earn|win|avail|flat|extra|up ?to|you save) (?:(?:a|an|up ?to|flat|extra|instant) ){0,2}$" +
            "|\\b(?:cash ?-?back|discount|rewards?|vouchers?|coupons?) (?:of|worth) (?:up ?to )?$",
    )
    private val OFFERED_AFTER = rx("^(?: ?/-)? ?(?:(?:instant|extra|flat) )?(?:off|cash ?-?back|discount|rewards?|or more|and above)\\b")

    /** Words that money moved: with one in its sentence, "Cashback of Rs 45 ... credited to your card" is no promise. */
    private val MOVED = rx("\\b(?:debited|credited|deducted|withdrawn|refunded|reversed|received|added)\\b")

    /** True when the amount at [at] is a rate ([isRate]) or money an offer promises. */
    private fun isOffered(text: String, at: IntRange): Boolean {
        if (isRate(text, at)) return true
        val promised = OFFERED_AFTER.containsMatchIn(text.substring(at.last + 1)) ||
            OFFERED_BEFORE.containsMatchIn(text.substring(maxOf(0, at.first - BEFORE_REACH), at.first))
        return promised && firstDone(MOVED, text.substring(Sentences.around(text, at.first))) == null
    }

    /**
     * The rupees of an offer beside a payment in another currency, in words that a shop's name or a purchase could hold too: "500
     * points worth Rs 125", "Spend Rs 1,000", "Shop for Rs 3,000", "1 point per Rs 100", "Rs 500 voucher". Asked only of a sentence other
     * than the payment's. "This is worth Rs 70,985" says what the payment came to, so it is none.
     */
    private val OTHER_OFFER_BEFORE = rx(
        "\\b(?:every|each|per|when|once|if|(?<!\\b(?:is|was) )worth|spend|shop|min(?:imum|\\.)?|above|over|below|save|(?:off|cash ?-?back|discount) on) (?:(?:for|a|an) )?$",
    )
    private val OTHER_OFFER_AFTER = rx("^(?: ?/-)? ?(?:vouchers?|coupons?|points)\\b")

    /** True when [amount], printed in another sentence than the payment's own amount, belongs to an offer. */
    fun isOffersOwn(text: String, amount: Amount): Boolean = isOffered(text, amount.start until amount.end) ||
        OTHER_OFFER_AFTER.containsMatchIn(text.substring(amount.end)) ||
        OTHER_OFFER_BEFORE.containsMatchIn(text.substring(maxOf(0, amount.start - BEFORE_REACH), amount.start))

    /**
     * An advert that prints no other amount than its own: "Get $10 off on every $100 spent", "Rs 100 off on Rs 1,000 spent". Its
     * "spent" is no payment's word. With any other amount the message reads as it did before 1.0.0: "Purchase at COFFEE SHOP for Rs
     * 450 ... Earn 2 points for every Rs 100 spent" is a payment.
     */
    private fun isRewardForSpending(text: String): Boolean {
        val amounts = Amounts.spans(text).toList()
        return amounts.any { isRate(text, it) } && amounts.all { isOffered(text, it) } && Amounts.printedBare(text) == null
    }

    /** True when the start of [text] prints a payment: a plain rupee amount that no offer promises, or any amount with a finished money word. */
    fun startsWithPayment(text: String): Boolean {
        val plain = Amounts.all(text).filter { it.kind == AmountKind.PLAIN && !isOffered(text, it.start until it.end) }
        return plain.any { it.currency == MoneySigns.INR && !isOffersOwn(text, it) } || (plain.isNotEmpty() && (firstDone(DEBIT, text) ?: firstDone(CREDIT, text)) != null)
    }

    /**
     * The first completed action tied to an amount ("Rs.450 debited", "Paid Rs 20"), or null; SBI's "debited by 320.0", with no
     * sign, comes first ([Amounts.printedBare]). An advert has none ([isRewardForSpending]), and "Earn 10 points per $1 spent" under
     * a request or an offer of a loan is no payment's word either.
     */
    fun completedAction(text: String): Completed? {
        HINDI_PAST.find(text)?.let { return Completed(it.range.first, "debited") }
        Amounts.printedBare(text)?.let { return Completed(it.range.first, it.groupValues[1].lowercase()) }
        if (isRewardForSpending(text)) return null
        for (amount in Amounts.spans(text)) {
            if (isRate(text, amount) && !RUPEES.containsMatchIn(text.substring(amount))) continue
            val before = text.substring(maxOf(0, amount.first - BEFORE_REACH), amount.first)
            PAST_BEFORE_AMOUNT.find(before)?.let { m ->
                val at = amount.first - before.length + m.range.first
                if (isDone(text, at)) return Completed(at, m.groupValues[1].lowercase())
            }
            var after = text.substring(amount.last + 1, minOf(text.length, amount.last + 1 + AFTER_REACH))
            SENTENCE_END.find(after)?.let { after = after.substring(0, it.range.first) }
            for (m in PAST_WORD.findAll(after)) {
                if (isDone(text, amount.last + 1 + m.range.first)) return Completed(amount.first, m.groupValues[1].lowercase())
            }
        }
        return null
    }

    /** An amount in rupees. A rate in rupees ("for every Rs 100 spent") reads as it did before 1.0.0. */
    private val RUPEES = rx("^(?:Rs|INR|Rupees)")

    /**
     * Money that left under a mandate, too far from its amount for [completedAction]: "Trxn. of Rs.649.00 at NETFLIX against E-mandate
     * registered by you at merchant has been debited to your SBI Credit Card ending 7788". Group 1 is the shop.
     */
    private val WAS_DEBITED = rx("(?:\\bat\\s([^\\n]{2,60}?)\\s)?\\bagainst\\se-?mandate\\b[^.\\n]{0,80}\\bhas\\sbeen\\s(?:successfully\\s)?debited\\b")

    /**
     * Whom a payment under a mandate went to ([WAS_DEBITED]), read where these alerts print it, whatever the shop is called ("REFUND
     * HOUSE", "21 GEL ST"); null for any other message.
     */
    fun shopUnderMandate(text: String): String? = WAS_DEBITED.find(text)?.groups?.get(1)?.value?.let(Parties::clean)

    /** Whether [text] is about a one-time code in the words of [OTHER_OTP]: they come before the amount. */
    private fun startsWithCode(text: String): Boolean {
        val code = OTHER_OTP.find(text) ?: return false
        return Amounts.spans(text).firstOrNull()?.let { code.range.first < it.first } ?: true
    }

    /**
     * The skip that applies before any card bill or payment is read, or null. [text] has its safety footers removed;
     * [completed] is [completedAction] of it. A completed payment is not a promotion because it mentions an offer,
     * and a strong bank word ("debited") outweighs a mandate or request mention.
     */
    fun earlySkip(text: String, completed: Completed?): SkipReason? {
        val lower = text.lowercase()
        val strong = completed?.strong == true
        return when {
            OTP_GATE.matches(lower, text) || startsWithCode(text) -> SkipReason.OTP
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
     * Words for a card payment in another currency that 0.4.0 did not know: "was charged $45.00", "A transaction of EUR 45,00", "USD
     * 30.00 charged". They only name an amount, so they are read last and with care ([foreignDebit]).
     */
    private val FOREIGN_DEBIT = rx(
        "\\b(?:charged|transaction\\s+of)\\s+(?:an?\\s+amount\\s+of\\s+)?$FOREIGN_AMT" +
            "|$FOREIGN_AMT\\s(?:has been\\s|was\\s|is\\s)?charged\\b",
    )

    private val CREDIT = rx(
        "\\b(?:credited|refunded|deposited|disbursed|added to|credit ho|has a credit|refund|reversal|reversed\\s+(?:to|in|into|back)" +
            "|Cr\\.?\\s+to)\\b|क्रेडिट|जमा",
    )

    /** "Not permitted", "wasn't approved", "could not be authorised", "did not go through"; never "not authorised by you". */
    private const val NOT_LET_THROUGH =
        "(?:\\b(?:not|cannot|unable\\sto)|n['’]t)\\s(?:(?:be|been|yet|let|go|gone)\\s){0,2}" +
            "(?:permit(?:ted)?|allow(?:ed)?|approved?|authori[sz]ed?|process(?:ed)?|completed?|accept(?:ed)?|honou?r(?:ed)?|supported|enabled|done|made|through)" +
            "\\b(?!\\sby\\syou\\b)"

    /**
     * What a message says, wherever, when the money did not leave the card or came back, when that is not known yet, or when it asks
     * the person: "was not permitted", "has been cancelled", "is on hold", "was attempted", "suspicious", "Approve", "Reply YES".
     */
    private val FOREIGN_NOT_SPENT = rx(
        "$NOT_LET_THROUGH|\\b(?:cancell?(?:ed|ation)|blocked|stopped|refused|denied|disallowed|prevented|restricted|disputed?|reversed|returned|void(?:ed)?" +
            "|received|on\\shold|held|pending|incomplete|expired|awaits|awaiting|under\\sreview|attempt(?:s|ed)?|suspicious|suspected|unusual|fraud(?:ulent)?" +
            "|insufficient|exceed(?:s|ed)?|enable|to\\scomplete)\\b" +
            "|\\b(?:needs|requires)\\s(?:your\\s)?(?:approval|confirmation|authori[sz]ation)\\b" +
            "|\\b(?:approve|authori[sz]e|(?<!\\bwe\\s)confirm|verify)\\b|\\breply\\s(?:with\\s)?(?:yes|no|y|n|\\d)\\b",
    )

    /** Where a sentence turns to what to do next, which says nothing of the payment: "if not authorised by you, call", "to block". */
    private val FOREIGN_ADVICE = rx(
        "\\b(?:if|in\\scase|not\\s(?:you|done|made|authori[sz]ed)\\sby|to\\s(?:block|dispute|report|cancel|stop)|(?:can|may)\\sbe)\\b(?:[^.?\\n]|\\.(?=\\S))*\\??",
    )
    private val NEGATED_BEFORE = Regex("n['’]t\\s$")

    /** What banks say of any payment, not of this one: "Refunds are credited within 5 days". */
    private val IN_GENERAL_BEFORE = rx("\\bare\\s$")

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
     * Where the word of a card payment in another currency starts ([FOREIGN_DEBIT]), or null. [sides] asks only when no word that
     * 0.4.0 knew says which way the money went: "Your transaction of USD 49.99 at STEAM was charged twice. We have credited Rs
     * 4,150.00" and "Card XX4521 was charged USD 45.00. This has now been refunded" are money in, as they were.
     *
     * The words say what the payment is, not that it happened. So nothing is read when the amount is not the one of the payment, or is a
     * threshold, a fee or a tariff ([THRESHOLD_AFTER], [FEE_CONDITION], [WOULD_COST]); when it stands in a question; when the
     * message says anywhere that the money did not leave, or asks ([FOREIGN_NOT_SPENT], besides advice such as "if not done by you,
     * call"); or when it holds a one-time code ([holdsCode]). A payment lost to that was none in 0.4.0 either.
     */
    private fun foreignDebit(text: String): Int? {
        val match = FOREIGN_DEBIT.findAll(text).firstOrNull { match ->
            val at = match.range.first
            isDone(text, at) && !NEGATED_BEFORE.containsMatchIn(text.substring(maxOf(0, at - NOT_DONE_REACH), at)) &&
                Amounts.payment(text, Amounts.all(text))?.start in match.range
        } ?: return null
        val rest = text.substring(match.range.last + 1, Sentences.end(text, match.range.last + 1)?.range?.first ?: text.length)
        if (THRESHOLD_AFTER.containsMatchIn(rest) || WOULD_COST.containsMatchIn(rest)) return null
        if (match.value.endsWith("charged", ignoreCase = true) && FEE_CONDITION.containsMatchIn(rest)) return null
        val said = Sentences.without(FOREIGN_ADVICE.replace(text, " ")) { _, stop -> stop == "?" }
        return match.range.first.takeUnless { match.value !in said || FOREIGN_NOT_SPENT.containsMatchIn(said) || holdsCode(text) }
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
        ).minOrNull()
        val credit = listOfNotNull(
            firstDone(CREDIT, text)?.range?.first,
            if (lower.contains("received")) {
                firstDone(RECEIVED, text)?.takeUnless { BILLER_RECEIPT.containsMatchIn(text) }?.range?.first
            } else {
                null
            },
        ).minOrNull()
        val foreign = lower.contains("charged") || lower.contains("transaction")
        if (debit != null || !foreign || (credit != null && !IN_GENERAL_BEFORE.containsMatchIn(text.substring(0, credit)))) return Sides(debit, credit)
        return Sides(foreignDebit(text), credit)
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

    /** The day an offer ends, which is not the purchase's: "Convert it by 20-11-26", "valid till 30 Nov". */
    private val UNTIL_BEFORE = rx("\\b(?:by|before|till|until|up ?to|valid(?: for| on)?|ends|expires)\\s(?:on\\s)?$")

    private val WENT_THROUGH = rx("\\b(?:successful(?:ly)?|approved|completed)\\b")

    /** Money left an account in the amount's sentence: "Auto Pay of Rs 2,500 debited from A/c XX4521 to BAJAJ FINANCE EMI" is an EMI paid. */
    private val TAKEN = rx("\\b(?:debited|deducted|withdrawn|auto-?\\s?pay|from\\s(?:your\\s)?(?:a/c|acct?|account))\\b")

    /**
     * True for a bank's offer to turn a purchase into EMIs, which comes hours or days after the purchase and is none of its own. The
     * sentence of the amount that is read makes it one: it starts with "Convert" or "Turn" ([TO_EMI]), speaks of "your purchase of"
     * that amount ([YOUR_PURCHASE]), or asks ([EMI_AFTER]). Whatever else a message says of EMIs, "Rs 12,000 spent on ICICI Bank Card
     * XX4521 at CROMA, eligible for EMI" and "INR 2,100 paid by Card XX4521 as EMI 1 of 6" are payments.
     *
     * It is the purchase itself, and never an offer, when another sentence says that money moved ("USD 450.00 spent on Card XX4521 at
     * AIRBNB. Convert Rs 37,500 into EMI"), when the amount's says that it was taken ([TAKEN]), and, unless the purchase "has been
     * converted", when the message prints its day or that it went through, wherever ([isPurchaseItself]).
     */
    fun isEmiOffer(text: String): Boolean {
        if (!text.contains("emi", ignoreCase = true)) return false
        val amount = Amounts.payment(text, Amounts.all(text)) ?: return false
        val at = Sentences.around(text, amount.start)
        val sentence = text.substring(at)
        if (TAKEN.containsMatchIn(sentence) || completedAction(text.replaceRange(at, "\n")) != null) return false
        if (TO_EMI.containsMatchIn(sentence)) return true
        val yours = YOUR_PURCHASE.findAll(sentence).firstOrNull { amount.start - at.first in it.range }
        if (yours?.groups?.get(1) != null) return true
        if (isPurchaseItself(text)) return false
        return yours != null || (!ACCOUNT_DIGITS.containsMatchIn(text) && EMI_AFTER.containsMatchIn(text.substring(at.last + 1)))
    }

    /** Whether [text] prints the day of a purchase, or that it went through. */
    private fun isPurchaseItself(text: String): Boolean = WENT_THROUGH.containsMatchIn(text) ||
        (DAY.findAll(text).map { it.range.first } + Dates.all(text).map { it.start }).any { !UNTIL_BEFORE.containsMatchIn(text.substring(0, it)) }

    /** Direction from the earliest action word that is not hypothetical or negated, or null when the text has none. A payment under a mandate says its own ([WAS_DEBITED]). */
    fun direction(text: String): Direction? {
        if (WAS_DEBITED.containsMatchIn(text)) return Direction.DEBIT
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
     * A salary word as a whole word: "SALARY OCT 2026", "SLRY NOV26", "ACME PAYROLL", "SALARY_NOV". Before the word for an account it is
     * the account's kind ("Salary A/c", "Salary-A/c", "Salary Savings A/c", "SALARY SB A/C", "Salary Savings XX7788").
     */
    private const val SALARY_WORD = "(?<![A-Za-z])(?:salary|salaries|slry|payroll)(?![A-Za-z])" +
        "(?![\\s/-]*(?:savings?\\b|sb\\b|(?:current\\s+)?(?:a/c|account|acct|acc|ac)\\b))"
    private val SALARY = rx(SALARY_WORD)

    /** The month a salary is for: "NOV26", "_NOV", " for the month of October", " ADVICE NOV", "-2026". */
    private const val FOR_A_MONTH =
        "(?:[\\s_-]+advice)?(?:\\s(?:for|of)(?:\\sthe)?(?:\\smonth)?(?:\\sof)?)?[\\s_-]?(?:(?:$MONTHS)[a-z]*|20\\d\\d|\\d{1,2}[-/](?:20)?\\d\\d)"

    /** The month before the word: "OCT SALARY", "October 2026 Salary". A whole month's name, so never "MAYA SALARY". */
    private const val ITS_MONTH =
        "(?:(?:jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sept?(?:ember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)" +
            "(?:[\\s'-]?(?:20)?\\d\\d)?[\\s-])?"

    /** What stands after a salary word that is what the money is: its month, its amount, the next field of the narration, who paid it, or nothing. */
    private const val SALARY_ENDS = "(?:\\s(?:credit|payment))?(?:$FOR_A_MONTH|\\s?(?:[-/]|$)|\\s(?:from|by|on|of\\s(?:Rs|INR))\\b)"

    /** The same, or the account's balance: "by Salary Avl Bal Rs", "for SALARY.Avl bal"; not "salary balance of". */
    private const val SALARY_OR_BALANCE = "(?:$SALARY_ENDS|(?:[.\\s]\\s?(?:avl|aval|avail(?:able)?|total|new)\\.?\\s|\\.)bal(?:ance)?\\b)"

    /** "Your salary has been credited", "Salary for Nov of Rs 48,000 credited", "salary is here"; not "Get your salary credited". */
    private val SALARY_CAME = rx(
        "(?:^\\W*|[:;,–-]\\s?|\\b(?<!\\b(?:get|have|want|receive|if|when|once)\\s)(?:your|the|monthly|net)\\s)$SALARY_WORD" +
            "(?:\\s(?:payment|amount|credit))?(?:$FOR_A_MONTH(?:[\\s'-]*\\d{2,4})?)?(?:\\s(?:for|of|from)\\s[^!?\\n]{1,80}?)?" +
            "\\s(?:(?:is|was|has\\sbeen)\\s)?(?:successfully\\s)?(?:credited|received|deposited|here)\\b",
    )

    /**
     * What the bank or the employer says the money is for: "Info: SALARY OCT 2026-SBI", "NEFT-UTIBN26334-SLRY NOV26",
     * "INFO: BATCHID:0001 SALARY NOV", "Info INF*000012345678*SALARY NOV", "Info: BY SALARY". Never "MAID SALARY".
     */
    private val SALARY_NARRATED = rx(
        "(?:\\b(?:info|remarks?|narration|description|particulars)\\b|\\b(?:NEFT|RTGS|ACH)\\b)(?:[^\\n]*[/:*-])?\\s?(?:by\\s)?(?:\\d+\\s)?$ITS_MONTH$SALARY_WORD$SALARY_OR_BALANCE",
    )

    /** A sentence or line that is only a salary and its month: "SALARY OCT 2026". The word alone may head an offer. */
    private val SALARY_ALONE = rx("^\\s*$SALARY_WORD$FOR_A_MONTH(?:[\\s'-]?\\d{2,4})?\\s*$")

    /**
     * The same inside the amount's own sentence: "towards your salary", "a credit by Salary of Rs 45,000", "thru SALARY OCT 2026", "thru
     * TRF/SALARY OCT 26", and a payer that is named so: "by NEFT from ACME PAYROLL", "from NIMBUS LABS SALARY_NOV26".
     */
    private val SALARY_BESIDE_AMOUNT = rx(
        "\\b(?:towards|for|as|by|thru|through)\\s(?:TRF/)?(?:(?:the|your|monthly|net)\\s){0,2}$ITS_MONTH$SALARY_WORD$SALARY_OR_BALANCE" +
            "|\\b(?:from|by)\\s(?:(?!\\s(?:to|in|into|on|at)\\s)[^/:;,\\n-]){2,60}[\\s_]$SALARY_WORD$SALARY_ENDS",
    )

    /** The ways money comes that people use among themselves. A salary by one of them is asked about, once ("Every time"). */
    private val NO_SALARY_BY = setOf(Channel.UPI, Channel.IMPS, Channel.CHEQUE, Channel.CARD, Channel.WALLET, Channel.ATM)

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

    /** The note that came with the money, whatever else stands in its line: "Remarks: salary of cook", "IMPS/P2A/632012340001/RAHUL MENON/maid salary". */
    private val NOTE = rx("\\b(?:remarks?|note|msg|message)\\s?[:-][^.\\n]*|/P2[AM]/[^\\n]*")

    /**
     * What the money in of [text] says it is ([MoneyInKind]), or null for a debit and for money in that says nothing of
     * it. SALARY is counted as income without asking, so a message must say that the money it reads is a salary ([isSalary]) and
     * hold no word of another kind: a refund of tax cut from a salary, a salary advance or interest paid into a salary account is
     * none. Nor is a salary the person paid to someone ([TO_BENEFICIARY], [TO_SOMEONES_ACCOUNT]) or an advert ([OFFERED_CREDIT], or an
     * offer that names no account). Money by UPI, IMPS or cheque never is one ([NO_SALARY_BY]), nor is it for a word in the note a
     * person typed ([NOTE]), but by NEFT and RTGS, where the employer types it. Whatever is left out is plain money in: Home asks about
     * it only when it is a bank transfer from a payer that reads like a company.
     */
    fun moneyIn(text: String, direction: Direction, channel: Channel): MoneyInKind? {
        if (direction != Direction.CREDIT) return null
        NOT_INCOME_KINDS.firstOrNull { (_, words) -> words.containsMatchIn(text) }?.let { return it.first }
        if (channel in NO_SALARY_BY || !saysSalary(text)) return null
        val said = if (channel == Channel.NEFT || channel == Channel.RTGS) text else NOTE.replace(text, " ")
        return if (isSalary(said) && !isSomeoneElsesOrOffered(text)) MoneyInKind.SALARY else null
    }

    /**
     * Whether [text] says that the amount it reads is a salary. Its sentence says so, or it says that money came and another one names
     * what for ([SALARY_NARRATED], [SALARY_ALONE]) or opened with the salary ("Your salary has been credited! Amount: Rs 50,000"). The
     * word alone is not enough: banks print it in an account's name ("Salary Family A/c", "A/c XX4521 (Salary)") and in offers after
     * the payment ("Salary offers: flat 10% off", "Move your salary to"). Never in a question, nor when the words before the amount
     * tell the person to do something with it ("Your salary is credited! Make it grow: open an FD of Rs 10,000").
     */
    private fun isSalary(text: String): Boolean {
        val amount = Amounts.payment(text, Amounts.all(text)) ?: return false
        val at = Sentences.around(text, amount.start)
        val sentence = text.substring(at)
        if (TO_DO_BEFORE.containsMatchIn(text.substring(at.first, amount.start))) return false
        val asks = Sentences.end(text, at.last + 1)?.value == "?"
        if (!asks && (SALARY_CAME.containsMatchIn(sentence) || SALARY_NARRATED.containsMatchIn(sentence) || SALARY_BESIDE_AMOUNT.containsMatchIn(sentence))) return true
        if (!MONEY_CAME.containsMatchIn(sentence) && !AMOUNT_ALONE.matches(sentence)) return false
        var said = false
        var from = 0
        Sentences.without(text) { words, end ->
            val names = SALARY_NARRATED.containsMatchIn(words) || SALARY_ALONE.matches(words)
            if (end != "?") said = said || names || (from < at.first && SALARY_CAME.containsMatchIn(words))
            from += words.length + (end?.length ?: 0)
            false
        }
        return said
    }

    /** A sentence that is only the amount, its label and who paid it: "Amount: Rs 50,000", "INR 85,000 - ACME CORP". */
    private val AMOUNT_ALONE = Regex("\\s*(?i:(?:amount|amt)\\s?[:-]?\\s?)?(?i:$AMT)(?:\\s?[-–]\\s?\\p{Lu}[\\p{Lu}\\d &.'-]*)?\\s*")

    /** What an advert asks the person to do, before its amount: "Invest", "open an FD of", "Start a SIP from", "Pay". Not "pay for Nov of". */
    private val TO_DO_BEFORE = rx(
        "(?:^|[:;,!–-]\\s?|\\b(?:and|to|now|please|or)\\s)\\W*(?:invest|open|start|book|buy|shop|spend|upgrade|apply|activate|save|deposit|pay(?!\\s(?:of|for|slip|roll|day|date)\\b))\\b",
    )
    private val MONEY_CAME = rx("\\b(?:credited|received|deposited)\\b|\\bin\\s(?:to\\s)?(?:your\\s(?:[A-Za-z]+\\s){0,3})?(?:a/c|acct?|account)\\b")

    private fun isSomeoneElsesOrOffered(text: String): Boolean =
        TO_BENEFICIARY.containsMatchIn(text) ||
            TO_SOMEONES_ACCOUNT.findAll(text).any { !OWN_ACCOUNT_WORD.containsMatchIn(it.groupValues[1]) && Banks.fromText(it.groupValues[1]) == null } ||
            OFFERED_CREDIT.containsMatchIn(text) ||
            (PROMOTION_GATE.matches(text.lowercase(), text) && !ACCOUNT_DIGITS.containsMatchIn(text))

    /** Whether [text] holds a salary word ([SALARY]: never the name of a salary account). */
    fun saysSalary(text: String): Boolean = SALARY.containsMatchIn(text)
}
