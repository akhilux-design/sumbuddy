package com.expenses.app.ui.screens.onboarding

import android.content.Context
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect

/** A setting Android locks for an app installed from a downloaded file, until the person allows restricted settings. */
enum class Guarded {
    /** Notification access (Android 13 and later). */
    NOTIFICATION_ACCESS,

    /** SMS access (Android 15 and later). */
    SMS,
}

/** Android's package sources of an install from a file: a file on the phone, or one downloaded by a browser. */
private val DownloadedSources = setOf(
    PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE,
    PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE,
)

/**
 * Pure, for tests: does Android lock [what] for this install (build/keep/v1.0.0/spec.md b8)? Android 13 locks
 * notification access, and Android 15 SMS access too, for an app installed from a downloaded or local file. Any other
 * install (a store, Obtainium, `adb`), or an unknown source, is not locked.
 *
 * @param sdk the phone's Android version (`Build.VERSION.SDK_INT`).
 * @param packageSource the install's `InstallSourceInfo.packageSource`, or null when it is not known.
 * @param what the setting.
 */
fun restrictedByAndroid(sdk: Int, packageSource: Int?, what: Guarded): Boolean = when (what) {
    Guarded.NOTIFICATION_ACCESS -> sdk >= Build.VERSION_CODES.TIRAMISU && packageSource in DownloadedSources
    Guarded.SMS -> sdk >= Build.VERSION_CODES.VANILLA_ICE_CREAM && packageSource in DownloadedSources
}

/**
 * How Android says this app was installed (`InstallSourceInfo.packageSource`, Android 13 and later), or null before
 * Android 13 or when Android does not say.
 */
internal fun Context.installPackageSource(): Int? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
    return try {
        packageManager.getInstallSourceInfo(packageName).packageSource
    } catch (_: Exception) {
        null
    }
}

/**
 * True when Android locks [what] for this install, so a "no" from Android may be its lock rather than the person's
 * answer. The app cannot ask whether the person already allowed restricted settings: the help is shown only after
 * Android refused.
 */
fun Context.isRestrictedByAndroid(what: Guarded): Boolean =
    restrictedByAndroid(Build.VERSION.SDK_INT, installPackageSource(), what)

/** Which help: SMS in onboarding (C 50 to C 52), SMS turned on later (C 53), or notification access (C 55, C 56). */
enum class RestrictedHelpKind {
    /** Onboarding, after Privacy promise: no top bar; "Not now, I'll type them in". */
    SmsOnboarding,

    /** Turning SMS tracking on from You or the Home tip: Top Bar "SMS auto-tracking"; "Not now". */
    SmsLater,

    /** Payment notifications, back from Android's Notification access page without access: Top Bar; "Not now". */
    NotificationAccess,
}

/** Where the help screen is in its steps; each step changes the main button (and C 52 adds the warning). */
enum class RestrictedHelpStep {
    /** First shown (C 50, C 53, C 55): the main button is "Open App info". */
    Steps,

    /** Back from App info with access still off (C 51, C 56): the main button asks again. */
    BackFromAppInfo,

    /** Asked again and Android said no a second time (C 52, SMS only): the warning, and "Open App info" again. */
    StillOff,
}

/** Which page outside the app the help opened, so that coming back can be told apart from other resumes. */
enum class RestrictedHelpAway {
    /** The app's page in Settings, App info. */
    AppInfo,

    /** Android's Notification access page for this app. */
    AccessPage,
}

/** Pure, for tests: the steps of the help as the person goes to App info and back, and asks again. */
object RestrictedHelpFlow {
    /**
     * The step after the app is shown again, when access is still off: back from App info asks again (C 51, C 56);
     * back from Android's Notification access page without access shows the steps again (C 55). Any other return
     * (the person left the app by themselves) changes nothing.
     */
    fun afterReturn(step: RestrictedHelpStep, away: RestrictedHelpAway?): RestrictedHelpStep = when (away) {
        RestrictedHelpAway.AppInfo -> RestrictedHelpStep.BackFromAppInfo
        RestrictedHelpAway.AccessPage -> RestrictedHelpStep.Steps
        null -> step
    }

    /** The step after Android said no again to the ask from [RestrictedHelpStep.BackFromAppInfo] (C 52). */
    fun afterRefused(): RestrictedHelpStep = RestrictedHelpStep.StillOff
}

/**
 * The state of one help screen, kept across rotation and while the app is in the background: the step, which page
 * outside the app it opened, and whether access came on. Use [rememberRestrictedHelp].
 */
@Stable
class RestrictedHelpState internal constructor(
    private val stepState: MutableState<RestrictedHelpStep>,
    private val awayState: MutableState<RestrictedHelpAway?>,
    private val doneState: MutableState<Boolean>,
) {
    /** The step shown. */
    val step: RestrictedHelpStep get() = stepState.value

    /** Remembers that the person is sent to [page], so coming back from it moves the step on. */
    fun leaveFor(page: RestrictedHelpAway) {
        awayState.value = page
    }

    /** Android said no again: the warning and "Open App info" (C 52). */
    fun refused() {
        stepState.value = RestrictedHelpFlow.afterRefused()
    }

    /** Access is on: calls [onAccessOn] the first time only, so an answer and the resume after it go on once. */
    fun accessOn(onAccessOn: () -> Unit) {
        if (doneState.value) return
        doneState.value = true
        onAccessOn()
    }

    /** The app is shown again: with access on, [accessOn]; otherwise the step after coming back. */
    internal fun shownAgain(hasAccess: Boolean, onAccessOn: () -> Unit) {
        if (hasAccess) {
            accessOn(onAccessOn)
        } else if (!doneState.value) {
            stepState.value = RestrictedHelpFlow.afterReturn(stepState.value, awayState.value)
        }
        awayState.value = null
    }
}

/**
 * Keeps a help screen's step and calls [hasAccess] each time the app is shown again: with access on, [onAccessOn]
 * (once, also when an answer to Android's dialog already went on); otherwise the step follows
 * [RestrictedHelpFlow.afterReturn].
 *
 * @param hasAccess whether the locked setting is on now.
 * @param onAccessOn called when the person comes back with access on.
 */
@Composable
internal fun rememberRestrictedHelp(hasAccess: () -> Boolean, onAccessOn: () -> Unit): RestrictedHelpState {
    val step = rememberSaveable { mutableStateOf(RestrictedHelpStep.Steps) }
    val away = rememberSaveable { mutableStateOf<RestrictedHelpAway?>(null) }
    val done = rememberSaveable { mutableStateOf(false) }
    val help = remember(step, away, done) { RestrictedHelpState(step, away, done) }
    val currentHasAccess by rememberUpdatedState(hasAccess)
    val currentOnAccessOn by rememberUpdatedState(onAccessOn)
    LifecycleResumeEffect(help) {
        help.shownAgain(currentHasAccess(), currentOnAccessOn)
        onPauseOrDispose {}
    }
    return help
}

/**
 * "One more step for notification access" (C 55, C 56) with its state, for Payment notifications (part A) to show on
 * an install Android locks ([isRestrictedByAndroid] with [Guarded.NOTIFICATION_ACCESS]) when the person comes back
 * from Android's Notification access page without access. "Open App info" opens the app's page in Settings; back
 * from there, "Allow notification access" opens Android's page again through [openAccessPage]. Each time the app is
 * shown again with access on, [onAccessOn] is called once.
 *
 * @param hasAccess whether the app has notification access now.
 * @param openAccessPage opens Android's Notification access page for this app.
 * @param onAccessOn called when the person comes back with access on.
 * @param onNotNow called by Not now: the person goes back and nothing is turned on.
 * @param onBack called by the top bar's back button.
 */
@Composable
fun NotificationAccessRestrictedHelp(
    hasAccess: () -> Boolean,
    openAccessPage: () -> Unit,
    onAccessOn: () -> Unit,
    onNotNow: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val help = rememberRestrictedHelp(hasAccess = hasAccess, onAccessOn = onAccessOn)
    RestrictedHelpScreen(
        kind = RestrictedHelpKind.NotificationAccess,
        step = help.step,
        onOpenAppInfo = {
            help.leaveFor(RestrictedHelpAway.AppInfo)
            context.openAppSettings()
        },
        onAllow = {
            help.leaveFor(RestrictedHelpAway.AccessPage)
            openAccessPage()
        },
        onNotNow = onNotNow,
        onBack = onBack,
    )
}
