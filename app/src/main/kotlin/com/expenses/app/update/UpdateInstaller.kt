package com.expenses.app.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.core.content.IntentCompat
import com.expenses.app.sms.appContainer
import java.io.File
import java.io.IOException

/** What Android's installer said about a session. */
enum class InstallStatus {
    /** Android needs the person to say yes in its own dialog. */
    NEEDS_PERSON,

    /** Installed: Android now replaces the app (this process ends). */
    DONE,

    /** The person said no in Android's dialog. */
    CANCELLED,

    /** Android refused or could not install it. */
    FAILED,
}

/**
 * Hands a checked APK to Android's installer in a `PackageInstaller` session (no FileProvider; ACTION_INSTALL_PACKAGE
 * is deprecated). The session's answer goes to [UpdateInstallReceiver]. Needs "Install unknown apps" for this app
 * ([canInstall]); App update explains that step first (v0.3.3 63).
 */
object UpdateInstaller {
    private const val SESSION_FILE = "base.apk"
    private const val REQUEST_STATUS = 0

    /** True when Android lets this app install packages. */
    fun canInstall(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    /**
     * Writes [apk] into a new session and commits it. Returns false when that could not be done (the file went, no
     * room, Android refused the session); the session is then abandoned. Android answers through the receiver.
     */
    fun install(context: Context, apk: File): Boolean {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
            // Android always asks the person, as App update says ("Android asks once more before it installs").
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
            }
        }
        var sessionId = -1
        return try {
            sessionId = installer.createSession(params)
            installer.openSession(sessionId).use { session ->
                apk.inputStream().use { input ->
                    session.openWrite(SESSION_FILE, 0, apk.length()).use { output ->
                        input.copyTo(output)
                        session.fsync(output)
                    }
                }
                session.commit(statusReceiver(context).intentSender)
            }
            true
        } catch (_: IOException) {
            if (sessionId >= 0) runCatching { installer.abandonSession(sessionId) }
            false
        } catch (_: RuntimeException) {
            if (sessionId >= 0) runCatching { installer.abandonSession(sessionId) }
            false
        }
    }

    /** The status of a session, as [PackageInstaller.EXTRA_STATUS] gives it. */
    fun statusOf(code: Int): InstallStatus = when (code) {
        PackageInstaller.STATUS_PENDING_USER_ACTION -> InstallStatus.NEEDS_PERSON
        PackageInstaller.STATUS_SUCCESS -> InstallStatus.DONE
        PackageInstaller.STATUS_FAILURE_ABORTED -> InstallStatus.CANCELLED
        else -> InstallStatus.FAILED
    }

    /** Mutable: Android adds the status and, when it needs the person, its dialog's intent to it. */
    private fun statusReceiver(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_STATUS,
        Intent(context, UpdateInstallReceiver::class.java).setPackage(context.packageName),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
    )
}

/**
 * Gets Android's answer about an update session ([UpdateInstaller]). Not exported: only the session's own PendingIntent
 * reaches it. Nothing is logged.
 */
class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = UpdateInstaller.statusOf(intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE))
        val confirm = if (status == InstallStatus.NEEDS_PERSON) {
            IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
        } else {
            null
        }
        context.appContainer.appUpdates.onInstallerStatus(status, confirm)
    }
}
