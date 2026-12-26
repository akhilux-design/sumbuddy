package com.expenses.app.notify

import android.app.Notification
import android.os.Bundle
import android.os.Process
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.expenses.app.ExpensesApplication
import com.expenses.app.data.settings.AppSettings
import com.expenses.app.ingest.NewPaymentsFollowUp
import com.expenses.app.ingest.NotificationIngest
import com.expenses.app.ingest.NotificationPost
import com.expenses.parser.AppKind
import com.expenses.parser.AppNotification
import java.time.Clock
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Reads payments from the notifications of the listed apps (1.0.0, part A; build/keep/v1.0.0/spec.md b2), while the
 * person has turned Payment notifications on and given notification access in Android.
 *
 * The first line of [onNotificationPosted] is the per-app filter: a notification of any app not in [PaymentApps]
 * (SumBuddy's own "Payment detected" included) returns at once, and nothing of it but its package is read. The rest
 * runs in the app's scope off the main thread ([PaymentNotificationReader]): never through WorkManager, an Intent,
 * saved state or a file.
 *
 * The listener never cancels, snoozes or acts on a notification; it only reads. On connecting it reads, once, what of
 * the listed apps is still in the shade (posted while it was down); the read-once keys make that safe. While the
 * feature is off it asks Android to disconnect it, and it does so at once when the feature is turned off. Android's
 * access stays as the person set it.
 *
 * Nothing is logged.
 */
class PaymentNotificationListener : NotificationListenerService() {
    /** Follows the feature's switch while connected; cancelled when the listener disconnects. */
    private var watching: Job? = null

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        // 1. Only the listed apps, and only this person's own (not a work profile's). Of any other notification nothing
        // but its package and profile is read.
        if (sbn == null || !PaymentNotificationReader.isListedAndOwn(sbn)) return
        (applicationContext as ExpensesApplication).container.paymentNotificationReader.onPosted(sbn)
    }

    override fun onListenerConnected() {
        val app = (applicationContext as ExpensesApplication).container
        watching?.cancel()
        watching = app.appScope.launch {
            var shadeRead = false
            app.settings.settings.map { it.paymentNotificationsOn }.distinctUntilChanged().collect { on ->
                if (!on) {
                    unbind()
                } else if (!shadeRead) {
                    shadeRead = true
                    for (sbn in stillInShade()) app.paymentNotificationReader.read(sbn)
                }
            }
        }
    }

    override fun onListenerDisconnected() {
        watching?.cancel()
        watching = null
    }

    override fun onDestroy() {
        watching?.cancel()
        watching = null
        super.onDestroy()
    }

    /** The listed apps' notifications of this profile in the shade, oldest first; nothing of the others is read. */
    private fun stillInShade(): List<StatusBarNotification> {
        val active = try {
            activeNotifications
        } catch (_: RuntimeException) {
            // Not connected after all (access taken away meanwhile): nothing to read.
            null
        }
        return active.orEmpty().filter(PaymentNotificationReader::isListedAndOwn).sortedBy { it.postTime }
    }

    private fun unbind() {
        try {
            requestUnbind()
        } catch (_: RuntimeException) {
            // Already disconnected.
        }
    }
}

/**
 * What the listener does with one notification of a listed app (spec.md b2, steps 2 to 7), apart from Android so it
 * can be tested: the gates, then reading the text in memory, then [NotificationIngest.ingestNotification] and the
 * shared follow-up ([NewPaymentsFollowUp]: the hooks and "Payment detected").
 *
 * @param settings the app's settings: the feature's switch, onboarding, the apps switched off and when it and each app
 * were turned on.
 * @param ingest stores what a notification gives.
 * @param followUp what runs after new payments were stored.
 * @param clock "now", for the follow-up.
 * @param scope where [onPosted] runs its work: the app's scope.
 * @param isFound whether a listed app (its package) is on this phone now (`PaymentApps.isFound` in the app; spec.md b1:
 * checked each time a notification arrives).
 */
class PaymentNotificationReader(
    private val settings: Flow<AppSettings>,
    private val ingest: NotificationIngest,
    private val followUp: NewPaymentsFollowUp,
    private val clock: Clock,
    private val scope: CoroutineScope,
    private val isFound: (packageName: String) -> Boolean,
) {
    /** Reads [sbn] later in [scope] ([read]); for a notification Android hands over. */
    fun onPosted(sbn: StatusBarNotification) {
        if (!isListedAndOwn(sbn)) return
        scope.launch { read(sbn) }
    }

    /**
     * Reads [sbn] when it passes every gate and stores what it gives. A failure stores nothing and is not logged: the
     * post was not marked read, so a reconnect may read it again.
     */
    suspend fun read(sbn: StatusBarNotification) {
        val post = postOf(sbn) ?: return
        val result = try {
            ingest.ingestNotification(post)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return
        }
        followUp.run(result, clock.instant())
    }

    /**
     * The gates of spec.md b2 in their order, each returning at once, then (only then) the text read in memory. Null
     * when the notification is not to be read.
     */
    internal suspend fun postOf(sbn: StatusBarNotification): NotificationPost? {
        // 1. A listed app, of this person's own profile (never a work profile's: Android hands those to a listener too),
        // found on this phone now (spec.md b1).
        val app = PaymentApps.of(sbn.packageName) ?: return null
        if (sbn.user != Process.myUserHandle() || !isFound(app.packageName)) return null
        val now = settings.first()
        // 2. The feature on, onboarding done.
        if (!now.paymentNotificationsOn || !now.onboardingDone) return null
        // 3. The app not switched off.
        if (app.packageName in now.paymentNotificationsAppsOff) return null
        // 4. Not a group summary, not ongoing, not a foreground service's. Nor a chat of a payment or bank app: that is a
        // person's own words, and "paid you ₹1,200" in it is no alert (W14 review, BW14a-3). An email is a message by
        // nature and settles nothing by itself (IngestResult.actsAlone), so a mail app's notification is still read.
        val notification = sbn.notification ?: return null
        if (notification.flags and SKIPPED_FLAGS != 0) return null
        if (app.kind != AppKind.EMAIL && isChat(notification)) return null
        // 5. Not posted before the feature was turned on, nor before this app was switched back on (edge case 11: what
        // it posted while off and still in the shade at a reconnect is never read).
        val since = now.paymentNotificationsSince ?: return null
        val from = maxOf(since, now.paymentNotificationsAppsOnSince[app.packageName] ?: since)
        if (sbn.postTime < from.toEpochMilli()) return null
        // 6. Only then: the title, the big text (else the text) and the text lines, each turned into one string.
        val extras = notification.extras ?: return null
        val title = extras.line(Notification.EXTRA_TITLE)
        val body = extras.line(Notification.EXTRA_BIG_TEXT).ifBlank { extras.line(Notification.EXTRA_TEXT) }
        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.joinToString("\n").orEmpty()
        val text = listOf(body, lines).filter { it.isNotBlank() }.joinToString("\n")
        return NotificationPost(
            packageName = app.packageName,
            notificationKey = sbn.key,
            whenMillis = notification.`when`,
            notification = AppNotification(
                kind = app.kind,
                bankHint = app.bankHint,
                title = title,
                text = text,
                postedAtMillis = sbn.postTime,
                knownAs = app.knownAs,
                alsoShown = alsoShown(extras, app.kind, title, text),
            ),
        )
    }

    /** The reader's filters. */
    companion object {
        /** Step 4: a group summary repeats its children; ongoing and foreground service notifications are not alerts. */
        private const val SKIPPED_FLAGS =
            Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE

        /** Where else a notification shows words: the text its big text takes the place of, the big title, and the small lines beside them. */
        private val OTHER_LINES = listOf(
            Notification.EXTRA_TEXT, Notification.EXTRA_TITLE_BIG, Notification.EXTRA_SUB_TEXT, Notification.EXTRA_INFO_TEXT, Notification.EXTRA_SUMMARY_TEXT,
        )

        private val SPACES = Regex("\\s+")

        private fun Bundle.line(key: String): String = getCharSequence(key)?.toString().orEmpty()

        /**
         * What a notification of a payment or bank app shows that its [title] and [text] do not repeat ([AppNotification.alsoShown]): the
         * shade may show "This payment is pending" closed and "Tap to view." opened. A line cut short with "…" is repeated by the one
         * that goes on. For an email only the text, its subject: the small lines are the mail account.
         */
        private fun alsoShown(extras: Bundle, kind: AppKind, title: String, text: String): String {
            fun plain(line: String) = line.replace(SPACES, " ").trim()
            val read = listOf(plain(title), plain(text))
            return OTHER_LINES.filter { kind != AppKind.EMAIL || it == Notification.EXTRA_TEXT }
                .map { extras.line(it) }
                .filter { line -> plain(line).removeSuffix("…").removeSuffix("...").trim().let { said -> said.isNotEmpty() && read.none { said in it } } }
                .distinct().joinToString("\n")
        }

        /** How the template extra of every messaging style ends: Android's own and the support library's. */
        private const val MESSAGING_STYLE = "MessagingStyle"

        /** Step 4: [notification] says it is a conversation. Only its kind is looked at, none of its text. */
        private fun isChat(notification: Notification): Boolean {
            val extras = notification.extras ?: return false
            return notification.category == Notification.CATEGORY_MESSAGE ||
                extras.containsKey(Notification.EXTRA_MESSAGES) ||
                extras.getString(Notification.EXTRA_TEMPLATE)?.endsWith(MESSAGING_STYLE) == true ||
                extras.getString(NotificationCompat.EXTRA_COMPAT_TEMPLATE)?.endsWith(MESSAGING_STYLE) == true
        }

        /**
         * Step 1's first line: [sbn] is a listed app's and of this person's own profile. Of any other notification
         * nothing but its package and profile is read.
         */
        fun isListedAndOwn(sbn: StatusBarNotification): Boolean =
            PaymentApps.of(sbn.packageName) != null && sbn.user == Process.myUserHandle()
    }
}
