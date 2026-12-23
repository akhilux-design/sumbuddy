package com.expenses.app.ui.screens.month

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import com.expenses.app.R
import com.expenses.app.data.model.Expense
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.ui.unit.IntOffset
import com.expenses.app.ui.format.categoryIcon
import com.expenses.app.ui.format.categoryName
import com.expenses.app.ui.theme.Motion
import com.expenses.app.ui.motion.AnimatedItem
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.EmptyState
import com.expenses.app.ui.components.ExpenseRow
import com.expenses.app.ui.components.ExpenseRowKind
import com.expenses.app.ui.components.IncomeLine
import com.expenses.app.ui.components.IncomeLineLook
import com.expenses.app.ui.components.MonthCard
import com.expenses.app.ui.components.SectionLabel
import com.expenses.app.ui.components.TopBar
import com.expenses.app.ui.components.buttonReadAs
import com.expenses.app.ui.format.currencyTag
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.format.spokenMoneyText
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.screens.activity.SectionExtraGap
import com.expenses.app.ui.screens.activity.activityDays
import com.expenses.app.ui.screens.payment.monthName as monthOnly
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space

/**
 * Month view (v0.3.3 00 to 04, 07): the top bar "Your month" with "Statistics" at its right (not for a month with nothing
 * in it), then the month card (round Previous and Next around the
 * month's name and its hint, what was spent and how many expenses), the spending per category with each one's share,
 * the month's income per category with "+ Add income" (1.0.0 part I, design/spec/v1.0.0 I 279 to I 282; also a line in the
 * month card), card bill payments apart as not counted (v0.3.3 31), then the month's payments by day. The card scrolls
 * with the list; the month before's total is not shown (Previous shows that month). The page under the top bar swipes sideways to the
 * month before or after, as Previous and Next do ([MonthSwipe], v0.3.3 83). Draws the whole screen, keeping clear of
 * the system bars, and scrolls.
 *
 * @param state what to show; see [MonthUiState].
 * @param modifier outer modifier. The screen fills the space it is given.
 * @param beside the months on either side, read ahead for the swipe; without them a swipe brings in an empty page
 * until the month is read. One in another currency than [state], for a moment after a switch, is as one not read yet.
 * @param onEvent called with what the person tapped; see [MonthEvent].
 */
@Composable
fun MonthScreen(
    state: MonthUiState,
    modifier: Modifier = Modifier,
    beside: MonthsBeside<MonthUiState> = MonthsBeside(),
    onEvent: (MonthEvent) -> Unit = {},
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(AppTheme.colors.bgCanvas)
            .safeDrawingPadding(),
    ) {
        // The chart icon and "Statistics" at the right open Statistics on this month; a month with nothing in it has
        // none (v0.3.3 00, 04).
        TopBar(
            title = stringResource(R.string.month_title),
            currencyTag = currencyTag(state.currency),
            onBack = { onEvent(MonthEvent.Back) },
            actionLabel = stringResource(R.string.stats_title).takeIf { state.days.isNotEmpty() },
            actionIcon = R.drawable.ic_chart_line,
            onAction = { onEvent(MonthEvent.OpenStatistics) },
        )
        // Previous and Next: the new month (its card and list) slides in 30 dp from the side it comes from as it fades in, the old one
        // slides away the other way as it fades out (motion/spring/screen, fade-through). A swipe moves the page with the finger.
        MonthSwipe(
            shown = state,
            beside = MonthsBeside(
                before = beside.before?.takeIf { it.currency == state.currency },
                after = beside.after?.takeIf { it.currency == state.currency },
            ),
            month = { it.month },
            canGoPrevious = state.canGoPrevious,
            canGoNext = state.canGoNext,
            onPrevious = { onEvent(MonthEvent.PreviousMonth) },
            onNext = { onEvent(MonthEvent.NextMonth) },
            label = "month",
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) { shown, active ->
            MonthPage(shown, onEvent = if (active) onEvent else { _ -> })
        }
    }
}

/** One month's page under the top bar: the month card, By category, Income, Not counted and the days. */
@Composable
private fun MonthPage(shown: MonthUiState, onEvent: (MonthEvent) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = Space.s16, vertical = Space.s8),
        verticalArrangement = Arrangement.spacedBy(Space.s8),
    ) {
        item(key = "month-card") {
            AnimatedItem {
                MonthCard(
                    month = monthName(shown.month),
                    hint = monthHintText(shown.hint),
                    label = stringResource(R.string.month_spent),
                    amount = formatMoney(shown.spentMinor, shown.currency),
                    count = monthCount(shown.count, nothingListed = shown.days.isEmpty()),
                    canGoPrevious = shown.canGoPrevious,
                    canGoNext = shown.canGoNext,
                    onPrevious = { onEvent(MonthEvent.PreviousMonth) },
                    onNext = { onEvent(MonthEvent.NextMonth) },
                    income = {
                        IncomeLine(
                            amountMinor = shown.incomeMinor,
                            modifier = Modifier.fillMaxWidth(),
                            currency = shown.currency,
                            look = IncomeLineLook.Month,
                        )
                    },
                )
            }
        }
        if (shown.categories.isEmpty() && shown.days.isEmpty()) {
            item(key = "empty") {
                AnimatedItem {
                    EmptyState(
                        icon = AppIcon.Chart,
                        title = stringResource(R.string.month_empty_title),
                        body = stringResource(R.string.month_empty_body),
                        modifier = Modifier.padding(top = SectionExtraGap),
                    )
                }
            }
        }
        if (shown.categories.isNotEmpty()) {
            item(key = "by-category") {
                AnimatedItem {
                    SectionLabel(
                        text = stringResource(R.string.month_by_category),
                        modifier = Modifier.padding(vertical = SectionExtraGap),
                    )
                }
            }
            // Every own category is Other underneath, so its id keeps the keys apart.
            items(shown.categories, key = { "category-${it.category}-${it.custom?.id}" }) { category ->
                AnimatedItem {
                    CategoryRow(category, shown.currency)
                }
            }
        }
        incomeRows(shown, onAdd = { onEvent(MonthEvent.AddIncome) })
        if (shown.notCounted.isNotEmpty() || shown.lent != null || shown.paidBack != null || shown.moved != null) {
            notCountedRows(shown.notCounted, shown.lent, shown.currency, shown.paidBack, shown.moved)
        }
        activityDays(days = shown.days, onItemClick = { onEvent(MonthEvent.ItemClicked(it)) })
    }
}

/**
 * 1.0.0 part I (I 280, I 281, I 282): INCOME, on every month: a row per income category, most first, or a line that says
 * nothing counts, then "+ Add income"; 12 dp around each part, as around "By category".
 */
private fun LazyListScope.incomeRows(month: MonthUiState, onAdd: () -> Unit) {
    item(key = "income") {
        AnimatedItem {
            SectionLabel(text = stringResource(R.string.month_income), modifier = Modifier.padding(vertical = SectionExtraGap))
        }
    }
    if (month.income.isEmpty()) {
        item(key = "income-none") {
            AnimatedItem {
                AppText(
                    text = stringResource(R.string.month_income_none, monthOnly(month.month)),
                    style = AppTheme.type.bodyM,
                    color = AppTheme.colors.textSecondary,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
    items(month.income, key = { "income-${it.category}" }) { row -> AnimatedItem { IncomeCategoryRow(row, month.currency) } }
    item(key = "income-add") {
        AnimatedItem {
            AppButton(
                label = stringResource(R.string.month_income_add),
                onClick = onAdd,
                modifier = Modifier
                    .padding(top = SectionExtraGap)
                    .fillMaxWidth()
                    .buttonReadAs(stringResource(R.string.month_income_add_spoken), onClick = onAdd),
                style = ButtonStyle.Secondary,
                size = ButtonSize.Medium,
            )
        }
    }
}

/**
 * One income category: "Salary · 1 payment · +₹85,000", with no note under the amount and nothing to tap (as By category).
 * Screen readers read "Salary, 1 payment, plus ₹85,000".
 */
@Composable
private fun IncomeCategoryRow(row: MonthIncome, currency: String) {
    val name = stringResource(row.category.label)
    val count = pluralStringResource(R.plurals.month_not_counted_count, row.count, row.count)
    val amount = formatMoney(row.totalMinor, currency)
    val spoken = stringResource(R.string.month_income_row_spoken, name, count, spokenMoneyText(amount))
    ExpenseRow(
        title = name,
        subtitle = count,
        amount = stringResource(R.string.income_amount_plus, amount),
        meta = "",
        modifier = Modifier.clearAndSetSemantics { contentDescription = spoken },
        icon = row.category.icon,
        kind = ExpenseRowKind.Personal,
    )
}

/**
 * Card bill payments under their own heading, "Not counted" in place of a percent, and a line that says why (v0.3.3
 * 31-month-view-your-own-category-and-card-bill): 12 dp around the heading and the line, as around "By category".
 */
private fun LazyListScope.notCountedRows(
    rows: List<MonthCategory>,
    lent: MonthLent?,
    currency: String,
    paidBack: MonthLent? = null,
    moved: MonthLent? = null,
) {
    item(key = "not-counted") {
        AnimatedItem {
            SectionLabel(
                text = stringResource(R.string.month_not_counted),
                modifier = Modifier.padding(vertical = SectionExtraGap),
            )
        }
    }
    items(rows, key = { "not-counted-${it.category}" }) { row ->
        AnimatedItem { NotCountedRow(row, currency) }
    }
    // Payments marked as lent (design/spec/screens/02-everyday 275): one line after the card bills.
    if (lent != null) item(key = "not-counted-lent") { AnimatedItem { LentRow(lent, currency) } }
    // 1.0.0 part E2 (E 127): payments paying back money borrowed, one line after "Lent".
    if (paidBack != null) item(key = "not-counted-paid-back") { AnimatedItem { PaidBackRow(paidBack, currency) } }
    // 1.0.0 part G5 (G 226): payments moved to another currency, one line after "Paid back".
    if (moved != null) item(key = "not-counted-moved") { AnimatedItem { MovedRow(moved, currency) } }
    item(key = "not-counted-note") {
        AnimatedItem {
            AppText(
                text = notCountedNoteText(
                    cardBills = rows.isNotEmpty(),
                    lent = lent != null,
                    paidBack = paidBack != null,
                    moved = moved != null,
                ),
                style = AppTheme.type.caption,
                color = AppTheme.colors.textSecondary,
                modifier = Modifier.fillMaxWidth().padding(top = SectionExtraGap),
            )
        }
    }
}

/** A category that is not spending: "Card bill · 1 payment · ₹24,300 · Not counted", in the month's [currency]. */
@Composable
private fun NotCountedRow(row: MonthCategory, currency: String) {
    ExpenseRow(
        title = stringResource(row.category.label),
        subtitle = pluralStringResource(R.plurals.month_not_counted_count, row.count, row.count),
        amount = formatMoney(row.totalMinor, currency),
        meta = stringResource(R.string.month_not_counted_meta),
        icon = row.category.icon,
        kind = ExpenseRowKind.Personal,
    )
}

/**
 * The line under NOT COUNTED IN SPENDING: why each kind there is left out of the month's total (v0.3.3 31, A 18; 1.0.0
 * part E2, E 127, with paying back a loan).
 */
@StringRes
internal fun notCountedNote(cardBills: Boolean, lent: Boolean, paidBack: Boolean): Int = when {
    paidBack && lent && cardBills -> R.string.lend_month_note_all
    paidBack && lent -> R.string.lend_month_note_lent_paid_back
    paidBack && cardBills -> R.string.lend_month_note_card_bill_paid_back
    paidBack -> R.string.lend_month_note_paid_back
    !lent -> R.string.month_not_counted_note
    !cardBills -> R.string.lend_month_note_lent
    else -> R.string.lend_month_note_both
}

/**
 * The line under NOT COUNTED IN SPENDING with 1.0.0 part G5's moved money (G 226): without it, [notCountedNote]'s words;
 * with it, each reason the month lists joined as the others are ("…, lent money comes back, paying back a loan is not
 * spending, and money moved to another currency is spent there.").
 */
@Composable
private fun notCountedNoteText(cardBills: Boolean, lent: Boolean, paidBack: Boolean, moved: Boolean): String {
    if (!moved) return stringResource(notCountedNote(cardBills = cardBills, lent = lent, paidBack = paidBack))
    val reasons = buildList {
        if (cardBills) add(stringResource(R.string.currency_month_note_card_bill))
        if (lent) add(stringResource(R.string.currency_month_note_lent))
        if (paidBack) add(stringResource(R.string.currency_month_note_paid_back))
        add(stringResource(R.string.currency_month_note_moved))
    }
    val joined = if (reasons.size == 1) {
        reasons.single()
    } else {
        stringResource(R.string.currency_month_note_last, reasons.dropLast(1).joinToString(stringResource(R.string.currency_month_note_separator)), reasons.last())
    }
    return stringResource(R.string.currency_month_note, joined)
}

/**
 * 1.0.0 part G5 (spec-G.md b9, G 226): the month's payments moved to another currency: "Moved to other currencies · 1
 * payment · ₹40,000 · Not counted", with the coins icon.
 */
@Composable
private fun MovedRow(moved: MonthLent, currency: String) {
    ExpenseRow(
        title = stringResource(R.string.currency_month_moved),
        subtitle = pluralStringResource(R.plurals.month_not_counted_count, moved.count, moved.count),
        amount = formatMoney(moved.totalMinor, currency),
        meta = stringResource(R.string.month_not_counted_meta),
        icon = AppIcon.Coins,
        kind = ExpenseRowKind.Personal,
    )
}

/**
 * 1.0.0 part E2 (E 127): the month's payments marked as paying back money borrowed: "Paid back · 2 payments · ₹4,500 ·
 * Not counted", in the month's [currency].
 */
@Composable
private fun PaidBackRow(paidBack: MonthLent, currency: String) {
    ExpenseRow(
        title = stringResource(R.string.lend_month_paid_back),
        subtitle = pluralStringResource(R.plurals.month_not_counted_count, paidBack.count, paidBack.count),
        amount = formatMoney(paidBack.totalMinor, currency),
        meta = stringResource(R.string.month_not_counted_meta),
        icon = AppIcon.Repeat,
        kind = ExpenseRowKind.Personal,
    )
}

/**
 * The month's payments marked as lent: "Lent · 2 payments · ₹7,500 · Not counted" (design/spec/screens/02-everyday
 * 275).
 */
@Composable
private fun LentRow(lent: MonthLent, currency: String) {
    ExpenseRow(
        title = stringResource(R.string.lend_month_lent),
        subtitle = pluralStringResource(R.plurals.month_not_counted_count, lent.count, lent.count),
        amount = formatMoney(lent.totalMinor, currency),
        meta = stringResource(R.string.month_not_counted_meta),
        icon = AppIcon.Cash,
        kind = ExpenseRowKind.Personal,
    )
}

/**
 * The month card's line under the amount: "42 expenses", or "Nothing added yet" when the month lists nothing at all
 * ([nothingListed]). A month whose payments are all left out of spending (card bill payments, money in) says
 * "0 expenses". Also Month view (Family)'s.
 */
@Composable
internal fun monthCount(count: Int, nothingListed: Boolean): String =
    if (count == 0 && nothingListed) {
        stringResource(R.string.month_nothing_added)
    } else {
        pluralStringResource(R.plurals.month_category_count, count, count)
    }

/**
 * One category: its icon and name, how many expenses, the total and its share of the month. A category of the
 * person's own shows its own name and icon. Also Month view (Family)'s, in rupees. The total is in [currency], the month's.
 */
@Composable
internal fun CategoryRow(category: MonthCategory, currency: String = Expense.INR) {
    ExpenseRow(
        title = categoryName(category.category, category.custom),
        subtitle = pluralStringResource(R.plurals.month_category_count, category.count, category.count),
        amount = formatMoney(category.totalMinor, currency),
        meta = stringResource(R.string.month_category_percent, category.percent),
        icon = categoryIcon(category.category, category.custom),
        kind = ExpenseRowKind.Personal,
    )
}

/** No move between months (Remove animations). Also Month view (Family)'s. */
internal fun noMonthMove(): ContentTransform = ContentTransform(EnterTransition.None, ExitTransition.None, sizeTransform = null)

/**
 * The move to the next month ([forward]) or the previous one, by [axisPx] (30 dp); Start and End flip in RTL. Also Month
 * view (Family)'s.
 */
internal fun <S> AnimatedContentTransitionScope<S>.monthMove(forward: Boolean, axisPx: Int): ContentTransform {
    val towards = if (forward) SlideDirection.Start else SlideDirection.End
    val slide = Motion.Spring.Screen.spec(IntOffset.VisibilityThreshold)
    val offset = { full: Int -> if (full < 0) -axisPx else axisPx }
    return ContentTransform(
        targetContentEnter = slideIntoContainer(towards, slide, offset) +
            fadeIn(Motion.fade(Motion.FadeThrough.InMillis, delayMillis = Motion.FadeThrough.InDelayMillis)),
        initialContentExit = slideOutOfContainer(towards, slide, offset) + fadeOut(Motion.fade(Motion.FadeThrough.OutMillis)),
        sizeTransform = null,
    )
}
