package com.expenses.app.ui.screens.payment

import androidx.annotation.StringRes
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import com.expenses.app.R
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CategoryChoice
import com.expenses.app.data.category.CustomCategory
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.AppChip
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.EmptyState
import com.expenses.app.ui.components.SectionLabel
import com.expenses.app.ui.components.SurfaceCard
import com.expenses.app.ui.components.SurfaceCardStyle
import com.expenses.app.ui.components.Tag
import com.expenses.app.ui.components.TagTone
import com.expenses.app.ui.components.TextWithTag
import com.expenses.app.ui.components.TitleBar
import com.expenses.app.ui.components.TopBar
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.format.categoryName
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space

// Layout pieces the payment screens share. They are made of the shared components and add no look of their own.

/** How many categories Add to expenses shows as chips before "More", as in the design. */
private const val QuickCategoryCount = 3

/**
 * The frame of a payment screen, as in the design: the top bar, a body that scrolls (16dp at the sides, 8dp above
 * and below, 12dp between the parts) and a footer pinned to the bottom (16dp above, 8dp below, 12dp between
 * buttons). The frame keeps clear of the system bars and of the keyboard, so the footer rises above the keyboard.
 *
 * @param title the screen's title in the top bar.
 * @param onBack called by the back button; null hides it.
 * @param modifier outer modifier. The frame fills the space it is given.
 * @param actionLabel text of the top bar's action, or null for none.
 * @param onAction called when the action is tapped, or null for none.
 * @param footer the buttons at the bottom, or null for no footer.
 * @param currencyTag 1.0.0: the open currency's code under the title while it is not rupees (Review payments,
 * build/keep/v1.0.0/plan-1.0.md 2.7), else null; see [TopBar].
 * @param scrollState the body's scroll position, for a caller that sets it (a preview drawn at the end of the page).
 * @param tab 1.0.0 part J (spec-J.md R14 to R18): the padding `MainScaffold` gives the page of a tab, when this is one
 * (the Add tab); null for a page of its own. In a tab the bar holds the title alone ([TitleBar]) and the footer sits right
 * above the bottom navigation, or, while the keyboard covers that, right above the keyboard.
 * @param titleSpoken in a tab: what screen readers say for [title] when it is more than what is written, else null.
 * @param body the content of the scrolling body, top to bottom.
 */
@Composable
internal fun PaymentPage(
    title: String?,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    currencyTag: String? = null,
    scrollState: ScrollState = rememberScrollState(),
    tab: PaddingValues? = null,
    titleSpoken: String? = null,
    body: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(AppTheme.colors.bgCanvas)
            .then(if (tab == null) Modifier.safeDrawingPadding() else Modifier.tabPadding(tab)),
    ) {
        if (title != null && tab != null) {
            TitleBar(title = title, spoken = titleSpoken ?: title)
        } else if (title != null) {
            TopBar(title = title, onBack = onBack, actionLabel = actionLabel, onAction = onAction, currencyTag = currencyTag)
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(horizontal = Space.s16, vertical = Space.s8),
            verticalArrangement = Arrangement.spacedBy(Space.s12),
            content = body,
        )
        if (footer != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AppTheme.colors.bgCanvas)
                    .padding(start = Space.s16, top = Space.s16, end = Space.s16, bottom = Space.s8),
                verticalArrangement = Arrangement.spacedBy(Space.s12),
                content = footer,
            )
        }
    }
}

/**
 * Keeps a page in a tab clear of the status bar, of whatever lies at the screen's sides, and of the higher of the bottom
 * navigation and the keyboard, as [tab] (`MainScaffold`'s padding) and the phone say. The keyboard covers the bar, so the
 * two never add up.
 */
@Composable
private fun Modifier.tabPadding(tab: PaddingValues): Modifier = this
    .padding(top = tab.calculateTopPadding())
    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
    .windowInsetsPadding(WindowInsets(bottom = tab.calculateBottomPadding()).union(WindowInsets.ime.only(WindowInsetsSides.Bottom)))

/**
 * The centred block at the top of Add to expenses and Expense detail: a tag saying where the payment came from,
 * the amount in `Amount/L` and the line with when and how it was paid.
 *
 * @param tag the tag's text, for example "From SMS".
 * @param tagTone the tag's colours.
 * @param amount the formatted amount, "₹450".
 * @param caption the line under it, "Today 9:12 · HDFC card ••4521".
 * @param line one more line under the caption in Body/M, or null for none: "Paid to Priya Nair" on Lent to a friend
 * (design/spec/screens/02-everyday 254).
 * @param amountSpoken what screen readers say for [amount] when it differs from what is written (1.0.0 part I: an
 * income's "+₹12,000" is said "plus ₹12,000", never "plus sign"); null reads it as written.
 */
@Composable
internal fun AmountHeader(
    tag: String,
    tagTone: TagTone,
    amount: String,
    caption: String,
    line: String? = null,
    amountSpoken: String? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(vertical = Space.s4),
        verticalArrangement = Arrangement.spacedBy(Space.s4),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Tag(label = tag, tone = tagTone, maxLines = 2)
        AppText(
            text = amount,
            style = AppTheme.type.amountL,
            modifier = if (amountSpoken == null) Modifier else Modifier.clearAndSetSemantics { contentDescription = amountSpoken },
            textAlign = TextAlign.Center,
        )
        AppText(
            text = caption,
            style = AppTheme.type.caption,
            color = AppTheme.colors.textSecondary,
            textAlign = TextAlign.Center,
        )
        if (line != null) {
            AppText(text = line, style = AppTheme.type.bodyM, color = AppTheme.colors.textSecondary, textAlign = TextAlign.Center)
        }
    }
}

/**
 * The CATEGORY label and its chips. With [onMore] the first three categories are shown (the chosen one first when it
 * is not among them, one of the person's own included) followed by "More", as on Add to expenses, on one line: a quick
 * chip that does not fit is left out ([QuickChipLine]); without it every category is shown, the person's own after the
 * built-in ones, wrapping onto more lines.
 *
 * @param selected the chosen category.
 * @param onSelect called with the category the person tapped.
 * @param onMore opens the full list (Choose category), or null to show every category here.
 * @param customCategories the person's own categories: every one is a chip without [onMore], and the chosen one's name
 * is read from here. One chosen that is not here (deleted meanwhile) shows as Other.
 * @param tag 1.0.0 part F (S14): a Blue Tag at the end of the label's line, 24 high ("FROM PHOTO", F 166), or 8 under the
 * label, at its start, when both do not fit on one line (a large text size); null for none.
 * Screen readers do not read it: the chosen chip says it instead ([selectedState]).
 * @param selectedState what screen readers say for the chosen chip in place of "selected" ("Selected, from your photo"),
 * or null.
 * @param choices the built-in categories offered, in order: the spending ones, or for an income (1.0.0 part I,
 * build/keep/v1.0.0/spec-I.md b6, design/spec/v1.0.0 I 295) [Category.income], with no [customCategories] and no
 * [onMore]. An income category is never a chip among the spending ones.
 */
@Composable
internal fun CategoryPicker(
    selected: CategoryChoice,
    onSelect: (CategoryChoice) -> Unit,
    onMore: (() -> Unit)?,
    customCategories: List<CustomCategory> = emptyList(),
    tag: String? = null,
    selectedState: String? = null,
    choices: List<Category> = Category.spending,
) {
    val shownSelected = selected.takeIf { c -> c.customId == null || customCategories.any { it.id == c.customId } }
        ?: CategoryChoice(selected.category)
    if (tag == null) {
        SectionLabel(text = stringResource(R.string.payment_label_category))
    } else {
        TextWithTag(
            text = { SectionLabel(text = stringResource(R.string.payment_label_category)) },
            tag = { Tag(label = tag, tone = TagTone.Blue, modifier = Modifier.clearAndSetSemantics {}) },
            under = Space.s8,
            modifier = Modifier.fillMaxWidth(),
            tagAtEnd = true,
        )
    }
    val chosenState = selectedState?.let { words -> Modifier.semantics { stateDescription = words } } ?: Modifier
    if (onMore == null) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(Space.s8),
            verticalArrangement = Arrangement.spacedBy(Space.s12),
        ) {
            val all = choices.map { CategoryChoice(it) } + customCategories.map { CategoryChoice.custom(it.id) }
            all.forEach { choice ->
                val chosen = choice == shownSelected
                CategoryChip(choice, customCategories, selected = chosen, onSelect = onSelect, modifier = if (chosen) chosenState else Modifier)
            }
        }
    } else {
        val quick = choices.take(QuickCategoryCount).map { CategoryChoice(it) }
        val shown = if (shownSelected in quick) quick else listOf(shownSelected) + quick.take(QuickCategoryCount - 1)
        // One line: the chosen chip and "More" always show, the other quick chips only while they fit (Card bill
        // chosen on a 360dp phone leaves Groceries out). Only a very large font size wraps them.
        QuickChipLine(
            kept = setOf(shown.indexOf(shownSelected), shown.size),
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
        ) {
            shown.forEach { choice ->
                CategoryChip(choice, customCategories, selected = choice == shownSelected, onSelect = onSelect)
            }
            AppChip(
                label = stringResource(R.string.payment_category_more),
                selected = false,
                onClick = onMore,
                role = Role.Button,
            )
        }
    }
}

/**
 * The quick category chips and "More" on one line, 4 apart: every chip is measured, and the ones not in [kept] are
 * left out from the end while the line is wider than the row ([quickChipsOnOneLine]); a chip left out is not placed,
 * so it is neither drawn, touched nor read out. Only when the [kept] chips alone are wider than the row (a very large
 * font size) do they wrap, 8 between lines, as a flow row would.
 *
 * @param kept indexes of the chips that always show, in the order [content] emits them.
 * @param modifier layout changes from the caller; the line takes the row's full width.
 * @param content the chips, in order.
 */
@Composable
private fun QuickChipLine(kept: Set<Int>, modifier: Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val gap = Space.s4.roundToPx()
        val lineGap = Space.s8.roundToPx()
        val chips = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val shown = quickChipsOnOneLine(chips.map { it.width }, kept, gap, constraints.maxWidth)
        val lines = mutableListOf<MutableList<Placeable>>()
        var lineWidth = 0
        shown.forEach { index ->
            val chip = chips[index]
            if (lines.isEmpty() || lineWidth + gap + chip.width > constraints.maxWidth) {
                lines += mutableListOf(chip)
                lineWidth = chip.width
            } else {
                lines.last() += chip
                lineWidth += gap + chip.width
            }
        }
        val widest = lines.maxOfOrNull { line -> line.sumOf { it.width } + gap * (line.size - 1) } ?: 0
        val height = lines.sumOf { line -> line.maxOf { it.height } } + lineGap * (lines.size - 1).coerceAtLeast(0)
        layout(constraints.constrainWidth(widest), constraints.constrainHeight(height)) {
            var y = 0
            lines.forEach { line ->
                val lineHeight = line.maxOf { it.height }
                var x = 0
                line.forEach { chip ->
                    chip.placeRelative(x, y + (lineHeight - chip.height) / 2)
                    x += chip.width + gap
                }
                y += lineHeight + lineGap
            }
        }
    }
}

/**
 * Which quick chips fit on one line [maxWidth] wide, as indexes into [widths], in order. The chips in [kept] (the
 * chosen one and "More") always stay; the others are left out from the end, one at a time, while the chips with
 * [gap] between them are wider than [maxWidth]. When the kept ones alone are still too wide, only they are left.
 *
 * Add to expenses with Card bill chosen on a 360dp phone (v0.3.3 102: Card bill 89, Food 66, Groceries 99, More 67,
 * 4 apart, in 328) leaves out Groceries: Card bill, Food, More.
 */
internal fun quickChipsOnOneLine(widths: List<Int>, kept: Set<Int>, gap: Int, maxWidth: Int): List<Int> {
    val shown = widths.indices.toMutableList()
    while (shown.sumOf { widths[it] } + gap * (shown.size - 1).coerceAtLeast(0) > maxWidth) {
        val last = shown.indexOfLast { it !in kept }
        if (last < 0) break
        shown.removeAt(last)
    }
    return shown
}

/** One category as a chip: the built-in's name, or the person's own category's. */
@Composable
private fun CategoryChip(
    choice: CategoryChoice,
    customCategories: List<CustomCategory>,
    selected: Boolean,
    onSelect: (CategoryChoice) -> Unit,
    modifier: Modifier = Modifier,
) {
    val custom = choice.customId?.let { id -> customCategories.firstOrNull { it.id == id } }
    AppChip(label = categoryName(choice.category, custom), selected = selected, onClick = { onSelect(choice) }, modifier = modifier)
}

/**
 * The COUNT IT IN label with the Just me and Family chips.
 *
 * @param selected the chosen scope.
 * @param onSelect called with the scope the person tapped.
 */
@Composable
internal fun ScopePicker(selected: ExpenseScope, onSelect: (ExpenseScope) -> Unit) {
    SectionLabel(text = stringResource(R.string.payment_label_count_it_in))
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(Space.s8),
        verticalArrangement = Arrangement.spacedBy(Space.s8),
    ) {
        ExpenseScope.entries.forEach { scope ->
            AppChip(label = stringResource(scope.label), selected = scope == selected, onClick = { onSelect(scope) })
        }
    }
}

/** The name of each scope on the chips and in Expense detail. */
internal val ExpenseScope.label: Int
    @StringRes get() = when (this) {
        ExpenseScope.ME -> R.string.payment_scope_me
        ExpenseScope.FAMILY -> R.string.payment_scope_family
    }

/**
 * What a payment screen shows when its expense no longer exists: an empty state with a way back.
 *
 * @param onBack goes back to the previous screen.
 */
@Composable
internal fun PaymentGone(onBack: () -> Unit) {
    PaymentPage(title = null, onBack = null) {
        EmptyState(
            icon = AppIcon.Search,
            title = stringResource(R.string.payment_gone_title),
            body = stringResource(R.string.payment_gone_body),
            modifier = Modifier.padding(top = Space.s40),
        ) {
            AppButton(
                label = stringResource(R.string.payment_go_back),
                onClick = onBack,
                style = ButtonStyle.Secondary,
                size = ButtonSize.Medium,
            )
        }
    }
}

/** The empty frame shown for the moment it takes to read an expense from the database. */
@Composable
internal fun PaymentLoading() {
    PaymentPage(title = null, onBack = null) {}
}
