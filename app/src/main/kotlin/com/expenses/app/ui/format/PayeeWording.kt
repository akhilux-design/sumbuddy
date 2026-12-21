package com.expenses.app.ui.format

import androidx.annotation.StringRes
import com.expenses.app.R
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.PaidWith

/**
 * How a payment's amount and payee read together. The design's merchants read "₹450 at Swiggy"; that reads wrong for
 * a person paid by UPI ("₹350 at Ramesh") and for something typed in ("₹350 at Auto to station"), so those read
 * "₹350 to Ramesh" and "₹350 for Auto to station". Used by Home's payment card, the "Payment detected" notification
 * and Expense added.
 *
 * Owned by the small-fixes area (docs/groups-build-plan.md), which checked the rule against the parser's sample SMS
 * (see [payeeWording]).
 */
enum class PayeeWording(@StringRes val amountAndPayee: Int) {
    /** A shop or service: "₹450 at Swiggy". */
    AT(R.string.format_amount_at),

    /** A person, an account or a UPI ID that money was sent to: "₹350 to Ramesh", "₹5,000 to Vikram Sethi". */
    TO(R.string.format_amount_to),

    /** What it was for, as typed: "₹350 for Auto to station". */
    FOR(R.string.format_amount_for),
}

/**
 * How this payment's amount and payee read together.
 *
 * - Typed in, or someone else's group expense: "for", since the payee is what it was for.
 * - The payee shown is a UPI ID (the SMS gives no name), or a name holding one or a phone or account number: "to".
 * - A card payment: "at" (cards pay shops).
 * - A bank transfer (NEFT, IMPS, RTGS, net banking, cheque, mandate): "to"; it goes to an account or a biller.
 * - UPI, a wallet or a payment of unknown kind: "at" when the name is a shop's (a merchant the category keywords know,
 *   a word such as "Store", "Traders" or "Pharmacy", or a merchant QR code's UPI ID), else "to". Banks print a UPI
 *   payee's registered name, and most names that are not a shop's are people's. "To" also reads right for a shop, so
 *   the doubtful case reads "to".
 */
fun Expense.payeeWording(): PayeeWording = when {
    source == ExpenseSource.MANUAL || source == ExpenseSource.GROUP -> PayeeWording.FOR
    payeeIsAddress() -> PayeeWording.TO
    paidWith == PaidWith.CARD || paidWith == PaidWith.ATM -> PayeeWording.AT
    paidWith == PaidWith.BANK_TRANSFER -> PayeeWording.TO
    looksLikeShop() -> PayeeWording.AT
    else -> PayeeWording.TO
}

/** True when the payee shown is a UPI ID or holds a phone or account number: money sent to an address. */
private fun Expense.payeeIsAddress(): Boolean {
    val name = counterparty ?: return counterpartyVpa != null
    return name.contains('@') || PayeeKinds.hasLongDigits(name)
}

/** True when the payee's name, or the UPI ID it was paid on, is a shop's ([PayeeKinds]). */
private fun Expense.looksLikeShop(): Boolean {
    val name = counterparty ?: return false
    if (PayeeKinds.nameIsShop(name, counterpartyVpa)) return true
    return counterpartyVpa?.let(PayeeKinds::upiIdIsShop) ?: false
}
