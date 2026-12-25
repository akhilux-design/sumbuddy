package com.expenses.app.ui.screens.paynotif

import androidx.compose.runtime.Immutable
import com.expenses.app.data.model.ReadOutcome
import com.expenses.app.data.settings.AppSettings
import com.expenses.app.notify.PaymentApp
import com.expenses.app.notify.PaymentApps
import com.expenses.app.ui.nav.PayNotif
import com.expenses.app.ui.nav.PayNotifIntro
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

// Payment notifications (1.0.0, part A; build/keep/v1.0.0/spec.md b6; design/spec/v1.0.0 A 02 to A 10).

/**
 * The intro (A 02, A 20, A 21, A 09).
 *
 * @param sinceJanuary true from 1 Jan 2027 in India: the body says "Since January, some banks no longer send ..."
 * (A 21) instead of "From January, some banks stop sending ..." (A 02), as Home's note does (D 75).
 * @param accessOff true while the feature is on but Android's notification access was taken away: the warning line of
 * A 09 shows above the buttons.
 */
@Immutable
data class PayNotifIntroUiState(val sinceJanuary: Boolean, val accessOff: Boolean)

/** What the intro asks of its route. */
sealed interface PayNotifIntroEvent {
    /** "Allow notification access": Android's page (A 03). */
    data object Allow : PayNotifIntroEvent

    /** "Not now", or the top bar's back: back to where it was opened from. */
    data object NotNow : PayNotifIntroEvent
}

/**
 * One listed app found on this phone, a row of A 05.
 *
 * @param app the app.
 * @param on whether its notifications are read (its own switch, spec.md b6: every found app is on until switched off).
 */
@Immutable
data class PayNotifApp(val app: PaymentApp, val on: Boolean)

/**
 * The SO FAR card's numbers (A 06): every payment notification ever read, by outcome (spec.md b6).
 *
 * @param found stored as new payments (PAYMENT).
 * @param already payments SumBuddy had already (DUPLICATE).
 * @param unreadable looked like payments but could not be read (UNREADABLE).
 */
@Immutable
data class PayNotifCounts(val found: Int = 0, val already: Int = 0, val unreadable: Int = 0) {
    /** Nothing counted yet: "Nothing found yet" (A 08). */
    val nothing: Boolean get() = found == 0 && already == 0 && unreadable == 0

    /** Read from the counts by outcome. */
    companion object {
        /** The counts out of [byOutcome]; outcomes never seen count 0. */
        fun of(byOutcome: Map<ReadOutcome, Int>): PayNotifCounts = PayNotifCounts(
            found = (byOutcome[ReadOutcome.PAYMENT] ?: 0) + (byOutcome[ReadOutcome.PAYMENT_UNSURE] ?: 0),
            already = byOutcome[ReadOutcome.DUPLICATE] ?: 0,
            unreadable = byOutcome[ReadOutcome.UNREADABLE] ?: 0,
        )
    }
}

/** The email tip under SO FAR (spec.md b6): one at a time, Gmail first. */
enum class EmailTip {
    /** "Bank emails in Gmail" (A 06). */
    Gmail,

    /** "Bank emails in Outlook" (A 10). */
    Outlook,
}

/**
 * The settings screen (A 05 to A 08, A 10).
 *
 * @param on whether the feature is on (the main switch).
 * @param since the day it was last turned on, for "On since 12 Nov"; null when never.
 * @param today today in the app's zone: the year is written only when [since] is in another year.
 * @param apps the listed apps on this phone, in the order of spec.md b1, each with its switch. Empty: A 08's block.
 * @param notFound the listed apps not on this phone, in b1's order, for "Also reads ..." (shown only while some are
 * found).
 * @param counts the SO FAR numbers.
 */
@Immutable
data class PayNotifUiState(
    val on: Boolean,
    val since: LocalDate?,
    val today: LocalDate,
    val apps: List<PayNotifApp>,
    val notFound: List<PaymentApp>,
    val counts: PayNotifCounts,
) {
    /** The email tip: Gmail while it is found and switched on; else Outlook while it is; else none. */
    val tip: EmailTip?
        get() = when {
            apps.any { it.app.packageName == PaymentApps.GMAIL && it.on } -> EmailTip.Gmail
            apps.any { it.app.packageName == PaymentApps.OUTLOOK && it.on } -> EmailTip.Outlook
            else -> null
        }

    /** "Also reads ..." shows only while some listed apps are found and some are not. */
    val showsAlsoReads: Boolean get() = apps.isNotEmpty() && notFound.isNotEmpty()
}

/** What the settings screen asks for. */
sealed interface PayNotifEvent {
    /** The main switch: on reads again from now, off stops reading at once and keeps Android's access. */
    data class SetOn(val on: Boolean) : PayNotifEvent

    /** An app's switch. */
    data class SetAppOn(val packageName: String, val on: Boolean) : PayNotifEvent

    /** "Open Android's notification access". */
    data object OpenAndroid : PayNotifEvent

    /** The top bar's back. */
    data object Back : PayNotifEvent
}

/**
 * The feature's state in a few words, for You's Tracking row (spec.md b6, A 00, A 01, A 19): "Off", "On · 5 apps",
 * "On · no apps found", "On · all apps off", "Needs access in Android".
 */
sealed interface PayNotifStatus {
    /** Off, with or without access. */
    data object Off : PayNotifStatus

    /** On, with access, reading [apps] found apps (1 or more). */
    data class On(val apps: Int) : PayNotifStatus

    /** On, with access, none of the listed apps on this phone. */
    data object NoAppsFound : PayNotifStatus

    /** On, with access, every found app switched off. */
    data object AllAppsOff : PayNotifStatus

    /** On, but Android's access was taken away (or not restored after a restore). */
    data object NeedsAccess : PayNotifStatus
}

/**
 * The [PayNotifStatus] for the feature switch [on], Android's access [hasAccess], the listed apps [found] on this phone
 * and the packages switched off [appsOff].
 */
fun payNotifStatus(on: Boolean, hasAccess: Boolean, found: List<PaymentApp>, appsOff: Set<String>): PayNotifStatus = when {
    !on -> PayNotifStatus.Off
    !hasAccess -> PayNotifStatus.NeedsAccess
    found.isEmpty() -> PayNotifStatus.NoAppsFound
    else -> found.count { it.packageName !in appsOff }.let { read -> if (read == 0) PayNotifStatus.AllAppsOff else PayNotifStatus.On(read) }
}

/**
 * [payNotifStatus] as it changes (1.0.0 part A, S8: You's Tracking row and Home's note): read again when the feature's
 * settings change, and at each of [checks] (the screen came to the front again: Android's access and the apps on this
 * phone have no flow of their own, and either may have changed in Android meanwhile).
 *
 * @param settings the person's settings: the feature's switch and the apps switched off.
 * @param checks one value each time the screen is shown again.
 * @param hasAccess whether Android gives the listener notification access now (`NotificationAccess.hasAccess`).
 * @param foundApps the listed apps on this phone now (`PaymentApps.found`).
 */
fun observePayNotifStatus(
    settings: Flow<AppSettings>,
    checks: Flow<Unit>,
    hasAccess: () -> Boolean,
    foundApps: () -> List<PaymentApp>,
): Flow<PayNotifStatus> = combine(
    settings.map { it.paymentNotificationsOn to it.paymentNotificationsAppsOff }.distinctUntilChanged(),
    checks,
) { (on, appsOff), _ -> payNotifStatus(on, hasAccess(), foundApps(), appsOff) }
    .distinctUntilChanged()

/**
 * Where a tap on You's Payment notifications row goes (spec.md b6): the settings screen while Android's access is given
 * (A 05, A 07, A 08), else the intro (A 02, or A 09 while the feature is on).
 */
fun payNotifRoute(hasAccess: Boolean): Any = if (hasAccess) PayNotif else PayNotifIntro
