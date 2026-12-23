package com.expenses.app.ui.screens.category

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.R
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CustomCategory
import com.expenses.app.data.repository.CustomCategoryRepository
import com.expenses.app.ui.components.SectionLabel
import com.expenses.app.ui.components.SettingRow
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.screens.payment.PaymentPage
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * What Categories (You > Categories, v0.3.3 27 and 28) shows.
 *
 * @param own the person's own categories, oldest first, each with how many expenses it has.
 * @param builtIn the spending categories that come with the app, in Choose category order; not editable. The income
 * categories (1.0.0 part I) are not listed: they are no place to put spending.
 */
@Immutable
data class CategoriesUiState(
    val own: List<OwnCategoryRow>,
    val builtIn: List<Category> = Category.spending,
)

/**
 * One category of the person's own on Categories: "Pets · 12 expenses · Edit".
 *
 * @param category the category.
 * @param expenseCount its expenses, added or waiting.
 */
@Immutable
data class OwnCategoryRow(val category: CustomCategory, val expenseCount: Int)

/** Everything the person can do on Categories. */
sealed interface CategoriesEvent {
    /** A row of their own (its "Edit", or anywhere on it): open Edit category. */
    data class Edit(val id: Long) : CategoriesEvent

    /** "New category": open New category. */
    data object New : CategoriesEvent

    /** The back button. */
    data object Back : CategoriesEvent
}

/**
 * Holds Categories: the person's own categories with their counts, live.
 *
 * @param categories the person's own categories.
 */
class CategoriesViewModel(categories: CustomCategoryRepository) : ViewModel() {
    /** The screen's state; null until the first read. */
    val state: StateFlow<CategoriesUiState?> =
        combine(categories.observeAll(), categories.observeExpenseCounts()) { own, counts ->
            CategoriesUiState(own = own.map { OwnCategoryRow(it, counts[it.id] ?: 0) })
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

/**
 * Categories (v0.3.3 27, and 28 with none of your own): YOUR OWN first, each row with its expense count and "Edit"
 * (the whole row opens Edit category), then the "New category" row; BUILT IN after it, with the line "These come with
 * the app and cannot be changed." and the built-in rows with their examples, which do nothing when tapped.
 *
 * @param state what to show; see [CategoriesUiState].
 * @param onEvent called with what the person did; see [CategoriesEvent].
 * @param modifier outer modifier. The screen fills the space it is given and keeps clear of the system bars.
 */
@Composable
fun CategoriesScreen(
    state: CategoriesUiState,
    onEvent: (CategoriesEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    PaymentPage(
        title = stringResource(R.string.category_list_title),
        onBack = { onEvent(CategoriesEvent.Back) },
        modifier = modifier,
    ) {
        SectionLabel(text = stringResource(R.string.category_your_own))
        if (state.own.isEmpty()) Note(stringResource(R.string.category_list_none_yet))
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s8)) {
            state.own.forEach { row -> OwnRow(row, onEdit = { onEvent(CategoriesEvent.Edit(row.category.id)) }) }
            NewCategoryRow(onClick = { onEvent(CategoriesEvent.New) })
        }
        SectionLabel(text = stringResource(R.string.category_list_built_in))
        Note(stringResource(R.string.category_list_built_in_note))
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s8)) {
            state.builtIn.forEach { category ->
                SettingRow(
                    title = stringResource(category.label),
                    subtitle = stringResource(category.examples),
                    icon = category.icon,
                )
            }
        }
    }
}

/** A row of the person's own: the whole row opens Edit category, so "Edit" and the row never do different things. */
@Composable
private fun OwnRow(row: OwnCategoryRow, onEdit: () -> Unit) {
    SettingRow(
        title = row.category.name,
        subtitle = if (row.expenseCount == 0) {
            stringResource(R.string.category_list_no_expenses)
        } else {
            pluralStringResource(R.plurals.category_list_expense_count, row.expenseCount, row.expenseCount)
        },
        icon = row.category.appIcon,
        onClick = onEdit,
        trailing = {
            AppText(
                text = stringResource(R.string.category_list_edit),
                style = AppTheme.type.bodyMStrong,
                color = AppTheme.colors.textBrand,
                modifier = Modifier.padding(end = Space.s4),
            )
        },
    )
}

/**
 * The "New category" row ("Name it and pick an icon", the plus icon) that ends the person's own categories on
 * Categories and on Choose category.
 *
 * @param onClick opens New category.
 */
@Composable
internal fun NewCategoryRow(onClick: () -> Unit) {
    SettingRow(
        title = stringResource(R.string.category_new_row_title),
        subtitle = stringResource(R.string.category_new_row_subtitle),
        icon = AppIcon.Plus,
        onClick = onClick,
    )
}

/** A line of explanation under a section label, in `Caption` and `color/text/secondary`. */
@Composable
private fun Note(text: String) {
    AppText(
        text = text,
        style = AppTheme.type.caption,
        color = AppTheme.colors.textSecondary,
        modifier = Modifier.fillMaxWidth(),
    )
}
