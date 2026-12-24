package com.expenses.app.ui.screens.home

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.expenses.app.R
import com.expenses.app.ui.icons.AppIcon

/**
 * One line of What's new (v0.3.3 82): an Info Row with a 3D icon, a short title and a line under it.
 *
 * @param icon the 3D icon.
 * @param title the feature, for example "Statistics".
 * @param body one to three short, plain sentences about it, for example "By category, people and time.".
 */
@Immutable
data class WhatsNewNote(val icon: AppIcon, @StringRes val title: Int, @StringRes val body: Int)

/**
 * The notes of one version, shipped inside the app (suggestion 5), so they show with no network and have no error
 * state.
 *
 * @param versionCode the version they are written for: Home announces them only on that version.
 * @param versionName as the bar and the sheet write it, "0.3.3" (a build's "-debug" never shows).
 * @param notes the lines of the sheet, in order.
 */
@Immutable
data class WhatsNew(val versionCode: Int, val versionName: String, val notes: List<WhatsNewNote>)

/** 0.3.3's notes (versionCode 6), as v0.3.3 82 draws them: Statistics, Light or dark, Card bills marked as paid. */
val WhatsNew033: WhatsNew = WhatsNew(
    versionCode = 6,
    versionName = "0.3.3",
    notes = listOf(
        WhatsNewNote(AppIcon.Chart, R.string.whats_new_0_3_3_statistics_title, R.string.whats_new_0_3_3_statistics_body),
        WhatsNewNote(AppIcon.Sun, R.string.whats_new_0_3_3_theme_title, R.string.whats_new_0_3_3_theme_body),
        WhatsNewNote(AppIcon.Card, R.string.whats_new_0_3_3_card_bills_title, R.string.whats_new_0_3_3_card_bills_body),
    ),
)

/**
 * 0.4.0's notes (versionCode 7), as design/spec/screens/02-everyday 162 draws them: Lent to a friend, Paid back, Who
 * still owes you.
 */
val WhatsNew040: WhatsNew = WhatsNew(
    versionCode = 7,
    versionName = "0.4.0",
    notes = listOf(
        WhatsNewNote(AppIcon.Cash, R.string.whats_new_0_4_0_lent_title, R.string.whats_new_0_4_0_lent_body),
        WhatsNewNote(AppIcon.CheckCircle, R.string.whats_new_0_4_0_paid_back_title, R.string.whats_new_0_4_0_paid_back_body),
        WhatsNewNote(AppIcon.Users, R.string.whats_new_0_4_0_who_owes_title, R.string.whats_new_0_4_0_who_owes_body),
    ),
)

/**
 * 1.0.0's notes, one value each (build/keep/v1.0.0/plan-1.0.md 2.6; the sheet is design/spec/v1.0.0 D 76 at its top
 * and G 229 at its end, at the largest text). Their strings are `whats_new_1_0_0_<note>_title` and `_body` in
 * `strings_whats_new.xml`.
 */
object WhatsNew100Notes {
    /**
     * `sprout` "Income" / "Add salary or pocket money with the plus in the bar. Home shows it beside what you spent."
     * (parts I and J).
     */
    val Income: WhatsNewNote = WhatsNewNote(
        AppIcon.Sprout,
        R.string.whats_new_1_0_0_income_title,
        R.string.whats_new_1_0_0_income_body,
    )

    /**
     * `cash` "Money you borrowed" / "Mark money in as borrowed. A payment that gives it back is not spending: choose
     * Lent or paid back on it." (part E).
     */
    val Borrowed: WhatsNewNote = WhatsNewNote(
        AppIcon.Cash,
        R.string.whats_new_1_0_0_borrowed_title,
        R.string.whats_new_1_0_0_borrowed_body,
    )

    /**
     * `coins` "Other currencies" / "Spend in another currency? Add it in You > Currency. It stays apart from your
     * rupees." (part G).
     */
    val Currency: WhatsNewNote = WhatsNewNote(
        AppIcon.Coins,
        R.string.whats_new_1_0_0_currency_title,
        R.string.whats_new_1_0_0_currency_body,
    )

    /** `camera` "Fill in from a photo" / "Take a photo of a bill or price tag on Add expense." (part F). */
    val Photo: WhatsNewNote = WhatsNewNote(
        AppIcon.Camera,
        R.string.whats_new_1_0_0_photo_title,
        R.string.whats_new_1_0_0_photo_body,
    )

    /** `plus` "Quick add" / "Add an expense from Quick Settings or the app icon." (part B). */
    val QuickAdd: WhatsNewNote = WhatsNewNote(
        AppIcon.Plus,
        R.string.whats_new_1_0_0_quick_add_title,
        R.string.whats_new_1_0_0_quick_add_body,
    )

    /** `bell` "Payment notifications" / "Try it: payments from bank emails and app notifications." (part A). */
    val PaymentNotifications: WhatsNewNote = WhatsNewNote(
        AppIcon.Bell,
        R.string.whats_new_1_0_0_payment_notifications_title,
        R.string.whats_new_1_0_0_payment_notifications_body,
    )

    /** `help` "Help when Android blocks access" / "Clear steps for SMS and notification access." (part C). */
    val RestrictedHelp: WhatsNewNote = WhatsNewNote(
        AppIcon.Help,
        R.string.whats_new_1_0_0_restricted_help_title,
        R.string.whats_new_1_0_0_restricted_help_body,
    )

    /**
     * The seven notes in the sheet's order (plan-1.0.md 2.6, PL4): Income first; then what nothing else announces
     * (money you borrowed, other currencies, fill in from a photo); then Quick add and Payment notifications, which the
     * Home note already tells everyone about; then the help.
     */
    val InOrder: List<WhatsNewNote> =
        listOf(Income, Borrowed, Currency, Photo, QuickAdd, PaymentNotifications, RestrictedHelp)
}

/**
 * 1.0.0's notes (versionCode 8): [WhatsNew100Notes.InOrder]. The bar reads "Updated to 1.0.0" (design/spec/v1.0.0
 * D 71) and the sheet "What's new in 1.0.0" (D 76); its heading and notes scroll above a pinned "Got it" when they are
 * taller than the room, as on a phone 800 high (D 76) and at the largest text (G 229).
 */
val WhatsNew100: WhatsNew = WhatsNew(versionCode = 8, versionName = "1.0.0", notes = WhatsNew100Notes.InOrder)

/**
 * The notes this build ships. For each release write new ones (a value like [WhatsNew100], with its strings in
 * `strings_whats_new.xml`), short and plain, never leading with SMS; or set this to null for a release with nothing to
 * announce (docs/releasing.md). Notes left for an older version are never shown, and notes for a newer one (1.0.0's
 * while this build is still versionCode 7) wait for it.
 */
val ShippedWhatsNew: WhatsNew? = WhatsNew100

/**
 * The notes Home announces on this open, or null (v0.3.3 flow lane 09, "Suggestion 5: what's new"). The first open of
 * the version the notes are for claims them ([claim], `SettingsRepository.claimWhatsNew`), so they are announced at most
 * once; they are announced only when that open follows an update ([updated]), never after a fresh install, which still
 * claims them so a later reinstall of the same version says nothing.
 *
 * @param notes the notes this build ships, or null for none.
 * @param installedVersionCode the version that runs (`BuildConfig.VERSION_CODE`).
 * @param updated true when the app was updated rather than freshly installed ([appWasUpdated]).
 * @param claim notes the version as announced and says whether this call did it.
 */
suspend fun whatsNewToAnnounce(
    notes: WhatsNew?,
    installedVersionCode: Int,
    updated: () -> Boolean,
    claim: suspend (versionCode: Int) -> Boolean,
): WhatsNew? {
    if (notes == null || notes.versionCode != installedVersionCode || notes.notes.isEmpty()) return null
    val first = claim(notes.versionCode)
    return notes.takeIf { first && updated() }
}

/**
 * True when this app was updated over an earlier install rather than freshly installed: Android gives a fresh install
 * the same first-install and last-update times. False when Android cannot say.
 */
fun appWasUpdated(context: Context): Boolean = runCatching {
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    info.lastUpdateTime > info.firstInstallTime
}.getOrDefault(false)
