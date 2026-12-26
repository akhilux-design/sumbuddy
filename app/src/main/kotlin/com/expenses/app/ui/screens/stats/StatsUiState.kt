package com.expenses.app.ui.screens.stats

import androidx.compose.runtime.Immutable
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CustomCategory
import com.expenses.app.data.model.Expense
import com.expenses.app.ui.components.AvatarColor
import com.expenses.app.ui.screens.month.MonthCategory
import com.expenses.app.ui.screens.onboarding.AccountItem
import java.time.LocalDate
import java.time.YearMonth

/** Whose expenses Statistics shows (v0.3.3 69 "Show statistics for"). */
@Immutable
sealed interface StatsScope {
    /** The person's own spending: their share of every expense they added, Family and group shares included. */
    data object Me : StatsScope

    /** The family month's expenses, at their full amounts, by who paid. */
    data object Family : StatsScope

    /**
     * A group or a split with one friend: its expenses at their full amounts, with each member's share.
     *
     * @param groupId the group.
     */
    data class Group(val groupId: String) : StatsScope

    /** Writing a scope into a route or saved state, and reading it back. */
    companion object {
        /** The key of [Me] in a route. */
        const val ME: String = "me"

        /** The key of [Family] in a route. */
        const val FAMILY: String = "family"

        /** The key of a [Group] in a route; the group's id goes with it. */
        const val GROUP: String = "group"

        /** The scope written as [key] (and [groupId] for a group); Me for anything not known. */
        fun of(key: String?, groupId: String?): StatsScope = when {
            key == FAMILY -> Family
            key == GROUP && groupId != null -> Group(groupId)
            else -> Me
        }
    }
}

/** The key of this scope in a route ([StatsScope.of] reads it back). */
val StatsScope.key: String
    get() = when (this) {
        StatsScope.Me -> StatsScope.ME
        StatsScope.Family -> StatsScope.FAMILY
        is StatsScope.Group -> StatsScope.GROUP
    }

/** The group's id of a [StatsScope.Group], else null. */
val StatsScope.groupId: String? get() = (this as? StatsScope.Group)?.groupId

/** The range chips under the top bar (v0.3.3 40): one is always chosen. The names are kept in saved state. */
enum class StatsPreset {
    /** The calendar month of today. */
    THIS_MONTH,

    /** The calendar month before. */
    LAST_MONTH,

    /** This month and the two before it. */
    LAST_3_MONTHS,

    /** The calendar year of today. */
    THIS_YEAR,

    /** Days the person chose in "Choose dates" (v0.3.3 48), or an older month opened from Month view. */
    CUSTOM,
}

/**
 * The days Statistics counts: [from] to [to], both included. This month, Last month and This year cover the whole
 * calendar month or year, so the Time view draws the days and months still to come as empty bars (v0.3.3 42: 30 bars
 * for November on the 27th; the Months variant: January to December); Last 3 months ends today (47). What is counted
 * stops at today, and "A day" divides by the days up to today ([StatsMath.countedDays]).
 *
 * @param preset the chip that is chosen.
 * @param from the first day.
 * @param to the last day; after today for a preset that covers the rest of the month or year.
 */
@Immutable
data class StatsRange(val preset: StatsPreset, val from: LocalDate, val to: LocalDate) {
    /** Making ranges. */
    companion object {
        /** The range of [preset] seen on [today]. A [StatsPreset.CUSTOM] range has no days of its own: this month. */
        fun of(preset: StatsPreset, today: LocalDate): StatsRange {
            val month = YearMonth.from(today)
            return when (preset) {
                StatsPreset.THIS_MONTH, StatsPreset.CUSTOM -> StatsRange(preset, month.atDay(1), month.atEndOfMonth())
                StatsPreset.LAST_MONTH -> month.minusMonths(1).let { StatsRange(preset, it.atDay(1), it.atEndOfMonth()) }
                // Up to today, as drawn (47: thirteen weeks, the last "23 Nov" cut at the 27th).
                StatsPreset.LAST_3_MONTHS -> StatsRange(preset, month.minusMonths(2).atDay(1), today)
                StatsPreset.THIS_YEAR -> StatsRange(preset, today.withDayOfYear(1), today.withDayOfYear(today.lengthOfYear()))
            }
        }

        /**
         * The range Statistics opens on for [month], seen on [today] ("Opened on the month it came from"): This month,
         * Last month, or that month's days as Custom for an older one. Null gives This month.
         */
        fun forMonth(month: YearMonth?, today: LocalDate): StatsRange {
            val now = YearMonth.from(today)
            return when (month) {
                null, now -> of(StatsPreset.THIS_MONTH, today)
                now.minusMonths(1) -> of(StatsPreset.LAST_MONTH, today)
                else -> StatsRange(StatsPreset.CUSTOM, month.atDay(1), minOf(month.atEndOfMonth(), today))
            }
        }
    }
}

/** The three views of the Segmented Toggle (three) (v0.3.3 40, 43, 42). The names are kept in saved state. */
enum class StatsView {
    /** By category. */
    CATEGORY,

    /** By person: What each of you paid (Family), Each person's share (a group), By group and By account (Me). */
    PEOPLE,

    /** Spent each day, week or month, and the biggest expenses. */
    TIME,
    ;

    /** The views and the rule. */
    companion object {
        /**
         * The views offered while [currency] is open (1.0.0 part G5, spec-G.md b7, G 211): People is about splits and
         * Family, which are rupees only, so another currency has Category and Time.
         */
        fun shownIn(currency: String): List<StatsView> =
            if (currency == Expense.INR) entries else listOf(CATEGORY, TIME)
    }
}

/**
 * One choice of "Show statistics for" (v0.3.3 69): Me and Family with their 3D icons, a group or friend with the
 * initial of its name.
 *
 * @param scope what choosing it shows.
 * @param name the group's or friend's name; null for Me and Family, whose names are the app's words.
 * @param avatar the colour behind a group's or friend's initial; null for Me and Family.
 * @param direct true for a split with one friend.
 */
@Immutable
data class ScopeChoice(val scope: StatsScope, val name: String? = null, val avatar: AvatarColor? = null, val direct: Boolean = false)

/** The bottom sheet that is open over Statistics, if any. */
@Immutable
sealed interface StatsSheet {
    /** "Show statistics for" (v0.3.3 69). */
    data object Scope : StatsSheet

    /**
     * "Choose dates" (v0.3.3 48, 49).
     *
     * @param from the first day chosen.
     * @param to the last day chosen.
     * @param wrongOrder true once Show was tapped with [to] before [from]: To shows "The last day is before the first day."
     */
    data class Dates(val from: LocalDate, val to: LocalDate, val wrongOrder: Boolean = false) : StatsSheet

    /** "Export as CSV" (v0.3.3 88): the dates, whose expenses and the row count, Share and Save to Downloads. */
    data object Export : StatsSheet
}

/**
 * Everything Statistics shows (v0.3.3 group 08).
 *
 * @param scope whose expenses.
 * @param scopeName the group's or friend's name for a group scope (the picker's label, "Office lunch has no expenses");
 * null for Me and Family.
 * @param choices everything "Show statistics for" offers: Me, Family when there is one, then each group and friend. The
 * picker is left out when Me is the only one (v0.3.3 52).
 * @param range the days counted.
 * @param today the current day, India time.
 * @param view the view the toggle shows.
 * @param content the figures; null until the first read.
 * @param sheet the bottom sheet that is open, or null.
 * @param earliest the first day Choose dates offers (the first expense of the scope, or the tracking start), or null
 * for no limit.
 * @param exportMessage the bar above "Export as CSV" after Share or Save to Downloads (v0.3.3 89, 90), or null.
 * @param currency 1.0.0: the open currency (an ISO 4217 code). The figures are in [StatsContent.currency], and the Tag
 * under the title says theirs ([tagCurrency]; plan-1.0.md 2.7). 1.0.0 part G5 (spec-G.md b7; design/spec/README.md G 211):
 * in another currency than rupees Statistics is for Me only (no picker: Family and groups are rupees) and has the views
 * Category and Time ([views]; People is about splits, in rupees).
 */
@Immutable
data class StatsUiState(
    val scope: StatsScope,
    val scopeName: String?,
    val choices: List<ScopeChoice>,
    val range: StatsRange,
    val today: LocalDate,
    val view: StatsView,
    val content: StatsContent?,
    val sheet: StatsSheet? = null,
    val earliest: LocalDate? = null,
    val exportMessage: StatsExportMessage? = null,
    val currency: String = Expense.INR,
) {
    /** True when the top bar shows the picker: there is more than Me to choose. */
    val showsPicker: Boolean get() = choices.size > 1

    /** The last day counted: [StatsRange.to], or today for a range that goes on after it. */
    val countedTo: LocalDate get() = minOf(range.to, today)

    /** 1.0.0 part G5: the views the toggle offers, in order: all three in rupees, Category and Time in another (G 211). */
    val views: List<StatsView> get() = StatsView.shownIn(currency)

    /**
     * 1.0.0 part G5 (questions.md CL-8): the currency the Tag under the title names: the figures' own (Family and groups
     * are rupees whatever is open), the open one until they are read.
     */
    val tagCurrency: String get() = content?.currency ?: currency
}

/**
 * The figures of one scope and range.
 *
 * @param totalMinor what was spent: the person's share (Me), or the full amounts (Family, a group).
 * @param count how many expenses make it up.
 * @param perDayMinor "A day": [totalMinor] over [countedDays], in whole rupees.
 * @param countedDays the days "A day" divides by ([StatsMath.countedDays]).
 * @param categories the spending per category, largest first, with percentages that add up to 100. A category of the
 * person's own is its own row for Me; Family and groups see Other.
 * @param people the People view.
 * @param time the Time view.
 * @param rows the [count] expenses as Export as CSV writes them, oldest first.
 * @param currency 1.0.0: the currency the figures are in: the open one for Me, rupees for Family and groups (rupees
 * only, spec-G.md decision 7).
 */
@Immutable
data class StatsContent(
    val totalMinor: Long,
    val count: Int,
    val perDayMinor: Long,
    val countedDays: Long,
    val categories: List<MonthCategory>,
    val people: StatsPeople,
    val time: StatsTime,
    val rows: List<StatsExportRow> = emptyList(),
    val currency: String = Expense.INR,
) {
    /** True when nothing was spent in the range: "Nothing in these dates" (v0.3.3 51). */
    val isEmpty: Boolean get() = count == 0
}

/** The People view, which differs by scope. */
@Immutable
sealed interface StatsPeople {
    /**
     * Me (v0.3.3 43, 44, 52): By group and By account.
     *
     * @param groups where the person's spending went: Just you, Family and each group or friend, largest first.
     * @param accounts which account paid, largest first; a "No account" row (null account) for cash, by hand and what
     * friends paid.
     * @param friendsInNoAccount true when the No account row holds a share of an expense a friend paid: the line "No
     * account also holds what friends paid for you." shows.
     * @param nobodyToCompare true when there is no family and no group: "Nobody to compare yet" stands in for By group.
     */
    data class Me(
        val groups: List<GroupShare>,
        val accounts: List<AccountShare>,
        val friendsInNoAccount: Boolean,
        val nobodyToCompare: Boolean,
    ) : StatsPeople

    /**
     * Family (v0.3.3 45): what each of you paid, at full amounts.
     *
     * @param people the person first, then the partner, by what they paid.
     */
    data class Family(val people: List<PersonShare>) : StatsPeople

    /**
     * A group or friend (v0.3.3 46): each member's share, with what they paid; settlements are never counted.
     *
     * @param people every member with a share or a payment, and every member still in it, largest share first.
     */
    data class Group(val people: List<PersonShare>) : StatsPeople
}

/** Where a part of the person's spending went (By group). */
@Immutable
sealed interface GroupShareKind {
    /** Expenses only the person's ("Just you", the 3D user). */
    data object JustYou : GroupShareKind

    /** Expenses counted in Family (the 3D users). */
    data object Family : GroupShareKind

    /**
     * The person's share of a group's or friend's expenses.
     *
     * @param groupId the group.
     * @param name its name, or the friend's.
     * @param avatar the colour behind its initial.
     */
    data class Group(val groupId: String, val name: String, val avatar: AvatarColor) : GroupShareKind
}

/**
 * One row of By group: "Flat 302 · 12 expenses · ₹9,400 · 52%".
 *
 * @param kind where it went.
 * @param count how many expenses.
 * @param totalMinor the person's share of them.
 * @param percent its part of the person's spending.
 */
@Immutable
data class GroupShare(val kind: GroupShareKind, val count: Int, val totalMinor: Long, val percent: Int)

/**
 * One row of By account: "HDFC Bank · Bank account ••4521 · ₹10,480 · 58%".
 *
 * @param account the account; null for "No account" (cash, by hand, what friends paid).
 * @param count how many expenses.
 * @param totalMinor the person's share of them.
 * @param percent its part of the person's spending.
 */
@Immutable
data class AccountShare(val account: AccountItem?, val count: Int, val totalMinor: Long, val percent: Int)

/**
 * One person of the People view: "Arjun (you) · 38 expenses · ₹24,100 · 57%" (Family) or "Rahul · Paid ₹3,200 · ₹8,300 ·
 * 25%" (a group).
 *
 * @param memberId the member.
 * @param name their short name ("Arjun").
 * @param isMe true for the person ("Arjun (you)", their own picture).
 * @param avatar the colour behind their initial.
 * @param count how many expenses they paid (Family) or have a share of (a group).
 * @param amountMinor what they paid (Family) or their share (a group).
 * @param paidMinor what they paid.
 * @param percent [amountMinor]'s part of the total.
 */
@Immutable
data class PersonShare(
    val memberId: String,
    val name: String,
    val isMe: Boolean,
    val avatar: AvatarColor,
    val count: Int,
    val amountMinor: Long,
    val paidMinor: Long,
    val percent: Int,
)

/**
 * The Time view (v0.3.3 42, 47).
 *
 * @param size how long each bar is.
 * @param buckets the bars, oldest first, the whole range (days still to come at 0).
 * @param chosen the bar labelled when the view opens: the tallest; -1 when nothing was spent.
 * @param averageMinor the average for one bar (the dashed line): a day, a week (7 days) or a month (30 days).
 * @param biggest the three biggest expenses, biggest first.
 */
@Immutable
data class StatsTime(
    val size: BucketSize,
    val buckets: List<StatsBucket>,
    val chosen: Int,
    val averageMinor: Long,
    val biggest: List<BiggestRow>,
)

/**
 * One of "Biggest expenses": "Rent · 1 Nov · Rent and bills · ₹6,000 · Flat 302".
 *
 * @param key keeps the row in place in the list.
 * @param title who was paid or what it was for; null when the payment names nobody ("Payment").
 * @param date its day.
 * @param category its category; Other for one of the person's own.
 * @param custom the person's own category, or null.
 * @param amountMinor what it counts for: the person's share (Me) or the full amount.
 * @param meta the note under the amount.
 * @param target what a tap opens, or null when it opens nothing (a partner's or a friend's expense).
 */
@Immutable
data class BiggestRow(
    val key: String,
    val title: String?,
    val date: LocalDate,
    val category: Category,
    val custom: CustomCategory?,
    val amountMinor: Long,
    val meta: BiggestMeta,
    val target: StatsTarget?,
)

/** The note under the amount of a Biggest row (and the kind of row it is). */
@Immutable
sealed interface BiggestMeta {
    /** The person's own: "Just you". */
    data object JustYou : BiggestMeta

    /** Counted in Family: "Family". */
    data object Family : BiggestMeta

    /**
     * The person's share of a group's expense: the group's name.
     *
     * @param name the group's or friend's name.
     */
    data class Group(val name: String) : BiggestMeta

    /** The person paid it (Family, a group): "You paid". */
    data object YouPaid : BiggestMeta

    /**
     * Someone else paid it: "Meera paid".
     *
     * @param name their short name.
     */
    data class Paid(val name: String) : BiggestMeta
}

/** What a tapped row opens. */
@Immutable
sealed interface StatsTarget {
    /**
     * Expense detail of the person's own payment.
     *
     * @param expenseId the payment.
     */
    data class Expense(val expenseId: Long) : StatsTarget

    /**
     * Expense detail of the person's row for a group expense (their payment, or their share of a friend's).
     *
     * @param groupExpenseId the group expense.
     */
    data class GroupExpense(val groupExpenseId: String) : StatsTarget
}

/** Everything the person can do on Statistics. */
sealed interface StatsEvent {
    /** The back button. */
    data object Back : StatsEvent

    /** The picker in the top bar: open "Show statistics for". */
    data object OpenScopes : StatsEvent

    /**
     * A choice of "Show statistics for". The dates and the view stay.
     *
     * @param scope whose statistics.
     */
    data class ScopeChosen(val scope: StatsScope) : StatsEvent

    /** The scrim, a drag down, Back or Cancel: close the sheet. */
    data object CloseSheet : StatsEvent

    /**
     * A range chip. Custom opens "Choose dates".
     *
     * @param preset the chip.
     */
    data class PresetChosen(val preset: StatsPreset) : StatsEvent

    /**
     * A day picked for From in "Choose dates".
     *
     * @param date the day.
     */
    data class FromPicked(val date: LocalDate) : StatsEvent

    /**
     * A day picked for To in "Choose dates".
     *
     * @param date the day.
     */
    data class ToPicked(val date: LocalDate) : StatsEvent

    /** Show in "Choose dates": count those days, unless To is before From. */
    data object ShowDates : StatsEvent

    /**
     * A part of the toggle.
     *
     * @param view the view.
     */
    data class ViewChosen(val view: StatsView) : StatsEvent

    /**
     * A category row: open its expenses (v0.3.3 41).
     *
     * @param category the row.
     */
    data class CategoryTapped(val category: MonthCategory) : StatsEvent

    /**
     * A Biggest row that opens something.
     *
     * @param target what it opens.
     */
    data class RowTapped(val target: StatsTarget) : StatsEvent

    /** "Export as CSV" at the end of a view: open its sheet (v0.3.3 88). */
    data object OpenExport : StatsEvent

    /** Share in the Export sheet: Android's share sheet with the file. */
    data object ShareExport : StatsEvent

    /** Save to Downloads in the Export sheet. */
    data object SaveExport : StatsEvent

    /**
     * The place the person chose in Android's "Save to" screen (Android 8 and 9).
     *
     * @param uri the new document, or null when they backed out.
     */
    data class PlacePicked(val uri: String?) : StatsEvent

    /** Try again on "Could not save" (v0.3.3 90): the same again, without the sheet. */
    data object RetryExport : StatsEvent

    /** Open on "Saved to Downloads" (v0.3.3 89): the file in an app that shows CSV files. */
    data object OpenSaved : StatsEvent

    /** The person scrolled the list: the bar above "Export as CSV" goes. */
    data object ExportMessageGone : StatsEvent
}
