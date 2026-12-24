package com.expenses.app.ui.nav

import com.expenses.app.lend.LoanDirection
import com.expenses.app.ui.components.MainTab
import java.time.YearMonth
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

// Type-safe navigation routes. Each is registered by exactly one feature file (see docs/architecture.md).

/** The onboarding graph. Its start is [Welcome]. Removed from the back stack when onboarding finishes. */
@Serializable
data object OnboardingGraph

/** Welcome (design 01-onboarding/00-welcome). */
@Serializable
data object Welcome

/**
 * Sign in (design 01-onboarding/01-sign-in and 02-sign-in-could-not-sign-in). Asked only when splitting first needs
 * it (Groups, Split on a payment, You), or from Welcome's "I already have an account". Owned by the sign-in feature.
 *
 * @param fromWelcome true from Welcome: once signed in, onboarding goes on at Privacy promise. Otherwise Sign in
 * returns to the screen that opened it and sets [SIGNED_IN_KEY] in that screen's saved state.
 * @param forJoin true when a friend's link opened the app signed out: the screen reads "Join a group" (design
 * 02-everyday/49-join-group-sign-in-first), and Join group opens again after sign-in.
 * @param forFamily true from Set up Family or Family settings (the You row, Home's Set up card): the screen reads
 * "Share a family month" (design 06-family/08-sign-in-family). A family invite link opened signed out keeps [forJoin]:
 * its kind is not known before sign-in (docs/family.md 1.1).
 */
@Serializable
data class SignIn(val fromWelcome: Boolean = false, val forJoin: Boolean = false, val forFamily: Boolean = false)

/**
 * Your name (after sign-in) (design 01-onboarding/03-your-name-after-sign-in), after the first sign-in of a new
 * account.
 *
 * @param fromWelcome as in [SignIn].
 */
@Serializable
data class SignInName(val fromWelcome: Boolean = false)

/** The saved state key under which Sign in tells the screen that opened it that the person is now signed in. */
const val SIGNED_IN_KEY: String = "signed_in"

/** Your name (design 01-onboarding/04-your-name). */
@Serializable
data object YourName

/** Privacy promise (design 01-onboarding/05-privacy-promise), shown before the system SMS prompt. */
@Serializable
data object PrivacyPromise

/** The step that asks for SMS access with the real system dialog. */
@Serializable
data object SmsPermission

/**
 * One more step for SMS (design/spec/v1.0.0 C 50 to C 52): Android 15 or later refused SMS access by itself because
 * the app was installed from a downloaded file, and the person must allow restricted settings in App info once.
 */
@Serializable
data object SmsRestricted

/** Allow notifications (design 01-onboarding/07-allow-notifications); skipped below Android 13. */
@Serializable
data object NotificationPermission

/** How far back (design 01-onboarding/08-how-far-back). */
@Serializable
data object HowFarBack

/** Scanning SMS (design 01-onboarding/09-scanning-sms). */
@Serializable
data object Scanning

/** Nothing found (design 01-onboarding/10-nothing-found). */
@Serializable
data object NothingFound

/** Confirm accounts (design 01-onboarding/11-confirm-accounts). */
@Serializable
data object ConfirmAccounts

/** The graph of the five main tabs. Its start is [Home]. */
@Serializable
data object MainGraph

/** The Home tab (design 02-everyday/00-home and its states). */
@Serializable
data object Home

/** The Groups tab (design 02-everyday/20-groups). */
@Serializable
data object Groups

/**
 * The Add tab (design/spec/v1.0.0 J 300 to J 302): the form that adds an expense or income by hand, above the bar. It
 * carries no values: an entry that comes back keeps the values it was first made with, and what a way in asks for is
 * new on every open. [AddExpense] is the same form as a page of its own.
 */
@Serializable
data object AddTab

/** The Activity tab (design 02-everyday/16-activity). */
@Serializable
data object Activity

/** The You tab (design 04-you/00-you). */
@Serializable
data object You

/**
 * Add to expenses for a detected payment (design 02-everyday/05-add-to-expenses). Also opened from the payment
 * detected notification.
 *
 * @param expenseId id of the DETECTED expense.
 * @param split true when the person tapped Split: the note that splitting comes with sign-in shows at once.
 */
@Serializable
data class AddToExpenses(val expenseId: Long, val split: Boolean = false)

/**
 * Choose category (design 02-everyday/06-choose-category).
 *
 * @param expenseId id of the expense whose category is chosen.
 * @param draft the category picked so far in an unsaved edit (a [com.expenses.app.data.category.Category] name), or
 * null. With a draft the choice is not stored: it goes back to the screen below under [CHOSEN_CATEGORY_KEY], so
 * Cancel there can still undo it.
 */
@Serializable
data class ChooseCategory(val expenseId: Long, val draft: String? = null)

/** The saved state key under which Choose category hands a draft choice back to the screen below it. */
const val CHOSEN_CATEGORY_KEY: String = "chosen_category"

/**
 * The saved state key under which Choose category tells Expense detail, below it, that it stored a new category: the
 * value is the category it replaced ([com.expenses.app.data.category.CategoryChoice.encode]). Expense detail then asks
 * "Change the others too?" (v0.3.3 76).
 */
const val CATEGORY_CHANGED_KEY: String = "category_changed"

/** Categories (v0.3.3 27): the person's own categories and the built-in ones, from You. */
@Serializable
data object Categories

/**
 * New category (v0.3.3 22).
 *
 * @param pick true when Choose category opened it: once saved, the new category's id goes back to Choose category
 * under [NEW_CATEGORY_KEY], which picks it for the payment ("Back where they were, with the new category picked").
 */
@Serializable
data class NewCategory(val pick: Boolean = false)

/**
 * Edit category (v0.3.3 29).
 *
 * @param categoryId the person's own category edited.
 */
@Serializable
data class EditCategory(val categoryId: Long)

/** The saved state key under which New category hands the id of the category it saved back to Choose category. */
const val NEW_CATEGORY_KEY: String = "new_category"

/**
 * Expense added (design 02-everyday/07-expense-added).
 *
 * @param expenseId id of the expense just added.
 * @param photoNotKept 1.0.0 part F4 (S15, spec-F.md b9): Keep this photo was on but the photo could not be kept, so the
 * expense was added without it; the page says so in a Caption.
 * @param phoneFull with [photoNotKept]: the reason was a full phone ("The photo could not be kept: this phone is full.").
 * @param returnTo 1.0.0 part J (S26, spec-J.md R34, R38): where Done, Back and Undo of a typed row lead, as text: empty for
 * Home (as after Add to expenses), the name of the main tab the Add tab was opened from, or [RETURN_UNDER] for the page
 * under it (Your month's "+ Add income"). Never the [MainTab] itself (`RouteArgumentsTest`).
 */
@Serializable
data class ExpenseAdded(
    val expenseId: Long,
    val photoNotKept: Boolean = false,
    val phoneFull: Boolean = false,
    val returnTo: String = "",
)

/** [ExpenseAdded.returnTo]: Done goes to the page under Expense added. */
const val RETURN_UNDER: String = "under"

/**
 * Expense detail (design 02-everyday/08-expense-detail).
 *
 * @param expenseId id of the expense shown.
 */
@Serializable
data class ExpenseDetail(val expenseId: Long)

/**
 * Add expense by hand (design 02-everyday/15-add-expense): amount, what for, who paid, paid with, and "Split this", as a
 * page of its own: a group's own Add and Your month's "+ Add income". Every other way in opens the Add tab, [AddTab]
 * (1.0.0 part J, S26).
 *
 * @param groupId the group to split it with, when opened from a Group page's "Add" ("Split this" starts on, with that
 * group); null from Your month.
 * @param income 1.0.0 part I (build/keep/v1.0.0/spec-I.md b5, I 267): the form's switch opens on Income ("+ Add income"
 * on Month view); false from a group. A Boolean, never an enum
 * (`RouteArgumentsTest`).
 * @param day 1.0.0 part I: the day the form starts on, as an epoch day (the last day of a past month that Month view
 * shows), or null for today.
 */
@Serializable
data class AddExpense(val groupId: String? = null, val income: Boolean = false, val day: Long? = null)

/**
 * Review payments (design 02-everyday/34 to 38): the payments waiting for a decision as a stack of cards, swiped
 * right to add and left to ignore, with Add all. Opened from "Review all" on Home's payment card.
 */
@Serializable
data object ReviewPayments

/** Needs review (design 02-everyday/19-needs-review). */
@Serializable
data object NeedsReview

/**
 * Month view (design 02-everyday/18-month-view).
 *
 * @param yearMonth the month as ISO text, for example "2026-11"; read it with [month].
 */
@Serializable
data class MonthView(val yearMonth: String) {
    /** The month shown. */
    val month: YearMonth get() = YearMonth.parse(yearMonth)

    /** Making the route from a month. */
    companion object {
        /** The route for [month]. */
        fun of(month: YearMonth): MonthView = MonthView(month.toString())
    }
}

/** Accounts and cards (design 04-you/01-accounts-and-cards). */
@Serializable
data object AccountsAndCards

/** What we've read (design 04-you/04-what-we-ve-read). */
@Serializable
data object WhatWeHaveRead

/**
 * App update (v0.3.3 group 09, 60 to 68): the newest version, what is new, "Download and install", and "Check for
 * updates". From the You banner, the App version row and the update notifications. Owned by the update area
 * (`ui/screens/update/UpdateNav.kt`).
 *
 * @param install true from "ready to install": Android's install dialog opens as the screen does.
 */
@Serializable
data class AppUpdate(val install: Boolean = false)

/** Tracking start date (design 04-you/05-tracking-start-date). */
@Serializable
data object TrackingStartDate

/**
 * Privacy promise (design 01-onboarding/05-privacy-promise) shown again outside onboarding, right before Android's
 * SMS dialog, when the person turns SMS tracking on from the Home tip or the switch on You.
 */
@Serializable
data object TurnOnSmsTracking

/**
 * One more step for SMS (design/spec/v1.0.0 C 53) after [TurnOnSmsTracking], when Android refused SMS access by itself
 * because the app was installed from a downloaded file. Tracking turns on once access is allowed.
 */
@Serializable
data object TurnOnSmsRestricted

// ---- Groups and splitting (docs/groups-build-plan.md). Ids are the server's lowercase UUID strings. ----

/**
 * A group's page (design 02-everyday/24-group-page; 23-could-not-load, 40-group-page-someone-joined, 41-join-undone,
 * 42-you-owe, 43-change-not-saved). Also a direct split with one friend. Owned by the group-page area.
 *
 * @param groupId the group.
 */
@Serializable
data class GroupPage(val groupId: String)

/**
 * Group settings (design 02-everyday/25-group-settings, 45-not-owner, 46-friend-s-link). Owned by the group-page area.
 *
 * @param groupId the group.
 */
@Serializable
data class GroupSettings(val groupId: String)

/**
 * New group (design 02-everyday/26-new-group). Owned by the groups-tab area. When made, the new group's id is set
 * under [CREATED_GROUP_KEY] in the previous screen's saved state (Split it, Choose people "Make a group") and New
 * group leaves; opened from the Groups tab, it opens the new group's page instead.
 *
 * @param people the people to fill in, as [com.expenses.app.groups.data.Person.key]s joined with commas (Choose
 * people "Make a group", 02-everyday/48); empty for none. Read with [peopleKeys].
 * @param friends friends to fill in who are in no group yet (added on Choose people with "Add someone", so New group
 * cannot find them by key), as a JSON list of [AddedFriend]; empty for none. Read with [newFriends].
 */
@Serializable
data class NewGroup(val people: String = "", val friends: String = "") {
    /** The keys of the people to fill in. */
    val peopleKeys: List<String> get() = people.split(',').filter { it.isNotBlank() }

    /** The friends in no group yet to fill in, switched on as if they came back from Add friend. */
    val newFriends: List<AddedFriend>
        get() = if (friends.isBlank()) emptyList() else runCatching { RouteJson.decodeFromString(FRIENDS, friends) }.getOrDefault(emptyList())

    /** Making the route from a list of people. */
    companion object {
        private val FRIENDS = ListSerializer(AddedFriend.serializer())
        private val RouteJson = Json { ignoreUnknownKeys = true }

        /** New group with [keys] and the friends in no group yet [friends] filled in. */
        fun with(keys: List<String>, friends: List<AddedFriend> = emptyList()): NewGroup =
            NewGroup(keys.joinToString(","), if (friends.isEmpty()) "" else RouteJson.encodeToString(FRIENDS, friends))
    }
}

/** The saved state key under which New group hands the id of the group it made back to the screen below it. */
const val CREATED_GROUP_KEY: String = "created_group"

/**
 * Add friend (design 02-everyday/27-add-friend): a name and an optional phone number, or one picked from contacts.
 * Owned by the groups-tab area.
 *
 * @param groupId the group to add the friend to at once (Group settings "Add someone"); null from New group, where
 * the friend is handed back under [ADDED_FRIEND_KEY] (an [AddedFriend] as JSON) and added when the group is made.
 */
@Serializable
data class AddFriend(val groupId: String? = null)

/** The saved state key under which Add friend hands the new friend back to New group. */
const val ADDED_FRIEND_KEY: String = "added_friend"

/**
 * The friend Add friend hands back to New group under [ADDED_FRIEND_KEY], encoded as JSON.
 *
 * @param name the name typed or picked.
 * @param phone the phone number as typed or picked, or null.
 */
@Serializable
data class AddedFriend(val name: String, val phone: String? = null)

/**
 * Join group from a friend's link (design 02-everyday/32-join-group; 50-join-group-link-no-longer-works). Signed out,
 * Sign in opens first ([SignIn] with `forJoin`, 02-everyday/49). Opened by the App Link `https://<LINK_HOST>/pay/<token>`.
 * Owned by the you-and-join area.
 *
 * @param token the link's 24 character token. Never logged.
 */
@Serializable
data class JoinGroup(val token: String)

/**
 * Split it for a payment of the person's own (design 02-everyday/09-split-details, 10, 11): from Split on Home, the
 * notification, Review payments, Add to expenses "Split it instead" and Expense detail "Split this expense". Signed
 * out, Sign in opens first and Not now leaves the payment waiting (see `SignInGate`). Owned by the split-flow area.
 *
 * @param expenseId the personal payment (a DETECTED debit, or an ADDED one not yet split).
 */
@Serializable
data class SplitPayment(val expenseId: Long)

/**
 * Split it for an expense typed in on Add expense with "Split this" on (design 02-everyday/15-add-expense, "Next:
 * choose split"); it may be paid by someone else. Owned by the split-flow area.
 *
 * @param draft the typed expense, in a JSON form the split-flow area defines (amount, what for, category, date,
 * who paid, paid with).
 */
@Serializable
data class SplitTyped(val draft: String)

/**
 * Choose people (design 02-everyday/12-choose-people, 48-choose-people-several-friends): one group or one friend for
 * a split. The choice goes back under [CHOSEN_SPLIT_GROUP_KEY] (a group id; a friend's direct split is found or made
 * first). Owned by the split-flow area.
 *
 * @param selectedGroupId the group chosen so far, or null.
 */
@Serializable
data class ChoosePeople(val selectedGroupId: String? = null)

/** The saved state key under which Choose people hands the chosen group id back to Split it. */
const val CHOSEN_SPLIT_GROUP_KEY: String = "chosen_split_group"

/**
 * Split. Sorted. (design 02-everyday/13-split-added), with Undo. Owned by the split-flow area.
 *
 * @param groupExpenseId the group expense just made.
 * @param priorStatus the name of the `ExpenseStatus` the payment had before it was split, or null for a typed expense.
 * Kept in the route so Undo still puts the payment back after Android stopped the app in the background.
 */
@Serializable
data class SplitAdded(val groupExpenseId: String, val priorStatus: String? = null)

/**
 * Same split? (design 02-everyday/14-recurring-split-offer): a payment to a merchant split the same way before.
 * Owned by the split-flow area.
 *
 * @param expenseId the new payment.
 */
@Serializable
data class RecurringSplitOffer(val expenseId: Long)

/**
 * Settle up with one person in one group (design 03-getting-paid-back/00-settle-up, 07-settle-up-no-upi-id): what the
 * person owes them, Pay by UPI or Paid another way. Owned by the settle-up area.
 *
 * @param groupId the group.
 * @param memberId the other person.
 */
@Serializable
data class SettleUp(val groupId: String, val memberId: String)

/**
 * Mark as paid (design 03-getting-paid-back/01-mark-as-paid): the other person paid the person in cash or another way.
 * Owned by the settle-up area.
 *
 * @param groupId the group.
 * @param memberId who paid.
 */
@Serializable
data class MarkAsPaid(val groupId: String, val memberId: String)

/**
 * Money received (design 03-getting-paid-back/02-payment-match): "Was this Rahul paying you back?". Opened from the
 * notification of an unclear match. Owned by the settle-up area.
 *
 * @param creditExpenseId the money-in row read from SMS.
 */
@Serializable
data class PaymentMatch(val creditExpenseId: Long)

/**
 * All square (design 03-getting-paid-back/03-balance-cleared): a balance closed by itself from an SMS. Owned by the
 * settle-up area.
 *
 * @param groupId the group.
 * @param memberId the friend who paid.
 * @param amountMinor what arrived, in paise.
 * @param app 1.0.0 W4 review (part A, questions.md BW4-3): the package of the listed app whose notification the money
 * was read from, for "We matched the Google Pay notification…"; null for an SMS.
 */
@Serializable
data class BalanceCleared(val groupId: String, val memberId: String, val amountMinor: Long, val app: String? = null)

/**
 * Remind on WhatsApp (design 03-getting-paid-back/05-remind-on-whatsapp): the message and the friend's pay link, sent
 * from the person's own WhatsApp. Owned by the settle-up area.
 *
 * @param groupId the group.
 * @param memberId the friend who owes.
 */
@Serializable
data class RemindOnWhatsApp(val groupId: String, val memberId: String)

/**
 * Card bill (design 03-getting-paid-back/04, 20 to 26; docs/card-bills.md 2.3): a credit card bill, what friends owe
 * of it and Remind everyone. From Home's CARD BILLS rows and the card bill reminder. Owned by the card bill area
 * (`ui/screens/cardbill/CardBillNav.kt`).
 *
 * @param billId the bill.
 * @param remind true from the reminder's "Remind friends": Remind everyone runs once as the view opens.
 */
@Serializable
data class CardBillView(val billId: Long, val remind: Boolean = false)

/**
 * Import from Splitwise (design 02-everyday/28 to 30, 133 to 140; docs/splitwise-import.md 5.6): pick a group's export
 * file, say which column is you, and bring the group across. From New group opened on the Groups tab, and You > More.
 * Signed in only (`SignInGate`). Owned by the splitwise area (`ui/screens/splitwise/SplitwiseNav.kt`).
 */
@Serializable
data object ImportSplitwise

/**
 * Group imported (design 02-everyday/31, 141), right after an import finished: one message with every friend's link.
 * Owned by the splitwise area.
 *
 * @param groupId the imported group.
 */
@Serializable
data class GroupImported(val groupId: String)

/**
 * Account (design 04-you/02-account; 03-delete-account-confirm, 07-account-upi-id-not-valid,
 * 08-sign-out-changes-not-sent): name, phone, UPI ID, Sign out, Delete account. Owned by the you-and-join area.
 */
@Serializable
data object YouAccount

// ---- Family (docs/family.md 8.3). Owned by the family area (`ui/screens/family/FamilyNav.kt`). ----

/**
 * Set up Family (design 06-family/00, 09 to 12): the family's name, what is shared, and "Invite partner", which sets
 * the family up, makes the partner's link and opens the share sheet. From Home's Set up Family card and the You row.
 * Signed in only (`SignInGate` with `SignIn(forFamily = true)`).
 */
@Serializable
data object SetUpFamily

/**
 * Family settings (design 06-family/17 to 24): the family's name, the two people, the invite sheet, and Leave Family.
 * From the You row and Home's family card. Signed in only (`SignInGate` with `SignIn(forFamily = true)`).
 *
 * @param sendLink true from Home's "Send link again" and "Invite partner": the link is made and the share sheet
 * opens as soon as the screen does ("Invite partner" when there is no invite out).
 */
@Serializable
data class FamilySettings(val sendLink: Boolean = false)

/**
 * Month view (Family) (design 06-family/27): every family expense of a month by day, by person and by category. From
 * the Balance Card on Home's Family side with a family.
 *
 * @param yearMonth the month as ISO text, for example "2026-11"; read it with [month].
 */
@Serializable
data class FamilyMonthView(val yearMonth: String) {
    /** The month shown. */
    val month: YearMonth get() = YearMonth.parse(yearMonth)

    /** Making the route from a month. */
    companion object {
        /** The route for [month]. */
        fun of(month: YearMonth): FamilyMonthView = FamilyMonthView(month.toString())
    }
}

/**
 * Statistics (v0.3.3 group 08): spending by category, people and time for a range of days. From the "Statistics" action
 * of Month view (Me) and Month view (Family) (Family), and the "Statistics" row of a Group page (that group). It opens
 * on that scope and on the month it came from; the range is not remembered.
 *
 * @param scope whose expenses: "me", "family" or "group" (`StatsScope.of` reads it).
 * @param groupId the group, for "group".
 * @param yearMonth the month it came from as ISO text ("2026-11"), or null for this month; read it with [month].
 */
@Serializable
data class Statistics(val scope: String = "me", val groupId: String? = null, val yearMonth: String? = null) {
    /** The month it came from, or null. */
    val month: YearMonth? get() = yearMonth?.let(YearMonth::parse)

    /** Making the route. */
    companion object {
        /** Statistics for the person, on [month]. */
        fun me(month: YearMonth): Statistics = Statistics(scope = "me", yearMonth = month.toString())

        /** Statistics for the family, on [month]. */
        fun family(month: YearMonth): Statistics = Statistics(scope = "family", yearMonth = month.toString())

        /** Statistics for group [groupId], on this month. */
        fun group(groupId: String): Statistics = Statistics(scope = "group", groupId = groupId)
    }
}

/**
 * One category's expenses in Statistics (v0.3.3 41), from its row there.
 *
 * @param scope whose expenses, as [Statistics.scope].
 * @param groupId the group, for "group".
 * @param from the first day as ISO text.
 * @param to the last day as ISO text.
 * @param category the built-in category's name (Other for one of the person's own).
 * @param customId the person's own category's id, or null.
 */
@Serializable
data class StatisticsCategory(
    val scope: String,
    val groupId: String?,
    val from: String,
    val to: String,
    val category: String,
    val customId: Long? = null,
)

/**
 * Lent to a friend (design/spec/screens/02-everyday 254, 256 to 260): who a payment was lent to, and a note. A modal,
 * opened from Home's payment card, Review payments, Add to expenses and Expense detail. Owned by the lend feature.
 *
 * @param expenseId the payment to mark as lent.
 * @param personId 1.0.0 part E (W4 review, questions.md BW4-6): the friend chosen to start with, as "Lent to Sneha" on
 * Lent or paid back named them (E 115, [com.expenses.app.lend.LendPerson.id]); null for the friend the payment names
 * (0.4.0).
 */
@Serializable
data class LendPayment(val expenseId: Long, val personId: Long? = null)

/**
 * Lent (result) (design/spec/screens/02-everyday 261): "Lent to Priya" with Done and Undo, after "Mark as lent".
 *
 * @param loanId the loan just made.
 */
@Serializable
data class LoanAdded(val loanId: Long)

/**
 * The Lent section (design/spec/screens/03-getting-paid-back 33, 35 to 37, 39, 40): everyone lent to and what is still
 * to come back. A push screen, entered from Home's LENT card (C 50), You > More's "Lent to friends" (C 53) and the "See
 * everything you lent" row of [LoanAdded] and [LoanRepaid]. Owned by the lend feature.
 *
 * 1.0.0 part E3 (S13a; build/keep/v1.0.0/spec-E.md E 128 to E 132): "Lent and borrowed", with a Lent | Borrowed toggle
 * that switches the side in place; the route keeps the side it opened on, so Back returns to it.
 *
 * The side is a [LoanDirection]'s name, never the enum itself: Navigation finds an enum argument's class by its name,
 * which R8 renames in a release build, so the app would stop on start (W6 review, questions.md BW6-2;
 * `RouteArgumentsTest`).
 *
 * @param sideName the side to open on, a [LoanDirection]'s name: Lent, or Borrowed (the Borrowed results and, from
 * S13b, Home's second row); read it with [side].
 */
@Serializable
data class Lent(val sideName: String = LoanDirection.LENT.name) {
    /** The route for [side]. */
    constructor(side: LoanDirection) : this(side.name)

    /** The side to open on; Lent for a name it does not know. */
    val side: LoanDirection get() = loanDirectionOf(sideName)
}

/**
 * A loan's page (design/spec/screens/03-getting-paid-back 47, 48, 50 to 52): who, how much, what is back and the
 * payment it came from. A push screen, opened from a person's page, the "Lent to Priya" row of a lent payment's Expense
 * detail (A 14) and the "Rahul paid you back" row of money in that repaid one loan (B 42). Owned by the lend feature.
 *
 * @param loanId the loan.
 */
@Serializable
data class LoanPage(val loanId: Long)

/**
 * Money received, for a loan (design/spec/screens/03-getting-paid-back 77, 81 to 84, 87, 89, 90): "Was this Rahul
 * paying you back?", "What was this ₹1,200 from Rahul?" (a loan or a group balance), "Who paid you back?" and Nothing
 * to mark. A push screen, opened from the "Money you lent" notification and from "Mark as repaid" on the money in's
 * Expense detail (B 41). Owned by the lend feature.
 *
 * @param creditExpenseId the money in.
 */
@Serializable
data class RepaidMatch(val creditExpenseId: Long)

/**
 * Paid back (result) (design/spec/screens/03-getting-paid-back 91, 92, 94, 95): what the money in repaid, with Done and
 * Undo.
 *
 * @param creditExpenseId the money in just marked as a repayment.
 */
@Serializable
data class LoanRepaid(val creditExpenseId: Long)

/**
 * A person's page in Lent (design/spec/screens/03-getting-paid-back 42, 45): what they still owe and their loans. A
 * push screen, opened from Lent's rows and from the "Rahul paid you back" row of money in that repaid several loans (B
 * 46). Owned by the lend feature.
 *
 * 1.0.0 part E3 (S13a; spec-E.md E 133 to E 135): both directions; [side] is the side of the section it was opened
 * from, which its "Add" passes on to [AddLoan] (b10).
 *
 * @param personId the person ([com.expenses.app.lend.LendPerson.id]).
 * @param sideName the side of the section the page was opened from, a [LoanDirection]'s name (as [Lent.sideName]);
 * Lent from anywhere else. Read it with [side].
 */
@Serializable
data class LentPerson(val personId: Long, val sideName: String = LoanDirection.LENT.name) {
    /** The route for [personId] opened from [side]. */
    constructor(personId: Long, side: LoanDirection) : this(personId, side.name)

    /** The side of the section the page was opened from. */
    val side: LoanDirection get() = loanDirectionOf(sideName)
}

/**
 * Add a loan (design/spec/screens/03-getting-paid-back 65, 66, 68): money lent by hand, with no payment behind it. A
 * modal, opened from "Add" on Lent and on a person's page and from "Add a loan" on Lent's empty card; "Add loan"
 * replaces it with the new loan's page. Owned by the lend feature.
 *
 * 1.0.0 part E3 (S13a; spec-E.md b10, E 142, E 143): a Lent | Borrowed toggle, set from [side]; "Came into your bank?"
 * replaces it with [BorrowPayment] for the money in picked.
 *
 * @param personId the person chosen to start with ("Add" on their page), or null for nobody.
 * @param sideName the side chosen to start with, a [LoanDirection]'s name (as [Lent.sideName]): Borrowed from the
 * Borrowed side or a person page opened from it. Read it with [side].
 */
@Serializable
data class AddLoan(val personId: Long? = null, val sideName: String = LoanDirection.LENT.name) {
    /** The route for [personId] (or nobody) on [side]. */
    constructor(personId: Long? = null, side: LoanDirection) : this(personId, side.name)

    /** The side chosen to start with. */
    val side: LoanDirection get() = loanDirectionOf(sideName)
}

/** The [LoanDirection] named [name] in a route, or Lent for a name it does not know (W6 review, BW6-2). */
private fun loanDirectionOf(name: String): LoanDirection = LoanDirection.entries.firstOrNull { it.name == name } ?: LoanDirection.LENT

/**
 * Edit loan (design/spec/screens/03-getting-paid-back 71, 74, 76): who, the note and, for a loan added by hand, the
 * amount and the day; "Delete loan". A modal, opened from "Edit" on a loan's page. Owned by the lend feature.
 *
 * @param loanId the loan.
 */
@Serializable
data class EditLoan(val loanId: Long)

// ---- 1.0.0 part E1 (S11): money in marked as borrowed. ----

/**
 * Borrowed from a friend (build/keep/v1.0.0/spec-E.md E 102 to E 107): who lent the money in, and a note. A modal, opened
 * from "Borrowed from a friend" on the money in's Expense detail (E 100, E 101), and in Money received's place by "Rahul
 * lent me this" (E 111). "Mark as borrowed" replaces it with [LoanAdded] (E 108). Owned by the lend feature.
 *
 * @param creditExpenseId the money in.
 * @param personId the friend chosen to start with ("Rahul lent me this"), or null for the rules of spec-E.md b5.
 */
@Serializable
data class BorrowPayment(val creditExpenseId: Long, val personId: Long? = null)

// ---- 1.0.0 part A (S6): Payment notifications (build/keep/v1.0.0/spec.md b6; design/spec/v1.0.0 A 02 to A 10) ----

/**
 * Payment notifications' intro (A 02, A 09): what the feature reads and keeps, then Android's Notification access. A
 * push screen, opened from You's Tracking row without access and from Home's note; back with access the settings
 * screen replaces it. Owned by the paynotif screens.
 */
@Serializable
data object PayNotifIntro

/**
 * Payment notifications' settings (A 05 to A 08, A 10): the main switch, the listed apps on this phone and what was
 * found. A push screen, opened from You's Tracking row with access, or in place of the intro once access is given.
 * Owned by the paynotif screens.
 */
@Serializable
data object PayNotif

// ---- 1.0.0 part E2 (W4 lane 2): a payment paying back money borrowed. ----

/**
 * Lent or paid back (build/keep/v1.0.0/spec-E.md E 115 to E 118, E 107): whether a payment was lent to a friend or pays
 * back money borrowed; steps Choose (E 115, E 116), Who (E 117) and Extra (E 118) inside one screen. A modal, opened by
 * "Lent or paid back" on Home's payment card, Review payments' Lent, Add to expenses and Expense detail (wired in W5).
 * Continue with "Lent to …" replaces it with [LendPayment]; marking replaces it with [PaidBack]. Owned by the lend
 * feature.
 *
 * @param debitExpenseId the payment.
 */
@Serializable
data class PayBack(val debitExpenseId: Long)

/**
 * Paid back (result) of a payment (spec-E.md E 119, E 120): "You paid Sneha back" or "₹2,000 given back to Sneha", with
 * Done and Undo, after [PayBack] marked it.
 *
 * @param debitExpenseId the payment that pays back.
 */
@Serializable
data class PaidBack(val debitExpenseId: Long)

// ---- 1.0.0 part G1 prepared (W4 lane 2): the currency screens (build/keep/v1.0.0/spec-G.md b3, b4) ----

/**
 * Add a currency (G 188 to G 192): every current currency but rupees, SUGGESTED first, with search; a tap asks "Keep US
 * dollars apart?", and "Add US dollars" adds it, opens it and goes to Home. A push screen. Nothing opens it yet: S16
 * (W8) opens it from the Currency sheet on You. Owned by the currency screens.
 */
@Serializable
data object AddCurrency

// ---- 1.0.0 part F prepared (W5 lane 2): the photo kept with an expense (build/keep/v1.0.0/spec-F.md b10, (c)) ----

/**
 * The photo kept with an expense (F 177): the whole photo with zoom, and "Remove photo", which asks first (F 178). A push
 * screen, opened from Expense detail's Photo section (F 176; S15). Owned by the payment screens.
 *
 * @param expenseId the expense whose photo is shown.
 */
@Serializable
data class ExpensePhoto(val expenseId: Long)

// ---- 1.0.0 part I (S21): income (build/keep/v1.0.0/spec-I.md b4, I 284 to I 287, I 295) ----

/**
 * The Count as income sheet for money in (I 284): the five income categories, "Every time from <payer>" and "Count as
 * income". A bottom sheet drawn over the screen that opened it (money in's page, Home's question), which stays under
 * it. Counting hands the page what it changed under [INCOME_COUNTED_KEY], for the bar's Undo. Owned by the income
 * screens.
 *
 * @param expenseId the money in to count.
 */
@Serializable
data class CountAsIncome(val expenseId: Long)

/**
 * Saved-state key under which [CountAsIncome] hands the screen below what counting changed: an
 * [IncomeBefore][com.expenses.app.data.income.IncomeBefore] encoded as text (`IncomeBefore.encode`), which the bar's
 * Undo gives back to `ExpenseRepository.undoIncome`. The reader clears it once read.
 */
const val INCOME_COUNTED_KEY: String = "income_counted"

/** The route of each main tab. */
val MainTab.route: Any
    get() = when (this) {
        MainTab.Home -> Home
        MainTab.Groups -> Groups
        MainTab.Add -> AddTab
        MainTab.Activity -> Activity
        MainTab.You -> You
    }
