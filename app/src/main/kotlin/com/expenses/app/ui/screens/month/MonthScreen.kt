package com.expenses.app.ui.screens.month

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
import com.expenses.app.R
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import com.expenses.app.ui.format.categoryIcon
import com.expenses.app.ui.format.categoryName
import com.expenses.app.ui.theme.LocalReducedMotion
import com.expenses.app.ui.theme.Motion
import com.expenses.app.ui.motion.AnimatedItem
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.components.EmptyState
import com.expenses.app.ui.components.ExpenseRow
import com.expenses.app.ui.components.ExpenseRowKind
import com.expenses.app.ui.components.MonthCard
import com.expenses.app.ui.components.SectionLabel
import com.expenses.app.ui.components.TopBar
import com.expenses.app.ui.format.formatRupees
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.screens.activity.SectionExtraGap
import com.expenses.app.ui.screens.activity.activityDays
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space

/**
 * Month view (v0.3.3 00 to 04, 07): the top bar "Your month" with "Statistics" at its right (not for a month with nothing
 * in it), then the month card (round Previous and Next around the
 * month's name and its hint, what was spent and how many expenses), the spending per category with each one's share,
 * card bill payments apart as not counted (v0.3.3 31), then the month's payments by day. The card scrolls with the list;
 * the month before's total is not shown (Previous shows that month). Draws the whole screen, keeping clear of the system
 * bars, and scrolls.
 *
 * @param state what to show; see [MonthUiState].
 * @param modifier outer modifier. The screen fills the space it is given.
 * @param onEvent called with what the person tapped; see [MonthEvent].
 */
@Composable
fun MonthScreen(
    state: MonthUiState,
    modifier: Modifier = Modifier,
    onEvent: (MonthEvent) -> Unit = {},
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(AppTheme.colors.bgCanvas)
            .safeDrawingPadding(),
    ) {
        // "Statistics" at the right opens Statistics on this month; a month with nothing in it has none (v0.3.3 04).
        TopBar(
            title = stringResource(R.string.month_title),
            onBack = { onEvent(MonthEvent.Back) },
            actionLabel = stringResource(R.string.stats_title).takeIf { state.days.isNotEmpty() },
            onAction = { onEvent(MonthEvent.OpenStatistics) },
        )
        // Previous and Next: the new month (its card and list) slides in 30 dp from the side it comes from as it fades in, the old one
        // slides away the other way as it fades out (motion/spring/screen, fade-through).
        val reduced = LocalReducedMotion.current
        val axis = with(LocalDensity.current) { Motion.AxisDistance.roundToPx() }
        AnimatedContent(
            targetState = state,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = { if (reduced) noMonthMove() else monthMove(forward = targetState.month > initialState.month, axis) },
            contentKey = { it.month },
            label = "month",
        ) { shown ->
            // The month leaving is hidden from screen readers, so they read only the new one.
            val leaving = transition.targetState != EnterExitState.Visible
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (leaving) Modifier.semantics { hideFromAccessibility() } else Modifier),
                contentPadding = PaddingValues(horizontal = Space.s16, vertical = Space.s8),
                verticalArrangement = Arrangement.spacedBy(Space.s8),
            ) {
                item(key = "month-card") {
                    AnimatedItem {
                        MonthCard(
                            month = monthName(shown.month),
                            hint = monthHintText(shown.hint),
                            label = stringResource(R.string.month_spent),
                            amount = formatRupees(shown.spentMinor),
                            count = monthCount(shown.count, nothingListed = shown.days.isEmpty()),
                            canGoPrevious = shown.canGoPrevious,
                            canGoNext = shown.canGoNext,
                            onPrevious = { onEvent(MonthEvent.PreviousMonth) },
                            onNext = { onEvent(MonthEvent.NextMonth) },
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
                            CategoryRow(category)
                        }
                    }
                }
                if (shown.notCounted.isNotEmpty()) notCountedRows(shown.notCounted)
                activityDays(days = shown.days, onItemClick = { onEvent(MonthEvent.ItemClicked(it)) })
            }
        }
    }
}

/**
 * Card bill payments under their own heading, "Not counted" in place of a percent, and a line that says why (v0.3.3
 * 31-month-view-your-own-category-and-card-bill): 12 dp around the heading and the line, as around "By category".
 */
private fun LazyListScope.notCountedRows(rows: List<MonthCategory>) {
    item(key = "not-counted") {
        AnimatedItem {
            SectionLabel(
                text = stringResource(R.string.month_not_counted),
                modifier = Modifier.padding(vertical = SectionExtraGap),
            )
        }
    }
    items(rows, key = { "not-counted-${it.category}" }) { row ->
        AnimatedItem { NotCountedRow(row) }
    }
    item(key = "not-counted-note") {
        AnimatedItem {
            AppText(
                text = stringResource(R.string.month_not_counted_note),
                style = AppTheme.type.caption,
                color = AppTheme.colors.textSecondary,
                modifier = Modifier.fillMaxWidth().padding(top = SectionExtraGap),
            )
        }
    }
}

/** A category that is not spending: "Card bill · 1 payment · ₹24,300 · Not counted". */
@Composable
private fun NotCountedRow(row: MonthCategory) {
    ExpenseRow(
        title = stringResource(row.category.label),
        subtitle = pluralStringResource(R.plurals.month_not_counted_count, row.count, row.count),
        amount = formatRupees(row.totalMinor),
        meta = stringResource(R.string.month_not_counted_meta),
        icon = row.category.icon,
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
 * person's own shows its own name and icon. Also Month view (Family)'s.
 */
@Composable
internal fun CategoryRow(category: MonthCategory) {
    ExpenseRow(
        title = categoryName(category.category, category.custom),
        subtitle = pluralStringResource(R.plurals.month_category_count, category.count, category.count),
        amount = formatRupees(category.totalMinor),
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
