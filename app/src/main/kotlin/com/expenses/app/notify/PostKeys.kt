package com.expenses.app.notify

import com.expenses.parser.Direction
import com.expenses.parser.ParseResult
import java.security.MessageDigest

/**
 * The keys a read notification is remembered by (1.0.0, part A; build/keep/v1.0.0/spec.md (c) and b5), so each post is
 * handled once and the same alert posted again is not a second payment. Each is SHA-256 over the joined values with a
 * fixed separator, in hex, cut to its first 32 characters: never the values themselves. The notification's key
 * (`StatusBarNotification.key`, which can hold a Gmail account name) and its text are never kept.
 */
object PostKeys {
    /** Joins the values, so "ab" + "c" and "a" + "bc" give different keys. A character no notification key or amount holds. */
    private const val SEPARATOR = '\u001F'

    /** How many hex characters of the SHA-256 are kept. */
    private const val LENGTH = 32

    private const val HEX = "0123456789abcdef"

    /**
     * This one post: the notification's [notificationKey], its `Notification.when` ([whenMillis]), its facts ([factsKey])
     * and whether it is [plain], which an update of it may be though it says the same and keeps its time. The very same post seen again (a listener reconnect, `getActiveNotifications`) gives the same key
     * while the parser reads it the same way; the pipeline also knows the post by its [slotKey] and post time, which do
     * not hang on the parser (W3 deep review).
     */
    fun postKey(notificationKey: String, whenMillis: Long, factsKey: String?, plain: Boolean = false): String =
        hash(notificationKey, whenMillis.toString(), factsKey.orEmpty(), if (plain) "plain" else "")

    /** The alert's place in the shade: the notification's [notificationKey] alone, the same when the app updates it. */
    fun slotKey(notificationKey: String): String = hash(notificationKey)

    /**
     * What a payment says: direction, amount, currency, reference and payee (the payee's name, else its UPI ID). Null
     * when [result] read no payment (skipped, unreadable or a card bill).
     */
    fun factsKey(result: ParseResult): String? {
        val payment = (result as? ParseResult.Payment)?.payment ?: return null
        return factsKey(payment.direction, payment.amountMinor, payment.currency, payment.referenceId, payment.counterparty ?: payment.vpa)
    }

    /**
     * [factsKey] of a payment that says exactly this: a stored payment gives the key of the notification it was read from
     * while nothing of it was changed. [payee] is the payee's name, else its UPI ID.
     */
    fun factsKey(direction: Direction, amountMinor: Long, currency: String, referenceId: String?, payee: String?): String =
        hash(direction.name, amountMinor.toString(), currency, referenceId.orEmpty(), payee.orEmpty())

    private fun hash(vararg values: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(values.joinToString(SEPARATOR.toString()).toByteArray(Charsets.UTF_8))
        val hex = StringBuilder(digest.size * 2)
        for (byte in digest) {
            val value = byte.toInt() and 0xFF
            hex.append(HEX[value ushr 4]).append(HEX[value and 0x0F])
        }
        return hex.substring(0, LENGTH)
    }
}
