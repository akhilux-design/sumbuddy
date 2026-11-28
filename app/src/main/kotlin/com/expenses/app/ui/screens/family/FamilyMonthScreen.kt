package com.expenses.app.ui.screens.family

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
import androidx.compose.ui.res.stringResource
import com.expenses.app.R
import com.expenses.app.ui.components.MonthCard
import com.expenses.app.ui.components.SectionLabel
import com.expenses.app.ui.components.TopBar
import com.expenses.app.ui.format.formatRupees
import com.expenses.app.ui.motion.AnimatedItem
import com.expenses.app.ui.screens.activity.SectionExtraGap
import com.expenses.app.ui.screens.activity.label
import com.expenses.app.ui.screens.month.CategoryRow
import com.expenses.app.ui.screens.month.MonthSwipe
import com.expenses.app.ui.screens.month.MonthsBeside
import com.expenses.app.ui.screens.month.monthCount
import com.expenses.app.ui.screens.month.monthHintText
import com.expenses.app.ui.screens.month.monthName
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space

/**
 * Month view (Family) (v0.3.3 03-month-view-family, 05 nothing yet): the top bar "Family month", the month card (round
 * Previous and Next around the month's name and its hint, "Family spent" and how many expenses), By person, By category
 * with each one's share, then every family expense of the month by day (Kind=Shared, Meta "Family"). The person's own
 * rows open Expense detail; the partner's are not tappable. A month with nothing has the "Nothing in the family month
 * yet" card. Months move as Month view's do, by Previous and Next or a sideways swipe of the page (v0.3.3 83), and the
 * card scrolls with the list. The month before's total is not shown (Previous shows that month).
 *
 * @param state what to show.
 * @param onEvent called with what the person tapped.
 * @param modifier outer modifier. The screen fills the space it is given.
 * @param beside the months on either side, read ahead for the swipe.
 */
@Composable
fun FamilyMonthScreen(
    state: FamilyMonthUiState,
    modifier: Modifier = Modifier,
    beside: MonthsBeside<FamilyMonthUiState> = MonthsBeside(),
    onEvent: (FamilyMonthEvent) -> Unit = {},
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(AppTheme.colors.bgCanvas)
            .safeDrawingPadding(),
    ) {
        // The chart icon and "Statistics" at the right open Statistics on Family for this month; none for a month with
        // nothing (v0.3.3 03, 05).
        TopBar(
            title = stringResource(R.string.family_month_title),
            onBack = { onEvent(FamilyMonthEvent.Back) },
            actionLabel = stringResource(R.string.stats_title).takeIf { state.days.isNotEmpty() },
            actionIcon = R.drawable.ic_chart_line,
            onAction = { onEvent(FamilyMonthEvent.OpenStatistics) },
        )
        MonthSwipe(
            shown = state,
            beside = beside,
            month = { it.month },
            canGoPrevious = state.canGoPrevious,
            canGoNext = state.canGoNext,
            onPrevious = { onEvent(FamilyMonthEvent.PreviousMonth) },
            onNext = { onEvent(FamilyMonthEvent.NextMonth) },
            label = "familyMonth",
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) { shown, active ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = Space.s16, vertical = Space.s8),
                verticalArrangement = Arrangement.spacedBy(Space.s8),
            ) {
                monthItems(shown, onEvent = if (active) onEvent else { _ -> })
            }
        }
    }
}

/** The month's parts: 12dp between the parts and 8dp between the rows of one part, as 03 draws them. */
private fun LazyListScope.monthItems(state: FamilyMonthUiState, onEvent: (FamilyMonthEvent) -> Unit) {
    item(key = "month-card") {
        AnimatedItem {
            MonthCard(
                month = monthName(state.month),
                hint = monthHintText(state.hint),
                label = stringResource(R.string.family_month_spent),
                amount = formatRupees(state.totalMinor),
                count = monthCount(state.count, nothingListed = state.days.isEmpty()),
                canGoPrevious = state.canGoPrevious,
                canGoNext = state.canGoNext,
                onPrevious = { onEvent(FamilyMonthEvent.PreviousMonth) },
                onNext = { onEvent(FamilyMonthEvent.NextMonth) },
            )
        }
    }
    item(key = "by-person") { AnimatedItem { Label(stringResource(R.string.home_family_by_person)) } }
    item(key = "people") { AnimatedItem { FamilyPeople(state.people) } }
    if (state.categories.isNotEmpty()) {
        item(key = "by-category") { AnimatedItem { Label(stringResource(R.string.month_by_category)) } }
        items(state.categories, key = { "category-${it.category}" }) { category -> AnimatedItem { CategoryRow(category) } }
    }
    if (state.days.isEmpty()) {
        item(key = "empty") { AnimatedItem { FamilyEmptyCard(modifier = Modifier.padding(top = SectionExtraGap)) } }
    }
    state.days.forEach { day ->
        item(key = "day-${day.date}") { AnimatedItem { Label(day.date.label()) } }
        items(day.rows, key = { "row-${it.groupExpenseId}" }) { row ->
            AnimatedItem { FamilyExpenseRow(row = row, onOpen = { onEvent(FamilyMonthEvent.RowTapped(it)) }) }
        }
    }
}

/** A section label with the extra space that makes 12dp around it in the 8dp list. */
@Composable
private fun Label(text: String) {
    SectionLabel(text = text, modifier = Modifier.padding(vertical = SectionExtraGap))
}
