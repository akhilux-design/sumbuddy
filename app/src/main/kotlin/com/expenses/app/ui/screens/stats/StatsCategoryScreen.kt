package com.expenses.app.ui.screens.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.expenses.app.R
import com.expenses.app.data.model.Expense
import com.expenses.app.ui.components.ExpenseRow
import com.expenses.app.ui.components.ExpenseRowKind
import com.expenses.app.ui.components.SectionLabel
import com.expenses.app.ui.components.StatTile
import com.expenses.app.ui.components.StatTilePair
import com.expenses.app.ui.components.TopBar
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.format.categoryName
import com.expenses.app.ui.format.formatCount
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.motion.AnimatedItem
import com.expenses.app.ui.screens.activity.ActivityItemId
import com.expenses.app.ui.screens.activity.SectionExtraGap
import com.expenses.app.ui.screens.activity.activityDays
import com.expenses.app.ui.screens.activity.label
import com.expenses.app.ui.screens.family.FamilyExpenseRow
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space

/**
 * One category's expenses in Statistics (v0.3.3 41), opened from its row: the category's name in the top bar, whose and
 * when ("Me · 1 to 27 Nov 2026"), the Spent and Expenses tiles, then the expenses by day as Activity lists them (a
 * family's or a group's as their pages do). Rows of the person's own open Expense detail.
 *
 * @param state what to show.
 * @param onBack leaves the screen.
 * @param onOpen called with a row that opens Expense detail.
 * @param modifier outer modifier. The screen fills the space it is given.
 */
@Composable
fun StatsCategoryScreen(
    state: StatsCategoryUiState,
    onBack: () -> Unit,
    onOpen: (StatsTarget) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(AppTheme.colors.bgCanvas)
            .safeDrawingPadding(),
    ) {
        TopBar(title = categoryName(state.category, state.custom), onBack = onBack)
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = Space.s16, vertical = Space.s8),
            verticalArrangement = Arrangement.spacedBy(Space.s8),
        ) {
            item(key = "whose") {
                val whose = when (state.scope) {
                    StatsScope.Me -> stringResource(R.string.stats_scope_me)
                    StatsScope.Family -> stringResource(R.string.stats_scope_family)
                    is StatsScope.Group -> state.scopeName.orEmpty()
                }
                AppText(
                    text = stringResource(R.string.stats_whose_when, whose, datesText(state.from, state.to)),
                    style = AppTheme.type.bodyM,
                    color = AppTheme.colors.textSecondary,
                )
            }
            item(key = "totals") {
                val spent = stringResource(R.string.stats_spent)
                val expenses = stringResource(R.string.stats_expenses)
                StatTilePair(
                    first = { StatTile(label = spent, value = formatMoney(state.totalMinor, state.currency)) },
                    second = { StatTile(label = expenses, value = formatCount(state.count)) },
                    modifier = Modifier.padding(top = SectionExtraGap),
                )
            }
            when (val days = state.days) {
                is StatsCategoryDays.Personal -> activityDays(days.days) { id ->
                    (id as? ActivityItemId.Expense)?.let { onOpen(StatsTarget.Expense(it.expenseId)) }
                }
                is StatsCategoryDays.Shared -> days.days.forEach { day ->
                    item(key = "day-${day.date}") {
                        AnimatedItem {
                            SectionLabel(text = day.date.label(), modifier = Modifier.padding(vertical = SectionExtraGap))
                        }
                    }
                    items(day.rows, key = { it.key }) { row -> AnimatedItem { SharedExpenseRow(row, onOpen) } }
                }
            }
        }
    }
}

/** A family expense as Month view (Family) draws it, or a group's as "Swiggy" / "Food · Rahul paid" / "₹450" / "Flat 302". */
@Composable
private fun SharedExpenseRow(row: SharedRow, onOpen: (StatsTarget) -> Unit) {
    when (row) {
        is SharedRow.FamilyItem -> FamilyExpenseRow(row = row.row, onOpen = { onOpen(StatsTarget.Expense(it)) })
        is SharedRow.GroupItem -> ExpenseRow(
            title = row.title,
            subtitle = stringResource(
                R.string.stats_row_paid,
                stringResource(row.category.label),
                if (row.paidByMe) stringResource(R.string.stats_you_paid) else stringResource(R.string.stats_someone_paid, row.payerName),
            ),
            // Groups are in rupees only (spec-G.md decision 7).
            amount = formatMoney(row.amountMinor, Expense.INR),
            meta = row.groupName,
            icon = row.category.icon,
            kind = ExpenseRowKind.Shared,
            onClick = if (row.opensDetail) ({ onOpen(StatsTarget.GroupExpense(row.groupExpenseId)) }) else null,
        )
    }
}
