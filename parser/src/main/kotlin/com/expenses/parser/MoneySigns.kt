package com.expenses.parser

/**
 * The money signs and currency codes the app reads, in one table, so a bank SMS, a payment notification and a
 * photographed bill name a currency the same way (1.0.0, build/keep/v1.0.0/plan-1.0.md 1.5 items 3 and 4).
 *
 * - Rupees: "₹", "₨", "Rs", "INR" and "Rupees", in any case.
 * - "$" is US dollars unless it is glued to a prefix: "US$" US dollars, "S$" Singapore dollars, "A$" and "AU$"
 *   Australian dollars, "C$" and "CA$" Canadian dollars, "HK$" Hong Kong dollars, "NZ$" New Zealand dollars. The
 *   prefixes are read in capitals only. A "$" glued to any other letters ("R$", "MX$") is not read at all.
 * - "€" euros, "£" pounds.
 * - "¥" is not read: it is yen or yuan. The codes "JPY" and "CNY" are.
 * - The codes of [FOREIGN_CODES], in capitals only, so words such as "try" or "php" never count.
 */
object MoneySigns {
    const val INR = "INR"

    /** Currencies Indian cards are commonly used in abroad. Read in capitals only. */
    val FOREIGN_CODES: Set<String> = linkedSetOf(
        "USD", "EUR", "GBP", "AED", "SGD", "JPY", "AUD", "CAD", "CHF", "THB", "MYR", "HKD", "SAR", "QAR",
        "NZD", "CNY", "OMR", "KWD", "BHD", "LKR", "NPR", "IDR", "ZAR", "SEK", "KRW", "VND", "MVR", "TRY",
        "EGP", "PHP", "DKK", "NOK", "PLN", "CZK", "HUF", "ILS", "KES", "MUR", "BDT", "PKR", "TWD", "MXN",
        "BRL", "RUB", "KZT", "UZS", "GEL", "AZN", "JOD", "MAD", "TZS", "UGX", "ARS", "CLP", "COP", "PEN",
        "ISK", "RON", "BGN", "MMK", "KHR", "LAK", "BTN", "FJD", "SCR", "MOP",
    )

    /** Signs and the currency each stands for, longest first. The ones that start with letters are read in capitals. */
    private val SIGNS: List<Pair<String, String>> = listOf(
        "US$" to "USD", "AU$" to "AUD", "CA$" to "CAD", "HK$" to "HKD", "NZ$" to "NZD",
        "S$" to "SGD", "A$" to "AUD", "C$" to "CAD",
        "$" to "USD", "€" to "EUR", "£" to "GBP",
    )
    private val SIGN_CURRENCY: Map<String, String> = SIGNS.toMap()

    /** Rupee forms, compared in capitals. */
    private val RUPEE_FORMS = setOf("₹", "₨", "RS", "INR", "RUPEES")

    /**
     * The currency [token] names, as an ISO 4217 code ("INR", "USD", "SGD"), or null when the app does not read it as
     * money ("¥", "R$", "usd", a word). [token] is the sign or code alone, as printed: "$", "US$", "€", "Rs.", "INR",
     * "USD". Spaces around it and one closing "." or ":" are ignored ("Rs." and "INR:" are rupees).
     */
    fun currencyOf(token: String): String? {
        val trimmed = token.trim().removeSuffix(":").removeSuffix(".").trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.uppercase() in RUPEE_FORMS) return INR
        SIGN_CURRENCY[trimmed]?.let { return it }
        return trimmed.takeIf { it in FOREIGN_CODES }
    }

    /** One code of [FOREIGN_CODES] in capitals, checked by a fixed-width lookbehind (much cheaper than every code at every position). */
    internal val CODE: String = "(?-i:[A-Z]{3})(?<=(?-i:${FOREIGN_CODES.joinToString("|")}))"

    /** The signs: the ones that start with letters in capitals only, then "$", "€" and "£". */
    private val SIGN: String = "(?-i:" +
        SIGNS.filter { (sign, _) -> sign.first().isLetter() }.joinToString("|") { (sign, _) -> Regex.escape(sign) } +
        ")|\\$|€|£"

    /**
     * A currency token printed before an amount, for regexes that ignore case: the rupee forms in any case (the text
     * is normalised first, so "₹" is already "Rs"), a sign, or a code of [FOREIGN_CODES].
     */
    internal val TOKEN: String = "(?:Rs|INR|Rupees|$SIGN|$CODE)"

    /** [TOKEN] without the rupee forms: a sign or a code of another currency. */
    internal val FOREIGN_TOKEN: String = "(?:$SIGN|$CODE)"
}
