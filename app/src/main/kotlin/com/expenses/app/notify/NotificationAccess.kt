package com.expenses.app.notify

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationManagerCompat
import com.expenses.app.ui.screens.onboarding.openAppSettings

/**
 * Android's notification access for [PaymentNotificationListener] (1.0.0, part A; build/keep/v1.0.0/spec.md b2, b6):
 * whether it is given, Android's page to give or take it, and asking Android to connect the listener again.
 */
object NotificationAccess {
    /** The listener's component, as Android's settings name it. */
    fun component(context: Context): ComponentName = ComponentName(context, PaymentNotificationListener::class.java)

    /** True while the person has given this app notification access in Android. */
    fun hasAccess(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    /**
     * Opens Android's page where the access is given or taken: the listener's own page (Android 11 and later); if no
     * screen answers, the list of every app with notification access; if none, the app's page in Settings.
     */
    fun open(context: Context) {
        val detail = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component(context).flattenToString())
        } else {
            null
        }
        for (intent in listOfNotNull(detail, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))) {
            try {
                context.startActivity(intent)
                return
            } catch (_: ActivityNotFoundException) {
                // The next page down.
            } catch (_: SecurityException) {
                // As above: a phone that keeps the page to itself.
            }
        }
        runCatching { context.openAppSettings() }
    }

    /**
     * Asks Android to connect the listener again: when the feature is turned on, and at every app start while it is on
     * and access is given, because the listener can stay unbound after an update. Nothing happens without access.
     */
    fun rebind(context: Context) {
        rebindIfGiven(hasAccess = { hasAccess(context) }) { requestRebind(context) }
    }

    /**
     * At every app start (spec.md b2): asks Android to connect the listener again while the feature is [on] and access
     * is given ([hasAccess]), because Android can leave it unbound after an update. Nothing happens while it is off.
     */
    fun rebindAtStart(on: Boolean, hasAccess: () -> Boolean, rebind: () -> Unit) {
        if (on) rebindIfGiven(hasAccess, rebind)
    }

    /** Runs [rebind] only while access is given. */
    private inline fun rebindIfGiven(hasAccess: () -> Boolean, rebind: () -> Unit) {
        if (hasAccess()) rebind()
    }

    private fun requestRebind(context: Context) {
        try {
            NotificationListenerService.requestRebind(component(context))
        } catch (_: RuntimeException) {
            // Android refused (access went away meanwhile).
        }
    }
}
