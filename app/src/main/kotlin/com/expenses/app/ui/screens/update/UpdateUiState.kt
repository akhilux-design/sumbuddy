package com.expenses.app.ui.screens.update

import androidx.compose.runtime.Immutable
import com.expenses.app.update.DownloadState
import com.expenses.app.update.UpdateOverview
import com.expenses.app.update.UpdateProblem
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** What the card at the top of App update shows (v0.3.3 60 to 68). */
@Immutable
sealed interface UpdateCard {
    /** "SumBuddy 0.3.3" / "Up to date", with the check-circle (67). */
    data object UpToDate : UpdateCard

    /** "SumBuddy 0.3.3" / "Not checking for updates", with the download icon (68). */
    data object NotChecking : UpdateCard

    /** "SumBuddy 0.3.3" / "Not checked yet": on, but no check has had an answer yet (not drawn; the look of 68). */
    data object NotCheckedYet : UpdateCard

    /** "SumBuddy 0.3.4" / "4.2 MB · You have 0.3.3" (60, 64 to 66). */
    data class Available(val versionName: String, val sizeBytes: Long) : UpdateCard

    /** "Downloading", the bar with "2.6 of 4.2 MB · 62%" and "You can leave this screen." (61). */
    data class Downloading(val versionName: String, val done: Long, val total: Long) : UpdateCard

    /** "Downloaded and checked" and "Android asks once more before it installs." (62). */
    data class Ready(val versionName: String) : UpdateCard
}

/** The buttons at the bottom of App update. */
enum class UpdateFooter {
    /** Primary "Download and install" and Ghost "Not now" (60). */
    DOWNLOAD,

    /** Primary "Try again" and Ghost "Not now" (64 to 66). */
    TRY_AGAIN,

    /** Primary "Install" and Ghost "Not now" (62). */
    INSTALL,

    /** Secondary "Cancel" (61). */
    CANCEL,

    /** Secondary "Check now" (67, 68). */
    CHECK_NOW,

    /** Secondary "Checking…", not usable, while "Check now" runs (not drawn). */
    CHECKING,
}

/** The second line of "Check for updates". */
@Immutable
sealed interface CheckedLine {
    /** "Off". */
    data object Off : CheckedLine

    /** "On": no check has had an answer yet, the card says so (not drawn). */
    data object On : CheckedLine

    /** "Checked today, 9:12 am", "Checked yesterday, …" or "Checked 25 Nov, …". */
    data class At(val at: LocalDateTime, val today: LocalDate) : CheckedLine
}

/**
 * Everything App update shows.
 *
 * @param installedName the installed version, "0.3.3".
 * @param card the card at the top.
 * @param notes the lines under WHAT'S NEW, empty to leave the section out (no newer release, or no notes).
 * @param problem the banner above the card, or null.
 * @param checksOn the "Check for updates" switch.
 * @param checked its second line.
 * @param otherStoreOff true when another app store installed the app and checking is off: the second fine-print line
 * says so (68) instead of "Installed with Obtainium or Orion?".
 * @param footer the buttons.
 * @param allowStep true for the one-time Android step "Allow SumBuddy to install updates" (63).
 */
@Immutable
data class UpdateUiState(
    val installedName: String,
    val card: UpdateCard,
    val notes: List<String>,
    val problem: UpdateProblem?,
    val checksOn: Boolean,
    val checked: CheckedLine,
    val otherStoreOff: Boolean,
    val footer: UpdateFooter,
    val allowStep: Boolean = false,
)

/** Everything the person can tap on App update. */
sealed interface UpdateEvent {
    /** The back button, or "Not now". */
    data object Back : UpdateEvent

    /** The switch row "Check for updates". */
    data class SetChecks(val on: Boolean) : UpdateEvent

    /** The primary or secondary button of [footer]. */
    data class Footer(val footer: UpdateFooter) : UpdateEvent

    /** "Open settings" on the Android step: Android's "Install unknown apps" page for the app. */
    data object OpenSettings : UpdateEvent

    /** "Not now" on the Android step: back to the update. */
    data object CloseAllowStep : UpdateEvent
}

/**
 * The screen's state for [overview], on the Android step when [allowStep], with times in [zone] at [now].
 *
 * The card follows the release: none and checking off is "Not checking for updates", none before any answer "Not
 * checked yet", none is "Up to date"; with a
 * newer release it is downloading, ready (downloaded and checked) or available. A problem shows above the card; with a
 * release its footer is "Try again", without one "Check now" stays.
 */
fun updateUiState(overview: UpdateOverview, allowStep: Boolean, now: LocalDateTime, zone: ZoneId): UpdateUiState {
    val release = overview.release
    val downloading = overview.download as? DownloadState.Running
    val card = when {
        release == null && !overview.checksOn -> UpdateCard.NotChecking
        release == null && overview.lastCheckAt == null -> UpdateCard.NotCheckedYet
        release == null -> UpdateCard.UpToDate
        downloading != null -> UpdateCard.Downloading(
            release.versionName,
            downloading.done,
            if (downloading.total > 0) downloading.total else release.size,
        )
        overview.ready -> UpdateCard.Ready(release.versionName)
        else -> UpdateCard.Available(release.versionName, release.size)
    }
    val problem = overview.problem.takeIf { card !is UpdateCard.Downloading }
    val footer = when {
        card is UpdateCard.Downloading -> UpdateFooter.CANCEL
        release != null && problem != null -> UpdateFooter.TRY_AGAIN
        card is UpdateCard.Ready -> UpdateFooter.INSTALL
        card is UpdateCard.Available -> UpdateFooter.DOWNLOAD
        overview.checking -> UpdateFooter.CHECKING
        else -> UpdateFooter.CHECK_NOW
    }
    val checked = when {
        !overview.checksOn -> CheckedLine.Off
        overview.lastCheckAt == null -> CheckedLine.On
        else -> CheckedLine.At(LocalDateTime.ofInstant(overview.lastCheckAt, zone), now.toLocalDate())
    }
    return UpdateUiState(
        installedName = overview.installedName,
        card = card,
        notes = release?.notes.orEmpty(),
        problem = problem,
        checksOn = overview.checksOn,
        checked = checked,
        otherStoreOff = overview.otherStore && !overview.checksOn,
        footer = footer,
        allowStep = allowStep && release != null,
    )
}
