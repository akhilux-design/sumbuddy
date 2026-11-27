package com.expenses.app.update

import java.time.Clock
import java.time.Instant

/** What a check found. */
sealed interface CheckResult {
    /** No check was made: this build does not check, the switch is off, or the last try was less than a day ago. */
    data object Skipped : CheckResult

    /** The installed app is the newest (or the newest release is not one this app can take). */
    data object UpToDate : CheckResult

    /** A newer release this app can install. */
    data class Available(val release: ReleaseInfo) : CheckResult

    /** No connection. */
    data object Offline : CheckResult

    /** GitHub did not answer as expected (an error status, no `latest.json`, a broken file). */
    data object Failed : CheckResult
}

/** Tells the person about a new release (the "App updates" notification channel). */
fun interface UpdateAnnouncer {
    /** Posts "SumBuddy 0.3.4 is ready" for [release]. */
    fun announce(release: ReleaseInfo)
}

/**
 * The update check (v0.3.3, App update): asks for the newest release's `latest.json` and keeps what it found.
 *
 * In the background ([checkIfDue]) it runs only while "Check for updates" is on, at most once a day
 * ([UpdateRules.isCheckDue], counted from the last try, answered or not), and announces each new version once. When
 * the person taps "Check now" ([checkNow]) it runs at once, whatever the switch, and announces nothing: they are looking
 * at the answer. Failures change nothing that was found before and are never logged.
 *
 * @param store what the check keeps.
 * @param source where releases are read from.
 * @param app the installed app, read when needed (an update replaces it).
 * @param config this build's update settings.
 * @param announcer posts the notification.
 * @param clock gives "now".
 */
class UpdateChecker(
    private val store: UpdateStore,
    private val source: UpdateSource,
    private val app: () -> InstalledApp,
    private val config: UpdateConfig,
    private val announcer: UpdateAnnouncer,
    private val clock: Clock,
) {
    /** "Check for updates" as it is now: the person's choice, else the installer's default. */
    suspend fun checksOn(): Boolean = effectiveChecksOn(store.read(), app())

    /**
     * The daily check: runs only when it is on and due. Whether it is due and the note of the try are one step
     * ([UpdateStore.claimTry]), so two checks that start together (the periodic job and the start job) ask GitHub once.
     */
    suspend fun checkIfDue(): CheckResult {
        if (!config.enabled) return CheckResult.Skipped
        val installed = app()
        if (!effectiveChecksOn(store.read(), installed)) return CheckResult.Skipped
        val now = clock.instant()
        if (!store.claimTry(now)) return CheckResult.Skipped
        val result = check(installed, now)
        // Read after the answer: a check that ended meanwhile may have announced this version already.
        if (result is CheckResult.Available && result.release.versionCode > store.read().notifiedCode) {
            announcer.announce(result.release)
            store.setNotified(result.release.versionCode)
        }
        return result
    }

    /** "Check now": runs at once. A release found here is not announced later, the person has seen it. */
    suspend fun checkNow(): CheckResult {
        if (!config.enabled) return CheckResult.Skipped
        val now = clock.instant()
        store.setTried(now)
        val result = check(app(), now)
        if (result is CheckResult.Available) store.setNotified(result.release.versionCode)
        return result
    }

    /** Asks for `latest.json` and keeps what came back; the try at [now] is already noted. */
    private suspend fun check(installed: InstalledApp, now: Instant): CheckResult {
        return when (val latest = source.latest()) {
            Fetched.Offline -> CheckResult.Offline
            Fetched.Failed -> CheckResult.Failed
            is Fetched.Ok -> {
                val release = latest.value.takeIf { UpdateRules.offers(it, installed, config) }
                store.setChecked(now, release)
                if (release == null) {
                    store.setReady(0)
                    CheckResult.UpToDate
                } else {
                    CheckResult.Available(release)
                }
            }
        }
    }

    /** The switch as it is now for [prefs] on [installed]. */
    companion object {
        /** The person's choice when they made one, else on unless another app store installed the app. */
        fun effectiveChecksOn(prefs: UpdatePrefs, installed: InstalledApp): Boolean =
            prefs.checksOn ?: UpdateRules.checksOnByDefault(installed.installer, installed.packageName)
    }
}
