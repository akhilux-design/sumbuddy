package com.expenses.app.update

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.io.File
import java.time.Clock
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where a download is, in this process. */
sealed interface DownloadState {
    /** Nothing downloads. */
    data object Idle : DownloadState

    /** [done] of [total] bytes have arrived ([total] 0 when not known yet). */
    data class Running(val done: Long, val total: Long) : DownloadState

    /** The last download did not work. */
    data class Failed(val problem: DownloadProblem) : DownloadState
}

/** A problem App update shows in its banner. */
enum class UpdateProblem {
    /** "You're offline". */
    OFFLINE,

    /** "Could not download". */
    DOWNLOAD_FAILED,

    /** "The download did not match". */
    MISMATCH,

    /** "Could not install" (not drawn; follows "Could not download"). */
    INSTALL_FAILED,

    /** "Could not check" (not drawn): "Check now" got no answer. */
    CHECK_FAILED,
}

/**
 * Everything You and App update show about updates.
 *
 * @param enabled false in a build that does not check (no row, no banner).
 * @param installedName the installed version, "0.3.3".
 * @param checksOn "Check for updates" as it is now.
 * @param otherStore true when another app store installed the app (the switch then starts off).
 * @param lastCheckAt when a check last got an answer.
 * @param release the newer release found that this app can take, or null when up to date.
 * @param ready true when its APK is downloaded, checked and still in the cache.
 * @param download the download in this process.
 * @param checking true while "Check now" runs.
 * @param problem the problem to show, or null.
 */
data class UpdateOverview(
    val enabled: Boolean,
    val installedName: String,
    val checksOn: Boolean,
    val otherStore: Boolean,
    val lastCheckAt: Instant?,
    val release: ReleaseInfo?,
    val ready: Boolean,
    val download: DownloadState,
    val checking: Boolean,
    val problem: UpdateProblem?,
)

/** What App update can ask for. Implemented by [AppUpdates]; tests pass a fake. */
interface UpdateActions {
    /** Turns "Check for updates" on or off. */
    fun setChecksOn(on: Boolean)

    /** "Check now". */
    fun checkNow()

    /** "Download and install" or "Try again": downloads the newest release in the background. */
    fun download()

    /** "Cancel" while downloading. */
    fun cancelDownload()

    /** "Install": hands the checked APK to Android's installer, which asks the person. */
    fun install()

    /** True when Android lets this app install packages ("Install unknown apps" is allowed for it). */
    fun canInstallPackages(): Boolean

    /** App update is open ([open] true) or closed: while it is open no update notification is shown. */
    fun screenOpen(open: Boolean)
}

/**
 * The in-app update (v0.3.3, App update): the daily check, the download, the check of the file and the hand-over to
 * Android's installer. One per process, made by the container.
 *
 * - The check ([UpdateChecker]) runs from WorkManager: a unique periodic job every 12 hours and a one-time job at each
 *   start, both only with a connection and only while "Check for updates" is on; the once-a-day rule decides whether
 *   either asks GitHub. A new version is announced once.
 * - Nothing downloads until the person taps "Download and install". The download ([UpdateDownloader]) runs in an
 *   expedited job, so it carries on when the screen closes; a quiet notification shows its bar while App update is
 *   not open (moved at most once a second, [DownloadNoticePacer]), and "ready to install" when it ends there.
 * - [install] writes the APK into a `PackageInstaller` session; [UpdateInstallReceiver] gets Android's answer. Android
 *   asks the person in its own dialog, started from App update while it is open ([confirmations]), else by tapping
 *   the "ready to install" notification.
 *
 * @param context the application context.
 * @param config this build's update settings.
 * @param store what the check keeps.
 * @param source where releases are read from.
 * @param clock gives "now".
 * @param scope the app's scope, for work that outlives a screen.
 * @param io the dispatcher for file work.
 * @param online whether the phone is online now.
 */
class AppUpdates(
    private val context: Context,
    val config: UpdateConfig,
    private val store: UpdateStore,
    source: UpdateSource,
    private val clock: Clock,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher,
    private val online: StateFlow<Boolean>,
) : UpdateActions {
    /** The installed app; read once, as an update replaces the process. */
    private val installed: InstalledApp by lazy { installedApp(context) }

    /** Where downloads are kept. */
    private val dir: File get() = File(context.cacheDir, UPDATES_DIR)

    /** The check. */
    val checker: UpdateChecker = UpdateChecker(
        store = store,
        source = source,
        app = { installed },
        config = config,
        announcer = { release -> if (screens.value == 0) UpdateNotifications.postAvailable(context, release) },
        clock = clock,
    )

    /** The download. */
    val downloader: UpdateDownloader = UpdateDownloader(source, store, { installed }, config, AndroidArchiveInspector(context), dir)

    private val download = MutableStateFlow<DownloadState>(DownloadState.Idle)
    private val checking = MutableStateFlow(false)
    private val checkProblem = MutableStateFlow<UpdateProblem?>(null)
    private val installFailed = MutableStateFlow(false)
    private val screens = MutableStateFlow(0)
    private val confirm = MutableStateFlow<Intent?>(null)
    private val pacer = DownloadNoticePacer()

    /** Android's install dialog, waiting to be started by App update while it is open; [confirmStarted] clears it. */
    val confirmations: StateFlow<Intent?> = confirm.asStateFlow()

    /** What You and App update show; emits again on every change. */
    val overview: Flow<UpdateOverview> = combine(
        store.prefs,
        download,
        checking,
        combine(checkProblem, installFailed) { check, install -> check to install },
    ) { prefs, downloading, isChecking, (check, install) ->
        val app = installed
        val release = prefs.release?.takeIf { UpdateRules.offers(it, app, config) }
        val ready = release != null && prefs.readyCode == release.versionCode &&
            UpdateDownloader.fileFor(dir, release).isFile
        UpdateOverview(
            enabled = config.enabled,
            installedName = app.versionName,
            checksOn = UpdateChecker.effectiveChecksOn(prefs, app),
            otherStore = !UpdateRules.checksOnByDefault(app.installer, app.packageName),
            lastCheckAt = prefs.lastCheckAt,
            release = release,
            ready = ready,
            download = downloading,
            checking = isChecking,
            problem = when {
                install -> UpdateProblem.INSTALL_FAILED
                downloading is DownloadState.Failed -> downloading.problem.toUpdateProblem()
                else -> check
            },
        )
    }.distinctUntilChanged().flowOn(io)

    /**
     * At every start: forgets a release that is now installed and deletes its file, then plans the checks (or cancels
     * them when the switch is off or this build does not check).
     */
    suspend fun onAppStart() {
        val work = WorkManager.getInstance(context)
        if (!config.enabled) {
            cancelChecks(work)
            return
        }
        withContext(io) {
            val prefs = store.read()
            val app = installed
            val release = prefs.release
            if (release != null && !UpdateRules.isNewer(release.versionCode, app.versionCode)) store.clearRelease()
            if (prefs.readyCode != 0 && !UpdateRules.isNewer(prefs.readyCode, app.versionCode)) store.setReady(0)
            val now = store.read()
            val keep = now.release?.takeIf { now.readyCode == it.versionCode }?.let { UpdateDownloader.fileFor(dir, it).name }
            dir.listFiles().orEmpty().filter { it.name != keep }.forEach { it.delete() }
        }
        if (checker.checksOn()) scheduleChecks(work) else cancelChecks(work)
    }

    override fun setChecksOn(on: Boolean) {
        scope.launch {
            store.setChecksOn(on)
            val work = WorkManager.getInstance(context)
            if (on) {
                checkProblem.value = null
                scheduleChecks(work)
            } else {
                // Off: nothing about updates shows any more, and a download running is stopped.
                cancelChecks(work)
                cancelDownload()
                store.clearRelease()
                UpdateNotifications.cancel(context)
            }
        }
    }

    override fun checkNow() {
        if (checking.value) return
        checking.value = true
        checkProblem.value = null
        installFailed.value = false
        scope.launch {
            try {
                checkProblem.value = when (checker.checkNow()) {
                    CheckResult.Offline -> UpdateProblem.OFFLINE
                    CheckResult.Failed -> UpdateProblem.CHECK_FAILED
                    else -> null
                }
            } finally {
                checking.value = false
            }
        }
    }

    override fun download() {
        if (download.value is DownloadState.Running) return
        checkProblem.value = null
        installFailed.value = false
        if (!online.value) {
            download.value = DownloadState.Failed(DownloadProblem.OFFLINE)
            return
        }
        download.value = DownloadState.Running(0, 0)
        pacer.reset()
        val request = OneTimeWorkRequestBuilder<UpdateDownloadWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(DOWNLOAD_WORK, ExistingWorkPolicy.KEEP, request)
    }

    override fun cancelDownload() {
        WorkManager.getInstance(context).cancelUniqueWork(DOWNLOAD_WORK)
        download.value = DownloadState.Idle
        UpdateNotifications.cancel(context)
    }

    override fun install() {
        installFailed.value = false
        scope.launch {
            val prefs = store.read()
            val release = prefs.release?.takeIf { UpdateRules.offers(it, installed, config) && prefs.readyCode == it.versionCode }
            val file = release?.let { UpdateDownloader.fileFor(dir, it) }
            if (file == null || !file.isFile) {
                store.setReady(0)
                return@launch
            }
            val started = withContext(io) { UpdateInstaller.install(context, file) }
            if (!started) installFailed.value = true
        }
    }

    override fun canInstallPackages(): Boolean = UpdateInstaller.canInstall(context)

    override fun screenOpen(open: Boolean) {
        screens.value = (screens.value + if (open) 1 else -1).coerceAtLeast(0)
        // The person is looking at the screen: the notification would only repeat it.
        if (open) UpdateNotifications.cancel(context)
    }

    /**
     * The release found by the last check, for the download's first notification; before any is kept (never, in
     * practice: the download starts from it) the installed version stands in.
     */
    internal suspend fun knownRelease(): ReleaseInfo = store.read().release
        ?: ReleaseInfo(installed.packageName, installed.versionCode, installed.versionName)

    /** Android's dialog was started (or could not be): it is not started again. */
    fun confirmStarted() {
        confirm.value = null
    }

    /**
     * The download worker's progress: the bar in the app at every step and, while App update is closed, in the
     * notification at most once a second ([pacer]), so Android never drops the posts that follow.
     */
    internal fun onDownloadProgress(release: ReleaseInfo, done: Long, total: Long, cancel: android.app.PendingIntent?) {
        download.value = DownloadState.Running(done, total)
        if (screens.value == 0 && pacer.allow(SystemClock.elapsedRealtime(), done, total)) {
            UpdateNotifications.postDownloading(context, UpdateNotifications.downloading(context, release, done, total, cancel))
        }
    }

    /** The download worker ended with [outcome]. */
    internal fun onDownloadEnded(outcome: DownloadOutcome) {
        pacer.reset()
        when (outcome) {
            is DownloadOutcome.Ready -> {
                download.value = DownloadState.Idle
                if (screens.value == 0) UpdateNotifications.postReady(context, outcome.release) else UpdateNotifications.cancel(context)
            }
            is DownloadOutcome.Problem -> {
                download.value = DownloadState.Failed(outcome.problem)
                UpdateNotifications.cancel(context)
            }
        }
    }

    /** The download worker was stopped (Cancel, or the switch turned off). */
    internal fun onDownloadStopped() {
        pacer.reset()
        if (download.value is DownloadState.Running) download.value = DownloadState.Idle
        UpdateNotifications.cancel(context)
    }

    /**
     * Android's installer answered ([UpdateInstallReceiver]). It needs the person ([confirmIntent]): App update starts
     * its dialog while open, otherwise "ready to install" is shown. The person said no: back to "Install". It failed:
     * "Could not install". It worked: this process ends as Android replaces the app.
     */
    internal fun onInstallerStatus(status: InstallStatus, confirmIntent: Intent?) {
        when (status) {
            InstallStatus.NEEDS_PERSON -> {
                if (confirmIntent != null && screens.value > 0) {
                    confirm.value = confirmIntent
                } else {
                    scope.launch {
                        store.read().release?.let { UpdateNotifications.postReady(context, it) }
                    }
                }
            }
            InstallStatus.DONE, InstallStatus.CANCELLED -> installFailed.value = false
            InstallStatus.FAILED -> installFailed.value = true
        }
    }

    private fun scheduleChecks(work: WorkManager) {
        val connected = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        val periodic = PeriodicWorkRequestBuilder<UpdateCheckWorker>(CHECK_PERIOD_HOURS, TimeUnit.HOURS)
            .setConstraints(connected)
            .build()
        work.enqueueUniquePeriodicWork(PERIODIC_CHECK_WORK, ExistingPeriodicWorkPolicy.KEEP, periodic)
        val now = OneTimeWorkRequestBuilder<UpdateCheckWorker>().setConstraints(connected).build()
        work.enqueueUniqueWork(START_CHECK_WORK, ExistingWorkPolicy.KEEP, now)
    }

    private fun cancelChecks(work: WorkManager) {
        work.cancelUniqueWork(PERIODIC_CHECK_WORK)
        work.cancelUniqueWork(START_CHECK_WORK)
    }

    /** Names of the work and the cache folder. */
    companion object {
        /** The periodic check. */
        const val PERIODIC_CHECK_WORK: String = "app_update_check"

        /** The check at a start. */
        const val START_CHECK_WORK: String = "app_update_check_start"

        /** The download. */
        const val DOWNLOAD_WORK: String = "app_update_download"

        /** The folder in the cache downloads are kept in. */
        const val UPDATES_DIR: String = "updates"

        /**
         * WorkManager wakes the check this often; the once-a-day rule lets one in 24 hours through, so a run that comes
         * a little early never pushes the next check to two days later.
         */
        const val CHECK_PERIOD_HOURS: Long = 12
    }
}

private fun DownloadProblem.toUpdateProblem(): UpdateProblem = when (this) {
    DownloadProblem.OFFLINE -> UpdateProblem.OFFLINE
    DownloadProblem.FAILED -> UpdateProblem.DOWNLOAD_FAILED
    DownloadProblem.MISMATCH -> UpdateProblem.MISMATCH
}
