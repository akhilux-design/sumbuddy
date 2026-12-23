package com.expenses.app.data.income

import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.parser.Direction
import com.expenses.parser.MoneyInKind
import com.expenses.parser.ParsedPayment
import com.expenses.parser.SmsMessage
import com.expenses.parser.SmsParser

/**
 * What the bank's words say stored money in is (1.0.0 part I, build/keep/v1.0.0/spec-I.md b4, critic): salary,
 * interest, a refund, cashback, a reversal, a loan. The hint is never stored (Room stays at 11), so the screens that
 * need it read the kept SMS again in memory: the Count as income sheet (the category it starts on, "This looks like a
 * refund.") and an income's page ("The bank's message says salary."). They read the payer again the same way
 * ([payer]), so a payer rule is kept under the name the bank sends when the person changed "From". The text is only
 * parsed: nothing of it is logged or sent anywhere. A row read from a notification keeps no text, so it has neither.
 */
object MoneyInHints {
    /**
     * The hint of [expense]'s kept SMS as [parser] reads it now, or null: not money in read from an SMS, no text kept,
     * or the text no longer reads as money in of this amount and currency (so words about another amount are never
     * taken for this one). Parses: call it off the main thread.
     */
    fun of(expense: Expense, parser: SmsParser): MoneyInKind? = readAgain(expense, parser)?.moneyIn

    /**
     * The payer of [expense]'s kept SMS as [parser] reads it now, whatever name its page shows, or null: as for [of], or
     * the message names nobody. Parses: call it off the main thread.
     */
    fun payer(expense: Expense, parser: SmsParser): String? = readAgain(expense, parser)?.counterparty

    /** [expense]'s kept SMS read again, or null when there is none or it no longer reads as this money in. */
    private fun readAgain(expense: Expense, parser: SmsParser): ParsedPayment? {
        if (expense.source != ExpenseSource.SMS || expense.direction != Direction.CREDIT) return null
        val sender = expense.smsSender ?: return null
        val text = expense.originalMessage?.takeIf { it.isNotBlank() } ?: return null
        val received = expense.smsReceivedAt ?: expense.occurredAt
        val read = parser.readIgnoringSkips(SmsMessage(sender, text, received.toEpochMilli())) ?: return null
        return read.takeIf {
            it.direction == Direction.CREDIT && it.amountMinor == expense.amountMinor && it.currency == expense.currency
        }
    }
}
