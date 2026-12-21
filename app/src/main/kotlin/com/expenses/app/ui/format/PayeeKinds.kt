package com.expenses.app.ui.format

import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CategoryGuesser
import java.text.Normalizer

/**
 * What kind of payee a name or a UPI ID is, pure Kotlin (no Android): a shop or company, or a person. [payeeWording]
 * reads it for "₹450 at Swiggy" against "₹350 to Ramesh"; lending reads it (1.0.0, build/keep/v1.0.0/spec-E.md b5 and
 * b7, R4) so a shop, company or bank is never filled in as a friend's name and never suggested as a friend paid back.
 */
object PayeeKinds {
    /** True when [text] holds a run of 6 or more digits: a phone or account number, as in a person's UPI ID. */
    fun hasLongDigits(text: String): Boolean = LONG_DIGITS.containsMatchIn(text)

    /**
     * True when the name [name] (paid on UPI ID [vpa], or null) is a shop's: a merchant the category keywords know, or a
     * word such as "Store", "Traders" or "Pharmacy". Accents are dropped first ("CAFÉ" reads as "cafe").
     */
    fun nameIsShop(name: String, vpa: String? = null): Boolean {
        val plain = withoutMarks(name)
        return CategoryGuesser.guess(plain, vpa) != Category.OTHER || SHOP_WORDS.containsMatchIn(CategoryGuesser.merchantKey(plain))
    }

    /**
     * True when the name [name] is a shop's ([nameIsShop]) or a company's (spec-E.md R4): "Cashfree Payments", "Orbit
     * Logistics", "Acme Technologies", "Zeta Capital". Wider than [nameIsShop], for the names lending must not take for
     * a friend's.
     */
    fun nameIsShopOrCompany(name: String, vpa: String? = null): Boolean =
        nameIsShop(name, vpa) || COMPANY_WORDS.containsMatchIn(CategoryGuesser.merchantKey(withoutMarks(name)))

    /** True when UPI ID [vpa] is a shop's QR code or a payment gateway's ("paytmqr…", "…@okbizaxis"). */
    fun upiIdIsShop(vpa: String): Boolean {
        val lower = vpa.lowercase()
        return SHOP_UPI_ID.containsMatchIn(lower.substringBefore('@')) || lower.substringAfter('@').startsWith("okbiz")
    }

    private fun withoutMarks(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD).replace(MARKS, "")

    /** A run of 6 or more digits: a phone or account number, as in a person's UPI ID. */
    private val LONG_DIGITS = Regex("[0-9]{6,}")

    /** Accents and other combining marks, dropped so "CAFÉ DE FLORE" reads as "cafe de flore". */
    private val MARKS = Regex("\\p{M}+")

    /** Words of a shop's or company's name, matched as whole words of [CategoryGuesser.merchantKey]. */
    private val SHOP_WORDS = Regex(
        "\\b(?:" + listOf(
            "store", "stores", "shop", "shoppe", "stall", "mart", "kirana", "bazaar", "bazar", "super", "supermarket",
            "market", "general", "provisions", "traders", "trading", "enterprises", "enterprise", "agency", "agencies",
            "limited", "ltd", "pvt", "private", "llp", "company", "corporation", "corp", "industries", "services",
            "solutions", "retail", "india", "sports", "motors", "electronics", "mobiles", "fashion", "garments",
            "collection", "emporium", "depot", "centre", "center", "pharmacy", "chemist", "chemists", "medical",
            "medicals", "medicos", "clinic", "hospital", "diagnostics", "hotel", "hotels", "restaurant", "cafe", "bakery",
            "bakers", "sweets", "foods", "kitchen", "dhaba", "canteen", "tea", "chai", "coffee", "juice", "dairy",
            "fuels", "petroleum", "station", "salon", "studio", "travels", "tours",
        ).joinToString("|") + ")\\b",
    )

    /** More words of a company's name (spec-E.md R4), for lending only: payment gateways, payroll, finance, software. */
    private val COMPANY_WORDS = Regex(
        "\\b(?:" + listOf(
            "payments", "payment", "pay", "logistics", "technologies", "technology", "tech", "labs", "payroll",
            "finance", "financial", "fintech", "capital", "securities", "insurance", "bank", "ventures", "infotech",
            "software", "systems", "global", "international",
        ).joinToString("|") + ")\\b",
    )

    /** The start of the UPI ID of a shop's QR code or payment gateway, before "@". */
    private val SHOP_UPI_ID = Regex("^(?:paytmqr|paytm-|bharatpe|gpay-|q[0-9]{6,}|razorpay|rzp|cashfree|payu|billdesk|mab\\.)")
}
