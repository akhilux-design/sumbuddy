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
        "exclusive", "without", "taxable", "assessable", "base amount", "base amt", "base fare", "basic", "ht", "hors",
        "netto", "zwischensumme", "imponible",
    )
    private val BILL = listOf(
        "grand total", "g total", "gr total", "grandtotal", "net amount", "net amt", "nett amount", "nett total", "net total",
        "bill amount", "bill amt", "bill total", "bill value", "total bill", "final total", "final amount", "final bill",
        "final price", "order total", "order amount", "invoice total", "invoice amount", "invoice value",
    )
    private val ASKED = listOf(
        "to pay", "payable", "to be paid", "please pay", "you pay", "amount due", "amt due", "total due", "due amount",
        "net due", "payment due", "zu zahlen", "a pagar", "da pagare", "net à payer", "net a payer", "te betalen",
    )
    private val GROSS = listOf("gross")
    private val AMOUNT = listOf("amount", "amt", "fare")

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
    private val LESS = listOf(
        "discount", "disc", "less", "coupon", "promo", "promotion", "offer", "offers", "wallet", "credit", "credits",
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
    private val PAID = BY_CARD + listOf(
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
        "dont", "di cui",
    )
    private val OLD_DEBT = listOf("previous", "prev", "old balance", "last balance")

    /** The words of a label that is a sum and nothing else ("Grand Total", "Amount to be paid"). */
    private val SUM_ALONE = setOf(
        "total", "tot", "grand", "g", "gr", "net", "nett", "amount", "amt", "bill", "final", "to", "pay", "payable", "due",
        "invoice", "order", "be", "paid", "rs", "inr",
    )

    /** How many, how heavy, loyalty points, and debts and balances that are not this bill's. */
    private val NOT_THE_BILL = listOf(
        "qty", "quantity", "items", "item s", "nos", "pcs", "pieces", "units", "covers", "guests", "weight", "wt", "km",
        "points", "point", "pts", "reward", "rewards", "earn", "earned", "opening", "closing", "available", "wallet balance",
        "card balance", "account balance", "per", "each", "suggested", "if", "mrp", "rate", "volume", "vol", "density", "after",
        "late",
    ) + OLD_DEBT

    /** All that is owed, old debts with this bill: its amount only when the bill has no other sum. */
    private val OWED = listOf("outstanding")

    /** A price is one thing's, unless it is the total's ("Total Price"). */
    private val PRICE = listOf("price")
    private val FUEL_SALE = listOf("sale")

    /** Points and coins that were turned into money off this bill. */
    private val TURNED_IN = listOf("redeemed", "redeem", "redemption", "discount")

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

    /** Words whose numbers are never money: ids, phone numbers, licences, batches. */
    const val ID_WORDS: String = "gstin|gst no|gst in|fssai|cin|pan|tin|batch|b no|mfg|mfd|lic|licence|license|d l no|txn|" +
        "transaction id|ref|rrn|tid|mid|terminal|approval|auth code|card no|a c no|account no|ph|phone|tel|mob|" +
        "mobile|contact|call|whatsapp|customer care|helpline"

    /** Words that name what a number counts through: "Bill 4821", "Table No 5". */
    const val NUMBERED_WORDS: String = "bill|invoice|inv|receipt|order|token|kot|table|voucher|serial|sr"
    private val ID = Regex("\\b(?:$ID_WORDS)\\b|(?<!(?:net|grand|final) )\\b(?:$NUMBERED_WORDS|memo)(?: no| number| id)?$")

    /** What a number of things bought is followed by: "3 items", "3 Item(s)", "12 pcs". */
    private const val THINGS = "items?(?: s)?|qty|quantity|nos|pcs|pieces?|units?|pkts?|packets?|products?|articles?"
    private val THINGS_FIRST = Regex("^(?:$THINGS)\\b\\s*")
    private val MEASURE_FIRST = Regex("^(?:g|gm|gms|kg|mg|ml|l|ltr|oz|lb|cm|km)\\b\\s*")
    private val COUNTED_FIRST = Regex("^(?:$THINGS|points?|pts)\\b\\s*")

    /** What [label] (normalised) says about its number, or null when it says nothing the bill's sum needs. */
    fun meaningOf(label: String, fuel: Boolean): LabelMeaning? {
        val words = withoutPassing(label)
        val total = mentions(words, TOTAL)
        val amount = mentions(words, AMOUNT)
        return when {
            !total && ID.containsMatchIn(words) -> LabelMeaning(LineMeaning.OTHER)
            total && mentions(words, PACK_TOTAL) -> LabelMeaning(LineMeaning.OTHER)
            mentions(words, OWED) -> LabelMeaning(LineMeaning.OTHER, ofAll = total)
            mentions(words, STEP) -> sum(SumRank.STEP)
            mentions(words, TURNED_IN) -> LabelMeaning(LineMeaning.LESS, ofAll = total)
            mentions(words, NOT_THE_BILL) -> LabelMeaning(LineMeaning.OTHER)
            !total && mentions(words, PRICE) && !mentions(words, BILL) -> LabelMeaning(LineMeaning.OTHER)
            mentions(words, ROUND) && !(total && mentions(words, ROUNDED)) -> LabelMeaning(LineMeaning.ROUND)
            mentions(words, CARD) -> LabelMeaning(LineMeaning.PAID, ofAll = total)
            mentions(words, LESS) -> LabelMeaning(LineMeaning.LESS, ofAll = total)
            mentions(words, TAX) -> LabelMeaning(LineMeaning.MORE, ofAll = total)
            mentions(words, CHANGE) -> LabelMeaning(LineMeaning.CHANGE)
            mentions(words, BALANCE) -> LabelMeaning(LineMeaning.BALANCE, if (mentions(words, DUE)) SumRank.ASKED else SumRank.STEP)
            mentions(words, ASKED) -> sum(SumRank.ASKED)
            !total && mentions(words, FEE) -> LabelMeaning(LineMeaning.MORE)
            mentions(words, PAID) || words.trim() in PAID_ALONE ->
                LabelMeaning(LineMeaning.PAID, ofAll = total || amount || mentions(words, listOf("you")))
            mentions(words, BILL) || words.trim() in NET_ALONE -> sum(SumRank.BILL)
            total && mentions(words, ROUNDED) -> sum(SumRank.BILL)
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

    /** True for a payment that is never more than the bill: by card or UPI. */
    fun isByCard(label: String): Boolean = mentions(label, BY_CARD) && !isCash(label)

    /** True for "Return", which may be goods as well as money. */
    fun mayBeGoodsBack(label: String): Boolean = mentions(label, listOf("return", "returned"))

    /** True for savings and taxes that are only told, not taken off or added below the total they are in. */
    fun isOnlyTold(label: String): Boolean = mentions(label, ONLY_TOLD)

    /** True for what pays a part of the bill, so what is left to pay is less than its total. */
    fun isPartPayment(label: String): Boolean = mentions(label, PART_PAYMENT)

    /** True for what was owed before this bill. */
    fun isAnOldDebt(label: String): Boolean = mentions(label, OLD_DEBT)

    /** True when [label] says it is a sum and nothing else ("Grand Total", "Amount to pay"), not a sentence that names one. */
    fun isBareSum(label: String): Boolean = label.split(' ').all { it in SUM_ALONE }

    /** True when [line] (normalised) is a bill's total line, whatever stands beside it: never a shop's name, never on a pack. */
    fun isTotalLine(line: String): Boolean =
        listOf(TOTAL, SUB_TOTAL, BILL, ASKED).any { mentions(line, it) } && !mentions(line, PACK_TOTAL)

    /** True when [label] heads a table of taxes: "GST Details", "HSN", "Taxable". */
    fun namesTaxes(label: String): Boolean = mentions(label, TAX) || mentions(label, listOf("taxable", "hsn"))

    /** [words] without a tax or a discount they only name in passing ("Incl. GST"). */
    fun withoutPassing(words: String): String = IN_PASSING.replace(AFTER.replace(words, " "), " ")

    /** [words] without the things the number before them counts ("items", "pcs"), or null when it counts none. */
    fun withoutThings(words: String): String? = THINGS_FIRST.withoutIn(words)

    /** [words] without the measure of the number before them ("500 ml", "12 g"), or null when it measures nothing. */
    fun withoutMeasure(words: String): String? = MEASURE_FIRST.withoutIn(words)

    /** [withoutThings], or loyalty points, when no other number follows: then the number before is no money at all. */
    fun withoutCounted(words: String): String? = COUNTED_FIRST.withoutIn(words)

    private fun Regex.withoutIn(words: String): String? = if (containsMatchIn(words)) replace(words, "") else null

    /** True when [text] (normalised) holds one of [words] as whole words. */
    fun mentions(text: String, words: List<String>): Boolean {
        val padded = " $text "
        return words.any { padded.contains(" $it ") }
    }

    /** True for "Net Total" and "Net Amount": after the discount, but on some bills before the tax. */
    fun isNet(label: String): Boolean = mentions(label, listOf("net", "nett"))
}
