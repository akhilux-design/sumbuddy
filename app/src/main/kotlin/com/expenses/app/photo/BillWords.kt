package com.expenses.app.photo

/** What the words of a bill's line say about the number beside them. */
internal enum class LineMeaning {
    /** What the bill comes to at that line: a sum before tax, a total, what is left to pay. How much it is trusted: [SumRank]. */
    SUM,

    /** Adds to the sum above it: a tax, a fee, a tip. */
    MORE,

    /** Takes from the sum above it: a discount, a wallet, credits, an advance. */
    LESS,

    /** Rounds the sum above it, up or down. */
    ROUND,

    /** Money given: cash, a card, UPI, "Total Paid". */
    PAID,

    /** Money given back. */
    CHANGE,

    /** "Balance": what is left to pay, the change, or in America the total; only the numbers tell. */
    BALANCE,

    /** A number that is no part of this bill's sum: a count, points, a rate, an old debt, a phone number. */
    OTHER,
}

/** How sure a sum's words are that it is the bill's, least first. */
internal enum class SumRank {
    /** A sum on the way: before tax, before fees, of the items. Never the bill's amount by itself. */
    STEP,

    /** "Amount" or "Fare" alone, as a card or fuel slip prints it. */
    AMOUNT,

    /** "Gross Total": before the discount, mostly. */
    GROSS,

    /** "Total". */
    TOTAL,

    /** "Grand Total", "Net Amount", "Bill Amount". */
    BILL,

    /** What the person is asked for: "To Pay", "Amount Payable", "Balance Due". */
    ASKED,
}

/** What a label's words mean, for [LineMeaning.SUM] with its rank, and whether they say it is a total of something. */
internal class LabelMeaning(val meaning: LineMeaning, val rank: SumRank = SumRank.STEP, val ofAll: Boolean = false)

/**
 * The words of bills, in one place: Indian bills first, then those of the countries people travel to. All are compared with
 * a label's normalised words ([PhotoWords.normalised]), as whole words.
 */
internal object BillWords {
    private val TOTAL = listOf(
        "total", "totals", "tot", "totale", "totaal", "summe", "gesamt", "gesamtbetrag", "jumlah", "importe",
    )
    private val SUB_TOTAL = listOf(
        "sub total", "subtotal", "subtotale", "item total", "items total", "item s total", "item bill", "goods total",
        "cart total", "cart value",
    )
    private val STEP = SUB_TOTAL + listOf(
        "before tax", "before taxes", "before gst", "before vat", "before discount", "excl", "excluding",
        "exclusive", "without", "taxable", "assessable", "base amount", "base amt", "base fare", "basic amount", "basic amt",
        "basic value", "basic fare", "basic price", "ht", "hors", "netto", "zwischensumme", "imponible",
    )
    private val BILL = listOf(
        "grand total", "g total", "gr total", "grandtotal", "net amount", "net amt", "nett amount", "nett amt", "nett total", "net total",
        "net bill", "bill amount", "bill amt", "bill total", "bill value", "total bill", "final total", "final amount", "final bill",
        "final price", "order total", "order amount", "invoice total", "invoice amount", "invoice value",
    )
    private val ASKED = listOf(
        "to pay", "payable", "to be paid", "please pay", "you pay", "amount due", "amt due", "total due", "due amount",
        "net due", "payment due", "net pay", "nett pay", "zu zahlen", "a pagar", "da pagare", "net à payer", "net a payer", "te betalen",
    )
    private val GROSS = listOf("gross", "brutto")
    private val AMOUNT = listOf("amount", "amt", "fare", "fuel sale")

    /** "NET 551.00", "Net Rs. 551": what is left after the discount, on many small printers. */
    private val NET_ALONE = listOf("net", "nett", "net rs", "net inr")

    private val TAX = listOf(
        "gst", "cgst", "sgst", "igst", "utgst", "cess", "tax", "taxes", "vat", "mwst", "ust", "tva", "iva", "btw", "pst", "hst",
        "qst", "levy",
    )
    private val FEE = listOf("fee", "fees", "charge", "charges", "chg", "chgs", "surcharge")
    private val EXTRA = listOf(
        "delivery", "packing", "packaging", "parcel", "handling", "shipping", "freight", "tip", "tips", "gratuity", "arrears",
        "service", "svc", "donation", "insurance",
    )

    /** Fees nobody pays without a bill around them. */
    private val PART_FEE = listOf("delivery", "packing", "packaging", "handling", "platform", "convenience", "tip", "tips", "gratuity")
    private val LESS = listOf(
        "discount", "discounts", "disc", "less", "coupon", "promo", "promotion", "offer", "offers", "wallet", "credit", "credits",
        "gift card", "gift voucher", "voucher", "redeemed", "redeem", "redemption", "advance", "adv", "deposit", "concession",
        "rebate", "exchange", "refund", "cashback", "coins", "savings", "saving", "saved", "you save", "rabatt", "remise",
        "sconto", "descuento", "korting",
    )
    private val ROUND = listOf("round off", "roundoff", "rounding", "rounded", "round", "r off")
    private val ROUNDED = listOf("rounded")
    private val CARD = listOf("credit card", "debit card")
    private val BY_CARD = listOf(
        "card", "visa", "mastercard", "master", "amex", "rupay", "maestro", "debit", "upi", "gpay", "google pay", "phonepe",
        "paytm", "bhim", "net banking", "netbanking", "eftpos", "ec karte", "girocard", "bancomat", "carte", "tarjeta",
    )

    /** Other ways to pay: a cheque or a transfer, a bank, a meal card's name, a lender's, an app's. */
    private val BY_OTHER_WAYS = listOf(
        "cheque", "chq", "demand draft", "neft", "rtgs", "imps", "bank transfer", "hdfc", "icici", "sbi", "sodexo", "pluxee", "zeta",
        "zaggle", "meal pass", "finserv", "finance", "lazypay", "amazon pay", "freecharge", "mobikwik",
    )
    private val PAID = BY_CARD + BY_OTHER_WAYS + listOf(
        "paid", "received", "recd", "rcvd", "payment", "payments", "tendered", "tender", "given", "cash", "gegeben",
        "contanti", "contante", "pagamento", "espèces", "especes", "efectivo", "entregado",
    )

    /** Words for money given that mean something else in company ("Bar Total" is a bar's), so only alone. */
    private val PAID_ALONE = listOf("bar", "pin", "cb")

    /** Cash handed over: more of it than the bill comes to is given back. */
    private val CASH = listOf(
        "cash", "tendered", "tender", "given", "gegeben", "contanti", "contante", "espèces", "especes", "efectivo",
        "entregado", "bar",
    )
    private val CHANGE = listOf(
        "change", "return", "returned", "rückgeld", "ruckgeld", "zurück", "wechselgeld", "resto", "cambio", "vuelto", "rendu",
        "wisselgeld",
    )
    private val BALANCE = listOf("balance", "bal")
    private val DUE = listOf("due", "payable", "to pay")

    /** What pays a part of the bill before the rest is asked for. */
    private val PART_PAYMENT = listOf(
        "wallet", "credit", "credits", "gift card", "gift voucher", "voucher", "redeemed", "redeem", "redemption", "advance",
        "adv", "deposit", "coins", "exchange", "refund",
    )

    /** What a line below the total only tells: what was saved, and what is in the total already. */
    private val ONLY_TOLD = listOf(
        "savings", "saving", "saved", "save", "saves", "includes", "included", "including", "incl", "inclusive", "of which",
        "dont", "di cui", "you got",
    )
    private val OLD_DEBT = listOf("previous", "prev", "old balance", "last balance")

    /** The words of a label that is a sum and nothing else ("Grand Total", "Amount to be paid"). */
    private val SUM_ALONE = setOf(
        "total", "tot", "grand", "g", "gr", "net", "nett", "amount", "amt", "bill", "final", "to", "pay", "payable", "due",
        "invoice", "order", "be", "paid", "rs", "inr", "for", "by", "before",
        "balance", "bal",
    )

    /** How many, how heavy, loyalty points, and debts and balances that are not this bill's. */
    private val NOT_THE_BILL = listOf(
        "qty", "quantity", "items", "item s", "nos", "pcs", "pieces", "units", "covers", "guests", "weight", "wt", "km",
        "points", "point", "pts", "reward", "rewards", "earn", "earned", "opening", "closing", "available", "wallet balance",
        "card balance", "account balance", "current balance", "new balance", "per", "each", "suggested", "if", "mrp", "rate", "volume", "vol", "density", "after",
        "late",
    ) + OLD_DEBT

    /**
     * What a slip measures ("Litres 4.75", "Distance 5.25"), and the words that may stand beside it ("Total Distance", "Volume L").
     * An "l" alone is none, as the border of a table is often read as one.
     */
    private val MEASURES = setOf(
        "lt", "lts", "ltr", "ltrs", "litre", "litres", "liter", "liters", "volume", "vol", "density", "km", "kms", "kilometre",
        "kilometres", "kilometer", "kilometers", "distance", "dist", "hour", "hours", "hr", "hrs", "time", "duration", "kg", "kgs", "gm",
        "gms", "gram", "grams", "weight", "wt", "tare", "size", "temp", "temperature", "unit", "units", "kw", "kwh", "reading", "load",
        "length", "width", "height",
    )
    private val BESIDE_MEASURES = setOf(
        "l", "total", "net", "gross", "in", "of", "sale", "petrol", "diesel", "cng", "out", "ride", "trip", "travel", "journey", "running", "waiting",
        "wait", "meter", "start", "end", "opening", "closing", "previous", "present", "current", "consumed", "sanctioned",
    )

    /** "In 10.20", "Out 12.45": the times on a parking slip. */
    private val IN_AND_OUT = setOf("in", "out")

    /** All that is owed, old debts with this bill: its amount only when the bill has no other sum. */
    private val OWED = listOf("outstanding")

    /** A price is one thing's, unless it is the total's ("Total Price"). */
    private val PRICE = listOf("price")
    private val FUEL_SALE = listOf("sale")

    /** What only holds for some bills or some days: "Return within 7 days", "Free delivery above Rs. 500", "Cash counter 3". */
    private val CONDITION = listOf(
        "within", "above", "below", "over", "beyond", "till", "until", "upto", "up to", "valid", "days", "day", "not", "no",
        "minimum", "min", "counter", "buy", "get", "win", "next", "allowed", "accepted", "applicable", "subject",
    )

    /** Prices nobody pays any more, or that are printed for every shop. */
    private val OLD_PRICE = listOf("mrp", "m r p", "maximum", "max", "regular", "list", "old", "original", "actual", "was", "market")

    /** A price of a part of the thing, or of a measure of it. */
    private val PART_OF_A_PRICE = listOf("unit", "per", "each", "emi", "month")

    /** What is printed with its price and not asked for. */
    private val WAIVED = listOf("free", "waived", "waived off")

    /** Words that may end a sum: "Total 420 only". */
    private val AFTER_A_SUM = listOf("only", "net", "each")
    private val TIP = listOf("tip", "tips", "gratuity")

    /** What the taxes of a bill are worked out on: a sum that may leave out what is not taxed. */
    private val TAX_BASE = listOf("taxable", "assessable", "netto", "imponible", "base amount", "base amt")

    private val TABLE = listOf(
        "details", "detail", "summary", "breakup", "break up", "breakdown", "break down", "analysis", "table", "wise", "split",
        "info", "information", "component", "components", "slab", "slabs",
    )

    /** Points and coins that were turned into money off this bill, and what turns a balance into such money. */
    private val TURNED_IN = listOf("redeemed", "redeem", "redemption", "discount")
    private val STORED = listOf("wallet", "balance", "points", "coins", "credit", "credits", "cash")
    private val USED = listOf("used", "applied", "adjusted")

    /** A deposit asked for with the rent, unlike one that was paid before. */
    private val TO_COME_BACK = listOf("refundable", "security deposit", "caution deposit")

    /** A food pack's own totals ("Total Fat 12 g") and a weight: no bill has them. */
    private val PACK_TOTAL = listOf(
        "fat", "fats", "carbohydrate", "carbohydrates", "carbs", "sugar", "sugars", "protein", "energy", "calories", "fibre",
        "fiber", "weight", "wt",
    )

    private const val TAX_WORDS = "(?:gst|tax|taxes|vat|iva|tva|mwst|btw)"

    /** "Inclusive of all taxes", "IVA incl.", "after discount": they name a tax or a discount, but the line is no such line. */
    private val IN_PASSING = Regex(
        "\\b(?:incl|inclusive|including|inc|with|plus)\\b(?: of)?(?: all)?(?: \\d+)* $TAX_WORDS\\b|" +
            "\\b$TAX_WORDS (?:incl|included|inclusive|inclusa|incluido)\\b(?! in\\b)",
    )
    private val AFTER = Regex(
        "\\bafter (?:all )?(?:tax|taxes|gst|vat|discounts?|disc|rounding|round off|savings|offers?|coupon|advance|credits?|wallet)\\b",
    )

    private const val MONTH = "(?:jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sept?(?:ember)?|" +
        "oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)"
    private const val YEAR = "(?:\\d{4}|\\d{2})(?![\\p{N}.,])"

    /** "28 Dec 2026", "28-Dec", "Dec 28, 2026", "December 2026": the numbers of a date are no money. */
    private val NAMED_DATE = Regex(
        "(?<!\\p{N})(?:\\d{1,2}(?:st|nd|rd|th)?[\\s\\-./,]*)?(?<!\\p{L})$MONTH\\b\\.?(?:[\\s\\-./]*\\d{1,2},(?=\\s*\\d{4}))?(?:[\\s\\-./,']*$YEAR)?",
        RegexOption.IGNORE_CASE,
    )

    /** Words whose numbers are never money: ids, phone numbers, licences, batches. */
    const val ID_WORDS: String = "gstin|gst no|gst in|fssai|cin|pan|tin|batch|b no|mfg|mfd|lic|licence|license|d l no|txn|" +
        "transaction id|ref|rrn|tid|mid|terminal|approval|auth code|card no|a c no|account no|ph|phone|tel|mob|" +
        "mobile|contact|call|whatsapp|customer care|helpline"

    /** Words that name what a number counts through: "Bill 4821", "Table No 5". */
    const val NUMBERED_WORDS: String = "bill|invoice|inv|receipt|order|token|kot|table|serial|sr"
    private val ID = Regex(
        "\\b(?:$ID_WORDS)\\b|(?<!(?:net|grand|final) )\\b(?:$NUMBERED_WORDS|memo)(?: no| number| id)?$|\\bvoucher (?:no|number|id|code)\\b",
    )

    /** What a number of things bought is followed by: "3 items", "3 Item(s)", "12 pcs". */
    private const val THINGS = "items?(?: s)?|qty|quantity|nos|pcs|pieces?|units?|pkts?|packets?|products?|articles?|guests?|covers?"
    private val THINGS_FIRST = Regex("^(?:$THINGS)\\b\\s*")
    private val MEASURE_FIRST = Regex("^(?:g|gm|gms|kg|mg|ml|l|ltr|oz|lb|cm|km|kms)\\b\\s*")
    private val COUNTED_FIRST = Regex("^(?:$THINGS|points?|pts)\\b\\s*")

    /** What a price is for, printed after it: "2,500.00 nos". */
    private val UNITS = setOf(
        "nos", "pc", "pcs", "piece", "pieces", "unit", "units", "pkt", "pkts", "kg", "kgs", "ltr", "ltrs", "mtr", "mtrs", "box", "set", "pair",
    )

    /** Every word of the lists above, and the small ones that stand between them: what a label with no thing's name is made of. */
    private val KNOWN: Set<String> by lazy {
        listOf(
            TOTAL, STEP, BILL, ASKED, GROSS, AMOUNT, NET_ALONE, TAX, FEE, EXTRA, LESS, ROUND, CARD, PAID, PAID_ALONE, CASH, CHANGE, BALANCE,
            DUE, ONLY_TOLD, OLD_DEBT, SUM_ALONE, NOT_THE_BILL, OWED, PRICE, TURNED_IN, USED, TO_COME_BACK,
            MEASURES, BESIDE_MEASURES,
            listOf(
                "the", "and", "from", "your", "back", "off", "customer", "goods", "sales", "collected", "via", "contactless", "nearest",
                "rupee", "rupees", "inr", "usd", "eur",
            ),
        ).flatten().flatMap { it.split(' ') }.toSet()
    }

    /** A fee for the hour, unlike a "Late fee" that is only asked for when the bill is paid late. */
    private const val LATE_NIGHT = "late night"
    private const val WORD_TOTAL = "total"
    private const val WORD_SUB_TOTAL = "subtotal"

    /** What [label] (normalised) says about its number, or null when it says nothing the bill's sum needs. */
    fun meaningOf(label: String, fuel: Boolean): LabelMeaning? {
        val words = withoutPassing(repaired(label))
        val total = mentions(words, TOTAL)
        val amount = mentions(words, AMOUNT)
        return when {
            !total && ID.containsMatchIn(words) || isAMeasure(words) -> LabelMeaning(LineMeaning.OTHER)
            total && mentions(words, PACK_TOTAL) -> LabelMeaning(LineMeaning.OTHER)
            mentions(words, OWED) -> LabelMeaning(LineMeaning.OTHER, ofAll = total)
            mentions(words, STEP) -> sum(SumRank.STEP)
            mentions(words, TO_COME_BACK) -> LabelMeaning(LineMeaning.MORE)
            mentions(words, TURNED_IN) || (mentions(words, STORED) && mentions(words, USED)) -> LabelMeaning(LineMeaning.LESS, ofAll = total)
            mentions(words, NOT_THE_BILL) && !words.contains(LATE_NIGHT) -> LabelMeaning(LineMeaning.OTHER)
            !total && mentions(words, PRICE) && !mentions(words, BILL) -> LabelMeaning(LineMeaning.OTHER)
            mentions(words, ROUND) && !((total || amount) && mentions(words, ROUNDED)) -> LabelMeaning(LineMeaning.ROUND)
            mentions(words, CARD) -> LabelMeaning(LineMeaning.PAID, ofAll = total)
            mentions(words, LESS) -> LabelMeaning(LineMeaning.LESS, ofAll = total)
            mentions(words, TAX) -> LabelMeaning(LineMeaning.MORE, ofAll = total)
            mentions(words, CHANGE) && !amount -> LabelMeaning(LineMeaning.CHANGE)
            mentions(words, BALANCE) -> LabelMeaning(LineMeaning.BALANCE, if (mentions(words, DUE)) SumRank.ASKED else SumRank.STEP)
            mentions(words, ASKED) -> sum(SumRank.ASKED)
            !total && mentions(words, FEE) -> LabelMeaning(LineMeaning.MORE)
            mentions(words, PAID) || words.trim() in PAID_ALONE ->
                LabelMeaning(LineMeaning.PAID, ofAll = total || amount || mentions(words, listOf("you")))
            mentions(words, BILL) || words.trim() in NET_ALONE -> sum(SumRank.BILL)
            mentions(words, ROUNDED) -> sum(SumRank.BILL)
            (total || amount) && AFTER.containsMatchIn(label) -> sum(SumRank.BILL)
            mentions(words, GROSS) -> sum(SumRank.GROSS)
            total -> sum(SumRank.TOTAL)
            mentions(words, EXTRA) -> LabelMeaning(LineMeaning.MORE)
            amount || (fuel && mentions(words, FUEL_SALE)) -> sum(SumRank.AMOUNT)
            else -> null
        }
    }

    private fun sum(rank: SumRank): LabelMeaning = LabelMeaning(LineMeaning.SUM, rank)

    /** True for cash handed over ("Cash Paid", "Amount Tendered"): alone it is no bill, as it may be more than the bill was. */
    fun isCash(label: String): Boolean = mentions(label, CASH)

    /** True for a payment that is never more than the bill: by card, UPI, cheque or transfer. */
    fun isByCard(label: String): Boolean = mentions(label, BY_CARD + BY_OTHER_WAYS) && !isCash(label)

    /** True for words that only a payment has ("Paid via UPI"), unlike "Cash Box" and "Greeting Card". */
    fun saysPaid(label: String): Boolean = mentions(label, listOf("paid", "payment", "payments", "received", "recd", "rcvd", "tendered"))

    /** True for "Return", which may be goods as well as money. */
    fun mayBeGoodsBack(label: String): Boolean = mentions(label, listOf("return", "returned"))

    /** True for "Refund", which below the money given is the change. */
    fun isRefund(label: String): Boolean = mentions(label, listOf("refund"))

    /**
     * True for savings and taxes that are only told, not taken off or added below the total they are in. Not for a fee that says
     * its tax is in it ("Delivery charge (incl. GST)").
     */
    fun isOnlyTold(label: String): Boolean = mentions(withoutPassing(label), ONLY_TOLD)

    /** True for "Cashback", which comes later, unless a minus says that it is taken off. */
    fun isCashback(label: String): Boolean = mentions(label, listOf("cashback", "cash back"))

    /** True for what pays a part of the bill, so what is left to pay is less than its total. */
    fun isPartPayment(label: String): Boolean = mentions(label, PART_PAYMENT)

    /** True for what was owed before this bill. */
    fun isAnOldDebt(label: String): Boolean = mentions(label, OLD_DEBT)

    /** True when [label] says it is a sum and nothing else ("Grand Total", "Amount to pay"), not a sentence that names one. */
    fun isBareSum(label: String): Boolean = withoutPassing(label).split(' ').all { it.all(Char::isDigit) || it in SUM_ALONE }

    /** True when [line] (normalised) is a bill's total line, whatever stands beside it: never a shop's name, never on a pack. */
    fun isTotalLine(line: String): Boolean {
        val words = repaired(line)
        return listOf(TOTAL, SUB_TOTAL, BILL, ASKED).any { mentions(words, it) } && !mentions(words, PACK_TOTAL)
    }

    /** [words] with a misread "total" put right: the word every bill turns on is often read as "T0TAL", "Tota" or "Iotal". */
    fun repaired(words: String): String = words.split(' ').joinToString(" ") { word ->
        val letters = if (word.any(Char::isLetter)) word.replace('0', 'o').replace('1', 'l') else word
        when {
            isAlmost(letters, WORD_TOTAL) -> WORD_TOTAL
            isAlmost(letters, WORD_SUB_TOTAL) -> WORD_SUB_TOTAL
            else -> word
        }
    }

    /** "Totals" and "tot" are words of their own. */
    private fun isAlmost(word: String, other: String): Boolean = word == other || (word !in TOTAL && isOneOff(word, other))

    /** True when [a] is [b] but for one letter or digit read wrongly, left out or put in. */
    fun isOneOff(a: String, b: String): Boolean {
        val longer = if (a.length >= b.length) a else b
        val shorter = if (a.length >= b.length) b else a
        if (a == b || longer.length - shorter.length > 1) return false
        val same = longer.zip(shorter).takeWhile { (one, other) -> one == other }.size
        val skip = if (longer.length == shorter.length) 1 else 0
        return longer.drop(same + 1) == shorter.drop(same + skip)
    }

    /** [text] without the dates written with a month's name. */
    fun withoutDates(text: String): String = NAMED_DATE.replace(text, " ")

    /** True for "NET" alone: what is left after a discount, or what the bill was before its taxes. */
    fun isNetAlone(label: String): Boolean = label.trim() in NET_ALONE

    /** True for "Bill" alone: a bill's number, or what it comes to when the number beside it is money. */
    fun isBill(label: String): Boolean = label == "bill"

    /** True for a line that tells what holds under some condition, so its number says nothing about this bill. */
    fun isACondition(label: String): Boolean = mentions(label, CONDITION)

    /** True when the number before [words] is a price that is not asked for: "25 FREE". */
    fun isWaived(words: String): Boolean = words in WAIVED

    /** True for words that may stand after a sum without counting it. */
    fun endsASum(words: String): Boolean = words in AFTER_A_SUM

    fun isTip(label: String): Boolean = mentions(label, TIP)

    /** True for a price or a rate of something. */
    fun namesAPrice(label: String): Boolean = mentions(label, PRICE + "rate")

    /** True for the price of the thing a tag is on ("Special Price"), and false for "Unit price" and an old price ("Regular price"). */
    fun isThePrice(label: String): Boolean = mentions(label, PRICE) && !mentions(label, OLD_PRICE + PART_OF_A_PRICE)

    /** True for "Taxable value", which may be less than all that was bought. */
    fun isATaxBase(label: String): Boolean = mentions(label, TAX_BASE)

    /** True for a tax ("CGST 2.5%"), not for a fee with its tax in it ("Convenience fee (incl. of GST)"). */
    fun namesTaxes(label: String): Boolean = mentions(withoutPassing(label), TAX)

    /**
     * True when [label], with no number beside it, heads a table of taxes: "GST Details", "HSN", "Taxable", "CGST SGST Total",
     * "Taxes included in above", or a tax in a row of headings ([inColumns]: "Tax% | Tax Amt").
     */
    fun headsATaxTable(label: String, inColumns: Boolean): Boolean = mentions(label, TAX_BASE + "hsn") ||
        (namesTaxes(label) && (inColumns || mentions(label, TABLE) || label.split(' ').count { it in TAX } > 1)) ||
        (mentions(label, TAX) && mentions(label, ONLY_TOLD) && !mentions(label, TOTAL + BILL + ASKED + AMOUNT))

    /** True when [label], with no number beside it, heads a list of what the total above is made of: "Fee break-up". */
    fun headsABreakdown(label: String): Boolean = mentions(label, TABLE) && mentions(label, FEE + TAX + AMOUNT + PRICE + "bill")

    /** True for what is asked for beside other things only: a delivery, a tax. A fee of another name may be all there is to pay. */
    fun isAlwaysAPart(label: String): Boolean = namesTaxes(label) || mentions(label, PART_FEE)

    /** True for "Delivery fee" and the like, which stand on a bill also when their number was not read. */
    fun isAPartFee(label: String): Boolean = mentions(label, PART_FEE) && mentions(label, FEE)

    /** True for a fee that says it is not asked for ("Delivery fee FREE"): the price in its row is the one of other days. */
    fun namesNoPrice(label: String): Boolean = mentions(label, WAIVED)

    /** True when [label] holds a word that is none of a bill's: a thing's name, a shop's own word for a discount. */
    fun hasOtherWords(label: String): Boolean = label.split(' ').any { word -> word.count(Char::isLetter) > 2 && word !in KNOWN }

    /** [words] without a tax or a discount they only name in passing ("Incl. GST"). */
    fun withoutPassing(words: String): String = IN_PASSING.replace(AFTER.replace(words, " "), " ")

    /** True for "nos" alone. */
    fun isAUnit(words: String): Boolean = words.trim() in UNITS

    /** [words] without the things the number before them counts ("items", "pcs"), or null when it counts none. */
    fun withoutThings(words: String): String? = THINGS_FIRST.withoutIn(words)

    /**
     * [words] without the measure of the number before them ("500 ml", "12 g"), or null when it measures nothing. After an amount
     * of money ([ofMoney]) one letter is no measure: the border of a table is often read as "l".
     */
    fun withoutMeasure(words: String, ofMoney: Boolean): String? = MEASURE_FIRST.withoutIn(words)?.takeUnless { ofMoney && words.length - it.trim().length < 2 }

    /** [withoutThings], or loyalty points, when no other number follows: then the number before is no money at all. */
    fun withoutCounted(words: String): String? = COUNTED_FIRST.withoutIn(words)

    private fun Regex.withoutIn(words: String): String? = if (containsMatchIn(words)) replace(words, "") else null

    /** True for a row that says how much, not for how much money: all its words are of a measure. "Milk 2 litre" is a thing. */
    private fun isAMeasure(words: String): Boolean = words.trim().split(' ').let { all ->
        all.any { it in MEASURES } && all.all { it in MEASURES || it in BESIDE_MEASURES } || all.singleOrNull() in IN_AND_OUT
    }

    /** True when [text] (normalised) holds one of [words] as whole words. */
    fun mentions(text: String, words: List<String>): Boolean {
        val padded = " $text "
        return words.any { padded.contains(" $it ") }
    }
}
