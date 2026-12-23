package com.expenses.app.ui.screens.currency

import android.content.res.Resources
import com.expenses.app.R
import com.expenses.app.ui.format.CurrencyInfo
import com.expenses.app.ui.format.formatCount
import com.expenses.app.ui.format.formatMoney
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/** How 1,234.50 looks in a currency, for Add a currency's rows (spec-G.md b3, G 188): the whole part of 1234.5 and its decimals. */
private const val SAMPLE_MAJOR = 1234L
private const val SAMPLE_HALF_DENOMINATOR = 2L

/**
 * A row's subtitle on Add a currency (G 188): the code and how 1,234.50 looks in it, "USD · $1,234.50",
 * "KWD · KWD 1,234.500"; a currency without decimals shows the whole part, "JPY · JP¥1,234".
 */
internal fun addRowDetail(resources: Resources, code: String): String {
    val info = CurrencyInfo.of(code)
    val sample = SAMPLE_MAJOR * info.minorPerMajor + info.minorPerMajor / SAMPLE_HALF_DENOMINATOR
    return resources.getString(R.string.currency_add_row_detail, info.code, formatMoney(sample, info, alwaysShowMinor = true))
}

/**
 * A row's subtitle on the Currency sheet (G 182): what was spent, "₹18,240 in November"; "Nothing in November" for a month
 * with nothing in it, and "Nothing spent in November" when it has income ([hasIncome]; W11 review, BW11-7).
 */
internal fun sheetRowTotal(resources: Resources, code: String, totalMinor: Long, month: YearMonth, hasIncome: Boolean = false): String {
    val name = month.month.getDisplayName(TextStyle.FULL, Locale.getDefault())
    return when {
        totalMinor != 0L -> resources.getString(R.string.currency_sheet_month_total, formatMoney(totalMinor, code), name)
        hasIncome -> resources.getString(R.string.currency_sheet_month_nothing_spent, name)
        else -> resources.getString(R.string.currency_sheet_month_nothing, name)
    }
}

/**
 * The body of "Delete US dollars?" (spec-G.md b6, G 187), built from the counts, each part only when its count is
 * above zero: "6 payments, 1 income and 1 loan in US dollars are deleted. 3 card payments from your bank messages go
 * back under rupees, where they are not counted. This cannot be undone." Income typed by hand is counted apart from the
 * payments (1.0.0 part I, build/keep/v1.0.0/spec-I.md G 187).
 */
internal fun deleteBody(resources: Resources, ask: CurrencyDeleteAsk): String {
    val plural = CurrencyInfo.of(ask.code).namePlural
    val kinds = listOf(
        ask.typed to R.plurals.currency_delete_payments,
        ask.income to R.plurals.currency_delete_income,
        ask.loans to R.plurals.currency_delete_loans,
    ).filter { (count, _) -> count > 0 }
    val words = kinds.map { (count, words) -> resources.getQuantityString(words, count, formatCount(count)) }
    val deleted = when (words.size) {
        0 -> null
        1 -> resources.getQuantityString(R.plurals.currency_delete_one_kind, kinds.single().first, words.single(), plural)
        2 -> resources.getString(R.string.currency_delete_both, words[0], words[1], plural)
        else -> resources.getString(R.string.currency_delete_three, words[0], words[1], words[2], plural)
    }
    val kept = ask.fromPhone.takeIf { it > 0 }?.let {
        resources.getQuantityString(R.plurals.currency_delete_from_phone, it, formatCount(it))
    }
    return listOfNotNull(deleted, kept, resources.getString(R.string.currency_delete_cannot_undo)).joinToString(" ")
}

/**
 * The body of "Keep US dollars apart?" (spec-G.md b4, G 191), with G 192's second paragraph when [moving] payments
 * read from the phone in it move there.
 */
internal fun keepApartBody(resources: Resources, code: String, moving: Int): String {
    val plural = CurrencyInfo.of(code).namePlural
    val body = resources.getString(R.string.currency_keep_apart_body, plural)
    if (moving <= 0) return body
    val more = resources.getQuantityString(R.plurals.currency_keep_apart_moving, moving, formatCount(moving), plural)
    return "$body\n\n$more"
}
