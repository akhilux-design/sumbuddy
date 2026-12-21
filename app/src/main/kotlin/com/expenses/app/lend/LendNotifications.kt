package com.expenses.app.lend

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.expenses.app.MainActivity
import com.expenses.app.R
import com.expenses.app.data.model.Expense
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.nav.AppLink
import com.expenses.app.ui.theme.appLook

/**
 * What the "Money you lent" notification says about money in (spec b10; design/spec/screens/02-everyday 251). Only a
 * friend's short name and amounts, never anything of the SMS.
 */
sealed interface RepaidNotice {
    /** What arrived, in minor units of [currency]. */
    val amountMinor: Long

    /** 1.0.0: the money in's currency (an ISO 4217 code), whose mark the amounts are written with. */
    val currency: String

    /**
     * The SMS names a friend who owes the person: "Was this Rahul paying you back?" / "₹2,000 arrived. Rahul still owes
     * you ₹6,500.".
     *
     * @param friend the friend's short name.
     * @param owedMinor everything they still owe, before this money.
     */
    data class SameName(
        override val amountMinor: Long,
        val friend: String,
        val owedMinor: Long,
        override val currency: String = Expense.INR,
    ) : RepaidNotice

    /** The amount is what one friend still owes: "₹2,500 arrived. It matches what Priya still owes you.". */
    data class SameAmount(override val amountMinor: Long, val friend: String, override val currency: String = Expense.INR) : RepaidNotice

    /** Several friends may have sent it: "Was this a friend paying you back?" / "₹1,000 arrived. Tap to say who it was from.". */
    data class Several(override val amountMinor: Long, override val currency: String = Expense.INR) : RepaidNotice
}

/**
 * The "Money you lent" notifications (spec b10; design/spec/screens/02-everyday 251): one per money in that looks like
 * a friend paying back a loan, posted by [LendMatcher]. A tap opens Money received for it ([AppLink.Repaid]); nothing
 * is marked until the person says so there. It goes when the person answers on that screen, or deletes the money in
 * ([cancel]). No notification ever goes to the friend.
 */
object LendNotifications {
    /** The id of the "Money you lent" channel. */
    const val CHANNEL_ID: String = "lend"

    /** The tag of every one of these notifications; its id is the money in's ([notificationId]). */
    const val TAG: String = "lend"

    /** The words of [notice]: its title. */
    fun title(context: Context, notice: RepaidNotice): String = when (notice) {
        is RepaidNotice.SameName -> context.getString(R.string.lend_notify_title, notice.friend)
        is RepaidNotice.SameAmount -> context.getString(R.string.lend_notify_title, notice.friend)
        is RepaidNotice.Several -> context.getString(R.string.lend_notify_title_several)
    }

    /** The words of [notice]: the line under its title. */
    fun body(context: Context, notice: RepaidNotice): String {
        val amount = formatMoney(notice.amountMinor, notice.currency)
        return when (notice) {
            is RepaidNotice.SameName ->
                context.getString(R.string.lend_notify_same_name, amount, notice.friend, formatMoney(notice.owedMinor, notice.currency))
            is RepaidNotice.SameAmount -> context.getString(R.string.lend_notify_same_amount, amount, notice.friend)
            is RepaidNotice.Several -> context.getString(R.string.lend_notify_several, amount)
        }
    }

    /**
     * Posts the notification of money in [creditId]. The same money read twice gives one notification. Does nothing
     * without POST_NOTIFICATIONS on Android 13 and later, or when the person turned notifications off.
     */
    fun post(context: Context, creditId: Long, notice: RepaidNotice) {
        if (!enabled(context)) return
        createChannel(context)
        val id = notificationId(creditId)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .appLook(context)
            .setContentTitle(title(context, notice))
            .setContentText(body(context, notice))
            .setStyle(NotificationCompat.BigTextStyle().bigText(body(context, notice)))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setShowWhen(true)
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    context,
                    id,
                    MainActivity.openLinkIntent(context, AppLink.Repaid(creditId)),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            .build()
        try {
            NotificationManagerCompat.from(context).notify(TAG, id, notification)
        } catch (_: SecurityException) {
            // Notifications were turned off between the check and the post: nothing to show.
        }
    }

    /** Removes the notification of money in [creditId], if it shows: the person answered, or deleted the money in. */
    fun cancel(context: Context, creditId: Long) {
        NotificationManagerCompat.from(context).cancel(TAG, notificationId(creditId))
    }

    /** Creates the "Money you lent" channel; safe to call again. */
    fun createChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL_ID, context.getString(R.string.lend_channel), NotificationManager.IMPORTANCE_DEFAULT)
            .apply { description = context.getString(R.string.lend_channel_description) }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /** The notification id of money in [creditId]: the key `repaid:<creditId>` of spec b10. */
    fun notificationId(creditId: Long): Int = (KEY_PREFIX + creditId).hashCode()

    private fun enabled(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private const val KEY_PREFIX = "repaid:"
}
