package com.expenses.app.ui.screens.home

import androidx.compose.runtime.Immutable
import com.expenses.app.cardbill.BillPaidNotice
import com.expenses.app.cardbill.CardBillSummary
import com.expenses.app.data.model.CategoryTotal
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.groups.data.FamilyPersonTotal
import com.expenses.app.groups.data.FamilyRow
import com.expenses.app.groups.data.LoadState
import com.expenses.app.lend.LendSummary
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.PayBackFace
import com.expenses.app.notify.PaymentApp
import com.expenses.app.ui.components.AvatarColor
import com.expenses.app.ui.format.PayeeWording
import com.expenses.app.ui.screens.activity.ActivityItem
import com.expenses.app.ui.screens.activity.ActivityItemId
import com.expenses.app.ui.screens.currency.SwitchedBar
import com.expenses.app.ui.screens.paynotif.PayNotifStatus
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/**
 * Everything the Home tab shows. One value covers every design state: the normal tracking view, a fresh start,
 * manual mode and the offline banner on top of any of them.
 *
 * @param user the person the greeting is for.
 * @param today today's date, shown under the greeting as "Sunday, 16 Nov".
 * @param view whose spending is shown: the person's own or the family's.
 * @param month the month the spent card counts; the card reads "Spent in November".
 * @param spentMinor what the person spent this month, in paise.
 * @param offline true when the phone has no connection while the person is signed in; a banner then says that
 * splits wait until it is back (on the Family side with a family: that the family month syncs when it is back).
 * @param content what follows the spent card; see [HomeContent].
 * @param familyCard the Family card under the spent card on the Family side (02-everyday/51, 06-family/03 and 04), or
 * null for none.
 * @param familyCaption the spent card's caption on the Family side, or null on the Me side.
 * @param cardBills the CARD BILLS rows between the split totals and Latest (design 02-everyday/145; docs/card-bills.md
 * 2.4): the current bill of each tracked card until it is paid. Empty on the Family side and in manual mode.
 * @param billPaidNotices "Bill marked as paid" / "HDFC Millennia" with Undo under the greeting (v0.3.3 17), one per
 * bill a Card bill payment closed in the last three days (docs/card-bills.md D30). Empty on the Family side and in
 * manual mode.
 * @param ignored "Payment ignored" / "₹450 at Swiggy" with Undo in the payment card's place (v0.3.3 70, 71): the
 * payment the person just ignored on Home, for a few seconds; null for none. Never on the Family side with a family
 * or in manual mode, which have no payment card.
 * @param whatsNew "Updated to 0.3.3" with See above the spent card, and the sheet it opens (v0.3.3 81, 82): once, on the
 * first open after an update; null for none.
 * @param lent the LENT AND BORROWED card between CARD BILLS and LATEST (design/spec/screens/02-everyday 248, 250; 1.0.0
 * part E3: design/spec/v1.0.0 E 146, E 147): what friends still owe and what is still to give back, on the Me side only,
 * while either is above 0; null for none.
 * @param note the note about the banks' SMS for small payments (build/keep/v1.0.0/spec.md b9; design/spec/v1.0.0 D 70
 * to D 80): a banner right above the spent card, under "Updated to 1.0.0", that opens the note as a sheet; on both
 * sides, after onboarding, until "Got it". Null for none.
 * @param currency 1.0.0: the currency [spentMinor] and [lent] are in: the open one on the Me side, rupees on the Family
 * side (Family is rupees only, spec-G.md decision 7).
 * @param waitingElsewhere 1.0.0 part G5 (spec-G.md b11; design/spec/v1.0.0 G 197, G 198): the line under the spent card
 * about payments that wait in other currencies than this one, words only; null for none. Never on the family month.
 * @param switched 1.0.0 part G5 (spec-G.md b5; G 199): the switched bar in the top slot after a link opened this
 * currency, words only; null for none.
 * @param incomeMinor 1.0.0 part I (build/keep/v1.0.0/spec-I.md b11; design/spec/v1.0.0 I 250): the month's income in
 * [currency], for the Income line on the spent card; 0 reads "₹0". Null for no line: the Family side, with a family or
 * without one, as income is the person's own. It never changes [spentMinor].
 * @param question 1.0.0 part I (spec-I.md b3; I 261, I 264, I 265): "Is this income?" about money in, in the payment
 * card's place; null for none. Never with a payment card or a bar in that place (payments first), never on the Family
 * side and never outside rupees.
 * @param incomeBar 1.0.0 part I (I 262, I 263): what the person just answered, with Undo, in the question's place; null
 * for none.
 */
@Immutable
data class HomeUiState(
    val user: HomeUser,
    val today: LocalDate,
    val view: HomeView,
    val month: YearMonth,
    val spentMinor: Long,
    val offline: Boolean,
    val content: HomeContent,
    val familyCard: FamilyCard? = null,
    val familyCaption: FamilyCaption? = null,
    val cardBills: List<CardBillSummary> = emptyList(),
    val billPaidNotices: List<BillPaidNotice> = emptyList(),
    val ignored: IgnoredPayment? = null,
    val whatsNew: WhatsNewBar? = null,
    val lent: LentEntry? = null,
    val note: SmsCutNote? = null,
    val currency: String = Expense.INR,
    val waitingElsewhere: WaitingElsewhere? = null,
    val switched: SwitchedBar? = null,
    val incomeMinor: Long? = null,
    val question: IncomeQuestion? = null,
    val incomeBar: HomeIncomeBar? = null,
) {
    /**
     * 1.0.0 part G5 (owner G1, option C; spec-G.md b7; G 194 to G 203): whether the greeting has the Me / Family toggle.
     * Only in rupees: in another currency nothing is beside the greeting, as Family is rupees only and nothing on Home
     * changes the currency.
     */
    val showsSideToggle: Boolean get() = currency == Expense.INR

    /**
     * 1.0.0 (build/keep/v1.0.0/spec-F.md b1, the owner's Q5): whether adding by hand from Home ([HomeEvent.AddExpense])
     * opens Add expense with Count it in: Family chosen. True on the Family side, with a family or without one. Family is
     * rupees only (spec-G.md R5): outside rupees Add expense ignores it.
     */
    val addsToFamily: Boolean get() = view == HomeView.Family

    /**
     * 1.0.0 part G (W8 review, BW8-5): whether this state was read for another currency than [openCurrency], the one open
     * now (null: not read yet). Home's state is kept while Home is away and stops being read 5 s after it left, so when
     * the person switched currency meanwhile, the first state Home gets back is the old currency's; Home waits for the
     * new one instead of drawing it (and its list at the old place). A Family side kept from rupees is one too (W9
     * review, BW9-16): Family is rupees only, so with another currency open Home is on Me (R5) and a rupee Family side is
     * never what it shows.
     */
    fun readForAnotherCurrency(openCurrency: String?): Boolean = openCurrency != null && currency != openCurrency
}

/**
 * The line under Home's spent card about payments that wait in other currencies than the one shown (1.0.0 part G5,
 * spec-G.md b11; design/spec/v1.0.0 G 197, G 198): a list card with the 3D clock, words only, no chevron and no tap
 * (owner G1, 21 Dec). "2 payments in rupees are waiting" / "To add or ignore them, go to You and switch to rupees.";
 * "1 payment in US dollars is waiting" / "To add or ignore it, go to You and switch to US dollars."; "3 payments in other
 * currencies are waiting" / "Choose a currency in You to see them.".
 *
 * @param count how many payments wait there.
 * @param currency the one currency they are listed in (rupees, or an added currency), or null when they wait in more
 * than one.
 */
@Immutable
data class WaitingElsewhere(val count: Int, val currency: String?) {
    /** The rule. */
    companion object {
        /**
         * The line for the payments that wait (in [waiting], each one's own currency) while [open] is open, or null when
         * none waits elsewhere. A payment waits in its home currency ([OpenCurrency.homeOf]): one in a currency not
         * added waits under rupees (spec-G.md D2).
         */
        fun of(open: OpenCurrency, waiting: List<String>): WaitingElsewhere? {
            val elsewhere = waiting.groupingBy(open::homeOf).eachCount().filterKeys { it != open.code }
            if (elsewhere.isEmpty()) return null
            return WaitingElsewhere(count = elsewhere.values.sum(), currency = elsewhere.keys.singleOrNull())
        }
    }
}

/**
 * Home's note about the banks' SMS for small payments (spec b9; design/spec/v1.0.0 D 70 to D 81): from January 2027
 * many banks stop sending an SMS for payments of ₹500 or less. The banner "Fewer SMS for small payments" / "₹500 or
 * less, from January" opens the note as a sheet ([sheet]) with the words for the date and the tracking mode, a row that
 * offers the Quick add tile, a row that offers payment notifications, and "Got it", which ends it for good.
 *
 * @param date which words the date calls for: "from January" before 1 Jan 2027 in India, "since January" from then
 * (D 75).
 * @param manual true in manual mode: the sheet does not say the app still reads every SMS (D 79).
 * @param tileAdded true while the Quick add tile is in Quick Settings: the first row is the tick "Quick Settings tile
 * added" with nothing to tap (D 72) instead of "Add an expense in two taps" (D 78).
 * @param notifications the second row: "Try payment notifications", or its tick while apps are read (D 73). Either
 * opens part A: the settings while Android gives access, else the intro.
 * @param sheet what is open over Home: the note, the steps to add the tile by hand (B 37, Android 12 and older), or
 * nothing.
 */
@Immutable
data class SmsCutNote(
    val date: NoteDate,
    val manual: Boolean,
    val tileAdded: Boolean,
    val notifications: PaymentNotificationsNote,
    val sheet: NoteSheet? = null,
)

/** The words of the note follow the date (spec b9): the banks' change starts on 1 January 2027. */
enum class NoteDate {
    /** Before 1 Jan 2027: "₹500 or less, from January"; "From January, many banks stop sending ..." (D 70, D 78). */
    FromJanuary,

    /** From 1 Jan 2027: "₹500 or less, since January"; "Since January, many banks no longer send ..." (D 75). */
    SinceJanuary,
}

/** What the note's banner has opened over Home. */
enum class NoteSheet {
    /** The note itself (D 78, D 79, D 72, D 73, D 75, D 80). */
    Note,

    /** The Quick add sheet's steps to add the tile by hand (B 37), for Android 12 and older, which have no add-tile dialog. */
    TileSteps,
}

/** The note's second row, about payment notifications (spec part A; D 78, D 73). */
@Immutable
sealed interface PaymentNotificationsNote {
    /** Not on: "Try payment notifications" / "Experimental: payments from bank emails and app notifications." (D 78). */
    data object Off : PaymentNotificationsNote

    /**
     * On: the tick "Payment notifications are on" / "Reading 5 apps", still with its chevron (D 73).
     *
     * @param apps how many listed apps are read.
     */
    data class On(val apps: Int) : PaymentNotificationsNote

    companion object {
        /**
         * The row for payment notifications' [status] (1.0.0 part A, S8): the tick only while apps are read; off, on
         * with no app read and access taken away all offer "Try payment notifications", which opens the screen that
         * says what is missing (A 05 with access, else the intro: A 09).
         */
        fun of(status: PayNotifStatus): PaymentNotificationsNote =
            if (status is PayNotifStatus.On) On(status.apps) else Off
    }
}

/**
 * Home's LENT AND BORROWED card (1.0.0 part E3, step S13b; build/keep/v1.0.0/spec-E.md b12, decision 12; design/spec/v1.0.0
 * E 146, E 147, H 231): one card with up to two rows, each with the cash icon and a chevron. "₹7,000 still to come back"
 * / "From 2 people" ("From Rahul" for one person) opens Lent and borrowed on its Lent side; "₹4,000 still to give back" /
 * "To 2 people" ("To Sneha") opens it on its Borrowed side. A row shows only while its amount is above 0, and the card
 * while either is. The two amounts are never netted (spec-E.md decision 11: the overall line is the person page's only).
 * Before 1.0.0 the card was LENT with the first row alone (design/spec/screens/02-everyday 248).
 *
 * @param stillOutMinor what friends still owe, still to come back; 0 leaves the first row out.
 * @param people how many people still owe something.
 * @param onlyName the short name of the one person who still owes, or null when it is not exactly one.
 * @param currency 1.0.0: the open currency, the loans' (spec-G.md b10).
 * @param toGiveBackMinor 1.0.0 part E3: what the person still has to give back to the friends they borrowed from; 0
 * leaves the second row out.
 * @param lenders how many friends are still to be paid back.
 * @param onlyLenderName the short name of the one friend still to be paid back, or null when it is not exactly one.
 */
@Immutable
data class LentEntry(
    val stillOutMinor: Long,
    val people: Int,
    val onlyName: String?,
    val currency: String = Expense.INR,
    val toGiveBackMinor: Long = 0,
    val lenders: Int = 0,
    val onlyLenderName: String? = null,
) {
    /** Constants and the rule. */
    companion object {
        /**
         * The card for both sides of lending in [currency] ([summary]), or null while nothing is out either way: the
         * card shows while still to come back or still to give back is above 0 (spec-E.md b12).
         */
        fun of(summary: LendSummary, currency: String): LentEntry? {
            val lent = summary.lent
            val borrowed = summary.borrowed
            if (lent.stillOutMinor <= 0 && borrowed.stillOutMinor <= 0) return null
            return LentEntry(
                stillOutMinor = lent.stillOutMinor.coerceAtLeast(0),
                people = lent.openPeople,
                onlyName = lent.onlyOpenName,
                currency = currency,
                toGiveBackMinor = borrowed.stillOutMinor.coerceAtLeast(0),
                lenders = borrowed.openPeople,
                onlyLenderName = borrowed.onlyOpenName,
            )
        }
    }
}

/**
 * What's new on Home (suggestion 5): the bar "Updated to 0.3.3" / "See what's new" with See (v0.3.3 81), and the sheet
 * "What's new in 0.3.3" it opens (82).
 *
 * @param whatsNew the notes, shipped inside the app.
 * @param sheetOpen true while the sheet is open over Home; the bar stays under it, and goes when it closes.
 */
@Immutable
data class WhatsNewBar(val whatsNew: WhatsNew, val sheetOpen: Boolean = false)

/**
 * The payment Home's "Payment ignored" bar names (v0.3.3 70, 71), as the payment card showed it.
 *
 * @param paymentId the expense id of the payment, sent back with Undo.
 * @param merchant who was paid, or null when the SMS names nobody.
 * @param payeeWording how the amount and [merchant] read together ("₹450 at Swiggy", "₹350 to Ramesh").
 * @param amountMinor the amount paid, in minor units of [currency].
 * @param currency 1.0.0: the payment's own currency, whose mark the bar writes.
 */
@Immutable
data class IgnoredPayment(
    val paymentId: Long,
    val merchant: String?,
    val payeeWording: PayeeWording = PayeeWording.AT,
    val amountMinor: Long,
    val currency: String = Expense.INR,
)

/** The Family card on Home's Family side (docs/family.md 1.5): a raised card with a Tag, a title, a line and a button. */
@Immutable
sealed interface FamilyCard {
    /** No family on this phone (02-everyday/51): Tag "Family", "Share this month with your partner", "Set up Family". */
    data object SetUp : FamilyCard

    /** An invite is out and nobody joined yet (06-family/03): Tag "Invite sent", "Waiting for your partner", "Send link again". */
    data object Waiting : FamilyCard

    /**
     * The partner left, was removed, or the invite was cancelled (06-family/04): Tag "Family", "Invite your partner",
     * "Home has just you now. …", "Invite partner".
     *
     * @param familyName the family's name.
     */
    data class Invite(val familyName: String) : FamilyCard
}

/** The spent card's caption on the Family side. */
@Immutable
sealed interface FamilyCaption {
    /** No family: "your Family expenses on this phone" (02-everyday/51). The label stays "Spent in November". */
    data object Local : FamilyCaption

    /**
     * A family with only the person in it: "Just you · 12 expenses". The label reads "Family spent in November".
     *
     * @param count the family month's expenses.
     */
    data class Alone(val count: Int) : FamilyCaption

    /**
     * The person and the partner: "Arjun and Meera · 64 expenses". The label reads "Family spent in November".
     *
     * @param me the person's first name.
     * @param partner the partner's first name.
     * @param count the family month's expenses.
     */
    data class Together(val me: String, val partner: String, val count: Int) : FamilyCaption
}

/**
 * The person using the app, as the greeting shows them.
 *
 * @param firstName the name used in "Hey <name>" and for the avatar's letter, or null when the person gave none;
 * the greeting then reads "Hey there" without an avatar.
 * @param avatarColor colour of the avatar circle.
 */
@Immutable
data class HomeUser(
    val firstName: String?,
    val avatarColor: AvatarColor,
)

/** Whose spending Home shows. It is chosen with the Me or Family toggle. */
enum class HomeView {
    /** The person's own month: their spending plus their share of splits. */
    Me,

    /** The family's pooled month. */
    Family,
}

/** The part of Home under the spent card. It differs by how the person tracks expenses. */
sealed interface HomeContent {
    /**
     * Expenses are read from SMS: a payment waiting for a decision, what is owed either way, and the latest
     * expenses.
     *
     * @param detected the oldest payment found in SMS that still needs Add, Split or Ignore, or null when none waits.
     * @param splitTotals "Owed to you" and "You owe", or null when the person splits with nobody (signed out, or in
     * no group or direct split); the tiles are then left out. 1.0.0 part E3 (spec-E.md b12, Q3 A): the label GROUPS
     * sits above the tiles whenever they show, and goes with them.
     * @param latest the most recent expenses, newest first.
     */
    @Immutable
    data class Tracking(
        val detected: DetectedPayment?,
        val splitTotals: SplitTotals?,
        val latest: List<ActivityItem>,
    ) : HomeContent

    /**
     * The person chose to start fresh and nothing has been spent yet: an empty state invites the first expense. 1.0.0
     * part G5 (G 194): in another currency than rupees with nothing listed and no payment card, in either tracking
     * mode: the card "Spending in US dollars" in Fresh start's place.
     */
    data object StartFresh : HomeContent

    /**
     * The person did not allow SMS access and adds expenses by hand. The split tiles are left out even for someone who
     * splits, as 02 draws them; their splits show in Latest and on the Groups tab.
     *
     * @param showTrackingTip true while the tip that offers automatic tracking is shown; false once dismissed.
     * @param latest the most recent expenses, newest first.
     * @param detected 1.0.0 part A (design/spec/v1.0.0 A 17, H 233): while payment notifications are on, the oldest
     * payment that waits for a decision, as the tracking body shows it, between the spent card and the tip; null when
     * none waits or the feature is off.
     */
    @Immutable
    data class Manual(
        val showTrackingTip: Boolean,
        val latest: List<ActivityItem>,
        val detected: DetectedPayment? = null,
    ) : HomeContent

    /**
     * The Family side with a family on this phone (06-family/02 to 07): By person, Top categories and Latest of the
     * family month. No payment card and no split tiles.
     *
     * @param load [LoadState.LOADING] until the first pull after Join Family or a sign-in ended: the placeholder shapes
     * of 06-family/06 show instead of the card and the sections.
     * @param people the person first, then the partner on the app, with ₹0 rows when they paid nothing.
     * @param topCategories the two largest categories, largest first; empty hides Top categories.
     * @param latest the newest five family expenses; empty shows "Nothing in the family month yet".
     */
    @Immutable
    data class FamilyMonth(
        val load: LoadState,
        val people: List<FamilyPersonTotal>,
        val topCategories: List<CategoryTotal>,
        val latest: List<FamilyRow>,
    ) : HomeContent {
        /** True while the family month loads for the first time. */
        val loading: Boolean get() = load == LoadState.LOADING
    }
}

/**
 * The two split tiles: what others owe the person and what the person owes, over every group and direct split
 * (docs/server.md 6.4).
 *
 * @param owedToYouMinor the sum of the person's positive nets, in paise.
 * @param youOweMinor the sum of the person's negative nets, as a positive amount in paise.
 */
@Immutable
data class SplitTotals(val owedToYouMinor: Long, val youOweMinor: Long)

/**
 * A payment read from a bank SMS (or, 1.0.0 part A, a notification) that waits for the person to add, split or ignore
 * it.
 *
 * @param id the expense id of the payment, sent back with the person's choice.
 * @param merchant who was paid, for example "Swiggy", or null when the SMS names nobody.
 * @param payeeWording how the amount and [merchant] read together ("₹450 at Swiggy", "₹350 to Ramesh").
 * @param amountMinor the amount paid, in paise.
 * @param accountLast4 the last four digits of the card or account the SMS names, or null when it names none.
 * @param seenAt when the payment was seen, for example "now".
 * @param lastSplitWith the group or person this merchant was split with last time, or null when it never was.
 * @param othersWaiting how many more payments wait after this one. When there are any, the card offers "Review all"
 * with every waiting payment, this one included.
 * @param splittable false for a card bill payment: it is not spending, so the card offers Add and Ignore only, as the
 * Review card leaves out "Split it instead". 1.0.0 part G5: false too for a payment in another currency than rupees
 * (splits are in rupees, spec-G.md b7; G 195).
 * @param lendable true when the payment can be marked as lent to a friend ([com.expenses.app.lend.LendMath.canLend],
 * given the added currencies): "Lent to a friend" shows under the buttons (design/spec/screens/02-everyday 00). False
 * for a card bill payment and for one in a currency not added.
 * @param currency 1.0.0: the payment's own currency (an ISO 4217 code), whose mark the card writes: "$12.99", never
 * "₹12.99" (spec-G.md decision 14).
 * @param app 1.0.0 part A: the listed app whose notification the payment was read from, or null for an SMS's: the card
 * names the app in place of the account ("Gmail · now", design/spec/v1.0.0 A 11), and a screen reader hears "Payment
 * detected from a Gmail notification, ₹180 at Swiggy".
 * @param payBack 1.0.0 part E2 (S12; build/keep/v1.0.0/spec-E.md b6, b7, E 112): non-null when the payment can be paying
 * back money borrowed: the friend button reads "Lent or paid back" and opens the chooser, and its hint ("You borrowed
 * ₹3,000 from Sneha on 2 Nov.") shows under the title in place of [lastSplitWith]'s line.
 */
@Immutable
data class DetectedPayment(
    val id: Long,
    val merchant: String?,
    val payeeWording: PayeeWording = PayeeWording.AT,
    val amountMinor: Long,
    val accountLast4: String?,
    val seenAt: SeenAt,
    val lastSplitWith: String?,
    val othersWaiting: Int,
    val splittable: Boolean = true,
    val lendable: Boolean = true,
    val currency: String = Expense.INR,
    val app: PaymentApp? = null,
    val payBack: PayBackFace? = null,
)

/**
 * Home's question about money in (1.0.0 part I, spec-I.md b3; design/spec/v1.0.0 I 261, I 264, I 265): "+₹12,000 from
 * Lumen Design Studio LLP" / "Is this income? It came by bank transfer from a company." with Income and Not income. Only
 * a rupee bank transfer of ₹1,000 or more from a company-looking payer is ever asked about, once
 * (`data/income/IncomeAsk`).
 *
 * @param id the expense id of the money in.
 * @param payer who sent it.
 * @param amountMinor how much, in paise.
 * @param accountLast4 the last four digits of the account it came into, or null when nothing names one.
 * @param arrivedAt when its message came, in the phone's time zone: today shows the time ("9:05"), an earlier day its date.
 * @param app the bank's app whose notification it was read from, named in place of the account (I 265), or null for an
 * SMS's.
 * @param moreAfter how many more questions wait after this one: "1 more after this" (I 264).
 */
@Immutable
data class IncomeQuestion(
    val id: Long,
    val payer: String,
    val amountMinor: Long,
    val accountLast4: String?,
    val arrivedAt: LocalDateTime,
    val app: PaymentApp? = null,
    val moreAfter: Int = 0,
)

/** What the person just answered to Home's question, with Undo, in its place (1.0.0 part I, spec-I.md b3). */
@Immutable
sealed interface HomeIncomeBar {
    /** The expense id of the money in. */
    val expenseId: Long

    /**
     * "Counted as income" / "+₹12,000 from Lumen Design Studio LLP" (I 262), after "Income" and the Count as income sheet.
     *
     * @param payer who sent it, or null when nothing names them.
     * @param amountMinor how much, in minor units of [currency].
     */
    data class Counted(
        override val expenseId: Long,
        val payer: String?,
        val amountMinor: Long,
        val currency: String = Expense.INR,
    ) : HomeIncomeBar

    /**
     * "Kept as money in" / "You won't be asked about Lumen Design Studio LLP again." (I 263), after "Not income".
     *
     * @param payer who is not asked about again.
     */
    data class Kept(override val expenseId: Long, val payer: String) : HomeIncomeBar
}

/** The payment card's payment, in the tracking body or (1.0.0 part A) in manual mode; null in every other body. */
val HomeContent.detectedPayment: DetectedPayment?
    get() = when (this) {
        is HomeContent.Tracking -> detected
        is HomeContent.Manual -> detected
        else -> null
    }

/** How long ago a payment was seen, as the payment card writes it. */
@Immutable
sealed interface SeenAt {
    /** Less than a minute ago: "now". */
    data object Now : SeenAt

    /**
     * Less than an hour ago: "5 min ago".
     *
     * @param minutes whole minutes, 1 to 59.
     */
    data class MinutesAgo(val minutes: Int) : SeenAt

    /**
     * Earlier today: "3 h ago".
     *
     * @param hours whole hours, 1 or more.
     */
    data class HoursAgo(val hours: Int) : SeenAt

    /**
     * Before today: "14 Nov".
     *
     * @param date the day it was seen.
     */
    data class OnDate(val date: LocalDate) : SeenAt
}

/** Everything the person can tap on Home. */
sealed interface HomeEvent {
    /** The Me or Family toggle was switched to [view]. */
    data class ViewChanged(val view: HomeView) : HomeEvent

    /** The spent card was tapped: open Month view, or Month view (Family) on the Family side with a family. */
    data object SpentClicked : HomeEvent

    /** "Add" on the detected payment [paymentId]: count it as the person's own expense. */
    data class AddDetectedPayment(val paymentId: Long) : HomeEvent

    /** "Split" on the detected payment [paymentId]: share it with others. */
    data class SplitDetectedPayment(val paymentId: Long) : HomeEvent

    /**
     * "Lent to a friend" on the detected payment [paymentId]: open Lent to a friend (design/spec/screens/02-everyday
     * 254).
     */
    data class LendDetectedPayment(val paymentId: Long) : HomeEvent

    /**
     * 1.0.0 part E2 (S12, E 112): "Lent or paid back" on the detected payment [paymentId], one that can be paying back
     * money borrowed: open Lent or paid back (E 115, E 116).
     */
    data class PayBackDetectedPayment(val paymentId: Long) : HomeEvent

    /** "Ignore" on the detected payment [paymentId]: do not count it. "Payment ignored" with Undo takes the card's place. */
    data class IgnoreDetectedPayment(val paymentId: Long) : HomeEvent

    /** "Undo" on "Payment ignored": the payment [paymentId] waits on Home again. */
    data class UndoIgnore(val paymentId: Long) : HomeEvent

    /** "Review all N" on the payment card: open Review payments with every waiting payment. */
    data object ReviewAll : HomeEvent

    /**
     * 1.0.0 part I (I 261): "Income" on the question about money in [expenseId]: open the Count as income sheet over Home.
     * Cancel there keeps the question.
     */
    data class CountIncome(val expenseId: Long) : HomeEvent

    /**
     * 1.0.0 part I (I 261): "Not income" on the question about money in [expenseId]: its payer is not asked about and not
     * counted by itself again. "Kept as money in" with Undo takes the card's place (I 263).
     */
    data class NotIncome(val expenseId: Long) : HomeEvent

    /** 1.0.0 part I: "Undo" on [HomeUiState.incomeBar]: the answer about money in [expenseId] is taken back and Home asks again. */
    data class UndoIncome(val expenseId: Long) : HomeEvent

    /**
     * "Add one by hand" on Start fresh and on a new currency's card: add an expense by hand, with Family chosen when
     * [HomeUiState.addsToFamily].
     */
    data object AddExpense : HomeEvent

    /** The expense row [id] was tapped, or the Tag and title of the question about it (1.0.0 part I): open its details. */
    data class ExpenseTapped(val id: ActivityItemId) : HomeEvent

    /** "Turn on" on the tip: start automatic tracking, which asks for SMS access. */
    data object TurnOnTracking : HomeEvent

    /** "Not now" on the tip: hide the tip. */
    data object DismissTrackingTip : HomeEvent

    /** "Owed to you" or "You owe": open the Groups tab. */
    data object SplitTotalsClicked : HomeEvent

    /** "Set up Family" on the Family card: open Set up Family (Sign in first when signed out). */
    data object SetUpFamily : HomeEvent

    /** "Send link again" or "Invite partner" on the Family card: open Family settings, which shares the link at once. */
    data object SendFamilyLink : HomeEvent

    /** One of the person's own family rows: open Expense detail of [expenseId]. The partner's rows are not tappable. */
    data class FamilyRowTapped(val expenseId: Long) : HomeEvent

    /** A CARD BILLS row: open the Card bill view of [billId]. */
    data class OpenCardBill(val billId: Long) : HomeEvent

    /**
     * "Undo" on "Bill marked as paid": the payments [paymentIds] did not pay that bill (D29); it is open again unless
     * something else paid it.
     */
    data class UndoBillPaid(val paymentIds: List<Long>) : HomeEvent

    /**
     * A row of the LENT AND BORROWED card: open Lent and borrowed on [side] (1.0.0 part E3, spec-E.md b12, E 146): the
     * first row on Lent, the second on Borrowed (design/spec/screens/02-everyday 248; 03-getting-paid-back 33; E 128,
     * E 129).
     */
    data class OpenLent(val side: LoanDirection) : HomeEvent

    /** "See" on "Updated to 0.3.3": open the sheet "What's new in 0.3.3" (v0.3.3 82). */
    data object SeeWhatsNew : HomeEvent

    /** "Got it", Back, a tap on the scrim or a swipe down on What's new: the sheet and the bar go for this version. */
    data object CloseWhatsNew : HomeEvent

    /** The note's banner "Fewer SMS for small payments": open the note as a sheet (design/spec/v1.0.0 D 78). */
    data object OpenNote : HomeEvent

    /**
     * Back, a tap above the sheet or a swipe down on the note, or Done on its tile steps (B 37): the sheet closes and the
     * banner stays.
     */
    data object CloseNote : HomeEvent

    /** "Got it" on the note: the sheet and the banner go, for good (spec b9). */
    data object NoteGotIt : HomeEvent

    /**
     * "Add an expense in two taps" on the note: offer the Quick add tile (spec b7). On Android 13 and later the caller
     * asks Android with its own dialog ([HomeViewModel.startTileRequest]); on Android 12 and older the steps to add it
     * by hand open over Home (B 37).
     */
    data object NoteAddTile : HomeEvent

    /** The note's second row: open payment notifications (A 02, or A 05 while they are on). The sheet closes. */
    data object TryPaymentNotifications : HomeEvent
}
