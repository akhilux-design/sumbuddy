package com.expenses.app.lend

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import com.expenses.app.R
import com.expenses.app.data.model.Expense
import com.expenses.app.ui.format.formatMoney
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * The reminder a friend can be sent about money lent to them (spec decision 16;
 * design/spec/screens/03-getting-paid-back 62, 63). It holds no link and nothing about an SMS; it is written on the
 * phone and handed to the app the person picks in Android's share sheet ([LendRemindShare]). Nothing goes through the
 * server and nothing is stored about it.
 */
sealed interface LendReminder {
    /** The friend's short name ("Hi Rahul"). */
    val friend: String

    /**
     * About one loan: "Hi Rahul, a reminder about the ₹5,000 I lent you on 12 Nov. ₹3,000 is still to come back.
     * Thanks!"; with nothing back yet the middle sentence is left out (C 71).
     *
     * @param amountMinor the loan's amount.
     * @param lentOn the day it was lent; a day of another year than [today] carries its year ("12 Nov 2025").
     * @param outMinor what is still out on it.
     * @param today today, for the year.
     * @param currency 1.0.0: the loan's currency, whose mark the amounts are written with.
     */
    data class OneLoan(
        override val friend: String,
        val amountMinor: Long,
        val lentOn: LocalDate,
        val outMinor: Long,
        val today: LocalDate,
        val currency: String = Expense.INR,
    ) : LendReminder

    /**
     * About a person with several open loans: "Hi Rahul, a reminder about the money I lent you. ₹4,500 is still to come
     * back. Thanks!" (C 72).
     *
     * @param outMinor everything they still owe.
     * @param currency 1.0.0: the currency of their loans (one currency at a time, spec-G.md b10).
     */
    data class Person(override val friend: String, val outMinor: Long, val currency: String = Expense.INR) : LendReminder

    /** The message, in the app's words. */
    fun text(res: Resources): String = when (this) {
        is OneLoan -> {
            val amount = formatMoney(amountMinor, currency)
            val day = lentOn.format(if (lentOn.year == today.year) DayMonth else DayMonthYear)
            if (outMinor >= amountMinor) {
                res.getString(R.string.lend_remind_one_nothing_back, friend, amount, day)
            } else {
                res.getString(R.string.lend_remind_one, friend, amount, day, formatMoney(outMinor, currency))
            }
        }
        is Person -> res.getString(R.string.lend_remind_person, friend, formatMoney(outMinor, currency))
    }

    /** Making the reminder of a loan or of a person. */
    companion object {
        /**
         * The reminder for [friend] about their loans still open, [open] (amount, day, what is out): with one, that
         * loan's message; with more, the person's, for everything still out. Null when nothing is out. The loans are all
         * in [currency] (1.0.0).
         */
        fun forPerson(friend: String, open: List<OpenFace>, today: LocalDate, currency: String = Expense.INR): LendReminder? =
            when (open.size) {
                0 -> null
                1 -> open.single().let { OneLoan(friend, it.amountMinor, it.lentOn, it.outMinor, today, currency) }
                else -> Person(friend, open.sumOf { it.outMinor }, currency)
            }
    }

    /**
     * What a reminder reads of one open loan.
     *
     * @param amountMinor the loan's amount.
     * @param lentOn the day it was lent.
     * @param outMinor what is still out on it, above 0.
     */
    data class OpenFace(val amountMinor: Long, val lentOn: LocalDate, val outMinor: Long)
}

/** "12 Nov". */
private val DayMonth: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM")

/** "12 Nov 2025", for a day of another year. */
private val DayMonthYear: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy")

/**
 * Sending a reminder: Android's share sheet over a plain-text `ACTION_SEND`, so the person picks WhatsApp, SMS or any
 * app, and the chat. The text is never logged.
 */
object LendRemindShare {
    /** What [share] starts: the chooser over `ACTION_SEND` text/plain with [text]. */
    fun intentFor(text: String): Intent =
        Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null)

    /** Opens the share sheet with [text]. False when nothing on the phone could take it. */
    fun share(context: Context, text: String): Boolean = try {
        context.startActivity(intentFor(text).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
