package com.expenses.app.ui.screens.currency

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import com.expenses.app.R
import com.expenses.app.ui.components.AppInput
import com.expenses.app.ui.components.AppInputState
import com.expenses.app.ui.components.ChoiceDialog
import com.expenses.app.ui.components.EmptyState
import com.expenses.app.ui.components.SectionLabel
import com.expenses.app.ui.components.Tag
import com.expenses.app.ui.components.TagTone
import com.expenses.app.ui.components.TopBar
import com.expenses.app.ui.format.CurrencyInfo
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.motion.AnimatedOverlay
import com.expenses.app.ui.motion.OverlayScope
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space

/**
 * Add a currency (1.0.0 part G1, build/keep/v1.0.0/spec-G.md b3, b4; design/spec/v1.0.0 G 188 to G 192), in the look of
 * 04-you/33 with the search field of 02-everyday/205: the Top Bar "Add a currency" with Back; the search field ("Search
 * by name, code or country"); then SUGGESTED and ALL CURRENCIES (G 188), or what the search finds with no labels
 * (G 189), or "No currency matches “xyz”" (G 190). Each row: the Currency Tile, the name, the code and how 1,234.50 looks
 * ("USD · $1,234.50"); a currency already added has the Tag "ADDED" and opens nothing. A tap on another asks "Keep US
 * dollars apart?" (G 191, G 192 with the payments that move).
 *
 * @param state what the screen shows.
 * @param onEvent gets every [AddCurrencyEvent].
 * @param onBack Back in the top bar.
 */
@Composable
fun AddCurrencyScreen(
    state: AddCurrencyUiState,
    onEvent: (AddCurrencyEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(AppTheme.colors.bgCanvas)
            .safeDrawingPadding(),
    ) {
        TopBar(title = stringResource(R.string.currency_add_title), onBack = onBack)
        LazyColumn(
            state = rememberLazyListState(),
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = Space.s16, top = Space.s8, end = Space.s16, bottom = Space.s8),
        ) {
            item(key = "search") { SearchField(query = state.query, onQuery = { onEvent(AddCurrencyEvent.Search(it)) }) }
            when (val list = state.list) {
                is AddCurrencyList.Browse -> {
                    section(R.string.currency_add_suggested, "suggested", list.suggested, onEvent)
                    section(R.string.currency_add_all, "all", list.all, onEvent)
                }
                is AddCurrencyList.Found -> rows("found", list.rows, onEvent, firstGap = Space.s12)
                is AddCurrencyList.NoMatch -> item(key = "none") {
                    EmptyState(
                        icon = AppIcon.Search,
                        title = stringResource(R.string.currency_add_none_title, list.query),
                        body = stringResource(R.string.currency_add_none_body),
                        modifier = Modifier.padding(top = Space.s12),
                    )
                }
            }
        }
    }
    AnimatedOverlay(state.asking) { ask -> KeepApartDialog(ask, onEvent, this) }
}

/** The search field: label "Search", the magnifier at the end; it keeps its focused look while a search is typed (G 189). */
@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    AppInput(
        value = query,
        onValueChange = onQuery,
        label = stringResource(R.string.currency_add_search_label),
        modifier = Modifier.fillMaxWidth(),
        placeholder = stringResource(R.string.currency_add_search_hint),
        state = if (query.isEmpty()) AppInputState.Default else AppInputState.Focused,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
        trailingIcon = AppIcon.Search,
    )
}

/** A section label (12 under what is above it) and its rows, when there are any. */
private fun LazyListScope.section(label: Int, key: String, rows: List<AddCurrencyRow>, onEvent: (AddCurrencyEvent) -> Unit) {
    if (rows.isEmpty()) return
    item(key = "label-$key") { SectionLabel(text = stringResource(label), modifier = Modifier.padding(top = Space.s12)) }
    rows(key, rows, onEvent, firstGap = Space.s12)
}

/** [rows], 8 apart, the first [firstGap] under what is above it. */
private fun LazyListScope.rows(key: String, rows: List<AddCurrencyRow>, onEvent: (AddCurrencyEvent) -> Unit, firstGap: Dp) {
    itemsIndexed(rows, key = { _, row -> "$key-${row.code}" }) { index, row ->
        AddRow(row = row, onEvent = onEvent, modifier = Modifier.padding(top = if (index == 0) firstGap else Space.s8))
    }
}

/** One currency: a button when it can be added; one read-only item, with the Tag "ADDED", when it is added. */
@Composable
private fun AddRow(row: AddCurrencyRow, onEvent: (AddCurrencyEvent) -> Unit, modifier: Modifier = Modifier) {
    val resources = LocalResources.current
    CurrencyRow(
        code = row.code,
        title = row.name,
        subtitle = addRowDetail(resources, row.code),
        look = CurrencyRowLook.Card,
        modifier = modifier,
        interaction = if (row.added) {
            Modifier.semantics(mergeDescendants = true) { }
        } else {
            Modifier.clickable(role = Role.Button) { onEvent(AddCurrencyEvent.Choose(row.code)) }
        },
    ) {
        if (row.added) Tag(label = stringResource(R.string.currency_add_added), tone = TagTone.Neutral)
    }
}

/**
 * "Keep US dollars apart?" (G 191; G 192 with "3 card payments in US dollars from your bank messages move here."): the
 * app's confirm dialog with the 3D coins (DG2), "Add US dollars" and "Cancel".
 */
@Composable
private fun KeepApartDialog(ask: KeepApartAsk, onEvent: (AddCurrencyEvent) -> Unit, overlay: OverlayScope) {
    KeepApartDialog(ask, onConfirm = { onEvent(AddCurrencyEvent.ConfirmAdd) }, onDismiss = { onEvent(AddCurrencyEvent.CancelAdd) }, overlay)
}

/**
 * "Keep US dollars apart?" (b4, G 191, G 192) wherever a currency is added: Add a currency, and 1.0.0 S18's "Add US
 * dollars" on Expense detail (G 221) and Needs review (G 228).
 */
@Composable
internal fun KeepApartDialog(ask: KeepApartAsk, onConfirm: () -> Unit, onDismiss: () -> Unit, overlay: OverlayScope) {
    val plural = CurrencyInfo.of(ask.code).namePlural
    ChoiceDialog(
        icon = AppIcon.Coins,
        title = stringResource(R.string.currency_keep_apart_title, plural),
        body = keepApartBody(LocalResources.current, ask.code, ask.moving),
        confirmLabel = stringResource(R.string.currency_keep_apart_add, plural),
        dismissLabel = stringResource(R.string.currency_cancel),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        overlay = overlay,
    )
}
