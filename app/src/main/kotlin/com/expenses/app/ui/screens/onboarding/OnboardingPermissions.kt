package com.expenses.app.ui.screens.onboarding

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

/** The SMS permissions asked for together: reading the inbox, and hearing about new messages. One system dialog. */
private val SmsPermissions = arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)

/** How the person answered the system's SMS dialog. */
internal enum class SmsAccessResult {
    /** SMS access is on. */
    Granted,

    /** They chose Don't allow; Android could ask again later. */
    Denied,

    /** Android will not show the dialog again ("don't ask again"): only Settings can turn SMS access on. */
    Blocked,

    /**
     * Android refused by itself: the app was installed from a downloaded file and Android 15 or later locks SMS
     * access until the person allows restricted settings in App info ("App was denied access to SMS"). Also a "no"
     * Android does not explain on such an install (build/keep/v1.0.0/spec.md b8).
     */
    Restricted,
}

/**
 * Pure, for tests: the answer to one ask for SMS access, or null when it is not known yet (a dialog closed without
 * an answer, the first time). See [rememberSmsAccessRequest].
 *
 * @param granted Android allowed SMS access.
 * @param explainedNow Android would now explain the request: the person tapped Don't allow on the real dialog.
 * @param explainedBefore Android would have explained the request before this ask.
 * @param unanswered how many asks in a row ended without an answer.
 * @param askedBefore the person said no to the dialog before, in an earlier screen or session.
 * @param restricted Android locks SMS access for this install ([restrictedByAndroid] with [Guarded.SMS]).
 */
internal fun smsAnswer(
    granted: Boolean,
    explainedNow: Boolean,
    explainedBefore: Boolean,
    unanswered: Int,
    askedBefore: Boolean,
    restricted: Boolean,
): SmsAccessResult? = when {
    granted -> SmsAccessResult.Granted
    explainedNow -> SmsAccessResult.Denied
    restricted -> SmsAccessResult.Restricted
    explainedBefore || unanswered > 0 || askedBefore -> SmsAccessResult.Blocked
    else -> null
}

/**
 * Pure, for tests: whether the answer is known before asking, without showing Android's dialog. Only "don't ask
 * again" is: the person said no before and Android would not explain the request. Never on an install Android locks,
 * where Android must show its own message each time for its "Allow restricted settings" to appear.
 */
internal fun smsAnswerBeforeAsking(
    granted: Boolean,
    explainedBefore: Boolean,
    askedBefore: Boolean,
    restricted: Boolean,
): SmsAccessResult? = if (!granted && askedBefore && !explainedBefore && !restricted) SmsAccessResult.Blocked else null

/** True when the app may read SMS. */
internal fun Context.hasSmsAccess(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

/**
 * True when Allow notifications should be shown: on Android 13 and later, while notifications are not allowed.
 * Older versions allow notifications without asking.
 */
internal fun Context.needsNotificationPrompt(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED

/** Opens this app's page in the phone's Settings, where its permissions can be changed. */
internal fun Context.openAppSettings() {
    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
}

/**
 * Prepares the system dialog that asks for SMS access, and returns the function that shows it. [onResult] is
 * called with the answer. When access is already on, Android answers at once without a dialog.
 *
 * Android does not say directly whether the person tapped Don't allow, dismissed the dialog, or will no longer be
 * asked, so it is read from whether Android would explain the request before and after asking: after a first Don't
 * allow it would; after a second one it stops asking. A dialog closed without an answer is not reported; when that
 * happens twice in a row, Android is no longer showing the dialog, so the answer is [SmsAccessResult.Blocked].
 *
 * Whether the person said no before, in an earlier screen or session, is kept on the phone ([askedBefore],
 * [onAnswered]): when they did and Android would not explain the request, Android shows no dialog any more, so the
 * answer is [SmsAccessResult.Blocked] at once, without a silent first tap.
 *
 * On an install Android locks (Android 15 and later, installed from a downloaded file) every tap shows Android's
 * request, and a "no" Android does not explain is [SmsAccessResult.Restricted]: Android showed its own message
 * instead of the dialog, or the person still has to allow restricted settings ([smsAnswer]).
 *
 * @param askedBefore true when the person said no to the dialog before.
 * @param onAnswered called when the person said no to the dialog ([SmsAccessResult.Denied] or
 * [SmsAccessResult.Blocked]), to remember it.
 * @param onResult called with the answer.
 */
@Composable
internal fun rememberSmsAccessRequest(
    askedBefore: Boolean,
    onAnswered: () -> Unit,
    onResult: (SmsAccessResult) -> Unit,
): () -> Unit {
    val activity = LocalActivity.current
    val currentOnResult by rememberUpdatedState(onResult)
    val currentOnAnswered by rememberUpdatedState(onAnswered)
    val currentAskedBefore by rememberUpdatedState(askedBefore)
    var explainedBefore by rememberSaveable { mutableStateOf(false) }
    var unanswered by rememberSaveable { mutableIntStateOf(0) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { answers ->
        val result = smsAnswer(
            granted = answers[Manifest.permission.READ_SMS] == true,
            explainedNow = activity?.shouldExplainSms() == true,
            explainedBefore = explainedBefore,
            unanswered = unanswered,
            askedBefore = currentAskedBefore,
            restricted = activity?.isRestrictedByAndroid(Guarded.SMS) == true,
        )
        if (result == null) {
            unanswered++
        } else {
            unanswered = 0
            // Android's own lock is not the person's no: an install that is no longer locked still shows the dialog.
            if (result == SmsAccessResult.Denied || result == SmsAccessResult.Blocked) currentOnAnswered()
            currentOnResult(result)
        }
    }
    return {
        explainedBefore = activity?.shouldExplainSms() == true
        val known = smsAnswerBeforeAsking(
            granted = activity?.hasSmsAccess() == true,
            explainedBefore = explainedBefore,
            askedBefore = currentAskedBefore,
            restricted = activity?.isRestrictedByAndroid(Guarded.SMS) == true,
        )
        if (known != null) currentOnResult(known) else launcher.launch(SmsPermissions)
    }
}

/** True when Android would show its explanation before asking for SMS access: the person said no once before. */
private fun Activity.shouldExplainSms(): Boolean =
    ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.READ_SMS)

/**
 * Prepares the system dialog that asks to show notifications (Android 13 and later), and returns the function
 * that shows it. [onAnswered] is called once the person answered, whatever the answer: the app works either way.
 * On older versions the function calls [onAnswered] straight away.
 */
@Composable
internal fun rememberNotificationRequest(onAnswered: () -> Unit): () -> Unit {
    val currentOnAnswered by rememberUpdatedState(onAnswered)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        currentOnAnswered()
    }
    return {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            currentOnAnswered()
        }
    }
}
