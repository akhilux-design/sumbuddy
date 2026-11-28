package com.expenses.app.cardbill

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.expenses.app.MainActivity
import com.expenses.app.R
import com.expenses.app.ui.format.formatRupees
import com.expenses.app.ui.format.shortName
import com.expenses.app.ui.nav.AppLink
import com.expenses.app.ui.theme.appLook
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * The "Card bills" notifications (docs/card-bills.md 2.7; design 02-everyday/04 and 146): "HDFC Millennia bill due in
 * 3 days" / "Friends owe you ₹8,200 of the ₹24,300.", with "Remind friends" when friends owe part of it, and "Mark as
 * paid" (v0.3.3 79). Only the card's name, the amounts, the due date and friends' first names show; never an SMS. A
 * tap opens the Card bill view; Remind friends opens it and runs Remind everyone once; Mark as paid and Undo are
 * handled by [CardBillActionReceiver] without opening the app, and the reminder changes in place ([postMarkedPaid],
 * v0.3.3 80).
 */
object CardBillNotifications {
    /** The id of the "Card bills" channel. */
    const val CHANNEL_ID: String = "card_bills"

    /** The tag of every card bill notification; its id is the bill's ([notificationId]). */
    const val TAG: String = "card_bill"

    /**
     * The extra that tells a "marked as paid" notification ([postMarkedPaid]) from a reminder ([post]), read back from
     * the notifications that show ([isMarkedPaid]).
     */
    const val EXTRA_MARKED_PAID: String = "com.expenses.app.cardbill.extra.MARKED_PAID"

    private const val REQUEST_OPEN = 0
    private const val REQUEST_REMIND = 1
    private const val REQUEST_MARK_PAID = 2
    private const val REQUEST_UNDO = 3
    private const val REQUESTS_PER_BILL = 4
    private const val NO_ICON = 0

    /** True when the app may post notifications now: allowed on Android 13 and later, and not turned off. */
    fun enabled(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /**
     * The notification's title on [today] for a bill due on [dueDate]: "HDFC Millennia bill due in 3 days". Past its due
     * date (only after Undo on a bill marked paid late): "HDFC Millennia bill was due 21 Nov".
     */
    fun title(context: Context, detail: CardBillDetail, dueDate: LocalDate, today: LocalDate): String {
        val name = cardName(context, detail)
        val days = ChronoUnit.DAYS.between(today, dueDate).toInt()
        return when {
            days < 0 -> context.getString(R.string.cardbill_notify_was_due, name, dueDate.format(dayMonth()))
            days == 0 -> context.getString(R.string.cardbill_notify_due_today, name)
            days == 1 -> context.getString(R.string.cardbill_notify_due_tomorrow, name)
            else -> context.resources.getQuantityString(R.plurals.cardbill_notify_due_in, days, name, days)
        }
    }

    /**
     * The notification's text: "Friends owe you ₹8,200 of the ₹24,300.", "Rahul owes you ₹4,100 of the ₹24,300." for
     * one friend, or "Pay ₹24,300 by 21 Nov." when nobody owes part of it or nobody is signed in.
     */
    fun body(context: Context, detail: CardBillDetail, dueDate: LocalDate): String {
        val total = formatRupees(detail.bill.totalDueMinor)
        val friends = detail.friends
        return when (friends.size) {
            0 -> context.getString(R.string.cardbill_notify_pay_by, total, dueDate.format(dayMonth()))
            1 -> context.getString(R.string.cardbill_notify_friend, shortName(friends.single().name), formatRupees(detail.friendsMinor), total)
            else -> context.getString(R.string.cardbill_notify_friends, formatRupees(detail.friendsMinor), total)
        }
    }

    /**
     * The text of the reminder after Mark as paid (v0.3.3 80): "Friends still owe you ₹8,200 of the ₹24,300.", "Rahul
     * still owes you ₹4,100 of the ₹24,300." for one friend, or "No more reminders for this ₹24,300 bill." when nobody
     * owes part of it or nobody is signed in.
     */
    fun markedPaidBody(context: Context, detail: CardBillDetail): String {
        val total = formatRupees(detail.bill.totalDueMinor)
        val friends = detail.friends
        return when (friends.size) {
            0 -> context.getString(R.string.cardbill_notify_marked_alone, total)
            1 -> context.getString(
                R.string.cardbill_notify_marked_friend,
                shortName(friends.single().name),
                formatRupees(detail.friendsMinor),
                total,
            )
            else -> context.getString(R.string.cardbill_notify_marked_friends, formatRupees(detail.friendsMinor), total)
        }
    }

    /**
     * Posts the reminder of [detail] on [today] (02-everyday/146, v0.3.3 79): Remind friends when friends owe part of
     * it, then Mark as paid. [quietly] (Undo) puts it back in place of the "marked as paid" one without a sound.
     * Does nothing without a due date, or when notifications are not allowed ([enabled]).
     */
    fun post(context: Context, detail: CardBillDetail, today: LocalDate, quietly: Boolean = false) {
        val dueDate = detail.bill.dueDate ?: return
        if (!enabled(context)) return
        createChannel(context)
        val billId = detail.bill.id
        val builder = builder(context, billId, quietly)
            .setContentTitle(title(context, detail, dueDate, today))
            .setContentText(body(context, detail, dueDate))
        if (detail.friendsMinor > 0) {
            builder.addAction(NO_ICON, context.getString(R.string.cardbill_notify_remind), open(context, billId, remind = true))
        }
        builder.addAction(
            NO_ICON,
            context.getString(R.string.cardbill_notify_mark_paid),
            action(context, billId, CardBillActionReceiver.ACTION_MARK_PAID, REQUEST_MARK_PAID),
        )
        notify(context, billId, builder)
    }

    /**
     * Changes the reminder of [detail] in place after Mark as paid (v0.3.3 80): "HDFC Millennia bill marked as paid" /
     * "Friends still owe you ₹8,200 of the ₹24,300.", with Undo, and Remind friends when friends owe part of it. No
     * sound: it answers a tap. A tap opens the Card bill view, paid and marked by you. It stays until swiped away.
     */
    fun postMarkedPaid(context: Context, detail: CardBillDetail) {
        if (!enabled(context)) return
        createChannel(context)
        val billId = detail.bill.id
        val builder = builder(context, billId, quietly = true)
            .setContentTitle(context.getString(R.string.cardbill_notify_marked_paid, cardName(context, detail)))
            .setContentText(markedPaidBody(context, detail))
            .addExtras(Bundle().apply { putBoolean(EXTRA_MARKED_PAID, true) })
            .addAction(
                NO_ICON,
                context.getString(R.string.cardbill_notify_undo),
                action(context, billId, CardBillActionReceiver.ACTION_UNDO, REQUEST_UNDO),
            )
        if (detail.friendsMinor > 0) {
            builder.addAction(NO_ICON, context.getString(R.string.cardbill_notify_remind), open(context, billId, remind = true))
        }
        notify(context, billId, builder)
    }

    /** True when [notification] is a "marked as paid" one ([postMarkedPaid]), not a reminder. */
    fun isMarkedPaid(notification: Notification): Boolean = notification.extras.getBoolean(EXTRA_MARKED_PAID, false)

    /** Removes the notification of bill [billId], if it shows. */
    fun cancel(context: Context, billId: Long) {
        NotificationManagerCompat.from(context).cancel(TAG, notificationId(billId))
    }

    /**
     * Removes every card bill notification that no longer says the truth: a reminder whose bill is not in [reminders]
     * (the current bills not paid), and a "marked as paid" one whose bill is not in [markedPaid] (the bills the person
     * marked paid). What a notification is comes from [known] (by bill: true for "marked as paid"), what this process
     * last posted, which Android may not list yet; else from the notification's own extra ([isMarkedPaid]).
     *
     * @return the bills whose notification was removed.
     */
    fun cancelStale(context: Context, reminders: Set<Long>, markedPaid: Set<Long>, known: Map<Long, Boolean>): Set<Long> {
        val byId = HashMap<Int, Long>()
        (reminders + markedPaid + known.keys).forEach { byId[notificationId(it)] = it }
        val manager = context.getSystemService(NotificationManager::class.java)
        val removed = HashSet<Long>()
        for (shown in manager.activeNotifications) {
            if (shown.tag != TAG) continue
            val billId = byId[shown.id]
            val marked = billId?.let(known::get) ?: isMarkedPaid(shown.notification)
            val keep = billId != null && billId in (if (marked) markedPaid else reminders)
            if (!keep) {
                manager.cancel(TAG, shown.id)
                billId?.let(removed::add)
            }
        }
        return removed
    }

    /** Creates the "Card bills" channel; safe to call again. */
    fun createChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.cardbill_channel),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply { description = context.getString(R.string.cardbill_channel_description) }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /** The notification id of bill [billId]. */
    fun notificationId(billId: Long): Int = billId.hashCode()

    private fun cardName(context: Context, detail: CardBillDetail): String =
        detail.cardName ?: context.getString(R.string.onboarding_account_credit_card)

    /** What both notifications share; [quietly] when it changes one that shows. */
    private fun builder(context: Context, billId: Long, quietly: Boolean): NotificationCompat.Builder =
        NotificationCompat.Builder(context, CHANNEL_ID)
            // The app's one small icon and colour (docs/card-bills.md 2.7): the status bar shows one icon for the app.
            .appLook(context)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setShowWhen(true)
            .setAutoCancel(true)
            .setOnlyAlertOnce(quietly)
            .setContentIntent(open(context, billId, remind = false))

    private fun notify(context: Context, billId: Long, builder: NotificationCompat.Builder) {
        try {
            NotificationManagerCompat.from(context).notify(TAG, notificationId(billId), builder.build())
        } catch (_: SecurityException) {
            // Notifications were turned off between the check and the post: nothing to show.
        }
    }

    private fun action(context: Context, billId: Long, action: String, request: Int): PendingIntent = PendingIntent.getBroadcast(
        context,
        billId.hashCode() * REQUESTS_PER_BILL + request,
        Intent(context, CardBillActionReceiver::class.java)
            .setAction(action)
            .putExtra(CardBillActionReceiver.EXTRA_BILL_ID, billId),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun open(context: Context, billId: Long, remind: Boolean): PendingIntent = PendingIntent.getActivity(
        context,
        billId.hashCode() * REQUESTS_PER_BILL + if (remind) REQUEST_REMIND else REQUEST_OPEN,
        MainActivity.openLinkIntent(context, AppLink.CardBill(billId, remind)),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun dayMonth(): DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
}
