package com.expenses.app.ui.screens.currency

import android.icu.util.Currency
import android.icu.util.ULocale
import com.expenses.app.data.model.Expense
import com.expenses.app.ui.format.CurrencyInfo
import java.text.Collator
import java.text.Normalizer
import java.util.Date
import java.util.Locale

/**
 * One currency that can be added (1.0.0 part G1, build/keep/v1.0.0/spec-G.md b3): its code and its name as a row's
 * title shows it.
 *
 * @param code the ISO 4217 code, for example "USD".
 * @param name the singular name with a capital first letter: "US dollar", "Euro".
 */
data class CurrencyEntry(val code: String, val name: String)

/** The name a row's title shows: the singular name with a capital first letter ("Euro", not ICU's "euro"). */
internal val CurrencyInfo.title: String
    get() = nameSingular.replaceFirstChar { it.titlecase(Locale.ROOT) }

/**
 * The currencies that can be added and the order the currency screens list them in (spec-G.md b3; design/spec/v1.0.0
 * G 185, G 188).
 */
object CurrencyCatalog {
    /** Metals, funds and test codes: not money a person pays with (b3). XAF, XOF, XPF and XCD are money and stay. */
    val NotMoney: Set<String> = setOf(
        "XAU", "XAG", "XPT", "XPD", "XDR", "XSU", "XUA", "XBA", "XBB", "XBC", "XBD", "XTS", "XXX",
        "BOV", "CHE", "CHW", "CLF", "COU", "MXV", "USN", "UYI", "UYW",
    )

    /** SUGGESTED after the phone's own region currency, in this order (b3, G 188). */
    val Suggested: List<String> = listOf("USD", "AED", "GBP", "EUR", "SGD", "SAR", "CAD", "AUD")

    /**
     * Every current currency Android knows, by code, on [today]: legal tender somewhere then, less [NotMoney] and
     * rupees (always there, never offered).
     */
    fun currentCodes(today: Date = Date()): Set<String> =
        Currency.getAvailableCurrencies()
            .map { it.currencyCode }
            .filter { code -> code !in NotMoney && code != Expense.INR && Currency.isAvailable(code, today, null) }
            .toSet()

    /** [codes] as entries, A to Z by English name (ALL CURRENCIES, b3). */
    fun entries(codes: Collection<String>): List<CurrencyEntry> =
        codes.map { CurrencyEntry(it, CurrencyInfo.of(it).title) }.sortedWith(byName)

    /**
     * SUGGESTED (b3): the phone's region currency [region] when it is not rupees, then [Suggested]; each only when it
     * is in [available] and not already in [added].
     */
    fun suggested(region: String?, available: Set<String>, added: Set<String>): List<String> =
        (listOfNotNull(region?.takeIf { it != Expense.INR }) + Suggested)
            .distinct()
            .filter { it in available && it !in added }

    /**
     * The order the Currency sheet lists [codes] in (G 185): rupees first, then those of [Suggested] in its order, then
     * the rest A to Z by name.
     */
    fun sheetOrder(codes: Collection<String>): List<String> {
        val distinct = codes.distinct()
        val rupees = distinct.filter { it == Expense.INR }
        val suggested = Suggested.filter { it in distinct }
        val rest = entries(distinct.filter { it != Expense.INR && it !in Suggested }).map { it.code }
        return rupees + suggested + rest
    }

    /**
     * The currency of the phone's region (the region of [locale]), for the top of SUGGESTED; null when the locale has no
     * region or Android knows no currency for it.
     */
    fun regionCurrency(locale: Locale = Locale.getDefault()): String? {
        if (locale.country.isNullOrEmpty()) return null
        return runCatching { Currency.getInstance(ULocale.forLocale(locale))?.currencyCode }.getOrNull()
            ?.takeIf { it.length == 3 && it != "XXX" }
    }

    /** A to Z by name in English, ignoring case and accents; the code breaks a tie. */
    private val byName: Comparator<CurrencyEntry> = run {
        val collator = Collator.getInstance(Locale.ENGLISH).apply { strength = Collator.PRIMARY }
        Comparator<CurrencyEntry> { a, b -> collator.compare(a.name, b.name) }.thenBy { it.code }
    }
}

/**
 * The search of Add a currency (spec-G.md b3, G 189, G 190): a currency matches when the query starts a word of its
 * name ("dol" finds every dollar), starts its code ("usd"), or starts a word of a country or city that uses it
 * ("Dubai" and "Emirates" find AED). Accents and case are ignored. Nothing is looked up over the network.
 */
object CurrencySearch {
    /**
     * Countries and cities that use a currency whose name does not say where (about 60, b3), by code. A name finds
     * the currency from the start of any of its words.
     */
    val Places: Map<String, List<String>> = mapOf(
        "AED" to listOf("United Arab Emirates", "UAE", "Dubai", "Abu Dhabi", "Sharjah"),
        "USD" to listOf("United States", "USA", "America", "New York"),
        "GBP" to listOf("United Kingdom", "UK", "Britain", "England", "Scotland", "London"),
        "EUR" to listOf(
            "Europe", "Germany", "France", "Italy", "Spain", "Netherlands", "Ireland", "Portugal", "Greece", "Austria",
            "Belgium", "Finland", "Paris", "Berlin", "Rome",
        ),
        "SGD" to listOf("Singapore"),
        "SAR" to listOf("Saudi Arabia", "Riyadh", "Jeddah", "Mecca"),
        "CAD" to listOf("Canada", "Toronto", "Vancouver"),
        "AUD" to listOf("Australia", "Sydney", "Melbourne"),
        "QAR" to listOf("Qatar", "Doha"),
        "KWD" to listOf("Kuwait"),
        "OMR" to listOf("Oman", "Muscat"),
        "BHD" to listOf("Bahrain"),
        "JPY" to listOf("Japan", "Tokyo"),
        "CNY" to listOf("China"),
        "THB" to listOf("Thailand", "Bangkok"),
        "MYR" to listOf("Malaysia", "Kuala Lumpur"),
        "NPR" to listOf("Nepal", "Kathmandu"),
        "LKR" to listOf("Sri Lanka", "Colombo"),
        "BDT" to listOf("Bangladesh", "Dhaka"),
        "MVR" to listOf("Maldives"),
        "NZD" to listOf("New Zealand"),
        "CHF" to listOf("Switzerland", "Zurich"),
        "HKD" to listOf("Hong Kong"),
        "ZAR" to listOf("South Africa"),
        "IDR" to listOf("Indonesia", "Bali"),
        "KRW" to listOf("South Korea", "Seoul"),
        "VND" to listOf("Vietnam"),
    )

    /** The entries of [entries] that [query] finds, in their order; all of them for a blank query. */
    fun search(entries: List<CurrencyEntry>, query: String): List<CurrencyEntry> {
        val wanted = normalize(query)
        if (wanted.isEmpty()) return entries
        return entries.filter { matches(it, wanted) }
    }

    /** True when [query] (already [normalize]d, not empty) finds [entry]. */
    internal fun matches(entry: CurrencyEntry, query: String): Boolean =
        normalize(entry.code).startsWith(query) ||
            startsAWord(normalize(entry.name), query) ||
            Places[entry.code].orEmpty().any { startsAWord(normalize(it), query) }

    /** [text] in lower case without accents, its runs of spaces made one: "  Curaçao " becomes "curacao". */
    internal fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(Marks, "")
            .lowercase(Locale.ROOT)
            .trim()
            .replace(Spaces, " ")

    /** True when [query] starts [text] or starts right after a space, a hyphen or another sign in it. */
    private fun startsAWord(text: String, query: String): Boolean {
        var from = 0
        while (true) {
            val at = text.indexOf(query, from)
            if (at < 0) return false
            if (at == 0 || !text[at - 1].isLetterOrDigit()) return true
            from = at + 1
        }
    }

    private val Marks = Regex("\\p{Mn}+")
    private val Spaces = Regex("\\s+")
}
