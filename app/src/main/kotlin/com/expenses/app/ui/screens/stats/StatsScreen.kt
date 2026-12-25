package com.expenses.app.ui.screens.stats

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.expenses.app.R
import com.expenses.app.ui.components.AppChip
import com.expenses.app.ui.components.BarChart
import com.expenses.app.ui.components.EmptyState
import com.expenses.app.ui.components.ExpenseRow
import com.expenses.app.ui.components.ExpenseRowKind
import com.expenses.app.ui.components.LocalSelfPhoto
import com.expenses.app.ui.components.ScopePickerButton
import com.expenses.app.ui.components.SectionLabel
import com.expenses.app.ui.components.SegmentedToggle
import com.expenses.app.ui.components.SegmentedToggleSide
import com.expenses.app.ui.components.SegmentedToggleThree
import com.expenses.app.ui.components.ShareRow
import com.expenses.app.ui.components.ShareRowLeading
import com.expenses.app.ui.components.StatTile
import com.expenses.app.ui.components.StatTilePair
import com.expenses.app.ui.components.TopBar
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.format.categoryIcon
import com.expenses.app.ui.format.categoryName
import com.expenses.app.ui.format.currencyTag
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.motion.AnimatedItem
import com.expenses.app.ui.motion.AnimatedOverlay
import com.expenses.app.ui.screens.activity.SectionExtraGap
import com.expenses.app.ui.screens.month.MonthCategory
import com.expenses.app.ui.screens.onboarding.accountDetail
import com.expenses.app.ui.screens.onboarding.accountName
import com.expenses.app.ui.screens.onboarding.icon
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.LocalReducedMotion
import com.expenses.app.ui.theme.Radius
import com.expenses.app.ui.theme.Space
import java.time.LocalDate
import kotlin.math.roundToInt

/** The legend's dashed line: 20 long, 1.5 wide, 4 on and 4 off, as the chart's. */
private val LegendLineLength = 20.dp
private val LegendLineWidth = 1.5.dp
private val LegendDash = 4.dp

/**
 * Statistics (v0.3.3 group 08): whose expenses (the Scope Picker in the top bar, left out when Me is the only choice),
 * one row of range chips, then the three-way toggle Category | People | Time, the Spent and A day tiles, and the view.
 * With nothing in the dates only the chips and "Nothing in these dates" show (51). "Show statistics for" (69) and
 * "Choose dates" (48, 49) are bottom sheets over it. The top bar stays; everything under it scrolls (44).
 *
 * Every view ends in "Export as CSV" (suggestion 8, 87), whose sheet is "Export as CSV" (88). After Save to Downloads
 * the bar "Saved to Downloads" or "Could not save" comes in above the button (89, 90) and the list scrolls to its end
 * so the bar shows; the person's next drag of the list takes the bar away.
 *
 * @param state what to show; see [StatsUiState].
 * @param modifier outer modifier. The screen fills the space it is given.
 * @param onEvent called with what the person tapped.
 * @param listState the list's scroll position.
 */
@Composable
fun StatsScreen(
    state: StatsUiState,
    modifier: Modifier = Modifier,
    onEvent: (StatsEvent) -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
) {
    ExportMessageEffects(state.exportMessage, listState, onEvent)
    Box(modifier = modifier.fillMaxSize().background(AppTheme.colors.bgCanvas)) {
        val sheet = state.sheet
        // While a sheet is open, screen readers see only the sheet.
        val covered = if (sheet != null) Modifier.clearAndSetSemantics {} else Modifier
        Column(modifier = covered.fillMaxSize().safeDrawingPadding()) {
            TopBar(
                title = stringResource(R.string.stats_title),
                // 1.0.0 part G5 (questions.md CL-8): the figures' currency.
                currencyTag = currencyTag(state.tagCurrency),
                onBack = { onEvent(StatsEvent.Back) },
                trailing = if (state.showsPicker) {
                    {
                        val label = scopeLabel(state)
                        ScopePickerButton(
                            label = label,
                            shared = state.scope != StatsScope.Me,
                            description = stringResource(R.string.stats_scope_picker_description, label),
                            onClick = { onEvent(StatsEvent.OpenScopes) },
                        )
                    }
                } else {
                    null
                },
            )
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                state = listState,
                contentPadding = PaddingValues(vertical = Space.s8),
                verticalArrangement = Arrangement.spacedBy(Space.s8),
            ) {
                item(key = "range") { RangeChips(state, onEvent) }
                val content = state.content
                if (content != null) {
                    if (content.isEmpty) {
                        item(key = "empty") {
                            AnimatedItem {
                                EmptyState(
                                    icon = AppIcon.Chart,
                                    title = stringResource(R.string.stats_empty_title),
                                    body = emptyBody(state),
                                    modifier = Modifier.padding(horizontal = Space.s16).padding(top = SectionExtraGap),
                                )
                            }
                        }
                    } else {
                        statsItems(state, content, onEvent)
                    }
                }
            }
        }
        if (sheet != null) BackHandler { onEvent(StatsEvent.CloseSheet) }
        AnimatedOverlay(sheet as? StatsSheet.Scope) { ScopeSheet(state, onEvent, overlay = this) }
        AnimatedOverlay(sheet as? StatsSheet.Dates) { dates -> DatesSheet(dates, state, onEvent, overlay = this) }
        AnimatedOverlay(sheet as? StatsSheet.Export) { ExportSheet(state, onEvent, overlay = this) }
    }
}

/**
 * The bar above "Export as CSV" (89, 90): when one comes, the list scrolls to its end so the bar, the button and the
 * caption show; while it shows, the person's own drag of the list (not that scroll) takes it away.
 */
@Composable
private fun ExportMessageEffects(message: StatsExportMessage?, listState: LazyListState, onEvent: (StatsEvent) -> Unit) {
    val reduced = LocalReducedMotion.current
    val event by rememberUpdatedState(onEvent)
    LaunchedEffect(message) {
        if (message == null) return@LaunchedEffect
        // After the frame that places the bar, so the end is where the button now is.
        withFrameNanos { }
        val last = listState.layoutInfo.totalItemsCount - 1
        if (last < 0) return@LaunchedEffect
        if (reduced) listState.scrollToItem(last) else listState.animateScrollToItem(last)
    }
    val shown = message != null
    LaunchedEffect(shown, listState) {
        if (!shown) return@LaunchedEffect
        listState.interactionSource.interactions.collect { if (it is DragInteraction.Start) event(StatsEvent.ExportMessageGone) }
    }
}

/** The picker's label: "Me", "Family", or the group's or friend's name. */
@Composable
internal fun scopeLabel(state: StatsUiState): String = when (state.scope) {
    StatsScope.Me -> stringResource(R.string.stats_scope_me)
    StatsScope.Family -> stringResource(R.string.stats_scope_family)
    is StatsScope.Group -> state.scopeName.orEmpty()
}

/** "Office lunch has no expenses from 1 to 27 Nov 2026. Try other dates." (51). */
@Composable
private fun emptyBody(state: StatsUiState): String {
    val dates = datesText(state.range.from, state.countedTo)
    return when (state.scope) {
        StatsScope.Me -> stringResource(R.string.stats_empty_body_me, dates)
        StatsScope.Family -> stringResource(R.string.stats_empty_body_family, dates)
        is StatsScope.Group -> stringResource(R.string.stats_empty_body_named, state.scopeName.orEmpty(), dates)
    }
}

/**
 * The range chips, 4 apart, in a row that scrolls sideways from edge to edge with 16 at its ends (40, 47, 50). The
 * chosen chip is scrolled to the middle as far as the row allows (47; at the end, 50): at once when the screen opens,
 * with motion when another is chosen. The Custom chip shows its dates once chosen ("10 – 24 Nov").
 */
@Composable
private fun RangeChips(state: StatsUiState, onEvent: (StatsEvent) -> Unit) {
    val scroll = rememberScrollState()
    val places = remember { ChipPlaces() }
    val chosen = state.range.preset
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(chosen, places.ready) {
        if (!places.ready) return@LaunchedEffect
        val content = places.content ?: return@LaunchedEffect
        val chip = places.chips[chosen] ?: return@LaunchedEffect
        if (!content.isAttached || !chip.isAttached) return@LaunchedEffect
        val centre = content.localPositionOf(chip, Offset.Zero).x + chip.size.width / 2f
        val target = (centre - places.viewport / 2f).roundToInt().coerceIn(0, scroll.maxValue)
        if (first) scroll.scrollTo(target) else scroll.animateScrollTo(target)
        first = false
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { places.viewport = it.width }
            .horizontalScroll(scroll)
            .onPlaced { places.content = it }
            .padding(horizontal = Space.s16)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(Space.s4),
    ) {
        StatsPreset.entries.forEach { preset ->
            val selected = preset == chosen
            AppChip(
                label = if (preset == StatsPreset.CUSTOM && selected) {
                    customChipText(state.range.from, state.range.to, state.today)
                } else {
                    stringResource(preset.label)
                },
                selected = selected,
                // Custom opens Choose dates, also when it is chosen already.
                onClick = { if (!selected || preset == StatsPreset.CUSTOM) onEvent(StatsEvent.PresetChosen(preset)) },
                modifier = Modifier.onPlaced { coordinates ->
                    places.chips[preset] = coordinates
                    places.ready = places.chips.size == StatsPreset.entries.size
                },
                role = Role.Tab,
            )
        }
    }
}

/** Where each range chip sits in its row, and how wide the row's window is, for scrolling the chosen one to the middle. */
private class ChipPlaces {
    val chips = HashMap<StatsPreset, LayoutCoordinates>()
    var content: LayoutCoordinates? = null
    var viewport = 0
    var ready by mutableStateOf(false)
}

/** The name of a range chip. */
private val StatsPreset.label: Int
    get() = when (this) {
        StatsPreset.THIS_MONTH -> R.string.stats_preset_this_month
        StatsPreset.LAST_MONTH -> R.string.stats_preset_last_month
        StatsPreset.LAST_3_MONTHS -> R.string.stats_preset_last_3_months
        StatsPreset.THIS_YEAR -> R.string.stats_preset_this_year
        StatsPreset.CUSTOM -> R.string.stats_preset_custom
    }

/** The name of a view on the toggle. */
private val StatsView.label: Int
    @StringRes get() = when (this) {
        StatsView.CATEGORY -> R.string.stats_view_category
        StatsView.PEOPLE -> R.string.stats_view_people
        StatsView.TIME -> R.string.stats_view_time
    }

/** The toggle, the tiles and the chosen view: 12 between parts and 8 between the rows of one part. */
private fun LazyListScope.statsItems(state: StatsUiState, content: StatsContent, onEvent: (StatsEvent) -> Unit) {
    item(key = "view") {
        val views = state.views
        val toggleModifier = Modifier.padding(horizontal = Space.s16).padding(top = SectionExtraGap)
        if (views.size == 2) {
            // 1.0.0 part G5 (G 211): Category and Time, the two-option Segmented Toggle: its track across the width, the
            // options as wide as their labels from its start.
            SegmentedToggle(
                left = stringResource(views[0].label),
                right = stringResource(views[1].label),
                selected = if (state.view == views[1]) SegmentedToggleSide.Right else SegmentedToggleSide.Left,
                onSelectedChange = { side -> onEvent(StatsEvent.ViewChosen(if (side == SegmentedToggleSide.Right) views[1] else views[0])) },
                modifier = toggleModifier.fillMaxWidth(),
            )
        } else {
            SegmentedToggleThree(
                labels = views.map { stringResource(it.label) },
                selected = views.indexOf(state.view),
                onSelect = { onEvent(StatsEvent.ViewChosen(views[it])) },
                modifier = toggleModifier,
            )
        }
    }
    item(key = "totals") {
        val spent = stringResource(
            when {
                state.scope == StatsScope.Family -> R.string.stats_family_spent
                // A friend's too: "Spent together" took two lines in the tile.
                state.scope is StatsScope.Group -> R.string.stats_group_spent
                else -> R.string.stats_spent
            },
        )
        val aDay = stringResource(R.string.stats_a_day)
        StatTilePair(
            first = { StatTile(label = spent, value = formatMoney(content.totalMinor, content.currency)) },
            second = { StatTile(label = aDay, value = formatMoney(content.perDayMinor, content.currency)) },
            modifier = Modifier.padding(horizontal = Space.s16).padding(top = SectionExtraGap),
        )
    }
    when (state.view) {
        StatsView.CATEGORY -> categoryItems(content, onEvent)
        StatsView.PEOPLE -> peopleItems(content)
        StatsView.TIME -> timeItems(state, content, onEvent)
    }
    exportItems(state, content, onEvent)
}

/**
 * The end of every view (87): 12 after the last part, the bar after Share or Save when there is one (89, 90), then
 * "Export as CSV" with its caption, 16 above the end of the list.
 */
private fun LazyListScope.exportItems(state: StatsUiState, content: StatsContent, onEvent: (StatsEvent) -> Unit) {
    val message = state.exportMessage
    if (message != null) {
        item(key = "export-message") {
            AnimatedItem {
                ExportMessageBar(message, onEvent, modifier = Modifier.padding(horizontal = Space.s16).padding(top = SectionExtraGap))
            }
        }
    }
    item(key = "export") {
        AnimatedItem {
            ExportBlock(
                state = state,
                content = content,
                onEvent = onEvent,
                modifier = Modifier
                    .padding(horizontal = Space.s16)
                    .padding(top = if (message == null) SectionExtraGap else Space.s0, bottom = Space.s8),
            )
        }
    }
}

/** A section label with the extra space that makes 12 around it in the 8-apart list. */
private fun LazyListScope.label(key: String, text: @Composable () -> String) {
    item(key = key) {
        AnimatedItem {
            SectionLabel(text = text(), modifier = Modifier.padding(horizontal = Space.s16).padding(vertical = SectionExtraGap))
        }
    }
}

/** A line of text under a list, 12 below it (44, 45, 46). */
private fun LazyListScope.note(key: String, text: @Composable () -> String) {
    item(key = key) {
        AnimatedItem {
            AppText(
                text = text(),
                style = AppTheme.type.bodyM,
                color = AppTheme.colors.textSecondary,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Space.s16).padding(top = SectionExtraGap),
            )
        }
    }
}

/** By category (40): a Share Row per category, biggest first; a tap lists its expenses (41). */
private fun LazyListScope.categoryItems(content: StatsContent, onEvent: (StatsEvent) -> Unit) {
    label("by-category") { stringResource(R.string.stats_by_category) }
    // Every own category is Other underneath, so its id keeps the keys apart.
    items(content.categories, key = { "category-${it.category}-${it.custom?.id}" }) { category ->
        AnimatedItem { CategoryShareRow(category, content.totalMinor, content.currency) { onEvent(StatsEvent.CategoryTapped(category)) } }
    }
}

@Composable
private fun CategoryShareRow(category: MonthCategory, totalMinor: Long, currency: String, onClick: () -> Unit) {
    ShareRow(
        title = categoryName(category.category, category.custom),
        subtitle = pluralStringResource(R.plurals.stats_expense_count, category.count, category.count),
        amount = formatMoney(category.totalMinor, currency),
        percent = stringResource(R.string.stats_percent, category.percent),
        amountMinor = category.totalMinor,
        totalMinor = totalMinor,
        leading = ShareRowLeading.Icon(categoryIcon(category.category, category.custom)),
        modifier = Modifier.padding(horizontal = Space.s16),
        onClick = onClick,
    )
}

/** People: By group and By account (Me, 43, 44, 52), What each of you paid (Family, 45), Each person's share (46). */
private fun LazyListScope.peopleItems(content: StatsContent) {
    when (val people = content.people) {
        is StatsPeople.Me -> {
            if (people.nobodyToCompare) {
                item(key = "nobody") {
                    AnimatedItem {
                        EmptyState(
                            icon = AppIcon.Users,
                            title = stringResource(R.string.stats_nobody_title),
                            body = stringResource(R.string.stats_nobody_body),
                            modifier = Modifier.padding(horizontal = Space.s16).padding(top = SectionExtraGap),
                        )
                    }
                }
            } else {
                label("by-group") { stringResource(R.string.stats_by_group) }
                items(people.groups, key = { "group-${it.kind.rowKey()}" }) { share ->
                    AnimatedItem { GroupShareRow(share, content.totalMinor, content.currency) }
                }
            }
            label("by-account") { stringResource(R.string.stats_by_account) }
            items(people.accounts, key = { "account-${it.account?.id}" }) { share ->
                AnimatedItem { AccountShareRow(share, content.totalMinor, content.currency) }
            }
            if (people.friendsInNoAccount) note("no-account-note") { stringResource(R.string.stats_no_account_note) }
        }
        is StatsPeople.Family -> {
            label("family-people") { stringResource(R.string.stats_family_people) }
            items(people.people, key = { "person-${it.memberId}" }) { person ->
                AnimatedItem {
                    PersonShareRow(person, content.totalMinor, content.currency, pluralStringResource(R.plurals.stats_expense_count, person.count, person.count))
                }
            }
            note("family-note") { stringResource(R.string.stats_family_note) }
        }
        is StatsPeople.Group -> {
            label("group-people") { stringResource(R.string.stats_group_people) }
            items(people.people, key = { "person-${it.memberId}" }) { person ->
                AnimatedItem {
                    PersonShareRow(person, content.totalMinor, content.currency, stringResource(R.string.stats_paid, formatMoney(person.paidMinor, content.currency)))
                }
            }
            note("group-note") { stringResource(R.string.stats_group_note) }
        }
    }
}

/** A stable key for a By group row. */
private fun GroupShareKind.rowKey(): String = when (this) {
    GroupShareKind.JustYou -> "just-you"
    GroupShareKind.Family -> "family"
    is GroupShareKind.Group -> groupId
}

@Composable
private fun GroupShareRow(share: GroupShare, totalMinor: Long, currency: String) {
    val (title, leading) = when (val kind = share.kind) {
        GroupShareKind.JustYou -> stringResource(R.string.stats_just_you) to ShareRowLeading.Icon(AppIcon.User)
        GroupShareKind.Family -> stringResource(R.string.stats_family_row) to ShareRowLeading.Icon(AppIcon.Users)
        is GroupShareKind.Group -> kind.name to ShareRowLeading.Avatar(initialOf(kind.name), kind.avatar)
    }
    ShareRow(
        title = title,
        subtitle = pluralStringResource(R.plurals.stats_expense_count, share.count, share.count),
        amount = formatMoney(share.totalMinor, currency),
        percent = stringResource(R.string.stats_percent, share.percent),
        amountMinor = share.totalMinor,
        totalMinor = totalMinor,
        leading = leading,
        modifier = Modifier.padding(horizontal = Space.s16),
    )
}

@Composable
private fun AccountShareRow(share: AccountShare, totalMinor: Long, currency: String) {
    val account = share.account
    ShareRow(
        title = if (account != null) accountName(account) else stringResource(R.string.stats_no_account),
        subtitle = if (account != null) accountDetail(account) else stringResource(R.string.stats_no_account_detail),
        amount = formatMoney(share.totalMinor, currency),
        percent = stringResource(R.string.stats_percent, share.percent),
        amountMinor = share.totalMinor,
        totalMinor = totalMinor,
        leading = ShareRowLeading.Icon(account?.type?.icon ?: AppIcon.Cash),
        modifier = Modifier.padding(horizontal = Space.s16),
    )
}

@Composable
private fun PersonShareRow(person: PersonShare, totalMinor: Long, currency: String, subtitle: String) {
    ShareRow(
        title = if (person.isMe) stringResource(R.string.stats_you, person.name) else person.name,
        subtitle = subtitle,
        amount = formatMoney(person.amountMinor, currency),
        percent = stringResource(R.string.stats_percent, person.percent),
        amountMinor = person.amountMinor,
        totalMinor = totalMinor,
        leading = ShareRowLeading.Avatar(
            initial = initialOf(person.name),
            color = person.avatar,
            // The person's own picture on their own row (v0.3.3 item 3); everyone else keeps the initial.
            photo = if (person.isMe) LocalSelfPhoto.current else null,
        ),
        modifier = Modifier.padding(horizontal = Space.s16),
    )
}

/** The letter of an avatar: the first letter of [name], in capitals. */
internal fun initialOf(name: String): String = name.trim().take(1).uppercase()

/** Time (42, 47): the chart card, then the three biggest expenses. */
private fun LazyListScope.timeItems(state: StatsUiState, content: StatsContent, onEvent: (StatsEvent) -> Unit) {
    val time = content.time
    item(key = "chart") {
        AnimatedItem {
            ChartCard(state, content, modifier = Modifier.padding(horizontal = Space.s16).padding(top = SectionExtraGap))
        }
    }
    if (time.biggest.isNotEmpty()) {
        label("biggest") { stringResource(R.string.stats_biggest) }
        items(time.biggest, key = { it.key }) { row ->
            AnimatedItem { BiggestExpenseRow(row, state.today, content.currency, onEvent) }
        }
    }
}

/**
 * The chart card (42): radius 24 on `color/bg/surface`, padding 16, 12 between the label ("Spent each day"), the Bar
 * Chart and the legend (a dashed line and "Average ₹676 a day, over 27 days").
 */
@Composable
private fun ChartCard(state: StatsUiState, content: StatsContent, modifier: Modifier = Modifier) {
    val time = content.time
    val dates = rememberStatsDates()
    // The tallest bar is chosen first; a tap or a drag chooses another until the bars change.
    var chosen by remember(time.buckets) { mutableIntStateOf(time.chosen) }
    val spansYears = state.range.from.year != state.range.to.year
    val amounts = time.buckets.map { formatMoney(it.totalMinor, content.currency) }
    val resources = LocalContext.current.resources
    val whens = time.buckets.map { bucket ->
        when (time.size) {
            BucketSize.DAY -> bucket.start.format(dates.weekday)
            BucketSize.WEEK -> if (bucket.start == bucket.end) {
                bucket.start.format(dates.dayMonth)
            } else {
                resources.getString(R.string.stats_week_dates, bucket.start.format(dates.dayMonth), bucket.end.format(dates.dayMonth))
            }
            BucketSize.MONTH -> bucket.start.format(if (spansYears) dates.monthYear else dates.month)
        }
    }
    val descriptions = whens.mapIndexed { i, text -> resources.getString(R.string.stats_bar_description, text, amounts[i]) }
    val count = time.buckets.size
    val axis = if (time.size == BucketSize.MONTH && count <= MONTHS_A_YEAR) {
        time.buckets.map { it.start.format(dates.monthLetter) }
    } else {
        val shown = StatsMath.axisLabelIndices(count).toSet()
        time.buckets.mapIndexed { i, bucket ->
            if (i in shown) bucket.start.format(if (time.size == BucketSize.MONTH) dates.shortMonthYear else dates.dayMonth) else null
        }
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(AppTheme.colors.bgSurface, RoundedCornerShape(Radius.xl))
            .padding(Space.s16),
        verticalArrangement = Arrangement.spacedBy(Space.s12),
    ) {
        SectionLabel(
            text = stringResource(
                when (time.size) {
                    BucketSize.DAY -> R.string.stats_spent_each_day
                    BucketSize.WEEK -> R.string.stats_spent_each_week
                    BucketSize.MONTH -> R.string.stats_spent_each_month
                },
            ),
        )
        BarChart(
            values = time.buckets.map { it.totalMinor },
            chosen = chosen,
            onChoose = { chosen = it },
            amounts = amounts,
            whens = whens,
            descriptions = descriptions,
            axisLabels = axis,
            averageMinor = time.averageMinor,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s8), verticalAlignment = Alignment.CenterVertically) {
            val line = AppTheme.colors.textPrimary
            Canvas(modifier = Modifier.size(width = LegendLineLength, height = LegendLineWidth)) {
                val dash = LegendDash.toPx()
                drawLine(
                    color = line,
                    start = Offset(0f, size.height / 2f),
                    end = Offset(size.width, size.height / 2f),
                    strokeWidth = LegendLineWidth.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash)),
                )
            }
            val average = formatMoney(time.averageMinor, content.currency)
            AppText(
                text = when (time.size) {
                    BucketSize.DAY -> stringResource(
                        R.string.stats_average_day,
                        average,
                        pluralStringResource(R.plurals.stats_days, content.countedDays.toInt(), content.countedDays.toInt()),
                    )
                    BucketSize.WEEK -> stringResource(R.string.stats_average_week, average)
                    BucketSize.MONTH -> stringResource(R.string.stats_average_month, average)
                },
                style = AppTheme.type.caption,
                color = AppTheme.colors.textSecondary,
            )
        }
    }
}

/** One of "Biggest expenses": "Rent" / "1 Nov · Rent and bills" / "₹6,000" / "Flat 302", in [currency], the figures'. */
@Composable
private fun BiggestExpenseRow(row: BiggestRow, today: LocalDate, currency: String, onEvent: (StatsEvent) -> Unit) {
    val (meta, kind) = when (val m = row.meta) {
        BiggestMeta.JustYou -> stringResource(R.string.stats_just_you) to ExpenseRowKind.Personal
        BiggestMeta.Family -> stringResource(R.string.stats_family_row) to ExpenseRowKind.Shared
        is BiggestMeta.Group -> m.name to ExpenseRowKind.Shared
        BiggestMeta.YouPaid -> stringResource(R.string.stats_you_paid) to ExpenseRowKind.Shared
        is BiggestMeta.Paid -> stringResource(R.string.stats_someone_paid, m.name) to ExpenseRowKind.Shared
    }
    val target = row.target
    ExpenseRow(
        title = row.title ?: stringResource(R.string.activity_row_untitled),
        subtitle = stringResource(R.string.stats_biggest_subtitle, rowDate(row.date, today), categoryName(row.category, row.custom)),
        amount = formatMoney(row.amountMinor, currency),
        meta = meta,
        modifier = Modifier.padding(horizontal = Space.s16),
        icon = categoryIcon(row.category, row.custom),
        kind = kind,
        onClick = target?.let { { onEvent(StatsEvent.RowTapped(it)) } },
    )
}

private const val MONTHS_A_YEAR = 12
