package com.expenses.app.update

import android.Manifest
import android.app.Notification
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
import com.expenses.app.ui.nav.AppLink
import com.expenses.app.ui.theme.appLook

/**
 * The "App updates" notifications (v0.3.3 54 to 56): "SumBuddy 0.3.4 is ready" with Update (once per version),
 * "Downloading SumBuddy 0.3.4" with the bar, "2.6 of 4.2 MB · 62%" and Cancel, and "SumBuddy 0.3.4 is ready to install"
 * when the download ends while App update is not open. Each opens App update; "ready to install" opens it and asks
 * Android to install at once. "is ready" and "Downloading" share one key, so the newer replaces the one before; "ready
 * to install" has its own tag and is posted only after the other is cancelled, so Android treats it as a new notification:
 * it never drops a new one, while it drops updates of an existing one posted more than about five times a second (the
 * download's bar moves often, see [DownloadNoticePacer]).
 */
object UpdateNotifications {
    /** The id of the "App updates" channel. */
    const val CHANNEL_ID: String = "app_updates"

    /** The one notification id of the channel. */
    const val NOTIFICATION_ID: Int = 0x55_50_44

    /** The tag of "SumBuddy 0.3.4 is ready" (a new version) and "Downloading". */
    const val TAG: String = "app_update"

    /** The tag of "ready to install". */
    const val READY_TAG: String = "app_update_ready"

    private const val REQUEST_OPEN = 0
    private const val REQUEST_INSTALL = 1
    private const val NO_ICON = 0
    private const val PERCENT = 100

    /** True when the app may post notifications now (allowed on Android 13 and later, and not turned off). */
    fun enabled(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /** "SumBuddy 0.3.4 is ready" / "Tap to see what's new and update." with Update. */
    fun postAvailable(context: Context, release: ReleaseInfo) {
        val open = open(context, install = false)
        post(
            context,
            TAG,
            builder(context)
                .setContentTitle(context.getString(R.string.update_notify_available_title, appName(context), release.versionName))
                .setContentText(context.getString(R.string.update_notify_available_text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .addAction(NO_ICON, context.getString(R.string.update_banner_action), open)
                .build(),
        )
    }

    /**
     * The quiet "Downloading SumBuddy 0.3.4" notification with its bar, "2.6 of 4.2 MB · 62%" and [cancel]. Built here
     * and posted by the download worker (also as its foreground notification on Android 11 and older).
     */
    fun downloading(context: Context, release: ReleaseInfo, done: Long, total: Long, cancel: PendingIntent?): Notification {
        val percent = percentOf(done, total)
        val builder = builder(context)
            .setContentTitle(context.getString(R.string.update_notify_downloading_title, appName(context), release.versionName))
            .setContentText(progressText(context, done, total))
            .setProgress(PERCENT, percent, total <= 0)
            .setContentIntent(open(context, install = false))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
        if (cancel != null) builder.addAction(NO_ICON, context.getString(R.string.update_cancel), cancel)
        return builder.build()
    }

    /** Shows (or moves) the download's bar. */
    fun postDownloading(context: Context, notification: Notification) = post(context, TAG, notification)

    /**
     * "SumBuddy 0.3.4 is ready to install" / "Tap to install. Android asks you first." The download's bar is cancelled
     * first and this one has its own tag, so it is a new notification that Android always shows, never an update of the
     * bar that it could drop.
     */
    fun postReady(context: Context, release: ReleaseInfo) {
        post(
            context,
            READY_TAG,
            builder(context)
                .setContentTitle(context.getString(R.string.update_notify_ready_title, appName(context), release.versionName))
                .setContentText(context.getString(R.string.update_notify_ready_text))
                .setContentIntent(open(context, install = true))
                .setAutoCancel(true)
                .build(),
        )
    }

    /** Removes whichever update notification shows. */
    fun cancel(context: Context) {
        val manager = NotificationManagerCompat.from(context)
        manager.cancel(TAG, NOTIFICATION_ID)
        manager.cancel(READY_TAG, NOTIFICATION_ID)
    }

    /** Creates the "App updates" channel; safe to call again. */
    fun createChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.update_channel),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply { description = context.getString(R.string.update_channel_description, appName(context)) }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /** "2.6 of 4.2 MB · 62%". */
    fun progressText(context: Context, done: Long, total: Long): String =
        context.getString(R.string.update_progress, megabytes(done), megabytes(maxOf(total, done)), percentOf(done, total))

    /** [done] of [total] as a whole percent, 0 to 100. */
    fun percentOf(done: Long, total: Long): Int =
        if (total <= 0) 0 else ((done.coerceIn(0, total) * PERCENT) / total).toInt()

    private fun builder(context: Context): NotificationCompat.Builder {
        createChannel(context)
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .appLook(context)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setShowWhen(true)
    }

    /** Posts [notification] under [tag], after taking away the one under the other tag: one update notification shows. */
    private fun post(context: Context, tag: String, notification: Notification) {
        val manager = NotificationManagerCompat.from(context)
        manager.cancel(if (tag == TAG) READY_TAG else TAG, NOTIFICATION_ID)
        if (!enabled(context)) return
        try {
            manager.notify(tag, NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Notifications were turned off between the check and the post: the banner on You still says it.
        }
    }

    private fun open(context: Context, install: Boolean): PendingIntent = PendingIntent.getActivity(
        context,
        if (install) REQUEST_INSTALL else REQUEST_OPEN,
        MainActivity.openLinkIntent(context, AppLink.Update(install = install)),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun appName(context: Context): String = context.getString(R.string.app_name)
}

/** [bytes] in megabytes with one decimal, "4.2" (1 MB = 1,000,000 bytes, as Android's own file sizes count). */
fun megabytes(bytes: Long): String {
    val tenths = (bytes.coerceAtLeast(0) + MB_TENTH / 2) / MB_TENTH
    return "${tenths / 10}.${tenths % 10}"
}

private const val MB_TENTH = 100_000L
