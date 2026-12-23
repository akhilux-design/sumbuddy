package com.expenses.app.ui.screens.home

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.expenses.app.R
import com.expenses.app.cardbill.BillPaidNotice
import com.expenses.app.cardbill.BillState
import com.expenses.app.cardbill.CardBillSummary
import com.expenses.app.data.model.Expense
import com.expenses.app.lend.LoanDirection
import com.expenses.app.notify.PaymentApp
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.Avatar
import com.expenses.app.ui.components.BalanceCard
import com.expenses.app.ui.components.BalanceCardIncome
import com.expenses.app.ui.components.Banner
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.EmptyState
import com.expenses.app.ui.components.InfoRow
import com.expenses.app.ui.components.LocalSelfPhoto
import com.expenses.app.ui.components.OnRaisedSurface
import com.expenses.app.ui.components.PlaceholderCard
import com.expenses.app.ui.components.SectionLabel
import com.expenses.app.ui.components.SegmentedToggle
import com.expenses.app.ui.components.SegmentedToggleSide
import com.expenses.app.ui.components.StatTile
import com.expenses.app.ui.components.StatTilePair
import com.expenses.app.ui.components.StatTileTone
import com.expenses.app.ui.components.SurfaceCard
import com.expenses.app.ui.components.Tag
import com.expenses.app.ui.components.TagTone
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.components.core.RaisedSurface
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.format.readAs
import com.expenses.app.ui.format.spokenMoneyText
import com.expenses.app.ui.format.upiIdLineBreaks
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.motion.AnimatedItem
import com.expenses.app.ui.motion.AnimatedOverlay
import com.expenses.app.ui.screens.activity.ActivityItem
import com.expenses.app.ui.screens.activity.ActivityItemId
import com.expenses.app.ui.screens.activity.ActivityItemRow
import com.expenses.app.ui.screens.cardbill.dayMonth
import com.expenses.app.ui.screens.currency.SwitchedBar
import com.expenses.app.ui.screens.currency.SwitchedBy
import com.expenses.app.ui.screens.currency.currencyWords
import com.expenses.app.ui.screens.lend.payBackHintText
import com.expenses.app.ui.screens.you.QuickAddPage
import com.expenses.app.ui.screens.you.QuickAddSheet
import com.expenses.app.ui.screens.you.YouEvent
import com.expenses.app.ui.shell.TabOverlay
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Radius
import com.expenses.app.ui.theme.Space
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Width of the yellow outline of the payment and tip cards. Figma counts it as layout, inside the 16 padding. */
private val HighlightBorderWidth = 2.dp

/** The line between the card's actions and what waits after it (Figma 1). */
private val DividerHeight = 1.dp

/**
 * The Home tab: greeting with the Me or Family toggle, the month's spending, and below it either the payment
 * waiting for a decision with split totals and the latest expenses, an empty state for a fresh start, or the
 * manual-mode list with a tip that offers automatic tracking. An offline banner sits above the spending when
 * the phone has no connection. On the Family side the Family card follows the spending (Set up Family without a
 * family, 02-everyday/51; the invite's state with one, 06-family/03 and 04), and with a family the family month's By
 * person, Top categories and Latest replace the rest (06-family/02 to 07). After an update, "Updated to 0.3.3" with See
 * sits right above the spent card (v0.3.3 81), and its sheet covers the whole scaffold, the bottom navigation included
 * (82); Back closes the sheet. After onboarding, until its "Got it", the note
 * about the banks' SMS for small payments is a banner in the same place, under "Updated to 1.0.0" (design/spec/v1.0.0
 * D 70, D 71); it opens the note as a sheet over the whole scaffold (D 78), and Back closes that sheet.
 *
 * **Currencies** (1.0.0 part G5; build/keep/v1.0.0/spec-G.md b5, b7, b11, part G2; design/spec/v1.0.0 G 194 to G 203):
 * in another currency than rupees nothing is beside the greeting (owner G1, option C), the spent card's caption names
 * the currency, and with nothing listed the card "Spending in US dollars" (3D coins) takes Fresh start's place (G 194).
 * In any currency, the line under the spent card says how many payments wait in other currencies and where to switch
 * (G 197, G 198; on the Family side after the Family card), and after a link opened this currency the switched bar
 * says so in the top slot, under the offline and bill-paid bars (G 199). Both are words only, read as text.
 *
 * **Income** (1.0.0 part I; build/keep/v1.0.0/spec-I.md b3, b11; design/spec/v1.0.0 I 250 to I 265): on the Me side the
 * spent card has the month's Income line under its caption, in any currency; the Family side has none. In rupees Home may
 * ask "Is this income?" about money in, in the payment card's place while no payment waits (I 261), and says there what
 * the person answered, with Undo (I 262, I 263).
 *
 * The list has nothing to add an expense with but "Add one by hand" on Start fresh and in a new currency: LATEST has no
 * "+ Add" and manual mode no "Add expense" at the end. Scrolled to its end, the last row stops 8 above the bottom
 * navigation, as on the other tabs (build/keep/v1.0.0/spec-J.md R42, R43).
 *
 * The screen draws only what lies between the status bar and the bottom navigation; the body scrolls and runs
 * under the bottom navigation.
 *
 * @param state what to show; see [HomeUiState].
 * @param modifier outer modifier. The screen fills the space it is given.
 * @param contentPadding the space to keep clear of the status bar (top) and the bottom navigation (bottom), as
 * given by `MainScaffold`.
 * @param listState the list's scroll position.
 * @param onEvent called with what the person tapped; see [HomeEvent].
 */
@Composable
fun HomeScreen(
    state: HomeUiState,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    listState: LazyListState = rememberLazyListState(),
    onEvent: (HomeEvent) -> Unit = {},
) {
    val layoutDirection = LocalLayoutDirection.current
    // The design gives the body 8 top padding on the tracking and family month screens and 12 on start fresh and
    // manual mode in rupees; in another currency 8 on all (G 194, G 201).
    val bodyTop = if (state.content is HomeContent.Tracking || state.content is HomeContent.FamilyMonth || state.currency != Expense.INR) {
        Space.s8
    } else {
        Space.s12
    }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(
            start = contentPadding.calculateStartPadding(layoutDirection) + Space.s16,
            top = contentPadding.calculateTopPadding() + bodyTop,
            end = contentPadding.calculateEndPadding(layoutDirection) + Space.s16,
            bottom = contentPadding.calculateBottomPadding() + Space.s8,
        ),
        verticalArrangement = Arrangement.spacedBy(Space.s12),
    ) {
        homeItems(state, onEvent)
    }
    val whatsNewSheet = state.whatsNew?.takeIf { it.sheetOpen }?.whatsNew
    val noteSheet = state.note?.takeIf { it.sheet == NoteSheet.Note }
    val tileSteps = state.note?.takeIf { it.sheet == NoteSheet.TileSteps }
    BackHandler(enabled = whatsNewSheet != null) { onEvent(HomeEvent.CloseWhatsNew) }
    BackHandler(enabled = state.note?.sheet != null) { onEvent(HomeEvent.CloseNote) }
    TabOverlay(modal = whatsNewSheet != null || state.note?.sheet != null) {
        AnimatedOverlay(whatsNewSheet) { whatsNew ->
            WhatsNewSheet(whatsNew, onClose = { onEvent(HomeEvent.CloseWhatsNew) }, overlay = this)
        }
        // The note (D 78), and after its first row on Android 12 and older the steps to add the tile by hand (B 37).
        AnimatedOverlay(noteSheet) { note -> SmsCutNoteSheet(note, onEvent = onEvent, overlay = this) }
        AnimatedOverlay(tileSteps) {
            QuickAddSheet(
                page = QuickAddPage.Steps,
                onEvent = { event -> if (event == YouEvent.CloseQuickAdd) onEvent(HomeEvent.CloseNote) },
                overlay = this,
            )
        }
    }
}

/**
 * Everything in Home's list, top to bottom: the greeting, the banners, the spent card and the body of [HomeUiState.content].
 */
private fun LazyListScope.homeItems(state: HomeUiState, onEvent: (HomeEvent) -> Unit) {
    item(key = "greeting") {
        AnimatedItem {
            Greeting(
                user = state.user,
                today = state.today,
                view = state.view,
                showsToggle = state.showsSideToggle,
                onViewChange = { onEvent(HomeEvent.ViewChanged(it)) },
            )
        }
    }
    if (state.offline) {
        item(key = "offline") { AnimatedItem { OfflineBanner(familyMonth = state.content is HomeContent.FamilyMonth) } }
    }
    state.billPaidNotices.forEach { notice ->
        item(key = "bill-paid-${notice.billId}") {
            AnimatedItem { BillPaidBanner(notice, onUndo = { onEvent(HomeEvent.UndoBillPaid(notice.paymentIds)) }) }
        }
    }
    state.switched?.let { bar ->
        // 1.0.0 part G5 (G 199): under the offline and bill-paid bars, above "Updated to 1.0.0" (spec-G.md part G2).
        item(key = "switched-${bar.shown}") { AnimatedItem { SwitchedBanner(bar) } }
    }
    state.whatsNew?.let { bar ->
        // Right above the spent card (v0.3.3 81).
        item(key = "whats-new") { AnimatedItem { WhatsNewBanner(bar.whatsNew, onSee = { onEvent(HomeEvent.SeeWhatsNew) }) } }
    }
    state.note?.let { note ->
        // Under "Updated to 1.0.0", right above the spent card (design/spec/v1.0.0 D 70, D 71). "Got it" removes it
        // with the list's motion.
        item(key = "sms-cut-note") { AnimatedItem { SmsCutNoteBanner(note, onOpen = { onEvent(HomeEvent.OpenNote) }) } }
    }
    if ((state.content as? HomeContent.FamilyMonth)?.loading == true) {
        // The first pull of the family month: the card's placeholder (06-family/06).
        item(key = "spent-loading") {
            AnimatedItem { PlaceholderCard(description = stringResource(R.string.home_family_loading)) }
        }
    } else {
        item(key = "spent") {
            AnimatedItem {
                val month = monthName(state.month)
                val caption = state.familyCaption
                BalanceCard(
                    label = if (caption != null) familySpentLabel(caption, month) else stringResource(R.string.home_spent_label, month),
                    amount = formatMoney(state.spentMinor, state.currency),
                    caption = if (caption != null) familyCaptionText(caption) else spentCaption(state),
                    onClick = { onEvent(HomeEvent.SpentClicked) },
                    fadeKey = state.view,
                    // 1.0.0 part I (I 250): the person's own income, none on the Family side.
                    income = state.incomeMinor?.let { BalanceCardIncome(amountMinor = it, currency = state.currency) },
                    opens = stringResource(
                        if (state.content is HomeContent.FamilyMonth) R.string.home_spent_opens_family else R.string.home_spent_opens,
                    ),
                )
            }
        }
    }
    state.familyCard?.let { card ->
        item(key = "family-card") { AnimatedItem { FamilyCardView(card = card, onEvent = onEvent) } }
    }
    state.waitingElsewhere?.let { waiting ->
        // 1.0.0 part G5 (G 197, G 198): under the spent card (the Family card on the Family side), above the payment card.
        item(key = "waiting-elsewhere") { AnimatedItem { WaitingElsewhereLine(waiting) } }
    }
    state.ignored?.let { ignored ->
        // In the payment card's place, above the next payment when more wait (v0.3.3 70, 71). Keyed by the payment,
        // so a bar that names the next one ignored comes in as new and is read out again.
        item(key = "ignored-${ignored.paymentId}") {
            AnimatedItem { IgnoredBanner(ignored, onUndo = { onEvent(HomeEvent.UndoIgnore(ignored.paymentId)) }) }
        }
    }
    state.incomeBar?.let { bar ->
        // 1.0.0 part I (I 262, I 263): in the question's place, keyed by the money in, as "Payment ignored" is.
        item(key = "income-bar-${bar.expenseId}") {
            AnimatedItem { IncomeAnsweredBanner(bar, onUndo = { onEvent(HomeEvent.UndoIncome(bar.expenseId)) }) }
        }
    }
    state.question?.let { question ->
        // 1.0.0 part I (I 261): in the payment card's place while no payment waits. Keyed by the money in, so the next
        // question fades in where the answered one was.
        item(key = "is-this-income-${question.id}") {
            AnimatedItem { IncomeQuestionCard(question, today = state.today, onEvent = onEvent) }
        }
    }
    when (val content = state.content) {
        is HomeContent.FamilyMonth -> familyMonthItems(content, onEvent)
        is HomeContent.Tracking -> trackingItems(content, state.cardBills, state.lent, onEvent)
        HomeContent.StartFresh -> {
            lentItems(state.lent, onEvent)
            item(key = "start-fresh-${state.currency}") {
                AnimatedItem {
                    if (state.currency == Expense.INR) {
                        StartFreshState(onAdd = { onEvent(HomeEvent.AddExpense) })
                    } else {
                        NewCurrencyState(currency = state.currency, onAdd = { onEvent(HomeEvent.AddExpense) })
                    }
                }
            }
        }
        is HomeContent.Manual -> manualItems(content, state.lent, onEvent)
    }
}

/**
 * The caption under the month's amount on the Me side: by the kind of content, and in another currency than rupees
 * with its name (1.0.0 part G5, spec-G.md b7): "your spending in US dollars" (G 196), "added by hand in US dollars"
 * (G 201), "nothing yet in US dollars" (G 194).
 */
@Composable
private fun spentCaption(state: HomeUiState): String {
    if (state.currency == Expense.INR) return stringResource(state.content.spentCaption)
    val words = currencyWords(state.currency)
    return when (state.content) {
        HomeContent.StartFresh -> stringResource(R.string.home_spent_caption_other_empty, words)
        is HomeContent.Manual -> stringResource(R.string.home_spent_caption_other_manual, words)
        else -> stringResource(R.string.home_spent_caption_other, words)
    }
}

/** The caption under the month's amount for each kind of content. */
private val HomeContent.spentCaption: Int
    @StringRes get() = when (this) {
        is HomeContent.Tracking -> R.string.home_spent_caption_tracking
        HomeContent.StartFresh -> R.string.home_spent_caption_start_fresh
        is HomeContent.Manual -> R.string.home_spent_caption_manual
        // The family month's caption is [HomeUiState.familyCaption]; this is never read for it.
        is HomeContent.FamilyMonth -> R.string.home_spent_caption_family
    }

/**
 * The tracking body: payment waiting for a decision, GROUPS and the split totals (1.0.0: the label, E 146), CARD BILLS
 * (design 02-everyday/145), LENT AND BORROWED (design/spec/screens/02-everyday 248, 250; 1.0.0: E 146, E 147), the Latest
 * header and the latest expenses.
 */
private fun LazyListScope.trackingItems(
    content: HomeContent.Tracking,
    cardBills: List<CardBillSummary>,
    lent: LentEntry?,
    onEvent: (HomeEvent) -> Unit,
) {
    content.detected?.let { payment ->
        // Keyed by the payment, so a new one fades in where the decided one was.
        item(key = "detected-${payment.id}") { AnimatedItem { DetectedPaymentCard(payment = payment, onEvent = onEvent) } }
    }
    content.splitTotals?.let { totals ->
        // 1.0.0 part E3 (spec-E.md b12, Q3 A; E 146): GROUPS above the tiles whenever they show, so YOU OWE reads as
        // group money and never as money borrowed. A heading, read "Groups".
        item(key = "groups-label") { AnimatedItem { SectionLabel(text = stringResource(R.string.home_groups_label)) } }
        item(key = "split-totals") { AnimatedItem { SplitTotalTiles(totals = totals, onClick = { onEvent(HomeEvent.SplitTotalsClicked) }) } }
    }
    if (cardBills.isNotEmpty()) {
        item(key = "card-bills-label") { AnimatedItem { SectionLabel(text = stringResource(R.string.cardbill_home_label)) } }
        item(key = "card-bills") { AnimatedItem { CardBillsCard(bills = cardBills, onOpen = { onEvent(HomeEvent.OpenCardBill(it)) }) } }
    }
    lentItems(lent, onEvent)
    // The LATEST label alone, with no "+ Add" (spec-F.md b1). With nothing under it, no label, as in manual mode (the
    // Family side with no family yet, a waiting payment only).
    if (content.latest.isNotEmpty()) {
        item(key = "latest-header") { AnimatedItem { SectionLabel(text = stringResource(R.string.home_latest_title)) } }
        expenseItems(content.latest, onEvent)
    }
}

/**
 * The manual-mode body: the payment waiting while payment notifications are on (1.0.0 part A, A 17), the tracking tip,
 * LENT AND BORROWED (H 233), the Latest label and the latest expenses. No "Add expense" at the end of the list (spec-F.md
 * b1).
 */
private fun LazyListScope.manualItems(content: HomeContent.Manual, lent: LentEntry?, onEvent: (HomeEvent) -> Unit) {
    content.detected?.let { payment ->
        // Keyed by the payment, as in the tracking body, so a new one fades in where the decided one was.
        item(key = "detected-${payment.id}") { AnimatedItem { DetectedPaymentCard(payment = payment, onEvent = onEvent) } }
    }
    if (content.showTrackingTip) {
        item(key = "tracking-tip") {
            AnimatedItem {
                TrackingTipCard(
                    onTurnOn = { onEvent(HomeEvent.TurnOnTracking) },
                    onNotNow = { onEvent(HomeEvent.DismissTrackingTip) },
                )
            }
        }
    }
    lentItems(lent, onEvent)
    if (content.latest.isNotEmpty()) {
        item(key = "latest-label") { AnimatedItem { SectionLabel(text = stringResource(R.string.home_latest_title)) } }
        expenseItems(content.latest, onEvent)
    }
}

/**
 * LENT AND BORROWED and its card (1.0.0 part E3, spec-E.md b12; design/spec/v1.0.0 E 146, E 147, H 231; before 1.0.0
 * LENT, design/spec/screens/02-everyday 248, 250): up to two Info Rows, each with the 3D cash icon and a chevron.
 * "₹7,000 still to come back" / "From 2 people" ("From Rahul" for one person) opens Lent and borrowed on its Lent side;
 * "₹4,000 still to give back" / "To 2 people" ("To Sneha") opens it on its Borrowed side. A row only while its amount
 * is above 0; nothing while nothing is out either way. The card's padding and the 12 between the rows are E 146's: each
 * row's 4 above and below in the design is the row's own touch area, which [InfoRow] reaches past its 44 (48 in all).
 * The label is a heading, read "Lent and borrowed"; each row is read as its two lines, "₹7,000 still to come back, From
 * 2 people".
 */
private fun LazyListScope.lentItems(lent: LentEntry?, onEvent: (HomeEvent) -> Unit) {
    if (lent == null) return
    item(key = "lent-label") { AnimatedItem { SectionLabel(text = stringResource(R.string.lend_home_label)) } }
    item(key = "lent") {
        AnimatedItem {
            SurfaceCard {
                if (lent.stillOutMinor > 0) {
                    InfoRow(
                        title = stringResource(R.string.lend_home_still_out, formatMoney(lent.stillOutMinor, lent.currency)),
                        subtitle = if (lent.onlyName != null) {
                            stringResource(R.string.lend_home_from_one, lent.onlyName)
                        } else {
                            pluralStringResource(R.plurals.lend_home_from_people, lent.people, lent.people)
                        },
                        icon = AppIcon.Cash,
                        onClick = { onEvent(HomeEvent.OpenLent(LoanDirection.LENT)) },
                        opens = true,
                    )
                }
                if (lent.toGiveBackMinor > 0) {
                    InfoRow(
                        title = stringResource(R.string.lend_home_still_to_give_back, formatMoney(lent.toGiveBackMinor, lent.currency)),
                        subtitle = if (lent.onlyLenderName != null) {
                            stringResource(R.string.lend_home_to_one, lent.onlyLenderName)
                        } else {
                            pluralStringResource(R.plurals.lend_home_to_people, lent.lenders, lent.lenders)
                        },
                        icon = AppIcon.Cash,
                        onClick = { onEvent(HomeEvent.OpenLent(LoanDirection.BORROWED)) },
                        opens = true,
                    )
                }
            }
        }
    }
}

/** One row per expense, drawn as Activity draws it; the amount is the person's share. */
private fun LazyListScope.expenseItems(expenses: List<ActivityItem>, onEvent: (HomeEvent) -> Unit) {
    items(expenses, key = { "expense-${it.id}" }) { expense ->
        AnimatedItem {
            ActivityItemRow(item = expense, onClick = { onEvent(HomeEvent.ExpenseTapped(expense.id)) })
        }
    }
}

/** The month's name as the spent card writes it, for example "November", in the phone's language. */
@Composable
private fun monthName(month: YearMonth): String {
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { DateTimeFormatter.ofPattern("LLLL", locale) }
    return month.format(formatter)
}

/** Today's date as the greeting writes it, for example "Sunday, 16 Nov", in the phone's language. */
@Composable
private fun todayLabel(today: LocalDate): String {
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { DateTimeFormatter.ofPattern("EEEE, d MMM", locale) }
    return today.format(formatter)
}

/** When a payment was seen, as the payment card writes it: "now", "5 min ago", "3 h ago" or "14 Nov". */
@Composable
private fun SeenAt.label(): String = when (this) {
    SeenAt.Now -> stringResource(R.string.home_seen_now)
    is SeenAt.MinutesAgo -> pluralStringResource(R.plurals.home_seen_minutes, minutes, minutes)
    is SeenAt.HoursAgo -> pluralStringResource(R.plurals.home_seen_hours, hours, hours)
    is SeenAt.OnDate -> {
        val locale = LocalConfiguration.current.locales[0]
        val formatter = remember(locale) { DateTimeFormatter.ofPattern("d MMM", locale) }
        date.format(formatter)
    }
}

/**
 * The top row: the avatar, "Hey <name>" over today's date, and the Me or Family toggle at the end. Without a name
 * the greeting reads "Hey there" and the avatar is left out.
 *
 * @param user who the greeting is for.
 * @param today today's date.
 * @param view the chosen side of the toggle.
 * @param showsToggle 1.0.0 part G5: false in another currency than rupees, where nothing is beside the greeting (owner
 * G1, option C; G 194 to G 203), so the name and the date have the whole row.
 * @param onViewChange called with the side the person switched to.
 */
@Composable
private fun Greeting(user: HomeUser, today: LocalDate, view: HomeView, showsToggle: Boolean, onViewChange: (HomeView) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Space.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val name = user.firstName
        if (name != null) {
            Avatar(initial = name.take(1).uppercase(), color = user.avatarColor, photo = LocalSelfPhoto.current)
        }
        Column(modifier = Modifier.weight(1f)) {
            AppText(
                text = if (name != null) {
                    stringResource(R.string.home_greeting, name)
                } else {
                    stringResource(R.string.home_greeting_no_name)
                },
                style = AppTheme.type.headingM,
                modifier = Modifier.semantics { heading() },
                color = AppTheme.colors.textPrimary,
            )
            AppText(text = todayLabel(today), style = AppTheme.type.caption, color = AppTheme.colors.textSecondary)
        }
        if (showsToggle) {
            SegmentedToggle(
                left = stringResource(R.string.home_view_me),
                right = stringResource(R.string.home_view_family),
                selected = if (view == HomeView.Me) SegmentedToggleSide.Left else SegmentedToggleSide.Right,
                onSelectedChange = { side ->
                    onViewChange(if (side == SegmentedToggleSide.Left) HomeView.Me else HomeView.Family)
                },
            )
        }
    }
}

/**
 * The switched bar (1.0.0 part G5, spec-G.md b5; design/spec/v1.0.0 G 199): a link opened [SwitchedBar.shown] while
 * another currency was open. The look of the offline bar (`color/accent/yellow-soft`, the 3D coins): "Showing rupees" /
 * "You opened a payment in rupees. For US dollars, go to You and switch back." No button (owner G1, 21 Dec); read as
 * text when it appears.
 */
@Composable
private fun SwitchedBanner(bar: SwitchedBar) {
    val opened = when (bar.by) {
        SwitchedBy.Payment -> stringResource(R.string.currency_switched_payment, currencyWords(bar.shown))
        SwitchedBy.Groups -> stringResource(R.string.currency_switched_groups)
        SwitchedBy.CardBills -> stringResource(R.string.currency_switched_card_bills)
        SwitchedBy.Family -> stringResource(R.string.currency_switched_family)
    }
    Banner(
        title = stringResource(R.string.currency_switched_title, currencyWords(bar.shown)),
        subtitle = stringResource(R.string.currency_switched_body, opened, currencyWords(bar.previous)),
        icon = AppIcon.Coins,
    )
}

/**
 * The line about payments that wait in other currencies (1.0.0 part G5, spec-G.md b11; design/spec/v1.0.0 G 197, G 198):
 * a list card with the 3D clock, "2 payments in rupees are waiting" / "To add or ignore them, go to You and switch to
 * rupees.", or with more than one other currency "3 payments in other currencies are waiting" / "Choose a currency in
 * You to see them.". Words only: no chevron and no tap (owner G1, 21 Dec); a screen reader reads it as text.
 */
@Composable
private fun WaitingElsewhereLine(waiting: WaitingElsewhere) {
    val currency = waiting.currency
    val title = if (currency != null) {
        pluralStringResource(R.plurals.currency_waiting_title, waiting.count, waiting.count, currencyWords(currency))
    } else {
        pluralStringResource(R.plurals.currency_waiting_others_title, waiting.count, waiting.count)
    }
    val body = if (currency != null) {
        pluralStringResource(R.plurals.currency_waiting_body, waiting.count, currencyWords(currency))
    } else {
        stringResource(R.string.currency_waiting_others_body)
    }
    SurfaceCard {
        InfoRow(title = title, subtitle = body, icon = AppIcon.Clock, modifier = Modifier.semantics(mergeDescendants = true) {})
    }
}

/**
 * The soft yellow banner that says the phone is offline. Screen readers announce it when it appears.
 *
 * @param familyMonth true on the Family side with a family: the family month syncs when the phone is back online
 * (06-family/07); otherwise splits do.
 */
@Composable
private fun OfflineBanner(familyMonth: Boolean) {
    Banner(
        title = stringResource(R.string.home_offline_title),
        subtitle = stringResource(if (familyMonth) R.string.home_offline_body_family else R.string.home_offline_body),
        icon = AppIcon.WifiOff,
    )
}

/**
 * "Bill marked as paid" / "HDFC Millennia" with a Secondary Medium "Undo" (v0.3.3 17): a Card bill payment closed the
 * bill (docs/card-bills.md D30). Undo says the payment paid no bill, and the bill is back on Home.
 */
@Composable
private fun BillPaidBanner(notice: BillPaidNotice, onUndo: () -> Unit) {
    Banner(
        title = stringResource(R.string.cardbill_paid_notice_title),
        subtitle = notice.cardName ?: stringResource(R.string.onboarding_account_credit_card),
        icon = AppIcon.CheckCircle,
    ) {
        AppButton(
            label = stringResource(R.string.cardbill_paid_notice_undo),
            onClick = onUndo,
            style = ButtonStyle.Secondary,
            size = ButtonSize.Medium,
        )
    }
}

/**
 * "Payment ignored" / "₹450 at Swiggy" with a Secondary Medium "Undo" (v0.3.3 70, 71): the Banner with the 3D eye-off
 * icon on `color/accent/yellow-soft`. Screen readers read it out when it appears.
 */
@Composable
private fun IgnoredBanner(payment: IgnoredPayment, onUndo: () -> Unit) {
    val merchant = payment.merchant ?: stringResource(R.string.home_detected_no_merchant)
    Banner(
        title = stringResource(R.string.home_ignored_title),
        subtitle = stringResource(payment.payeeWording.amountAndPayee, formatMoney(payment.amountMinor, payment.currency), merchant),
        icon = AppIcon.EyeOff,
    ) {
        AppButton(
            label = stringResource(R.string.home_ignored_undo),
            onClick = onUndo,
            style = ButtonStyle.Secondary,
            size = ButtonSize.Medium,
        )
    }
}

/**
 * What the person answered to "Is this income?", in the question's place with a Secondary Medium "Undo", in the look of
 * "Payment ignored" (1.0.0 part I, spec-I.md b3): the 3D sprout "Counted as income" / "+₹12,000 from Lumen Design Studio
 * LLP" (I 262), or the 3D plus "Kept as money in" / "You won't be asked about Lumen Design Studio LLP again." (I 263).
 * Screen readers read it out when it appears, "plus ₹12,000" for "+₹12,000".
 */
@Composable
private fun IncomeAnsweredBanner(bar: HomeIncomeBar, onUndo: () -> Unit) {
    val title: String
    val subtitle: String
    val spoken: String
    when (bar) {
        is HomeIncomeBar.Counted -> {
            val amount = formatMoney(bar.amountMinor, bar.currency)
            title = stringResource(R.string.income_bar_counted_title)
            subtitle = incomeFrom(stringResource(R.string.income_amount_plus, amount), bar.payer)
            spoken = spokenMoneyText(
                stringResource(R.string.home_income_counted_spoken, title, incomeFrom(stringResource(R.string.income_amount_spoken, amount), bar.payer)),
            )
        }
        is HomeIncomeBar.Kept -> {
            title = stringResource(R.string.home_income_kept_title)
            subtitle = stringResource(R.string.home_income_kept_body, bar.payer)
            spoken = stringResource(R.string.income_bar_spoken, title, subtitle)
        }
    }
    Banner(
        title = title,
        subtitle = subtitle,
        icon = if (bar is HomeIncomeBar.Counted) AppIcon.Sprout else AppIcon.Plus,
        spoken = spoken,
    ) {
        AppButton(
            label = stringResource(R.string.income_bar_undo),
            onClick = onUndo,
            style = ButtonStyle.Secondary,
            size = ButtonSize.Medium,
        )
    }
}

/** "+₹12,000 from Lumen Design Studio LLP" with [amount] as given, or [amount] alone for a payer nothing names. */
@Composable
private fun incomeFrom(amount: String, payer: String?): String =
    if (payer == null) amount else stringResource(R.string.income_bar_counted_from, amount, payer)

/**
 * Home's question about money in (1.0.0 part I, spec-I.md b3; design/spec/v1.0.0 I 261, I 264, I 265), in the payment
 * card's frame: the Tag "Money in" with where it was read and when ("••4521 · 9:05"; "HDFC Bank · 9:05" for a bank app's
 * notification; an earlier day's date), "+₹12,000 from Lumen Design Studio LLP", "Is this income? It came by bank transfer
 * from a company.", then Income and Not income. With more waiting, "1 more after this" under a line: text, not a button.
 *
 * The Tag, the title and the question are one target that opens the money in's page, and one stop for screen readers:
 * "Money in, plus ₹12,000 from Lumen Design Studio LLP. Is this income? It came by bank transfer from a company."
 *
 * @param question what is asked.
 * @param today today's date: the money in of today shows its time.
 * @param onEvent receives the answer.
 */
@Composable
private fun IncomeQuestionCard(question: IncomeQuestion, today: LocalDate, onEvent: (HomeEvent) -> Unit) {
    HighlightCard {
        val tag = stringResource(R.string.home_income_tag)
        val ask = stringResource(R.string.home_income_question)
        val amount = formatMoney(question.amountMinor, Expense.INR)
        val said = stringResource(
            R.string.home_income_card_spoken,
            tag,
            stringResource(R.string.income_bar_counted_from, stringResource(R.string.income_amount_spoken, amount), question.payer),
            ask,
        )
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(Radius.sm))
                .clickable(onClickLabel = stringResource(R.string.home_income_open)) {
                    onEvent(HomeEvent.ExpenseTapped(ActivityItemId.Expense(question.id)))
                }
                .semantics { contentDescription = said },
            verticalArrangement = Arrangement.spacedBy(Space.s12),
        ) {
            Row(modifier = Modifier.fillMaxWidth().clearAndSetSemantics {}, verticalAlignment = Alignment.CenterVertically) {
                Tag(label = tag, tone = TagTone.Brand)
                AppText(
                    text = incomeSourceText(question, today),
                    style = AppTheme.type.caption,
                    modifier = Modifier.weight(1f).padding(start = Space.s8),
                    color = AppTheme.colors.textSecondary,
                    textAlign = TextAlign.End,
                )
            }
            Column(modifier = Modifier.clearAndSetSemantics {}, verticalArrangement = Arrangement.spacedBy(Space.s4)) {
                AppText(
                    text = stringResource(R.string.income_bar_counted_from, stringResource(R.string.income_amount_plus, amount), question.payer),
                    style = AppTheme.type.headingL,
                    modifier = Modifier.fillMaxWidth(),
                    color = AppTheme.colors.textPrimary,
                )
                AppText(
                    text = ask,
                    style = AppTheme.type.bodyM,
                    modifier = Modifier.fillMaxWidth(),
                    color = AppTheme.colors.textSecondary,
                )
            }
        }
        EqualActions(spacing = Space.s8) {
            AppButton(
                label = stringResource(R.string.home_income_yes),
                onClick = { onEvent(HomeEvent.CountIncome(question.id)) },
                style = ButtonStyle.Primary,
                size = ButtonSize.Medium,
            )
            AppButton(
                label = stringResource(R.string.home_income_no),
                onClick = { onEvent(HomeEvent.NotIncome(question.id)) },
                style = ButtonStyle.Secondary,
                size = ButtonSize.Medium,
            )
        }
        if (question.moreAfter > 0) {
            CardDivider()
            AppText(
                text = pluralStringResource(R.plurals.home_income_more, question.moreAfter, question.moreAfter),
                style = AppTheme.type.bodyM,
                modifier = Modifier.fillMaxWidth(),
                color = AppTheme.colors.textSecondary,
            )
        }
    }
}

/** The top right of the question's card: "••4521 · 9:05", "HDFC Bank · 9:05", "••4521 · 15 Nov", or the time alone. */
@Composable
internal fun incomeSourceText(question: IncomeQuestion, today: LocalDate): String {
    val locale = LocalConfiguration.current.locales[0]
    val day = question.arrivedAt.toLocalDate()
    val at = if (day == today) {
        val time = remember(locale) { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale) }
        question.arrivedAt.toLocalTime().format(time)
    } else {
        SeenAt.OnDate(day).label()
    }
    return question.app?.let { stringResource(R.string.paynotif_home_source, stringResource(it.name), at) }
        ?: question.accountLast4?.let { stringResource(R.string.home_detected_source, it, at) }
        ?: at
}

/** The line in a [HighlightCard] between the actions and what waits after this one. */
@Composable
private fun CardDivider() {
    Box(modifier = Modifier.fillMaxWidth().height(DividerHeight).background(AppTheme.colors.borderSubtle))
}

/**
 * The raised card with a yellow outline and a yellow band under it, used for the detected payment, Home's question about
 * money in and the tip.
 * Radius 24, `color/bg/surface-raised`, 16 padding inside the 2dp outline, 12 between the parts.
 *
 * @param content the parts of the card, top to bottom.
 */
@Composable
internal fun HighlightCard(content: @Composable ColumnScope.() -> Unit) {
    RaisedSurface(
        faceColor = AppTheme.colors.bgSurfaceRaised,
        edgeColor = AppTheme.colors.accentYellowEdge,
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = Radius.xl,
        border = BorderStroke(HighlightBorderWidth, AppTheme.colors.accentYellow),
        contentAlignment = Alignment.TopStart,
    ) {
        // Split and Not now take the lighter Secondary face, so they do not look disabled on the grey card.
        OnRaisedSurface {
            Column(
                modifier = Modifier.fillMaxWidth().padding(Space.s16 + HighlightBorderWidth),
                verticalArrangement = Arrangement.spacedBy(Space.s12),
                content = content,
            )
        }
    }
}

/**
 * The payment found in SMS (or, 1.0.0 part A, in a notification: A 11) with its Add, Split and Ignore buttons (no Split
 * for a card bill payment), and "Lent to a friend" under them for a payment that can be lent
 * (design/spec/screens/02-everyday 00).
 *
 * @param payment the payment to decide on.
 * @param onEvent receives the choice.
 */
@Composable
private fun DetectedPaymentCard(payment: DetectedPayment, onEvent: (HomeEvent) -> Unit) {
    HighlightCard {
        // The tag, the source, the title and the note describe one payment: screen readers read them as one item,
        // with the same 12dp gap between the two parts as the card has. The buttons stay separate. One read from a
        // notification is read as "Payment detected from a Gmail notification, ₹180 at Swiggy" (A 11).
        val fromNotification = payment.app?.let { detectedFromNotification(payment, it) }
        Column(
            modifier = if (fromNotification != null) {
                Modifier.clearAndSetSemantics { contentDescription = fromNotification }
            } else {
                Modifier.semantics(mergeDescendants = true) {}
            },
            verticalArrangement = Arrangement.spacedBy(Space.s12),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Tag(label = stringResource(R.string.home_detected_tag), tone = TagTone.Yellow)
                // Pushed to the end; the start padding keeps it clear of the tag when a large font makes both wide.
                AppText(
                    text = detectedSourceText(payment),
                    style = AppTheme.type.caption,
                    modifier = Modifier.weight(1f).padding(start = Space.s8),
                    color = AppTheme.colors.textSecondary,
                    textAlign = TextAlign.End,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(Space.s4)) {
                val merchant = payment.merchant ?: stringResource(R.string.home_detected_no_merchant)
                // A payee known only by its UPI ID is shown whole and breaks only after its "@" ("₹312 to" /
                // "uberindia.rides@" / "hdfcbank"), never in the middle; screen readers read the plain sentence.
                val shownMerchant = upiIdLineBreaks(merchant)
                val isUpiId = shownMerchant != merchant
                val amount = formatMoney(payment.amountMinor, payment.currency)
                val headline = stringResource(payment.payeeWording.amountAndPayee, amount, merchant)
                AppText(
                    text = stringResource(payment.payeeWording.amountAndPayee, amount, shownMerchant),
                    style = AppTheme.type.headingL,
                    modifier = Modifier.fillMaxWidth().then(if (isUpiId) Modifier.readAs(headline) else Modifier),
                    color = AppTheme.colors.textPrimary,
                )
                payment.lastSplitWith?.let { group ->
                    val lastSplit = stringResource(R.string.home_detected_last_split, merchant, group)
                    AppText(
                        text = stringResource(R.string.home_detected_last_split, shownMerchant, group),
                        style = AppTheme.type.bodyM,
                        modifier = Modifier.fillMaxWidth().then(if (isUpiId) Modifier.readAs(lastSplit) else Modifier),
                        color = AppTheme.colors.textSecondary,
                    )
                }
                // 1.0.0 part E2 (E 112): who the payment may be paying back, in the same place and style; the view
                // model leaves the line above out when this shows.
                payment.payBack?.hint?.let { hint ->
                    AppText(
                        text = payBackHintText(hint),
                        style = AppTheme.type.bodyM,
                        modifier = Modifier.fillMaxWidth(),
                        color = AppTheme.colors.textSecondary,
                    )
                }
            }
        }
        EqualActions(spacing = Space.s8) {
            AppButton(
                label = stringResource(R.string.home_detected_add),
                onClick = { onEvent(HomeEvent.AddDetectedPayment(payment.id)) },
                style = ButtonStyle.Primary,
                size = ButtonSize.Medium,
            )
            // A card bill payment is not spending, so it is not split: Add and Ignore only.
            if (payment.splittable) {
                AppButton(
                    label = stringResource(R.string.home_detected_split),
                    onClick = { onEvent(HomeEvent.SplitDetectedPayment(payment.id)) },
                    style = ButtonStyle.Secondary,
                    size = ButtonSize.Medium,
                )
            }
            AppButton(
                label = stringResource(R.string.home_detected_ignore),
                onClick = { onEvent(HomeEvent.IgnoreDetectedPayment(payment.id)) },
                style = ButtonStyle.Ghost,
                size = ButtonSize.Medium,
            )
        }
        // Lent to a friend (design/spec/screens/02-everyday 00, 33): full width under the three, above "Review all".
        // 1.0.0 part E2 (E 112): "Lent or paid back" for a payment that can be paying back money borrowed.
        if (payment.lendable) {
            val payBack = payment.payBack != null
            AppButton(
                label = stringResource(if (payBack) R.string.lend_payback_title else R.string.lend_action),
                onClick = {
                    onEvent(if (payBack) HomeEvent.PayBackDetectedPayment(payment.id) else HomeEvent.LendDetectedPayment(payment.id))
                },
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.Ghost,
                size = ButtonSize.Medium,
            )
        }
        if (payment.othersWaiting > 0) {
            // Several wait: a line under the actions, then "Review all N" opens them as a stack (design 33).
            CardDivider()
            val waiting = payment.othersWaiting + 1
            AppButton(
                label = pluralStringResource(R.plurals.home_detected_review_all, waiting, waiting),
                onClick = { onEvent(HomeEvent.ReviewAll) },
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.Ghost,
                size = ButtonSize.Medium,
            )
        }
    }
}

/**
 * The top right of the payment card: where the payment was read and when, "••4521 · now"; a notification's payment
 * names its app in place of the account (1.0.0 part A, A 11: "Gmail · now"); "now" alone when neither is known.
 */
@Composable
internal fun detectedSourceText(payment: DetectedPayment): String {
    val seenAt = payment.seenAt.label()
    return payment.app?.let { stringResource(R.string.paynotif_home_source, stringResource(it.name), seenAt) }
        ?: payment.accountLast4?.let { stringResource(R.string.home_detected_source, it, seenAt) }
        ?: seenAt
}

/**
 * What a screen reader says for the payment card of a payment read from [app]'s notification (A 11): "Payment detected
 * from a Gmail notification, ₹180 at Swiggy", then the line about the last split when there is one. An amount in
 * another currency is read by its name.
 */
@Composable
private fun detectedFromNotification(payment: DetectedPayment, app: PaymentApp): String {
    val merchant = payment.merchant ?: stringResource(R.string.home_detected_no_merchant)
    val headline = stringResource(payment.payeeWording.amountAndPayee, formatMoney(payment.amountMinor, payment.currency), merchant)
    val from = stringResource(app.from)
    // 1.0.0 part E2 (E 112): the paying-back hint is read in the last split's place.
    val line = payment.payBack?.hint?.let { payBackHintText(it) }
        ?: payment.lastSplitWith?.let { group -> stringResource(R.string.home_detected_last_split, merchant, group) }
    val said = line?.let {
        stringResource(R.string.paynotif_home_detected_description_last_split, from, headline, it)
    } ?: stringResource(R.string.paynotif_home_detected_description, from, headline)
    return spokenMoneyText(said)
}

/**
 * The tip in manual mode that offers automatic tracking.
 *
 * @param onTurnOn called by "Turn on".
 * @param onNotNow called by "Not now".
 */
@Composable
private fun TrackingTipCard(onTurnOn: () -> Unit, onNotNow: () -> Unit) {
    HighlightCard {
        Tag(label = stringResource(R.string.home_tip_tag), tone = TagTone.Yellow)
        Column(verticalArrangement = Arrangement.spacedBy(Space.s4)) {
            AppText(
                text = stringResource(R.string.home_tip_title, stringResource(R.string.app_name)),
                style = AppTheme.type.headingM,
                modifier = Modifier.fillMaxWidth(),
                color = AppTheme.colors.textPrimary,
            )
            AppText(
                text = stringResource(R.string.home_tip_body),
                style = AppTheme.type.bodyM,
                modifier = Modifier.fillMaxWidth(),
                color = AppTheme.colors.textSecondary,
            )
        }
        EqualActions(spacing = Space.s12) {
            AppButton(
                label = stringResource(R.string.home_tip_turn_on),
                onClick = onTurnOn,
                style = ButtonStyle.Primary,
                size = ButtonSize.Medium,
            )
            AppButton(
                label = stringResource(R.string.home_tip_not_now),
                onClick = onNotNow,
                style = ButtonStyle.Secondary,
                size = ButtonSize.Medium,
            )
        }
    }
}

/** The two passes of [EqualActions]: the unplaced copy that gives the widest label, then the buttons shown. */
private enum class EqualActionsSlot { Probe, Buttons }

/**
 * Buttons side by side in equal widths, top aligned, as the design draws the card actions. When one label does
 * not fit its share on one line (a large font size), the buttons are stacked at full width instead, so no word is
 * broken. Review payments' footer uses it too (Ignore, Lent, Add; design/spec/screens/02-everyday 34).
 *
 * @param spacing the space between two buttons, across or down.
 * @param content the buttons, in order.
 */
@Composable
internal fun EqualActions(spacing: Dp, content: @Composable () -> Unit) {
    SubcomposeLayout(modifier = Modifier.fillMaxWidth()) { constraints ->
        val gap = spacing.roundToPx()
        val width = constraints.maxWidth
        // A copy of the buttons in one column, measured at their natural width only to choose the arrangement: the
        // column is as wide as the widest label. It is never placed, and screen readers and tests never see it.
        // Intrinsic measurements are not used because they keep the fallback font after the app font loads.
        val widest = subcompose(EqualActionsSlot.Probe) { Column(Modifier.clearAndSetSemantics {}) { content() } }
            .maxOfOrNull { it.measure(Constraints()).width } ?: 0
        val measurables = subcompose(EqualActionsSlot.Buttons, content)
        val count = measurables.size
        if (count == 0) return@SubcomposeLayout layout(width, 0) {}
        val share = (width - gap * (count - 1)) / count
        val fits = widest <= share
        if (fits) {
            // The last button takes the pixels left over by the division, so the row ends exactly at the edge.
            val last = width - (share + gap) * (count - 1)
            val placeables = measurables.mapIndexed { index, button ->
                button.measure(Constraints.fixedWidth(if (index == count - 1) last else share))
            }
            layout(width, placeables.maxOf { it.height }) {
                placeables.forEachIndexed { index, button -> button.placeRelative((share + gap) * index, 0) }
            }
        } else {
            val placeables = measurables.map { it.measure(Constraints.fixedWidth(width)) }
            layout(width, placeables.sumOf { it.height } + gap * (count - 1)) {
                var y = 0
                placeables.forEach { button ->
                    button.placeRelative(0, y)
                    y += button.height + gap
                }
            }
        }
    }
}

/**
 * The two tiles with what others owe the person and what the person owes. Both tiles keep the same height
 * when one of them wraps at a large font size. Each opens the Groups tab, as Activity's month tiles open Month view.
 * The design draws only amounts above ₹0, in green and red; ₹0 is in the neutral text colour, as the Groups card
 * and the Group page show a settled ₹0, so the colour never says money is owed when none is.
 *
 * @param totals the two amounts.
 * @param onClick called when either tile is tapped.
 */
@Composable
private fun SplitTotalTiles(totals: SplitTotals, onClick: () -> Unit) {
    val owedToYouLabel = stringResource(R.string.home_owed_to_you)
    val youOweLabel = stringResource(R.string.home_you_owe)
    val openLabel = stringResource(R.string.home_open_groups)
    val tileModifier = Modifier
        .clip(RoundedCornerShape(Radius.lg))
        .clickable(onClickLabel = openLabel, role = Role.Button, onClick = onClick)
    StatTilePair(
        first = {
            StatTile(
                label = owedToYouLabel,
                // Splits are in rupees only (spec-G.md decision 7).
                value = formatMoney(totals.owedToYouMinor, Expense.INR),
                modifier = tileModifier,
                tone = if (totals.owedToYouMinor > 0) StatTileTone.Positive else StatTileTone.Neutral,
            )
        },
        second = {
            StatTile(
                label = youOweLabel,
                value = formatMoney(totals.youOweMinor, Expense.INR),
                modifier = tileModifier,
                tone = if (totals.youOweMinor > 0) StatTileTone.Negative else StatTileTone.Neutral,
            )
        },
    )
}

/**
 * The empty state for a fresh start, with the button that adds the first expense by hand.
 *
 * @param onAdd called by "Add one by hand".
 */
@Composable
private fun StartFreshState(onAdd: () -> Unit) {
    EmptyState(
        icon = AppIcon.Sprout,
        title = stringResource(R.string.home_start_fresh_title),
        body = stringResource(R.string.home_start_fresh_body),
        action = {
            AppButton(
                label = stringResource(R.string.home_start_fresh_action),
                onClick = onAdd,
                style = ButtonStyle.Secondary,
                size = ButtonSize.Medium,
            )
        },
    )
}

/**
 * Home in a currency with nothing in it yet (1.0.0 part G5; design/spec/v1.0.0 G 194), in Fresh start's place and with
 * its look: the 3D coins, "Spending in US dollars" / "Add what you pay in US dollars. It stays apart from your rupees."
 * and "Add one by hand", which opens Add expense in this currency.
 *
 * @param currency the open currency.
 * @param onAdd called by "Add one by hand".
 */
@Composable
private fun NewCurrencyState(currency: String, onAdd: () -> Unit) {
    val words = currencyWords(currency)
    EmptyState(
        icon = AppIcon.Coins,
        title = stringResource(R.string.currency_home_empty_title, words),
        body = stringResource(R.string.currency_home_empty_body, words),
        action = {
            AppButton(
                label = stringResource(R.string.currency_home_empty_action),
                onClick = onAdd,
                style = ButtonStyle.Secondary,
                size = ButtonSize.Medium,
            )
        },
    )
}

/**
 * The CARD BILLS list card (design 02-everyday/145; docs/card-bills.md 2.4): one Info Row per card, "HDFC Millennia
 * bill" / "₹24,300 due in 5 days · friends owe ₹8,200". A row opens the Card bill view.
 */
@Composable
private fun CardBillsCard(bills: List<CardBillSummary>, onOpen: (Long) -> Unit) {
    SurfaceCard {
        bills.forEach { bill ->
            InfoRow(
                title = stringResource(R.string.cardbill_home_title, bill.cardName ?: stringResource(R.string.onboarding_account_credit_card)),
                subtitle = cardBillLine(bill),
                icon = AppIcon.Card,
                onClick = { onOpen(bill.billId) },
            )
        }
    }
}

/** "₹24,300 due in 5 days", "₹24,300 was due 14 Nov", "₹24,300 to pay", then " · friends owe ₹8,200" when they do. */
@Composable
private fun cardBillLine(bill: CardBillSummary): String {
    // Card bills are in rupees only (spec-G.md decision 7).
    val amount = formatMoney(bill.totalMinor, Expense.INR)
    val line = when (val state = bill.state) {
        is BillState.DueIn -> pluralStringResource(R.plurals.cardbill_home_due_in, state.days, amount, state.days)
        BillState.DueToday -> stringResource(R.string.cardbill_home_due_today, amount)
        BillState.DueTomorrow -> stringResource(R.string.cardbill_home_due_tomorrow, amount)
        is BillState.Overdue -> stringResource(R.string.cardbill_home_was_due, amount, dayMonth(state.dueDate))
        // Paid bills are not on Home; the line still reads as a bill to pay.
        BillState.NoDate, is BillState.Paid -> stringResource(R.string.cardbill_home_no_date, amount)
    }
    return if (bill.friendsMinor > 0) stringResource(R.string.cardbill_home_friends, line, formatMoney(bill.friendsMinor, Expense.INR)) else line
}

