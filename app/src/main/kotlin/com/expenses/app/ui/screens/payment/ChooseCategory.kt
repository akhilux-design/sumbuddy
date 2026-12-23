package com.expenses.app.ui.screens.payment

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.R
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CategoryChoice
import com.expenses.app.data.category.CustomCategory
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.repository.ExpenseRepository
import com.expenses.app.ui.components.SectionLabel
import com.expenses.app.ui.components.SettingRow
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.icons.LineIcon
import com.expenses.app.ui.screens.category.NewCategoryRow
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.LocalAppHaptics
import com.expenses.app.ui.theme.Space
import com.expenses.parser.Direction
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * What Choose category (design 02-everyday/06-choose-category, v0.3.3 20, 21 and 101) shows.
 *
 * @param current the expense's category now, marked in the list, or null while it is read or when the expense is gone.
 * One of the person's own that was deleted meanwhile is Other.
 * @param done true once a category was chosen (and stored, unless it is a draft); the caller then goes back.
 * @param chosen the category chosen, once [done].
 * @param choices the built-in rows, in order: every spending category, or for a split (a group expense) every one but
 * Card bill, since a card bill payment is never split ([Category.forGroups]); for an income ([income]) the five income
 * categories and nothing else.
 * @param custom the person's own categories, oldest first, listed under YOUR OWN before "New category".
 * @param split true for a split (a group expense): the person's own category stays on their own row while the others
 * in the split see Other, so a line under YOUR OWN says so.
 * @param replaced the category the expense was in before, once [done], when the choice was stored and changed it; null
 * for a draft or the same category again. Expense detail then asks "Change the others too?" (v0.3.3 76).
 * @param income 1.0.0 part I (build/keep/v1.0.0/spec-I.md b6, design/spec/v1.0.0 I 296): the expense is money in with
 * an income category. The list is the five income categories; the person's own categories and "New category" are not
 * offered (an income is never one of the person's own, and never spending). A spending category is never offered here,
 * and an income category is never offered anywhere else.
 * @param canBeNotIncome true when its page has "Not income" (money in that was read and that the one rule counts): only
 * then a line under the list says so (W10 review, BW10-8). False for one typed by hand, paid back, borrowed, deleted or
 * in a currency not added, whose pages have no such button.
 */
data class ChooseCategoryUiState(
    val current: CategoryChoice? = null,
    val done: Boolean = false,
    val chosen: CategoryChoice? = null,
    val choices: List<Category> = Category.spending,
    val custom: List<CustomCategory> = emptyList(),
    val split: Boolean = false,
    val replaced: CategoryChoice? = null,
    val income: Boolean = false,
    val canBeNotIncome: Boolean = false,
)

/** Everything the person can do on Choose category. */
sealed interface ChooseCategoryEvent {
    /** The row of [choice] was tapped. */
    data class Chosen(val choice: CategoryChoice) : ChooseCategoryEvent

    /** "New category" was tapped: open New category, which hands the new one back. Handled by the caller. */
    data object NewCategory : ChooseCategoryEvent

    /** The back button was tapped. */
    data object Back : ChooseCategoryEvent
}

/**
 * Choose category for the expense [expenseId]. The choice is stored at once, so the screen that opened this one
 * (Add to expenses or Expense detail) shows it when the person comes back. With a [draft] (an edit on Expense
 * detail that is not saved yet) nothing is stored: the caller hands the choice back to the edit.
 *
 * @param expenseId the expense whose category is chosen.
 * @param draft the category picked so far in an unsaved edit, or null.
 * @param expenses where the expense is read.
 * @param customCategories the person's own categories (`CustomCategoryRepository.observeAll`).
 * @param added the currencies the person added, rupees among them (`CurrencyRepository.open`): an income in another one
 * is not counted.
 * @param store stores a choice that is not a draft ([CategoryWriter.store]: a split's goes through its group expense).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ChooseCategoryViewModel(
    private val expenseId: Long,
    private val draft: CategoryChoice?,
    private val expenses: ExpenseRepository,
    customCategories: Flow<List<CustomCategory>> = flowOf(emptyList()),
    added: Flow<Set<String>> = flowOf(setOf(Expense.INR)),
    private val store: suspend (expenseId: Long, choice: CategoryChoice) -> Unit = { id, choice ->
        expenses.setCategory(id, choice.category, choice.customId)
    },
) : ViewModel() {
    /** The choice once made, with the category it replaced (see [ChooseCategoryUiState.replaced]). */
    private data class Pick(val choice: CategoryChoice, val replaced: CategoryChoice?)

    private val chosen = MutableStateFlow<Pick?>(null)

    private val row = expenses.observe(expenseId)

    /** Whether Expense detail shows "Not income" for it: read, and counted by the one rule in a currency that is added. */
    private val canBeNotIncome: Flow<Boolean> = combine(row, added) { row, added ->
        row?.expense?.takeIf { it.source != ExpenseSource.MANUAL && it.currency in added }?.currency
    }
        .distinctUntilChanged()
        .flatMapLatest { currency -> currency?.let { expenses.observeIsIncome(expenseId, it) } ?: flowOf(false) }

    /** The screen's state. */
    val state: StateFlow<ChooseCategoryUiState> =
        combine(row, customCategories, chosen, canBeNotIncome) { row, custom, chosen, canBeNotIncome ->
            val split = row != null && (row.expense.groupExpenseId != null || row.expense.source == ExpenseSource.GROUP)
            val current = draft ?: row?.expense?.categoryChoice
            // 1.0.0 part I: money in with an income category picks among the income categories only.
            val income = row?.expense?.direction == Direction.CREDIT && current?.category?.isIncome == true
            ChooseCategoryUiState(
                // One of the person's own that is gone shows as its fallback, Other.
                current = current?.takeIf { c -> c.customId == null || custom.any { it.id == c.customId } }
                    ?: current?.let { CategoryChoice(it.category) },
                done = chosen != null,
                chosen = chosen?.choice,
                choices = when {
                    income -> Category.income
                    split -> Category.spending.filter { it.countsAsSpending }
                    else -> Category.spending
                },
                custom = if (income) emptyList() else custom,
                split = split,
                replaced = chosen?.replaced,
                income = income,
                canBeNotIncome = income && canBeNotIncome,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ChooseCategoryUiState())

    /** Handles what the person did. Back and New category are handled by the caller and ignored here. */
    fun onEvent(event: ChooseCategoryEvent) {
        when (event) {
            is ChooseCategoryEvent.Chosen -> viewModelScope.launch {
                // 1.0.0 part I: an income takes an income category and nothing else does (the repository refuses the
                // rest too); a choice from a list that changed under the tap is dropped.
                val row = expenses.get(expenseId)
                val income = row?.direction == Direction.CREDIT && (draft ?: row.categoryChoice).category.isIncome
                if (event.choice.category.isIncome != income || (income && event.choice.customId != null)) return@launch
                val before = if (draft == null) row?.categoryChoice else null
                if (draft == null) store(expenseId, event.choice)
                chosen.value = Pick(event.choice, before?.takeIf { it != event.choice })
            }
            ChooseCategoryEvent.NewCategory, ChooseCategoryEvent.Back -> Unit
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

/**
 * Choose category (design 02-everyday/06-choose-category, v0.3.3 20 and 21): every built-in category as a row with
 * its examples, then YOUR OWN: the person's own categories (name only) and "New category". For a split (101) Card bill
 * is left out, and a line under YOUR OWN says that the others in the split see Other for these. The current one has a
 * tick at the end, so it does not show by colour alone. A row shows the flat pressed overlay while pressed, and choosing
 * another category plays `haptic/selection`. On an income (1.0.0 part I, design/spec/v1.0.0 I 296) the rows are the five
 * income categories, YOUR OWN and "New category" are not shown, and while its page has "Not income" a line under the
 * list says how to make it plain money in.
 *
 * @param state what to show; see [ChooseCategoryUiState].
 * @param onEvent called with what the person did; see [ChooseCategoryEvent].
 * @param modifier outer modifier. The screen fills the space it is given and keeps clear of the system bars.
 */
@Composable
fun ChooseCategoryScreen(
    state: ChooseCategoryUiState,
    onEvent: (ChooseCategoryEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    PaymentPage(
        title = stringResource(R.string.payment_category_title),
        onBack = { onEvent(ChooseCategoryEvent.Back) },
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(Space.s12),
        ) {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s8)) {
                state.choices.forEach { category ->
                    ChoiceRow(
                        choice = CategoryChoice(category),
                        title = stringResource(category.label),
                        subtitle = stringResource(category.examples),
                        icon = category.icon,
                        state = state,
                        onEvent = onEvent,
                    )
                }
            }
            // I 296: no own categories on an income; "Not income" on its page is the way back to plain money in.
            if (!state.income) {
                OwnCategories(state, onEvent)
            } else if (state.canBeNotIncome) {
                AppText(
                    text = stringResource(R.string.income_category_plain_note),
                    style = AppTheme.type.bodyM,
                    modifier = Modifier.fillMaxWidth(),
                    color = AppTheme.colors.textSecondary,
                )
            }
            // Scrolled to the end, the last row stays 28 above the gesture bar, as v0.3.3 21 draws it (8 + 12 + 8).
            Spacer(modifier = Modifier.height(Space.s8))
        }
    }
}

/** YOUR OWN: the note for a split, the person's own categories and "New category". */
@Composable
private fun OwnCategories(state: ChooseCategoryUiState, onEvent: (ChooseCategoryEvent) -> Unit) {
    SectionLabel(text = stringResource(R.string.category_your_own))
    // The person's own category stays on their row of a split; the group expense says Other.
    if (state.split) {
        AppText(
            text = stringResource(R.string.category_your_own_split_note),
            style = AppTheme.type.caption,
            modifier = Modifier.fillMaxWidth(),
            color = AppTheme.colors.textSecondary,
        )
    }
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s8)) {
        state.custom.forEach { custom ->
            ChoiceRow(
                choice = CategoryChoice.custom(custom.id),
                title = custom.name,
                subtitle = "",
                icon = custom.appIcon,
                state = state,
                onEvent = onEvent,
            )
        }
        NewCategoryRow(onClick = { onEvent(ChooseCategoryEvent.NewCategory) })
    }
}

/** One category row, with the tick when it is the current one. */
@Composable
private fun ChoiceRow(
    choice: CategoryChoice,
    title: String,
    subtitle: String,
    icon: AppIcon,
    state: ChooseCategoryUiState,
    onEvent: (ChooseCategoryEvent) -> Unit,
) {
    val isCurrent = choice == state.current
    val haptics = LocalAppHaptics.current
    val currentLabel = stringResource(R.string.payment_category_current)
    SettingRow(
        title = title,
        subtitle = subtitle,
        modifier = Modifier.semantics { selected = isCurrent },
        icon = icon,
        onClick = {
            // A tick when the category changes; picking the current one again is not a change.
            if (!isCurrent) haptics.selection()
            onEvent(ChooseCategoryEvent.Chosen(choice))
        },
        trailing = if (isCurrent) {
            { LineIcon(icon = AppIcon.Check, tint = AppTheme.colors.textBrand, contentDescription = currentLabel) }
        } else {
            null
        },
    )
}
