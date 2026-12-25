package com.expenses.parser

import java.time.Instant
import java.time.ZoneId

/** Who reported a payment the phone read (1.0.0). */
sealed interface Reporter {
    /** An SMS whose header [Banks.fromSender] knows. */
    data object BankSms : Reporter

    /** Any other SMS: a UPI app's, a merchant's, a biller's. */
    data object OtherSms : Reporter

    /** A notification of a listed app ([packageName], "com.google.android.apps.nbu.paisa.user"). */
    data class App(val packageName: String) : Reporter

    companion object {
        /** The reporter of an SMS from [sender]: [BankSms] when [Banks.fromSender] knows the header, else [OtherSms]. */
        fun ofSms(sender: String): Reporter = if (Banks.fromSender(sender) != null) BankSms else OtherSms
    }
}

/** One payment read from one SMS or notification, as handed to [Duplicates.compare] and [Duplicates.keepBankCopies]. */
data class ReadPayment(
    val reporter: Reporter,
    /** When the phone got the report: the SMS's receive time, or the notification's post time. Epoch millis. */
    val atMillis: Long,
    val payment: ParsedPayment,
    /** The SMS it was read from; null for a notification, which is never kept. */
    val smsOrNull: SmsMessage? = null,
) {
    /** A payment read from [sms]: the reporter comes from its sender ([Reporter.ofSms]), the time is its receive time. */
    constructor(sms: SmsMessage, payment: ParsedPayment) :
        this(Reporter.ofSms(sms.sender), sms.receivedAtMillis, payment, sms)

    /** The SMS this payment was read from. Only for a payment read from an SMS: a notification has none. */
    val sms: SmsMessage
        get() = checkNotNull(smsOrNull) { "This payment was read from a notification, not an SMS" }
}

/** Which of two reports [Duplicates.compare] keeps. */
enum class Keep {
    /** Two payments: keep both. */
    BOTH,

    /** One payment: keep the earlier report, the later one is a copy. */
    FIRST,

    /** One payment: keep the later report (the bank's SMS), the earlier one is a copy. */
    SECOND,
}

/**
 * Removes second reports of the same payment, so each payment is counted once and always from the bank's SMS.
 *
 * Apps, billers and merchants often confirm a payment that the bank also reports ("Paid Rs 450 to Swiggy" from a
 * UPI app, then "Rs 450 debited" from the bank). Two reports could be the same payment when they move money the same
 * way (both debits or both credits) by exactly the same amount in the same currency, and either print the same
 * reference number or arrive within the window of each other. Who reported them then decides ([compare]).
 */
object Duplicates {
    /** Default time between two reports of one payment. */
    const val DEFAULT_WINDOW_MILLIS: Long = 15 * 60 * 1000

    /**
     * Whether [earlier] and [later] are one payment, and which report to keep. Not the same direction,
     * currency and amount, or neither the same reference nor within [windowMillis]: [Keep.BOTH]. Otherwise:
     *
     * - A bank SMS and a bank SMS: one payment only with the same reference ([Keep.FIRST]), else [Keep.BOTH], because
     *   two real payments of the same amount a few minutes apart (two cups of tea) are common.
     * - A bank SMS and any other report, in either order: the bank's SMS is kept ([Keep.FIRST] or [Keep.SECOND]).
     * - Two notifications of the same app: one payment only with the same reference ([Keep.FIRST]), else [Keep.BOTH]:
     *   after the bank SMS cut most small payments are reported by an app alone, and two teas must stay two.
     * - Any other pair (two other SMS, two different apps, an app and another SMS): the earlier report ([Keep.FIRST]).
     */
    fun compare(earlier: ReadPayment, later: ReadPayment, windowMillis: Long = DEFAULT_WINDOW_MILLIS): Keep {
        if (!couldBeOne(earlier, later, windowMillis)) return Keep.BOTH
        val first = earlier.reporter
        val second = later.reporter
        return when {
            first == Reporter.BankSms && second == Reporter.BankSms -> if (sameReference(earlier, later)) Keep.FIRST else Keep.BOTH
            first == Reporter.BankSms -> Keep.FIRST
            second == Reporter.BankSms -> Keep.SECOND
            first is Reporter.App && first == second -> if (sameReference(earlier, later)) Keep.FIRST else Keep.BOTH
            else -> Keep.FIRST
        }
    }

    /**
     * Returns [items] without the copies, in their original order. Each pair is decided by [compare], the item that
     * comes first in [items] as the earlier one.
     */
    fun keepBankCopies(items: List<ReadPayment>, windowMillis: Long = DEFAULT_WINDOW_MILLIS): List<ReadPayment> {
        val drop = BooleanArray(items.size)
        for (i in items.indices) {
            for (j in i + 1 until items.size) {
                if (drop[i]) break
                if (drop[j]) continue
                when (compare(items[i], items[j], windowMillis)) {
                    Keep.FIRST -> drop[j] = true
                    Keep.SECOND -> drop[i] = true
                    Keep.BOTH -> Unit
                }
            }
        }
        return items.filterIndexed { index, _ -> !drop[index] }
    }

    /**
     * Whether two reports of about the time [atMillis] that print the references [a] and [b] are of two payments: both are UPI
     * references and not the same. Any other pair says nothing: an app or a shop prints an id of its own ("Txn ID
     * 778812349901", "T2511161305...") beside the UPI reference the bank prints for the same payment.
     *
     * A UPI reference is 12 digits and begins with the last digit of the year and the day of the year ("6320..." on 16
     * November 2026); a day either way is taken as well.
     */
    fun areTwoUpiPayments(a: String?, b: String?, atMillis: Long): Boolean {
        if (a == null || b == null || a == b) return false
        val day = Instant.ofEpochMilli(atMillis).atZone(INDIA).toLocalDate()
        val starts = (-1L..1L).map { day.plusDays(it) }.map { "${it.year % 10}${it.dayOfYear.toString().padStart(3, '0')}" }
        return listOf(a, b).all { reference -> UPI_REFERENCE.matches(reference) && starts.any(reference::startsWith) }
    }

    private val UPI_REFERENCE = Regex("\\d{12}")
    private val INDIA = ZoneId.of("Asia/Kolkata")

    private fun couldBeOne(a: ReadPayment, b: ReadPayment, windowMillis: Long): Boolean {
        val p = a.payment
        val q = b.payment
        if (p.direction != q.direction || p.currency != q.currency || p.amountMinor != q.amountMinor) return false
        return sameReference(a, b) || kotlin.math.abs(a.atMillis - b.atMillis) <= windowMillis
    }

    private fun sameReference(a: ReadPayment, b: ReadPayment): Boolean {
        val r = a.payment.referenceId
        return r != null && r == b.payment.referenceId
    }
}
