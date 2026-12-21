package com.expenses.app.data.model

/**
 * The currency the app shows now ("the open currency", build/keep/v1.0.0/spec-G.md b1) and the currencies the person
 * added, as `SettingsRepository` keeps them (`current_currency`, `currencies`; plan-1.0.md 1.3). Rupees until part G
 * lets the person add and switch currencies.
 *
 * Every per-currency list and total takes one, and only ViewModels pass it (spec-G.md R1): background readers (the
 * "Payment detected" notifications, What we've read, onboarding's scan, the lending question) read every currency, so a
 * switch never cancels, posts or changes a notification.
 *
 * - A row's **home currency** is its own currency when that is added, else rupees ([homeOf]).
 * - A row is **listed** in the open currency when its home currency is the open one ([lists]): a payment in a
 *   currency not added is listed under rupees, with its own mark, and never counted.
 * - A row is **counted** only in its own currency, and only when that is the open one ([counts]).
 *
 * @param code the open currency's ISO 4217 code.
 * @param added the currencies the person added; always holds rupees and [code].
 */
data class OpenCurrency(val code: String = Expense.INR, val added: Set<String> = setOf(Expense.INR)) {
    init {
        require(Expense.INR in added && code in added) { "added must hold INR and the open currency" }
    }

    /** True while rupees are open. */
    val isRupees: Boolean get() = code == Expense.INR

    /** The currency a row in [currency] is listed under: [currency] when it is added, else rupees. */
    fun homeOf(currency: String): String = if (currency in added) currency else Expense.INR

    /** True when a row in [currency] is listed while this currency is open. */
    fun lists(currency: String): Boolean = homeOf(currency) == code

    /** True when an added debit in [currency] counts in the totals while this currency is open: only its own. */
    fun counts(currency: String): Boolean = currency == code

    /** The open currency and the added ones. */
    companion object {
        /** Rupees open, nothing else added: every phone until part G, and every phone that never adds a currency. */
        val Rupees: OpenCurrency = OpenCurrency()

        /**
         * The open currency from the stored keys: [current] when it is added, else rupees; [currencies] with rupees put
         * back when missing.
         */
        fun of(current: String?, currencies: Set<String>?): OpenCurrency {
            val added = (currencies.orEmpty() + Expense.INR)
            val code = current?.takeIf { it in added } ?: Expense.INR
            return OpenCurrency(code, added)
        }
    }
}
