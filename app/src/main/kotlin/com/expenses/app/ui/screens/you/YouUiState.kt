package com.expenses.app.ui.screens.you

import androidx.compose.runtime.Immutable
import com.expenses.app.data.model.Expense
import com.expenses.app.data.settings.ThemeChoice
import com.expenses.app.lend.LendSummary
import com.expenses.app.lend.LoanDirection
import com.expenses.app.ui.components.AvatarColor
import com.expenses.app.ui.screens.paynotif.PayNotifStatus
import java.time.LocalDate

/**
 * Everything the You tab shows: who the person is and whether they are signed in, how tracking is set up, what has
 * been read on this phone, and the family. PRIVACY holds What we've read and See the code; MORE always holds Import
 * from Splitwise; Plus is left out (docs/product.md).
 *
 * @param profile the person's name and avatar at the top.
 * @param signedIn true when this phone is signed in: the line under the name reads "Signed in with Google" and opens
 * Account (04-you/00). False: it reads "Not signed in" and the "Sign in with Google" card follows (04-you/06).
 * @param smsTrackingOn whether payments are read from bank SMS. Shown by the switch on the "SMS auto-tracking" row.
 * @param trackedAccountCount how many accounts and cards are being tracked, for example 4.
 * @param remindersOn whether the app reminds the person before a card bill is due (docs/card-bills.md 2.7).
 * @param reminderDaysBefore how many days before the due date the reminders go out, for example 3.
 * @param trackingStartDate the first day whose SMS are read, or null when SMS were never read.
 * @param messagesRead how many bank messages have been used on this phone, for example 214.
 * @param messagesSent how many of them were sent off this phone. Always 0; shown so the person can see it.
 * @param family the family on this phone, for the row under FAMILY (docs/family.md 1.1).
 * @param customCategoryCount how many categories of their own the person made, for the Categories row under MORE
 * ("9 built in · 2 of your own", v0.3.3 26).
 * @param update the App version row under MORE and the update banner at the top (v0.3.3 57 to 59), or null in a build
 * that does not check for updates (no row, no banner).
 * @param theme the theme the person chose in the Theme sheet (v0.3.3 85, 86, 157): Light, Dark or Match the phone
 * ([ThemeChoice.SYSTEM], the choice after the update and on a new install). The sheet ticks it and the round button
 * names it to screen readers.
 * @param themeSheetOpen true while the Theme sheet the round button opens is over You.
 * @param lent what the first row under MORE, "Lent and borrowed" (before 1.0.0 "Lent to friends"), says under its title
 * and which side it opens (design/spec/screens/04-you 24; 1.0.0 part E3: design/spec/README.md E 148, H 241).
 * @param quickTileAdded true while the Quick add tile is in Quick Settings: MORE's second row, Quick add, reads "Tile
 * added to Quick Settings" (design/spec/README.md B 39) instead of "Add an expense from Quick Settings" (B 34).
 * @param quickAdd the page of the Quick add sheet while it is open over You (B 35 to B 38), or null while it is closed.
 * @param paymentNotifications 1.0.0 part A: what TRACKING's Payment notifications row says (spec.md b6;
 * design/spec/README.md A 00, A 01, A 19): "Off", "On · 5 apps", "On · no apps found", "On · all apps off" or "Needs access
 * in Android".
 * @param currency 1.0.0 part G (step S16): the open currency's ISO 4217 code, which the Currency row under CURRENCY
 * names, "Indian rupee (₹)" or "US dollar ($)" (design/spec/README.md G 180, G 181).
 * [lent] is read in it: the two rows change together, once the loans of a currency just opened are read.
 * @param openCurrency 1.0.0 part G: the open currency's code as the settings have it now, for the tick of the Currency
 * sheet while it leaves (questions.md BW8-2). It is [currency] but for the moment those loans are read.
 * @param currencySheetOpen 1.0.0 part G: true while the Currency sheet the Currency row opens is over You (G 182 to
 * G 187). It stays open under Add a currency, so Back from that screen shows it again (spec-G.md (d)).
 */
@Immutable
data class YouUiState(
    val profile: YouProfile,
    val signedIn: Boolean,
    val smsTrackingOn: Boolean,
    val trackedAccountCount: Int,
    val remindersOn: Boolean,
    val reminderDaysBefore: Int,
    val trackingStartDate: LocalDate?,
    val messagesRead: Int,
    val messagesSent: Int,
    val family: YouFamily = YouFamily.None,
    val customCategoryCount: Int = 0,
    val update: YouUpdate? = null,
    val theme: ThemeChoice = ThemeChoice.SYSTEM,
    val themeSheetOpen: Boolean = false,
    val lent: YouLent = YouLent.NoneYet,
    val quickTileAdded: Boolean = false,
    val quickAdd: QuickAddPage? = null,
    val paymentNotifications: PayNotifStatus = PayNotifStatus.Off,
    val currency: String = Expense.INR,
    val openCurrency: String = currency,
    val currencySheetOpen: Boolean = false,
)

/** What the Quick add sheet over You shows (design/spec/README.md B 35 to B 38; spec b7). */
enum class QuickAddPage {
    /** B 35: the two ways in, with "Add tile to Quick Settings" (Android 13 and later) and Close. */
    Offer,

    /** B 36: the tile is in Quick Settings: "Tile added", and Done. */
    Added,

    /** B 37: Android 12 and older have no add-tile dialog: the steps to add it by hand, and Done. */
    Steps,

    /**
     * B 38: Android did not add the tile (the person said no, Android refused by itself, or the request failed): the
     * steps, "Try again" and Close.
     */
    NotAdded,
}

/**
 * The page of the Quick add sheet (spec b7): [QuickAddPage.Added] while the tile is in Quick Settings ([tileAdded]);
 * otherwise the steps on a phone without Android's add-tile dialog ([canRequestTile] false, Android 12 and older), the
 * steps with "Try again" after Android's last answer was no ([refused]), and the offer before that.
 */
fun quickAddPage(tileAdded: Boolean, canRequestTile: Boolean, refused: Boolean): QuickAddPage = when {
    tileAdded -> QuickAddPage.Added
    !canRequestTile -> QuickAddPage.Steps
    refused -> QuickAddPage.NotAdded
    else -> QuickAddPage.Offer
}

/**
 * What "Lent and borrowed" under MORE says under its title (design/spec/screens/04-you 24; 1.0.0 part E3, step S13b:
 * spec-E.md b12, design/spec/README.md E 148, H 241), in the open currency. The row is always there,
 * signed in or not.
 */
@Immutable
sealed interface YouLent {
    /** Nothing was ever lent or borrowed: "Money you lent or borrowed". */
    data object NoneYet : YouLent

    /** Loans exist either way and nothing is out on either side: "Nothing still out". */
    data object NothingOut : YouLent

    /**
     * Something is out, in [currency], the open one (1.0.0): both sides, "₹7,000 to come back · ₹4,000 to give back"
     * (E 148); only lent, "₹7,000 still to come back"; only borrowed, "₹4,000 still to give back". The two amounts are
     * never netted (spec-E.md decision 11).
     *
     * @param toComeBackMinor what friends still owe; 0 when only borrowed money is out.
     * @param toGiveBackMinor what the person still has to give back; 0 when only lent money is out.
     */
    data class StillOut(val toComeBackMinor: Long, val toGiveBackMinor: Long = 0, val currency: String = Expense.INR) : YouLent

    /**
     * The side of Lent and borrowed the row opens: Borrowed while only borrowed money is out, else Lent (spec-E.md b12).
     */
    val opensOn: LoanDirection
        get() = if (this is StillOut && toComeBackMinor <= 0 && toGiveBackMinor > 0) LoanDirection.BORROWED else LoanDirection.LENT

    /** The rule. */
    companion object {
        /**
         * What the row says about both sides of lending in [currency] ([summary], read in it): nothing ever, nothing out,
         * or what is out on each side.
         */
        fun of(summary: LendSummary, currency: String = Expense.INR): YouLent = when {
            summary.nothingEitherWay -> NoneYet
            summary.lent.stillOutMinor > 0 || summary.borrowed.stillOutMinor > 0 -> StillOut(
                toComeBackMinor = summary.lent.stillOutMinor.coerceAtLeast(0),
                toGiveBackMinor = summary.borrowed.stillOutMinor.coerceAtLeast(0),
                currency = currency,
            )
            else -> NothingOut
        }
    }
}

/**
 * The app's version and its update, as You shows them (v0.3.3 57 to 59).
 *
 * @param installedName the installed version, "0.3.3".
 * @param newVersion the newer version found, "0.3.4", or null when up to date: with one, the banner "Update available"
 * shows at the top of You and the row reads "0.3.3 · 0.3.4 is ready".
 * @param checksOn "Check for updates": off (and nothing found), the row reads "0.3.3 · Not checking for updates".
 * @param checked false while no check has had an answer: the row reads "0.3.3 · Not checked yet", not "Up to date".
 */
@Immutable
data class YouUpdate(val installedName: String, val newVersion: String?, val checksOn: Boolean, val checked: Boolean = true)

/** The family as the FAMILY row on You says it. */
@Immutable
sealed interface YouFamily {
    /** No family on this phone: "Share a monthly total with your partner"; the row opens Set up Family. */
    data object None : YouFamily

    /** An invite is out: "Home · waiting for your partner"; the row opens Family settings. */
    data class Waiting(val name: String) : YouFamily

    /** Nobody else and no invite: "Home · just you". */
    data class Alone(val name: String) : YouFamily

    /** The person and the partner: "Home · Arjun and Meera". */
    data class Together(val name: String, val me: String, val partner: String) : YouFamily
}

/**
 * The person shown at the top of the You tab.
 *
 * @param name the name as the person entered it, for example "Arjun", or null when they gave none.
 * @param avatarColor the colour of the avatar circle.
 */
@Immutable
data class YouProfile(
    val name: String?,
    val avatarColor: AvatarColor,
)

/** Everything the person can tap on the You tab. */
sealed interface YouEvent {
    /** The name at the top was tapped while signed in: open Account. */
    data object OpenAccount : YouEvent

    /** The "Sign in with Google" card was tapped (signed out): open Sign in. */
    data object SignIn : YouEvent

    /** The "SMS auto-tracking" row was tapped (not its switch): open Accounts and cards. */
    data object OpenAccountsAndCards : YouEvent

    /**
     * The switch on the "SMS auto-tracking" row was flipped.
     *
     * @param on the new state: true to read bank SMS (which may first ask for SMS access), false to stop.
     */
    data class SetSmsTracking(val on: Boolean) : YouEvent

    /**
     * The "Automatic reminders" row was tapped, which flips its switch.
     *
     * @param on the new state: true to send reminders before card bills are due.
     */
    data class SetReminders(val on: Boolean) : YouEvent

    /** The "Tracking start date" row was tapped: open Tracking start date. */
    data object OpenTrackingStartDate : YouEvent

    /**
     * 1.0.0 part A: the "Payment notifications" row under TRACKING was tapped: open its settings while Android's access
     * is given (A 05), else its intro (A 02, A 09).
     */
    data object OpenPaymentNotifications : YouEvent

    /** The "What we've read" row was tapped: open What we've read. */
    data object OpenWhatWeRead : YouEvent

    /** The "See the code" row under PRIVACY was tapped: open the public repository in the browser. */
    data object OpenSourceCode : YouEvent

    /**
     * The "Lent and borrowed" row under MORE was tapped: open Lent and borrowed on [side] (design/spec/screens/04-you 24;
     * 03-getting-paid-back 33; 1.0.0 part E3: [YouLent.opensOn], E 128, E 129).
     */
    data class OpenLent(val side: LoanDirection) : YouEvent

    /** The "Categories" row under MORE was tapped: open Categories (v0.3.3 27). */
    data object OpenCategories : YouEvent

    /** The update banner, its Update button or the "App version" row under MORE: open App update (v0.3.3 60). */
    data object OpenAppUpdate : YouEvent

    /** The "Quick add" row under MORE was tapped: open the Quick add sheet (design/spec/README.md B 35). */
    data object OpenQuickAdd : YouEvent

    /**
     * "Add tile to Quick Settings" (B 35) or "Try again" (B 38) on the Quick add sheet: ask Android to add the tile with
     * its own dialog (B 32). The caller asks Android; see [YouViewModel.startTileRequest].
     */
    data object AddQuickTile : YouEvent

    /** The Quick add sheet was closed: Close, Done, a tap on the scrim, a drag down, or Back. */
    data object CloseQuickAdd : YouEvent

    /** The "Import from Splitwise" row under MORE was tapped: open Import from Splitwise (Sign in first if needed). */
    data object OpenImport : YouEvent

    /** The "Family" row: Set up Family without a family, Family settings with one (Sign in first if needed). */
    data object OpenFamily : YouEvent

    /** The round theme button at the end of the profile row was tapped: open the Theme sheet (v0.3.3 85). */
    data object OpenTheme : YouEvent

    /**
     * A choice in the Theme sheet was tapped (v0.3.3 85, 86, 157): it applies at once, is kept, and the sheet closes.
     *
     * @param choice Light, Dark, or [ThemeChoice.SYSTEM] for Match the phone.
     */
    data class ChooseTheme(val choice: ThemeChoice) : YouEvent

    /** The Theme sheet was closed without a new choice: a tap on the scrim or the chosen line, a drag down, or Back. */
    data object CloseTheme : YouEvent

    /** 1.0.0 part G: the Currency row under CURRENCY was tapped: open the Currency sheet (G 182 to G 185). */
    data object OpenCurrency : YouEvent

    /**
     * 1.0.0 part G: the Currency sheet closed: a currency was chosen (spec-G.md b5), or a tap on the scrim, a drag down,
     * or Back.
     */
    data object CloseCurrency : YouEvent
}
