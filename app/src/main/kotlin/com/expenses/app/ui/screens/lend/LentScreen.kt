package com.expenses.app.ui.screens.lend

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.expenses.app.R
import com.expenses.app.data.model.Expense
import com.expenses.app.lend.LoanDirection
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.AppChip
import com.expenses.app.ui.components.BalanceCard
import com.expenses.app.ui.components.BalanceCardTone
import com.expenses.app.ui.components.BalanceRow
import com.expenses.app.ui.components.BalanceRowDirection
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.EmptyState
import com.expenses.app.ui.components.PageFrame
import com.expenses.app.ui.components.PlaceholderCard
import com.expenses.app.ui.components.PlaceholderRow
import com.expenses.app.ui.components.PlaceholderRowCount
import com.expenses.app.ui.components.PlaceholderTile
import com.expenses.app.ui.components.SectionLabel
import com.expenses.app.ui.components.SegmentedToggle
import com.expenses.app.ui.components.SegmentedToggleSide
import com.expenses.app.ui.components.StatTile
import com.expenses.app.ui.components.StatTilePair
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.format.currencyTag
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.motion.FadeThroughContent
import com.expenses.app.ui.screens.currency.currencyWords
import com.expenses.app.ui.screens.payment.shortDate
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space
import java.time.LocalDate

/** How many lines a person's name takes at most on Lent (C 80): two, then "...". */
private const val NameLines = 2

/**
 * The Lent screen (design/spec/screens/03-getting-paid-back 33, 35 to 37, 39 to 41): a push screen with the top bar
 * "Lent" and its action "Add"; the Balance Card STILL TO COME BACK (Positive, or Neutral with ₹0 when everyone has paid
 * back), the tiles LENT IN ALL and GOT BACK, the chips Open, Repaid and All, the people under PEOPLE (All: STILL OWE
 * YOU · 2 and PAID YOU BACK · 1), and the caption that the list is kept on this phone only. A chip with nobody shows
 * the empty block of `02-everyday/79`; nothing lent at all shows only the empty card with "Add a loan" (C 58); loading
 * shows placeholders (C 59). A person's name wraps to two lines at most; the amount never wraps (C 80).
 *
 * 1.0.0 part E3 (S13a; build/keep/v1.0.0/spec-E.md E 128 to E 132): the title is "Lent and borrowed", and under it, full
 * width, the Lent | Borrowed toggle, on every state. It switches the side in place: the toggle stays and the rest fades
 * through. The Borrowed side mirrors the Lent side: STILL TO GIVE BACK on the pink card (Negative), BORROWED and
 * GAVE BACK, rows "-₹3,000" (You owe, read "still to give back", never "minus"), and its own empty states.
 *
 * @param state what to show.
 * @param onEvent what the person did.
 * @param modifier layout changes from the caller.
 * @param currency 1.0.0: the open currency (an ISO 4217 code) for the loading frame; another than rupees shows its Tag
 * under the title (build/keep/v1.0.0/plan-1.0.md 2.7). What was read shows the Tag of the currency it was read in, so the
 * Tag and the amounts change together.
 * @param side 1.0.0 part E3: the side the toggle shows; it moves at once, before that side's people are read.
 */
@Composable
fun LentScreen(
    state: LentUiState,
    onEvent: (LentEvent) -> Unit,
    modifier: Modifier = Modifier,
    currency: String = Expense.INR,
    side: LoanDirection = state.side ?: LoanDirection.LENT,
) {
    PageFrame(
        title = stringResource(R.string.lend_lent_title),
        onBack = { onEvent(LentEvent.Back) },
        modifier = modifier,
        actionLabel = stringResource(R.string.lend_lent_add),
        onAction = { onEvent(LentEvent.AddLoan) },
        currencyTag = currencyTag(state.currency ?: currency),
    ) {
        LendSideToggle(side = side, onSide = { onEvent(LentEvent.Side(it)) })
        FadeThroughContent(
            targetState = state,
            contentKey = { it::class to it.side },
            isLoading = { it is LentUiState.Loading },
        ) { shown ->
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s12)) {
                when (shown) {
                    LentUiState.Loading -> LentLoading(side)
                    is LentUiState.Empty -> LentEmpty(shown.side, shown.currency, onEvent)
                    is LentUiState.Shown -> LentContent(shown, onEvent)
                }
            }
        }
    }
}

/** The side a state is about; null while loading. */
private val LentUiState.side: LoanDirection?
    get() = when (this) {
        LentUiState.Loading -> null
        is LentUiState.Empty -> side
        is LentUiState.Shown -> side
    }

/** The currency a state was read in; null while loading. */
private val LentUiState.currency: String?
    get() = when (this) {
        LentUiState.Loading -> null
        is LentUiState.Empty -> currency
        is LentUiState.Shown -> currency
    }

/**
 * The Lent | Borrowed toggle across the width (`Segmented Toggle (E)`, E 128 to E 132, E 142 to E 144), read "Lent,
 * selected" and "Borrowed, not selected". [locked] draws it State=Disabled with those words read (E 144).
 */
@Composable
internal fun LendSideToggle(side: LoanDirection, onSide: (LoanDirection) -> Unit, locked: String? = null) {
    SegmentedToggle(
        left = stringResource(R.string.lend_side_lent),
        right = stringResource(R.string.lend_side_borrowed),
        selected = if (side == LoanDirection.BORROWED) SegmentedToggleSide.Right else SegmentedToggleSide.Left,
        onSelectedChange = { onSide(if (it == SegmentedToggleSide.Right) LoanDirection.BORROWED else LoanDirection.LENT) },
        fullWidth = true,
        locked = locked,
    )
}

/**
 * Nothing on this side yet (C 58, E 132): the empty card with "Add a loan". 1.0.0 part G5 (G 214): in another [currency]
 * than rupees the title names it, "Nothing lent in US dollars yet" ("Nothing borrowed in US dollars yet").
 */
@Composable
private fun LentEmpty(side: LoanDirection, currency: String, onEvent: (LentEvent) -> Unit) {
    val borrowed = side == LoanDirection.BORROWED
    EmptyState(
        icon = AppIcon.Cash,
        title = when {
            currency == Expense.INR -> stringResource(if (borrowed) R.string.lend_borrowed_empty_title else R.string.lend_lent_empty_title)
            borrowed -> stringResource(R.string.currency_borrowed_empty_title, currencyWords(currency))
            else -> stringResource(R.string.currency_lent_empty_title, currencyWords(currency))
        },
        body = stringResource(if (borrowed) R.string.lend_borrowed_empty_body else R.string.lend_lent_empty_body),
        action = {
            AppButton(
                label = stringResource(R.string.lend_lent_empty_action),
                onClick = { onEvent(LentEvent.AddLoan) },
                size = ButtonSize.Medium,
            )
        },
    )
}

/** The totals, the chips, the people and the caption (C 54 to C 57, C 80; E 129 to E 131). */
@Composable
private fun LentContent(state: LentUiState.Shown, onEvent: (LentEvent) -> Unit) {
    val borrowed = state.side == LoanDirection.BORROWED
    LentTotalCard(state)
    StatTilePair(
        first = {
            StatTile(
                label = stringResource(if (borrowed) R.string.lend_borrowed_in_all else R.string.lend_lent_in_all),
                value = formatMoney(state.lentInAllMinor, state.currency),
            )
        },
        second = {
            StatTile(
                label = stringResource(if (borrowed) R.string.lend_borrowed_gave_back else R.string.lend_lent_got_back),
                value = formatMoney(state.gotBackMinor, state.currency),
            )
        },
    )
    LentFilters(selected = state.filter, onSelect = { onEvent(LentEvent.Filter(it)) })
    when {
        state.nobody -> LentNobody(state.filter, state.side)
        state.filter == LentFilter.All -> {
            if (state.open.isNotEmpty()) {
                SectionLabel(
                    text = stringResource(if (borrowed) R.string.lend_borrowed_still_to_give else R.string.lend_lent_still_owe_you, state.open.size),
                )
                LentRows(state.open, state, onEvent)
            }
            if (state.repaid.isNotEmpty()) {
                SectionLabel(
                    text = stringResource(if (borrowed) R.string.lend_borrowed_given_back else R.string.lend_lent_paid_you_back, state.repaid.size),
                )
                LentRows(state.repaid, state, onEvent)
            }
        }
        else -> {
            SectionLabel(text = stringResource(R.string.lend_lent_people))
            LentRows(state.open + state.repaid, state, onEvent)
        }
    }
    AppText(
        text = stringResource(R.string.lend_lent_kept_here),
        style = AppTheme.type.caption,
        modifier = Modifier.fillMaxWidth(),
        color = AppTheme.colors.textSecondary,
    )
}

/**
 * STILL TO COME BACK: "₹7,000" "from 2 people" ("from Rahul" for one person) on the green card; "₹0" "everyone has paid
 * you back" on the grey card once nothing is out (C 57). Borrowed (E 129, E 131): STILL TO GIVE BACK, "₹4,000" "to 2
 * people" ("to Sneha") on the pink card; "₹0" "you have given everything back" on the grey card.
 */
@Composable
private fun LentTotalCard(state: LentUiState.Shown) {
    val nothingOut = state.stillOutMinor == 0L
    val borrowed = state.side == LoanDirection.BORROWED
    BalanceCard(
        label = stringResource(if (borrowed) R.string.lend_borrowed_card_label else R.string.lend_lent_card_label),
        amount = formatMoney(state.stillOutMinor, state.currency),
        caption = when {
            nothingOut && borrowed -> stringResource(R.string.lend_borrowed_card_all_back)
            nothingOut -> stringResource(R.string.lend_lent_card_all_back)
            state.onlyOpenName != null && borrowed -> stringResource(R.string.lend_borrowed_card_to_one, state.onlyOpenName)
            state.onlyOpenName != null -> stringResource(R.string.lend_lent_card_from_one, state.onlyOpenName)
            borrowed -> pluralStringResource(R.plurals.lend_borrowed_card_to_people, state.openPeople, state.openPeople)
            else -> pluralStringResource(R.plurals.lend_lent_card_from_people, state.openPeople, state.openPeople)
        },
        tone = when {
            nothingOut -> BalanceCardTone.Neutral
            borrowed -> BalanceCardTone.Negative
            else -> BalanceCardTone.Positive
        },
    )
}

/** The chips Open, Repaid and All, 4dp apart, read as tabs ("Open, selected"), as Activity's filters. */
@Composable
private fun LentFilters(selected: LentFilter, onSelect: (LentFilter) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(Space.s4),
    ) {
        LentFilter.entries.forEach { filter ->
            AppChip(label = filter.label(), selected = filter == selected, onClick = { onSelect(filter) }, role = Role.Tab)
        }
    }
}

@Composable
private fun LentFilter.label(): String = stringResource(
    when (this) {
        LentFilter.Open -> R.string.lend_lent_filter_open
        LentFilter.Repaid -> R.string.lend_lent_filter_repaid
        LentFilter.All -> R.string.lend_lent_filter_all
    },
)

/**
 * A chip that lists nobody: "Nothing still out" (Open, C 57) or "Nobody has repaid yet" (Repaid); Borrowed (E 131),
 * "Nothing still to give back" or "Nothing given back yet".
 */
@Composable
private fun LentNobody(filter: LentFilter, side: LoanDirection) {
    val repaid = filter == LentFilter.Repaid
    val borrowed = side == LoanDirection.BORROWED
    EmptyState(
        icon = if (repaid) AppIcon.Clock else AppIcon.CheckCircle,
        title = stringResource(
            when {
                borrowed && repaid -> R.string.lend_borrowed_none_back_title
                borrowed -> R.string.lend_borrowed_none_out_title
                repaid -> R.string.lend_lent_none_repaid_title
                else -> R.string.lend_lent_none_out_title
            },
        ),
        body = stringResource(
            when {
                borrowed && repaid -> R.string.lend_borrowed_none_back_body
                borrowed -> R.string.lend_borrowed_none_out_body
                repaid -> R.string.lend_lent_none_repaid_body
                else -> R.string.lend_lent_none_out_body
            },
        ),
    )
}

/** One Balance Row a person, 8dp apart. */
@Composable
private fun LentRows(rows: List<LentRow>, state: LentUiState.Shown, onEvent: (LentEvent) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s8)) {
        rows.forEach { row ->
            key(row.personId) {
                if (state.side == LoanDirection.BORROWED) {
                    BorrowedPersonBalance(row, state.today, state.currency, onEvent)
                } else {
                    LentPersonBalance(row, state.today, state.currency, onEvent)
                }
            }
        }
    }
}

/**
 * Rahul, "2 loans · ₹2,000 back", "+₹4,500" (Owes you), or Kiran, "1 loan · repaid on 1 Nov", "₹0" (Settled). Screen
 * readers hear "Rahul, still owes you ₹4,500, 2 loans, ₹2,000 back". Opens the person's page.
 */
@Composable
private fun LentPersonBalance(row: LentRow, today: LocalDate, currency: String, onEvent: (LentEvent) -> Unit) {
    val loans = pluralStringResource(R.plurals.lend_lent_loans, row.loanCount, row.loanCount)
    val open = row.outMinor > 0
    val state = when {
        !open -> stringResource(R.string.lend_lent_row_repaid_on, row.repaidOn?.let { shortDate(it, today) }.orEmpty())
        row.backMinor > 0 -> stringResource(R.string.lend_lent_row_back, formatMoney(row.backMinor, currency))
        else -> stringResource(R.string.lend_lent_row_not_repaid)
    }
    val amount = if (open) "+${formatMoney(row.outMinor, currency)}" else formatMoney(0, currency)
    BalanceRow(
        name = row.name,
        detail = stringResource(R.string.lend_lent_row_detail, loans, state),
        amount = amount,
        initial = row.initial,
        direction = if (open) BalanceRowDirection.OwesYou else BalanceRowDirection.Settled,
        avatarColor = row.avatarColor,
        onClick = { onEvent(LentEvent.OpenPerson(row.personId)) },
        nameMaxLines = NameLines,
        description = if (open) {
            stringResource(R.string.lend_lent_read_open, row.name, formatMoney(row.outMinor, currency), loans, state)
        } else {
            stringResource(R.string.lend_lent_read_repaid, row.name, loans, state)
        },
    )
}

/**
 * 1.0.0 (E 129, E 130): Sneha, "1 loan · nothing given back", "-₹3,000" (You owe), or Vikram, "1 loan · given back on 1
 * Nov", "₹0" (Settled). Screen readers hear "Sneha, still to give back ₹3,000, 1 loan, nothing given back", never
 * "minus". Opens the person's page.
 */
@Composable
private fun BorrowedPersonBalance(row: LentRow, today: LocalDate, currency: String, onEvent: (LentEvent) -> Unit) {
    val loans = pluralStringResource(R.plurals.lend_lent_loans, row.loanCount, row.loanCount)
    val open = row.outMinor > 0
    val state = when {
        !open -> stringResource(R.string.lend_borrowed_row_given_back_on, row.repaidOn?.let { shortDate(it, today) }.orEmpty())
        row.backMinor > 0 -> stringResource(R.string.lend_borrowed_row_back, formatMoney(row.backMinor, currency))
        else -> stringResource(R.string.lend_borrowed_row_nothing_back)
    }
    val amount = if (open) "-${formatMoney(row.outMinor, currency)}" else formatMoney(0, currency)
    BalanceRow(
        name = row.name,
        detail = stringResource(R.string.lend_lent_row_detail, loans, state),
        amount = amount,
        initial = row.initial,
        direction = if (open) BalanceRowDirection.YouOwe else BalanceRowDirection.Settled,
        avatarColor = row.avatarColor,
        onClick = { onEvent(LentEvent.OpenPerson(row.personId)) },
        nameMaxLines = NameLines,
        description = if (open) {
            stringResource(R.string.lend_borrowed_read_open, row.name, formatMoney(row.outMinor, currency), loans, state)
        } else {
            stringResource(R.string.lend_borrowed_read_given_back, row.name, loans, state)
        },
    )
}

/**
 * Grey shapes where the card, the tiles and the rows will be (C 59). Screen readers hear "Loading what you lent" ("Loading
 * what you borrowed" on the Borrowed side).
 */
@Composable
private fun LentLoading(side: LoanDirection) {
    PlaceholderCard(
        description = stringResource(if (side == LoanDirection.BORROWED) R.string.lend_borrowed_loading else R.string.lend_lent_loading),
    )
    StatTilePair(first = { PlaceholderTile() }, second = { PlaceholderTile() })
    repeat(PlaceholderRowCount) { PlaceholderRow() }
}
