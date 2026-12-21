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
import com.expenses.app.ui.components.StatTile
import com.expenses.app.ui.components.StatTilePair
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.format.currencyTag
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.motion.FadeThroughContent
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
 * @param state what to show.
 * @param onEvent what the person did.
 * @param modifier layout changes from the caller.
 * @param currency 1.0.0: the open currency (an ISO 4217 code); another than rupees shows its Tag under the title
 * (build/keep/v1.0.0/plan-1.0.md 2.7).
 */
@Composable
fun LentScreen(state: LentUiState, onEvent: (LentEvent) -> Unit, modifier: Modifier = Modifier, currency: String = Expense.INR) {
    FadeThroughContent(targetState = state, contentKey = { it::class }, isLoading = { it is LentUiState.Loading }) { shown ->
        PageFrame(
            title = stringResource(R.string.lend_lent_title),
            onBack = { onEvent(LentEvent.Back) },
            modifier = modifier,
            actionLabel = stringResource(R.string.lend_lent_add),
            onAction = { onEvent(LentEvent.AddLoan) },
            currencyTag = currencyTag(currency),
        ) {
            when (shown) {
                LentUiState.Loading -> LentLoading()
                LentUiState.Empty -> EmptyState(
                    icon = AppIcon.Cash,
                    title = stringResource(R.string.lend_lent_empty_title),
                    body = stringResource(R.string.lend_lent_empty_body),
                    action = {
                        AppButton(
                            label = stringResource(R.string.lend_lent_empty_action),
                            onClick = { onEvent(LentEvent.AddLoan) },
                            size = ButtonSize.Medium,
                        )
                    },
                )
                is LentUiState.Shown -> LentContent(shown, onEvent)
            }
        }
    }
}

/** The totals, the chips, the people and the caption (C 54 to C 57, C 80). */
@Composable
private fun LentContent(state: LentUiState.Shown, onEvent: (LentEvent) -> Unit) {
    LentTotalCard(state)
    StatTilePair(
        first = { StatTile(label = stringResource(R.string.lend_lent_in_all), value = formatMoney(state.lentInAllMinor, state.currency)) },
        second = { StatTile(label = stringResource(R.string.lend_lent_got_back), value = formatMoney(state.gotBackMinor, state.currency)) },
    )
    LentFilters(selected = state.filter, onSelect = { onEvent(LentEvent.Filter(it)) })
    when {
        state.nobody -> LentNobody(state.filter)
        state.filter == LentFilter.All -> {
            if (state.open.isNotEmpty()) {
                SectionLabel(text = stringResource(R.string.lend_lent_still_owe_you, state.open.size))
                LentRows(state.open, state.today, state.currency, onEvent)
            }
            if (state.repaid.isNotEmpty()) {
                SectionLabel(text = stringResource(R.string.lend_lent_paid_you_back, state.repaid.size))
                LentRows(state.repaid, state.today, state.currency, onEvent)
            }
        }
        else -> {
            SectionLabel(text = stringResource(R.string.lend_lent_people))
            LentRows(state.open + state.repaid, state.today, state.currency, onEvent)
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
 * you back" on the grey card once nothing is out (C 57).
 */
@Composable
private fun LentTotalCard(state: LentUiState.Shown) {
    val nothingOut = state.stillOutMinor == 0L
    BalanceCard(
        label = stringResource(R.string.lend_lent_card_label),
        amount = formatMoney(state.stillOutMinor, state.currency),
        caption = when {
            nothingOut -> stringResource(R.string.lend_lent_card_all_back)
            state.onlyOpenName != null -> stringResource(R.string.lend_lent_card_from_one, state.onlyOpenName)
            else -> pluralStringResource(R.plurals.lend_lent_card_from_people, state.openPeople, state.openPeople)
        },
        tone = if (nothingOut) BalanceCardTone.Neutral else BalanceCardTone.Positive,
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

/** A chip that lists nobody: "Nothing still out" (Open, C 57) or "Nobody has repaid yet" (Repaid). */
@Composable
private fun LentNobody(filter: LentFilter) {
    val repaid = filter == LentFilter.Repaid
    EmptyState(
        icon = if (repaid) AppIcon.Clock else AppIcon.CheckCircle,
        title = stringResource(if (repaid) R.string.lend_lent_none_repaid_title else R.string.lend_lent_none_out_title),
        body = stringResource(if (repaid) R.string.lend_lent_none_repaid_body else R.string.lend_lent_none_out_body),
    )
}

/** One Balance Row a person, 8dp apart. */
@Composable
private fun LentRows(rows: List<LentRow>, today: LocalDate, currency: String, onEvent: (LentEvent) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s8)) {
        rows.forEach { row -> key(row.personId) { LentPersonBalance(row, today, currency, onEvent) } }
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

/** Grey shapes where the card, the tiles and the rows will be (C 59). Screen readers hear "Loading what you lent". */
@Composable
private fun LentLoading() {
    PlaceholderCard(description = stringResource(R.string.lend_lent_loading))
    StatTilePair(first = { PlaceholderTile() }, second = { PlaceholderTile() })
    repeat(PlaceholderRowCount) { PlaceholderRow() }
}
