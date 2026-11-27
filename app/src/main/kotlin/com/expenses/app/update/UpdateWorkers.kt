package com.expenses.app.update

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.expenses.app.sms.appContainer
import kotlin.coroutines.cancellation.CancellationException

/**
 * The daily update check ([UpdateChecker.checkIfDue]): run by WorkManager every 12 hours and at each start, with a
 * connection. It asks GitHub only when the switch is on and a day has passed. It always ends as a success: a failed
 * check waits for the next one, and nothing is logged.
 */
class UpdateCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        applicationContext.appContainer.appUpdates.checker.checkIfDue()
        return Result.success()
    }
}

/**
 * Downloads and checks the newest release's APK ([UpdateDownloader]) after the person tapped "Download and install".
 * Expedited, so it carries on when App update closes; on Android 11 and older it then runs as a foreground service
 * with the download's notification. Cancel (in the app or on the notification) stops it and deletes what arrived.
 */
class UpdateDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val updates = applicationContext.appContainer.appUpdates
        val cancel = WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)
        return try {
            val outcome = updates.downloader.run { release, done, total ->
                updates.onDownloadProgress(release, done, total, cancel)
            }
            updates.onDownloadEnded(outcome)
            Result.success()
        } catch (e: CancellationException) {
            updates.onDownloadStopped()
            throw e
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val release = applicationContext.appContainer.appUpdates.knownRelease()
        val notification = UpdateNotifications.downloading(applicationContext, release, 0, release.size, null)
        return ForegroundInfo(UpdateNotifications.NOTIFICATION_ID, notification)
    }
}
