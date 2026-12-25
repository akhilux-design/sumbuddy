package com.expenses.app

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expenses.app.cardbill.CardBillNotifications
import com.expenses.app.data.settings.ThemeMirror
import com.expenses.app.groups.sync.GroupNotifications
import com.expenses.app.quickadd.QuickAdd
import com.expenses.app.ui.nav.AppLink
import com.expenses.app.ui.nav.PayLinks
import com.expenses.app.ui.shell.AppRoot
import com.expenses.app.ui.theme.ChosenTheme
import com.expenses.app.ui.theme.DarkColors
import com.expenses.app.ui.theme.LightColors
import java.security.MessageDigest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

/**
 * The app's only activity. It draws edge to edge with transparent system bars whose icons are light on the Dark
 * theme and dark on the Light theme.
 *
 * The theme is the person's choice ([ChosenTheme]; the Theme sheet the round button on You opens, v0.3.3): Light, Dark
 * or the phone's dark mode setting ("Match the phone", the default). A change applies at once, without recreating the
 * activity: the Compose theme, the bar icons and the window behind the app follow it in the same frame (v0.3.3 flow,
 * "After a theme switch"). The activity handles uiMode changes itself (manifest `configChanges`), so neither a change of the phone's setting nor the
 * app night mode [ThemeMirror] sets on Android 12 and later restarts it; Compose reads the new night mode from its
 * configuration. The first frame uses the choice kept by [ThemeMirror], as the settings are not loaded yet.
 *
 * Screens are opened from outside in three ways, each an [AppLink]:
 * - The app's own notifications, built with [openLinkIntent] (or [openExpenseIntent]). The activity is exported as the
 *   launcher, so it reads a link from extras only on intents sent to the non-exported `NotificationTarget` alias,
 *   which no other app can start. A "Groups" notification is told that it was tapped ([GroupNotifications]).
 * - A friend's pay link `https://<LINK_HOST>/pay/<token>` (the App Link intent filter, docs/server.md 9.8): only that
 *   exact shape is accepted, on the link host or the host links had before (`OLD_LINK_HOST`), and it opens Join
 *   group. The token is never logged. A friend who installed the app from
 *   the link goes through onboarding first: the link waits (also across recreation, in the saved state) and Join
 *   group opens when onboarding is done ([AppRoot]). A quick add or a notification tap meanwhile does not replace it
 *   ([linkAfter]).
 * - Quick add: the launcher shortcut and the Quick Settings tile "Add expense" start the activity with
 *   [QuickAdd.ACTION_ADD_EXPENSE], which opens Add expense ([AppLink.AddExpense]) once onboarding is done; before that
 *   the app opens where it was.
 *
 * The activity is single top, so a tap while the app is open arrives in [onNewIntent], and the app's own intents clear what
 * stands over it (a camera), so it is there once. A start from Recents carries
 * the intent that first started the task; its link was handled then, so it is not followed again.
 */
class MainActivity : ComponentActivity() {
    private val openLink = MutableStateFlow<AppLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // After recreation the intent is the one already handled, so it is read only on a fresh start. A link still
        // waiting (a friend's pay link kept until onboarding is done) comes back from the saved state.
        if (savedInstanceState == null) {
            readLink(intent)
        } else {
            savedInstanceState.getString(STATE_WAITING_LINK)?.let { text ->
                openLink.value = runCatching { LinkJson.decodeFromString(AppLink.serializer(), text) }.getOrNull()
            }
        }
        val themeMirror = ThemeMirror(this)
        // Until the settings load, the choice as last kept. The configuration holds the night mode Android gives the app.
        val keptTheme = themeMirror.read()
        val nightMode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        applySystemLook(dark = keptTheme.isDark(phoneDark = nightMode == Configuration.UI_MODE_NIGHT_YES))
        setContent {
            val toOpen by openLink.collectAsStateWithLifecycle()
            ChosenTheme(
                stored = remember { storedTheme() },
                kept = keptTheme,
                onStored = themeMirror::write,
                onLook = ::applySystemLook,
            ) {
                AppRoot(openLink = toOpen, onOpenLinkHandled = { openLink.value = null })
            }
        }
    }

    /** The person's theme choice as the settings store it; emits again when it changes. */
    private fun storedTheme() =
        (application as ExpensesApplication).container.settings.settings.map { it.theme }.distinctUntilChanged()

    /**
     * Shows the system bars and the window behind the app in the [dark] or the light theme: light bar icons on the Dark
     * theme, dark ones on the Light theme, and the canvas colour behind everything (what shows before the first frame
     * and around the keyboard as it moves).
     */
    private fun applySystemLook(dark: Boolean) {
        val bars = if (dark) {
            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        } else {
            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        window.setBackgroundDrawable(ColorDrawable((if (dark) DarkColors else LightColors).bgCanvas.toArgb()))
    }

    override fun onStart() {
        super.onStart()
        // Every start and return to the foreground: groups sync when signed in (docs/server.md 5.2).
        (application as ExpensesApplication).container.onForeground()
    }

    override fun onStop() {
        super.onStop()
        // 1.0.0 part J (S26): turning the phone stops the activity too, but the app never left the front.
        if (!isChangingConfigurations) (application as ExpensesApplication).container.onBackground()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        openLink.value?.let { outState.putString(STATE_WAITING_LINK, LinkJson.encodeToString(AppLink.serializer(), it)) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readLink(intent)
    }

    private fun readLink(intent: Intent?) {
        val link = linkOf(intent) ?: return
        openLink.value = linkAfter(waiting = openLink.value, incoming = link)
        // A tap on one of the app's own notifications. A "Groups" notification says which one it was, so its bundle's
        // summary goes with the last one now, without waiting for a sync (GroupNotifications.removedByPerson).
        if (intent?.component?.className == NOTIFICATION_TARGET) GroupNotifications(this).removedByPerson(intent)
        // A card bill reminder's tap or "Remind friends": the reminder has done its work (an action does not close it).
        if (link is AppLink.CardBill) CardBillNotifications.cancel(this, link.billId)
    }

    /** Intents that open the app at a given screen. */
    companion object {
        /** Intent extra: the [AppLink] to open, as JSON. */
        const val EXTRA_LINK: String = "com.expenses.app.extra.LINK"

        /** Intent extra: id of a detected payment to open in Add to expenses (notifications posted by older builds). */
        const val EXTRA_OPEN_EXPENSE_ID: String = "com.expenses.app.extra.OPEN_EXPENSE_ID"

        /** Intent extra: true when the payment was opened by Split (notifications posted by older builds). */
        const val EXTRA_SPLIT: String = "com.expenses.app.extra.SPLIT"

        private const val NO_ID = -1L

        /** Saved state: a link not followed yet (a friend's pay link waits while onboarding runs). */
        private const val STATE_WAITING_LINK = "waiting_link"

        /** The not exported activity alias that notification taps go through (see the manifest). */
        private const val NOTIFICATION_TARGET = "com.expenses.app.NotificationTarget"

        /** The hosts a pay link may have: the link host, and the host links had before (the same when there is none). */
        private val LINK_HOSTS = setOf(BuildConfig.LINK_HOST, BuildConfig.OLD_LINK_HOST)

        private val LinkJson = Json { ignoreUnknownKeys = true }

        /**
         * The screen [intent] asks for, or null for none: a friend's pay link ([Intent.ACTION_VIEW]), Quick add (the
         * launcher shortcut's or the tile's [QuickAdd.ACTION_ADD_EXPENSE]), or a link in the extras of an intent sent
         * to the `NotificationTarget` alias (the app's own notifications). A start from Recents gives none.
         */
        internal fun linkOf(intent: Intent?): AppLink? {
            if (intent == null) return null
            // Opened again from Recents: the task's first intent comes back, and its screen was already shown.
            if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
            if (intent.action == Intent.ACTION_VIEW) {
                val data = intent.data ?: return null
                val token = PayLinks.tokenOf(data.scheme, data.host, data.path, LINK_HOSTS) ?: return null
                return AppLink.Join(token)
            }
            if (intent.action == QuickAdd.ACTION_ADD_EXPENSE) return AppLink.AddExpense
            if (intent.component?.className != NOTIFICATION_TARGET) return null
            intent.getStringExtra(EXTRA_LINK)?.let { text ->
                return runCatching { LinkJson.decodeFromString(AppLink.serializer(), text) }.getOrNull()
            }
            val id = intent.getLongExtra(EXTRA_OPEN_EXPENSE_ID, NO_ID)
            return if (id != NO_ID) AppLink.Payment(id, split = intent.getBooleanExtra(EXTRA_SPLIT, false)) else null
        }

        /**
         * The link to follow when [incoming] arrives while [waiting] has not been followed yet. A friend's pay link
         * ([AppLink.Join]) is the only link kept while onboarding runs, and every other link is dropped then
         * ([AppRoot]): so a waiting pay link stays when anything but another pay link comes (a quick add from the
         * shortcut or the tile, a notification tap), and Join group still opens when onboarding is done. Otherwise the
         * newest link wins. (Once onboarding is done a pay link is followed at once, so it waits only for a moment.)
         */
        internal fun linkAfter(waiting: AppLink?, incoming: AppLink): AppLink =
            if (waiting is AppLink.Join && incoming !is AppLink.Join) waiting else incoming

        /**
         * An intent that opens [link] once onboarding is done, for notification taps and actions.
         *
         * Every different link gets different intent data, so Android never treats two of them as the same intent:
         * two PendingIntents made from different links stay apart whatever request codes their callers pick, and
         * `FLAG_UPDATE_CURRENT` on one never rewrites another's extras. The same link gives the same data. The data is
         * a digest of the link, so a token or an id never shows in the system's own log of started activities.
         *
         * It goes to the open activity, and what another app shows over it in the app's own task (the camera, the photo
         * picker) closes, as for [QuickAdd.addExpenseIntent].
         */
        fun openLinkIntent(context: Context, link: AppLink): Intent {
            val json = LinkJson.encodeToString(AppLink.serializer(), link)
            return Intent()
                .setComponent(ComponentName(context, NOTIFICATION_TARGET))
                .setData(linkIdentity(json))
                .putExtra(EXTRA_LINK, json)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }

        /** `app-link:open#<digest>`: the scheme part is what logs print; the digest is in the fragment, which they do not. */
        private fun linkIdentity(json: String): Uri {
            val digest = MessageDigest.getInstance("SHA-256").digest(json.toByteArray(Charsets.UTF_8))
            val hex = digest.take(LINK_DIGEST_BYTES).joinToString("") { "%02x".format(it) }
            return Uri.fromParts(LINK_SCHEME, LINK_PART, hex)
        }

        private const val LINK_SCHEME = "app-link"
        private const val LINK_PART = "open"
        private const val LINK_DIGEST_BYTES = 16

        /**
         * An intent that opens the detected payment [expenseId]: Add to expenses, or Split it when [split] (the
         * notification's Split button; signed out, Sign in opens first).
         */
        fun openExpenseIntent(context: Context, expenseId: Long, split: Boolean = false): Intent =
            openLinkIntent(context, AppLink.Payment(expenseId, split))
    }
}
