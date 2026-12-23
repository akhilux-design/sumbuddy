package com.expenses.app.ui.screens.activity

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import com.expenses.app.R
import com.expenses.app.data.model.Expense
import com.expenses.app.ui.motion.AnimatedItem
import com.expenses.app.ui.motion.FadeThroughContent
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.AppChip
import com.expenses.app.ui.components.AppInput
import com.expenses.app.ui.components.AppInputState
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.EmptyState
import com.expenses.app.ui.components.RoundIconButton
import com.expenses.app.ui.components.StatTile
import com.expenses.app.ui.components.StatTilePair
import com.expenses.app.ui.components.TabHeader
import com.expenses.app.ui.components.buttonReadAs
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.components.incomeLineAmount
import com.expenses.app.ui.components.touchOverhang
import com.expenses.app.ui.format.currencyTag
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.format.spokenMoneyText
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Radius
import com.expenses.app.ui.theme.Space
import com.expenses.app.ui.screens.currency.currencyWords
import java.time.format.DateTimeFormatter

/**
 * The Activity tab: the title with an add button, what was spent this month, and either the payments grouped by
 * day under a row of filters or, before anything is added, an empty state. Matches
 * design/spec/screens/02-everyday/16-activity.json and 17-activity-empty.json. It draws only what lies between
 * the status bar and the bottom navigation, and the whole body scrolls.
 *
 * Search (v0.3.3 suggestion 2): once something is listed, a round search button sits beside "+ Add" (73). It swaps the
 * two tiles for the Search field with the keyboard up (72); the chips stay and narrow the results, and a line under
 * them says how many match and what they count for the person. Nothing found shows "No payments match" with "Clear
 * search" (74). Back closes search and brings the tiles back.
 *
 * Income (1.0.0 part I, build/keep/v1.0.0/spec-I.md b12; design/spec/v1.0.0 I 275 to I 278): the Income chip lists the
 * money in that counts as income, of every month, with one tile, "Income in Nov", in the tiles' place; with none yet, "No
 * income yet" and "Add income".
 *
 * @param state what to show; see [ActivityUiState].
 * @param modifier outer modifier. The screen fills the space it is given.
 * @param contentPadding space to keep clear, from the shell: the top is kept above the title, the bottom is added
 * at the end of the list so the last row can scroll out from under the bottom navigation.
 * @param onEvent called with what the user tapped; see [ActivityEvent].
 * @param listState the list's scroll position, given by the route so a new currency starts at the top (W9 review, BW9-17).
 */
@Composable
fun ActivityScreen(
    state: ActivityUiState,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    onEvent: (ActivityEvent) -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
) {
    val filterScroll = rememberScrollState()
    val searching = state.search != null && state.content is ActivityContent.Days
    BackHandler(enabled = searching) { onEvent(ActivityEvent.SearchClosed) }
    // Set by the search button: the field takes the cursor (and the keyboard comes up) once it shows, not again after
    // a rotation or on coming back from a payment.
    var focusSearch by rememberSaveable { mutableStateOf(false) }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(
            start = Space.s16,
            top = contentPadding.calculateTopPadding() + Space.s8,
            end = Space.s16,
            bottom = contentPadding.calculateBottomPadding() + Space.s8,
        ),
        verticalArrangement = Arrangement.spacedBy(Space.s8),
    ) {
        item(key = "top") {
            AnimatedItem {
                ActivityTop(
                    state = state,
                    filterScroll = filterScroll,
                    focusSearch = focusSearch,
                    onSearchFocused = { focusSearch = false },
                    onEvent = { event ->
                        if (event == ActivityEvent.SearchClicked) focusSearch = true
                        onEvent(event)
                    },
                )
            }
        }
        when (val content = state.content) {
            ActivityContent.Empty -> item(key = "empty") {
                AnimatedItem {
                    EmptyState(
                        icon = AppIcon.Receipt,
                        title = stringResource(R.string.activity_empty_title),
                        // 1.0.0 part G5 (G 207): in another currency the words say where its payments show.
                        body = if (state.currency == Expense.INR) {
                            stringResource(R.string.activity_empty_body)
                        } else {
                            stringResource(R.string.currency_activity_empty_body, currencyWords(state.currency))
                        },
                        modifier = Modifier.padding(top = SectionExtraGap),
                        action = {
                            AppButton(
                                label = stringResource(R.string.activity_empty_action),
                                onClick = { onEvent(ActivityEvent.AddByHandClicked) },
                                style = ButtonStyle.Secondary,
                                size = ButtonSize.Medium,
                            )
                        },
                    )
                }
            }

            is ActivityContent.Days -> if (content.days.isEmpty() && state.search?.found != null) {
                item(key = "search-empty") {
                    AnimatedItem {
                        SearchEmpty(
                            filter = content.selectedFilter,
                            query = state.search.query,
                            currency = state.currency,
                            onClear = { onEvent(ActivityEvent.SearchCleared) },
                        )
                    }
                }
            } else if (content.days.isEmpty() && content.selectedFilter == ActivityFilter.Income) {
                item(key = "income-empty") {
                    AnimatedItem { IncomeEmpty(currency = state.currency, onAdd = { onEvent(ActivityEvent.AddIncomeClicked) }) }
                }
            } else if (content.days.isEmpty()) {
                item(key = "filter-empty") {
                    AnimatedItem {
                        EmptyState(
                            icon = AppIcon.Search,
                            title = stringResource(R.string.activity_filter_empty_title),
                            body = stringResource(R.string.activity_filter_empty_body),
                            modifier = Modifier.padding(top = SectionExtraGap),
                        )
                    }
                }
            } else {
                activityDays(days = content.days, onItemClick = { onEvent(ActivityEvent.ItemClicked(it)) })
            }
        }
    }
}

/**
 * The part above the list, 12dp apart: the header (with the search button once there is a list), the month numbers (this
 * month's income alone while the Income chip is on) or, while searching, the Search field in their place, then, when
 * there is a list, the filters, and while a search has found something, the line that says how much.
 *
 * @param focusSearch true to put the cursor in the Search field when it shows.
 * @param onSearchFocused called once the cursor was put there.
 */
@Composable
private fun ActivityTop(
    state: ActivityUiState,
    filterScroll: ScrollState,
    focusSearch: Boolean,
    onSearchFocused: () -> Unit,
    onEvent: (ActivityEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val content = state.content
    val search = state.search?.takeIf { content is ActivityContent.Days }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s12)) {
        val searchLabel = stringResource(R.string.activity_search_open)
        TabHeader(
            title = stringResource(R.string.activity_title),
            currencyTag = currencyTag(state.currency),
            actionLabel = stringResource(R.string.activity_add),
            onAction = { onEvent(ActivityEvent.AddClicked) },
            actionDescription = stringResource(R.string.activity_add_spoken),
            extraAction = if (content is ActivityContent.Days && search == null) {
                {
                    RoundIconButton(
                        icon = AppIcon.Search,
                        description = searchLabel,
                        onClick = { onEvent(ActivityEvent.SearchClicked) },
                    )
                }
            } else {
                null
            },
        )
        // Keyed by what shows (the field, the income tile, the month's tiles), so the field leaving shows its own last text
        // while it fades.
        FadeThroughContent(
            targetState = search to state.showsIncome,
            contentKey = { (open, income) -> if (open != null) "search" else income },
        ) { (open, income) ->
            when {
                open != null -> ActivitySearchField(
                    query = open.query,
                    focus = focusSearch,
                    onFocused = onSearchFocused,
                    onQueryChange = { onEvent(ActivityEvent.SearchChanged(it)) },
                )
                income -> IncomeStat(state = state, onClick = { onEvent(ActivityEvent.MonthClicked) })
                else -> ActivityStats(state = state, onClick = { onEvent(ActivityEvent.MonthClicked) })
            }
        }
        if (content is ActivityContent.Days) {
            ActivityFilters(
                filters = state.filters,
                selected = content.selectedFilter,
                scrollState = filterScroll,
                onSelect = { onEvent(ActivityEvent.FilterSelected(it)) },
            )
        }
        val found = search?.found
        if (found != null && found.count > 0) {
            // "+₹85,000 in all" is read "plus ₹85,000 in all".
            val spoken = if (found.income) found.text(state.currency, spoken = true) else null
            AppText(
                text = found.text(state.currency),
                style = AppTheme.type.bodyM,
                color = AppTheme.colors.textSecondary,
                // Said again as the person types, wherever the screen reader is.
                modifier = Modifier
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .then(if (spoken != null) Modifier.semantics { contentDescription = spoken } else Modifier),
            )
        }
    }
}

/**
 * The Search field in the tiles' place (72): label "Search", the search icon at its end, and the focused look for as
 * long as search is open (the green outline says the list is narrowed), with the keyboard's Search key closing the
 * keyboard.
 *
 * @param query what is typed.
 * @param focus true to put the cursor in the field (and bring the keyboard up) as it shows.
 * @param onFocused called once that was done.
 * @param onQueryChange called with the new text as the person types.
 */
@Composable
private fun ActivitySearchField(
    query: String,
    focus: Boolean,
    onFocused: () -> Unit,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    if (focus) {
        LaunchedEffect(Unit) {
            focusRequester.requestFocus()
            onFocused()
        }
    }
    AppInput(
        value = query,
        onValueChange = onQueryChange,
        label = stringResource(R.string.activity_search_label),
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(focusRequester),
        placeholder = stringResource(R.string.activity_search_hint),
        state = AppInputState.Focused,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
        trailingIcon = AppIcon.Search,
    )
}

/**
 * "3 expenses match · ₹750 in all" (72), or only "2 expenses match" when they count for nothing; the total in [currency],
 * the open one. 1.0.0 part I (I 278), under the Income chip: "1 income payment matches · +₹85,000 in all".
 *
 * @param spoken true for what screen readers say for the income line: "plus ₹85,000", never "plus sign".
 */
@Composable
private fun ActivityFound.text(currency: String, spoken: Boolean = false): String {
    val matches = pluralStringResource(if (income) R.plurals.activity_search_income_count else R.plurals.activity_search_count, count, count)
    if (countedPaise <= 0) return matches
    val amount = formatMoney(countedPaise, currency)
    val total = when {
        !income -> amount
        spoken -> stringResource(R.string.income_amount_spoken, spokenMoneyText(amount))
        else -> stringResource(R.string.income_amount_plus, amount)
    }
    return stringResource(R.string.activity_search_count_total, matches, total)
}

/**
 * Nothing matches the search (74): "No payments match", a line that names the chip so the person sees why, and "Clear
 * search", which empties the field and shows every payment again. 1.0.0 part G5 (G 208): in another [currency] than
 * rupees the line names the currency instead, so nobody thinks a rupee payment is gone ("Nothing in US dollars matches
 * “uber”."): search looks only in the open currency (R11).
 */
@Composable
private fun SearchEmpty(filter: ActivityFilter, query: String, currency: String, onClear: () -> Unit, modifier: Modifier = Modifier) {
    EmptyState(
        icon = AppIcon.Search,
        title = stringResource(R.string.activity_search_empty_title),
        body = if (currency == Expense.INR) {
            stringResource(R.string.activity_search_empty_body, filter.label(), query.trim())
        } else {
            stringResource(R.string.currency_activity_search_empty_body, currencyWords(currency), query.trim())
        },
        modifier = modifier.padding(top = SectionExtraGap),
        action = {
            AppButton(
                label = stringResource(R.string.activity_search_clear),
                onClick = onClear,
                style = ButtonStyle.Secondary,
                size = ButtonSize.Medium,
            )
        },
    )
}

/**
 * 1.0.0 part I (I 277): the Income chip is on and nothing counts as income in [currency] yet, in any month: "No income
 * yet" ("No income in US dollars yet"), what will show here, and "Add income", which opens Add expense on Income.
 */
@Composable
private fun IncomeEmpty(currency: String, onAdd: () -> Unit, modifier: Modifier = Modifier) {
    EmptyState(
        icon = AppIcon.Sprout,
        title = if (currency == Expense.INR) {
            stringResource(R.string.activity_income_empty_title)
        } else {
            stringResource(R.string.activity_income_empty_title_currency, currencyWords(currency))
        },
        body = stringResource(R.string.activity_income_empty_body),
        modifier = modifier.padding(top = SectionExtraGap),
        action = {
            AppButton(
                label = stringResource(R.string.activity_income_empty_action),
                onClick = onAdd,
                style = ButtonStyle.Secondary,
                size = ButtonSize.Medium,
            )
        },
    )
}

/**
 * 1.0.0 part I (I 276, I 277): "Income in Nov" alone, across the width, in the month tiles' place while the Income chip is
 * on: what counted as income this month ("+₹87,000", "₹0" for none). It opens Month view, as they do. Screen readers read
 * "Income in November, ₹87,000", without the "plus": the figure follows its own label.
 */
@Composable
private fun IncomeStat(state: ActivityUiState, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    val short = remember(locale) { DateTimeFormatter.ofPattern("MMM", locale) }
    val full = remember(locale) { DateTimeFormatter.ofPattern("LLLL", locale) }
    val spoken = stringResource(R.string.activity_stat_income_spoken, state.month.format(full), formatMoney(state.incomePaise, state.currency))
    StatTile(
        label = stringResource(R.string.activity_stat_income, state.month.format(short)),
        value = incomeLineAmount(state.incomePaise, state.currency),
        modifier = modifier
            .fillMaxWidth()
            .buttonReadAs(spokenMoneyText(spoken), onClickLabel = stringResource(R.string.activity_open_month), onClick = onClick)
            .clip(RoundedCornerShape(Radius.lg))
            .clickable(role = Role.Button, onClick = onClick),
    )
}

/**
 * The two month tiles side by side, 12dp apart, kept the same height when one of them wraps. Each opens Month view.
 * 1.0.0 part G5 (G 206, G 207): in another currency "Spent in Nov" alone, across the width (splits are in rupees).
 */
@Composable
private fun ActivityStats(state: ActivityUiState, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { DateTimeFormatter.ofPattern("MMM", locale) }
    val spentLabel = stringResource(R.string.activity_stat_spent, state.month.format(formatter))
    val splitsLabel = stringResource(R.string.activity_stat_from_splits)
    val openLabel = stringResource(R.string.activity_open_month)
    val tileModifier = Modifier
        .clip(RoundedCornerShape(Radius.lg))
        .clickable(onClickLabel = openLabel, role = Role.Button, onClick = onClick)
    if (!state.showsFromSplits) {
        StatTile(
            label = spentLabel,
            value = formatMoney(state.spentPaise, state.currency),
            modifier = modifier.fillMaxWidth().then(tileModifier),
        )
        return
    }
    StatTilePair(
        modifier = modifier,
        first = { StatTile(label = spentLabel, value = formatMoney(state.spentPaise, state.currency), modifier = tileModifier) },
        second = {
            StatTile(label = splitsLabel, value = formatMoney(state.fromSplitsPaise, state.currency), modifier = tileModifier)
        },
    )
}

/**
 * The filter chips, 4dp apart. They do not all fit, so the row scrolls sideways; as the design draws it (I 275), it runs on
 * to the edges of the screen, past the list's 16dp margins, where the chip that does not fit is cut.
 */
@Composable
private fun ActivityFilters(
    filters: List<ActivityFilter>,
    selected: ActivityFilter,
    scrollState: ScrollState,
    onSelect: (ActivityFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .touchOverhang(horizontal = Space.s16, vertical = Space.s0)
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .selectableGroup()
            .padding(horizontal = Space.s16),
        horizontalArrangement = Arrangement.spacedBy(Space.s4),
    ) {
        filters.forEach { filter ->
            AppChip(
                label = filter.label(),
                selected = filter == selected,
                onClick = { onSelect(filter) },
                role = Role.Tab,
            )
        }
    }
}

@Composable
private fun ActivityFilter.label(): String = stringResource(
    when (this) {
        ActivityFilter.All -> R.string.activity_filter_all
        ActivityFilter.Me -> R.string.activity_filter_me
        ActivityFilter.Family -> R.string.activity_filter_family
        ActivityFilter.Splits -> R.string.activity_filter_splits
        ActivityFilter.Income -> R.string.activity_filter_income
        ActivityFilter.Ignored -> R.string.activity_filter_ignored
    },
)
