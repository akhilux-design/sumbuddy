package com.expenses.app.ui.screens.activity

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.expenses.app.R
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.ExpenseWithAccount
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.model.payee
import com.expenses.app.data.repository.ExpenseRepository
import com.expenses.app.groups.data.SplitLabel
import com.expenses.app.lend.LendLabel
import com.expenses.app.notify.PaymentApps
import com.expenses.app.ui.components.ExpenseRow
import com.expenses.app.ui.components.ExpenseRowKind
import com.expenses.app.ui.components.SectionLabel
import com.expenses.app.ui.components.buttonReadAs
import com.expenses.app.ui.format.CurrencyInfo
import com.expenses.app.ui.format.ReadAmountsIn
import com.expenses.app.ui.format.categoryIcon
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.format.spokenMoneyText
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.motion.AnimatedItem
import com.expenses.app.ui.screens.currency.currencyWords
import com.expenses.app.ui.theme.Space
import com.expenses.parser.Direction
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * The list is spaced 8dp apart, the gap between the rows of one day. Day headings add this much above and below
 * themselves to make the 12dp gaps the design has around them.
 */
internal val SectionExtraGap = Space.s12 - Space.s8

/**
 * The row for one stored expense, as Activity, Home and Month view list it. Credits become
 * [ActivityItemDetail.MoneyIn], ignored payments [ActivityItemDetail.Ignored], payments of a card bill
 * [ActivityItemDetail.CardBill] ("Not counted", v0.3.3 17-home-card-bill-paid), Family expenses
 * [ActivityItemDetail.Pooled], a payment linked to a group expense found in [splitLabels] [ActivityItemDetail.Split]
 * ("Travel · your share of ₹558", the group's name under the amount), everything else
 * [ActivityItemDetail.Personal]. The amount is the person's share of a debit, or the whole amount of a credit.
 *
 * @param splitLabels `GroupsRepository.observeSplitLabels()`, so every list that shows rows (Activity, Home, Month
 * view) shows a split the same way. Empty when the person is signed out or splits nothing.
 * @param lendLabels `LendRepository.observePaymentLabels()`: a payment marked as lent ([ExpenseStatus.LENT]) comes
 * first of all cases, as [ActivityItemDetail.Lent] naming its friend (design/spec/screens/02-everyday 274); money in
 * that paid a loan back is [ActivityItemDetail.PaidBack] ("Rahul paid you back · UPI", the cash icon); 1.0.0, money in
 * marked as borrowed is [ActivityItemDetail.Borrowed] ("Borrowed from Sneha · UPI", the cash icon); 1.0.0 part E2, a
 * payment marked as paying back money borrowed ([ExpenseStatus.GAVE_BACK]) is [ActivityItemDetail.GaveBack] ("Paid Sneha
 * back · UPI", the cash icon, its whole amount; E 126).
 * @param openCurrency 1.0.0 part G5: the currency of the list the row is in, or null when it does not matter. An added
 * payment in another currency (one not added, listed under rupees: spec-G.md D2) is
 * [ActivityItemDetail.InAnotherCurrency]: "Netflix" / "ICICI card ••4521" / "$15.49" / "Not counted"
 * (design/spec/README.md G 222). 1.0.0 part I (spec-I.md b1, b12): money in that counts as income in [openCurrency] is
 * [ActivityItemDetail.Income] ([countsAsIncome]); without it no row is income.
 */
internal fun ExpenseWithAccount.toActivityItem(
    splitLabels: Map<String, SplitLabel> = emptyMap(),
    lendLabels: Map<Long, LendLabel> = emptyMap(),
    openCurrency: String? = null,
): ActivityItem {
    val paidWith = paidWithLabel()
    val split = expense.groupExpenseId?.let(splitLabels::get)
    if (expense.status == ExpenseStatus.LENT) {
        // Lent to a friend (design/spec/screens/02-everyday 274): its whole amount, the cash icon, never counted.
        val friend = (lendLabels[expense.id] as? LendLabel.Lent)?.shortName
        return ActivityItem(
            id = ActivityItemId.Expense(expense.id),
            title = expense.payee,
            icon = AppIcon.Cash,
            amountPaise = expense.amountMinor,
            detail = ActivityItemDetail.Lent(friend, paidWith),
            currency = expense.currency,
        )
    }
    // 1.0.0 part E2 (E 126): paying back money borrowed, never counted; its whole amount, as a lent payment's.
    val gaveBack = (lendLabels[expense.id] as? LendLabel.GaveBack)
        ?.takeIf { expense.status == ExpenseStatus.GAVE_BACK && expense.direction == Direction.DEBIT }
    if (gaveBack != null) {
        return ActivityItem(
            id = ActivityItemId.Expense(expense.id),
            title = expense.payee,
            icon = AppIcon.Cash,
            amountPaise = expense.amountMinor,
            detail = ActivityItemDetail.GaveBack(gaveBack.shortName, paidWith),
            currency = expense.currency,
        )
    }
    val movedTo = expense.movedTo
    if (expense.status == ExpenseStatus.MOVED && movedTo != null) {
        // 1.0.0 part G5 (spec-G.md b9): moved to another currency, "Moved to US dollars" and "Not spending", its whole
        // amount, never counted; the coins icon of G 224 to G 226.
        return ActivityItem(
            id = ActivityItemId.Expense(expense.id),
            title = expense.payee,
            icon = AppIcon.Coins,
            amountPaise = expense.amountMinor,
            detail = ActivityItemDetail.Moved(movedTo),
            currency = expense.currency,
        )
    }
    val paidBack = (lendLabels[expense.id] as? LendLabel.PaidBack)?.takeIf { expense.direction == Direction.CREDIT }
    val borrowed = (lendLabels[expense.id] as? LendLabel.Borrowed)?.takeIf { expense.direction == Direction.CREDIT }
    val detail = when {
        paidBack != null -> ActivityItemDetail.PaidBack(paidBack.shortName, paidWith)
        borrowed != null -> ActivityItemDetail.Borrowed(borrowed.shortName, paidWith)
        countsAsIncome(openCurrency) -> ActivityItemDetail.Income(expense.category, paidWith)
        expense.direction == Direction.CREDIT -> ActivityItemDetail.MoneyIn(paidWith)
        expense.status == ExpenseStatus.IGNORED -> ActivityItemDetail.Ignored(expense.category, paidWith)
        // 1.0.0 part G5 (G 222): listed under rupees in a currency not added, never counted.
        openCurrency != null && expense.currency != openCurrency -> ActivityItemDetail.InAnotherCurrency(paidWith)
        // 1.0.0 (plan-1.0.md 1.4): paying back money borrowed whose label is not read yet (and a moved row that names
        // no currency): listed, "Not counted".
        !expense.category.countsAsSpending || expense.status in ExpenseRepository.SET_ASIDE ->
            ActivityItemDetail.CardBill(expense.category, paidWith)
        expense.scope == ExpenseScope.FAMILY -> ActivityItemDetail.Pooled(expense.category, paidWith, groupName = null)
        split != null -> ActivityItemDetail.Split(expense.category, split.totalMinor, split.groupName)
        else -> ActivityItemDetail.Personal(expense.category, paidWith)
    }
    return ActivityItem(
        id = ActivityItemId.Expense(expense.id),
        title = expense.payee,
        icon = if (paidBack != null || borrowed != null) AppIcon.Cash else categoryIcon(expense.category, customCategory),
        amountPaise = if (expense.direction == Direction.CREDIT) expense.amountMinor else expense.myShareMinor,
        detail = detail,
        categoryName = customCategory?.name,
        currency = expense.currency,
    )
}

/**
 * Whether this money in counts as income in [openCurrency], by the one rule every income figure is summed with
 * (`ExpenseDao.observeIncome`, spec-I.md b1), so a list never shows income a total leaves out: added, in an income
 * category, in exactly that currency, into no account or a tracked one. A loan's or a repayment's is not income either: ask
 * after what lending says about the payment, which goes first.
 */
private fun ExpenseWithAccount.countsAsIncome(openCurrency: String?): Boolean =
    expense.direction == Direction.CREDIT && expense.status == ExpenseStatus.ADDED && expense.category.isIncome &&
        expense.currency == openCurrency && account?.tracked != false

/**
 * How the expense was paid, as the row names it: the account or card for card payments and bank transfers when it
 * is known ("HDFC Bank ••4521"), otherwise the app whose notification it was read from ("Google Pay", 1.0.0 part A),
 * otherwise the way of paying ("UPI").
 */
internal fun ExpenseWithAccount.paidWithLabel(): PaidWithLabel {
    val account = account
    val method = expense.paidWith
    val namesAccount = method == PaidWith.CARD || method == PaidWith.BANK_TRANSFER || method == PaidWith.ATM ||
        method == PaidWith.OTHER
    val name = account?.displayName ?: account?.bank
    return if (account != null && namesAccount && name != null && account.type != AccountType.UPI_ID) {
        PaidWithLabel.Account(name, account.last4)
    } else {
        PaymentApps.of(expense.notificationApp)?.let { PaidWithLabel.App(it.name) } ?: PaidWithLabel.Method(method)
    }
}

/** The heading for [date] seen on [today]: Today, Yesterday or the date itself. */
internal fun activityDateOf(date: LocalDate, today: LocalDate): ActivityDate = when (date) {
    today -> ActivityDate.Today
    today.minusDays(1) -> ActivityDate.Yesterday
    else -> ActivityDate.Earlier(date, showYear = date.year != today.year)
}

/**
 * Groups [items] by the day each happened, newest day first and newest item first in each day.
 *
 * @param items the rows, each with the moment it happened.
 * @param zone the time zone that decides the day.
 * @param today the current day in [zone].
 */
internal fun groupByDay(
    items: List<Pair<ActivityItem, Instant>>,
    zone: ZoneId,
    today: LocalDate,
): List<ActivityDay> = items
    .sortedByDescending { it.second }
    .groupBy { it.second.atZone(zone).toLocalDate() }
    .map { (date, dayItems) -> ActivityDay(activityDateOf(date, today), dayItems.map { it.first }) }

/** Adds each day to a list: its heading, then its rows 8dp apart. */
internal fun LazyListScope.activityDays(days: List<ActivityDay>, onItemClick: (ActivityItemId) -> Unit) {
    days.forEach { day ->
        item(key = "day-${day.date}") {
            AnimatedItem {
                SectionLabel(
                    text = day.date.label(),
                    modifier = Modifier.padding(vertical = SectionExtraGap),
                )
            }
        }
        items(items = day.items, key = { "item-${it.id}" }) { item ->
            AnimatedItem {
                ActivityItemRow(item = item, onClick = { onItemClick(item.id) })
            }
        }
    }
}

/**
 * One payment as an [ExpenseRow], with the second line and the note worked out from its detail. Money in that names
 * nobody is titled "Money in", so its second line names only the account or way it came in ("UPI"), not "Money in"
 * again. 1.0.0 part I: income that names nobody is titled with its category ("Salary") in the same way, and an income row
 * is read as one sentence ("Bluepeak Software Pvt Ltd, salary, HDFC Bank ••4521, plus ₹85,000, income").
 */
@Composable
internal fun ActivityItemRow(item: ActivityItem, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val detail = item.detail
    // What names nobody is titled with what it is, so its second line says only the account or way it came in.
    val cameIn = when (detail) {
        is ActivityItemDetail.MoneyIn -> detail.paidWith
        is ActivityItemDetail.Income -> detail.paidWith
        else -> null
    }
    val text = detail.rowText(item.categoryName, item.currency)
    val amount = item.amountPaise?.let { formatMoney(it, item.currency) } ?: stringResource(R.string.activity_row_amount_unknown, CurrencyInfo.of(item.currency).mark.trimEnd())
    // A payment in another currency than the open one (a yen row among rupee rows) is read in its own (spec-G.md).
    ReadAmountsIn(item.currency) {
        ExpenseRow(
            title = item.title ?: stringResource(detail.untitled()),
            subtitle = if (item.title == null && cameIn != null) cameIn.text() else text.subtitle,
            amount = if (cameIn != null || detail is ActivityItemDetail.PaidBack || detail is ActivityItemDetail.Borrowed) {
                stringResource(R.string.activity_row_money_in_amount, amount)
            } else {
                amount
            },
            meta = text.meta,
            modifier = if (detail is ActivityItemDetail.Income) modifier.readAsIncome(item, detail, amount, onClick) else modifier,
            icon = item.icon,
            kind = text.kind,
            onClick = onClick,
        )
    }
}

/**
 * 1.0.0 part I (I 251, I 275, I 276): how screen readers read the row of an income: one sentence that says "plus", never
 * "plus sign": "Bluepeak Software Pvt Ltd, salary, HDFC Bank ••4521, plus ₹85,000, income". The row stays a button.
 *
 * @param amount the row's amount without its plus sign.
 */
@Composable
private fun Modifier.readAsIncome(item: ActivityItem, detail: ActivityItemDetail.Income, amount: String, onClick: () -> Unit): Modifier {
    val category = stringResource(detail.category.label)
    val from = detail.paidWith.text()
    val spokenAmount = spokenMoneyText(amount)
    val payer = item.title
    val spoken = if (payer != null) {
        val quiet = category.lowercase(LocalConfiguration.current.locales[0])
        stringResource(R.string.income_row_spoken, payer, quiet, from, spokenAmount)
    } else {
        stringResource(R.string.activity_row_income_spoken_untitled, category, from, spokenAmount)
    }
    return buttonReadAs(spoken, onClick = onClick)
}

/** The second line, the note under the amount and the look of one payment row. */
@Immutable
private class ActivityRowText(val subtitle: String, val meta: String, val kind: ExpenseRowKind)

/** The name of [category] in a row: [ownCategory], the person's own category's name, in place of the built-in one. */
@Composable
private fun categoryText(category: Category, ownCategory: String?): String = ownCategory ?: stringResource(category.label)

/**
 * The row's texts; [ownCategory] is the name of the person's own category, said in place of the built-in one; [currency]
 * is the payment's, for the whole bill of a split.
 */
@Composable
private fun ActivityItemDetail.rowText(ownCategory: String?, currency: String): ActivityRowText = when (this) {
    is ActivityItemDetail.Personal -> ActivityRowText(
        subtitle = stringResource(R.string.activity_row_paid_with, categoryText(category, ownCategory), paidWith.text()),
        meta = stringResource(R.string.activity_row_just_you),
        kind = ExpenseRowKind.Personal,
    )

    is ActivityItemDetail.Split -> ActivityRowText(
        subtitle = stringResource(
            R.string.activity_row_your_share,
            categoryText(category, ownCategory),
            formatMoney(totalPaise, currency),
        ),
        meta = groupName,
        kind = ExpenseRowKind.Shared,
    )

    is ActivityItemDetail.Pooled -> ActivityRowText(
        subtitle = stringResource(R.string.activity_row_paid_with, categoryText(category, ownCategory), paidWith.text()),
        meta = groupName ?: stringResource(R.string.activity_row_family),
        kind = ExpenseRowKind.Shared,
    )

    is ActivityItemDetail.MoneyIn -> ActivityRowText(
        subtitle = stringResource(
            R.string.activity_row_paid_with,
            stringResource(R.string.activity_row_money_in),
            paidWith.text(),
        ),
        meta = stringResource(R.string.activity_row_not_spending),
        kind = ExpenseRowKind.Personal,
    )

    is ActivityItemDetail.Income -> ActivityRowText(
        subtitle = stringResource(R.string.income_row_detail, stringResource(category.label), paidWith.text()),
        meta = stringResource(R.string.income_row_meta),
        kind = ExpenseRowKind.Personal,
    )

    is ActivityItemDetail.CardBill -> ActivityRowText(
        subtitle = stringResource(R.string.activity_row_paid_with, categoryText(category, ownCategory), paidWith.text()),
        meta = stringResource(R.string.activity_row_not_counted),
        kind = ExpenseRowKind.Personal,
    )

    is ActivityItemDetail.InAnotherCurrency -> ActivityRowText(
        subtitle = paidWith.text(),
        meta = stringResource(R.string.activity_row_not_counted),
        kind = ExpenseRowKind.Personal,
    )

    is ActivityItemDetail.Moved -> ActivityRowText(
        subtitle = stringResource(R.string.currency_activity_moved_to, currencyWords(to)),
        meta = stringResource(R.string.activity_row_not_spending),
        kind = ExpenseRowKind.Personal,
    )

    is ActivityItemDetail.Ignored -> ActivityRowText(
        subtitle = stringResource(R.string.activity_row_paid_with, categoryText(category, ownCategory), paidWith.text()),
        meta = stringResource(R.string.activity_row_ignored),
        kind = ExpenseRowKind.Personal,
    )

    is ActivityItemDetail.PaidBack -> ActivityRowText(
        subtitle = stringResource(R.string.lend_row_paid_back, friend, paidWith.text()),
        meta = stringResource(R.string.activity_row_not_spending),
        kind = ExpenseRowKind.Personal,
    )

    is ActivityItemDetail.Borrowed -> ActivityRowText(
        subtitle = stringResource(R.string.lend_row_borrowed_from, friend, paidWith.text()),
        meta = stringResource(R.string.activity_row_not_spending),
        kind = ExpenseRowKind.Personal,
    )

    is ActivityItemDetail.GaveBack -> ActivityRowText(
        subtitle = stringResource(R.string.lend_row_gave_back, friend, paidWith.text()),
        meta = stringResource(R.string.activity_row_not_spending),
        kind = ExpenseRowKind.Personal,
    )

    is ActivityItemDetail.Lent -> ActivityRowText(
        subtitle = if (friend != null) {
            stringResource(R.string.lend_row_lent_to, friend, paidWith.text())
        } else {
            stringResource(R.string.activity_row_paid_with, stringResource(R.string.lend_action), paidWith.text())
        },
        meta = stringResource(R.string.activity_row_not_spending),
        kind = ExpenseRowKind.Personal,
    )

    ActivityItemDetail.NeedsReview -> ActivityRowText(
        subtitle = stringResource(R.string.activity_row_review_subtitle),
        meta = stringResource(R.string.activity_row_review_meta),
        kind = ExpenseRowKind.Review,
    )
}

/** The title of a row whose payment names nobody: "Payment", "Money in", or an income's category ("Salary"). */
@StringRes
private fun ActivityItemDetail.untitled(): Int = when (this) {
    is ActivityItemDetail.Income -> category.label
    is ActivityItemDetail.MoneyIn, is ActivityItemDetail.PaidBack, is ActivityItemDetail.Borrowed -> R.string.activity_row_money_in
    else -> R.string.activity_row_untitled
}

/** How a payment was made, as words: "UPI", "HDFC Bank ••4521" or (1.0.0 part A) "Google Pay". */
@Composable
internal fun PaidWithLabel.text(): String = when (this) {
    is PaidWithLabel.Method -> stringResource(method.label())
    is PaidWithLabel.Account -> if (last4 != null) {
        stringResource(R.string.activity_paid_with_account, name, last4)
    } else {
        name
    }
    is PaidWithLabel.App -> stringResource(name)
}

/** The name of a way of paying. */
@StringRes
private fun PaidWith.label(): Int = when (this) {
    PaidWith.CASH -> R.string.activity_paid_with_cash
    PaidWith.UPI -> R.string.activity_paid_with_upi
    PaidWith.CARD -> R.string.activity_paid_with_card
    PaidWith.BANK_TRANSFER -> R.string.activity_paid_with_bank_transfer
    PaidWith.WALLET -> R.string.activity_paid_with_wallet
    PaidWith.ATM -> R.string.activity_paid_with_atm
    PaidWith.OTHER -> R.string.activity_paid_with_other
}

/** The heading of a day as written: "Today", "Yesterday", "12 Nov" or "12 Nov 2025". */
@Composable
internal fun ActivityDate.label(): String = when (this) {
    ActivityDate.Today -> stringResource(R.string.activity_day_today)
    ActivityDate.Yesterday -> stringResource(R.string.activity_day_yesterday)
    is ActivityDate.Earlier -> {
        val locale = LocalConfiguration.current.locales[0]
        val pattern = if (showYear) "d MMM yyyy" else "d MMM"
        val formatter = remember(locale, pattern) { DateTimeFormatter.ofPattern(pattern, locale) }
        date.format(formatter)
    }
}
