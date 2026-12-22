package com.expenses.app.ui.screens.lend

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.expenses.app.R
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.LoanStatus
import com.expenses.app.lend.Overall
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.BalanceCard
import com.expenses.app.ui.components.BalanceCardTone
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.LoanRow
import com.expenses.app.ui.components.PageFrame
import com.expenses.app.ui.components.PlaceholderCard
import com.expenses.app.ui.components.PlaceholderRow
import com.expenses.app.ui.components.PlaceholderRowCount
import com.expenses.app.ui.components.SectionLabel
import com.expenses.app.ui.components.StatTile
import com.expenses.app.ui.components.StatTilePair
import com.expenses.app.ui.components.StatTileTone
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.motion.AnimatedOverlay
import com.expenses.app.ui.motion.FadeThroughContent
import com.expenses.app.ui.screens.payment.shortDate
import com.expenses.app.ui.screens.payment.sourceText
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space
import java.time.LocalDate

/**
 * A person's page in Lent (design/spec/screens/03-getting-paid-back 42, 45): a push screen with their whole name and
 * "Add" in the top bar; the card "RAHUL STILL OWES YOU" "₹4,500" "lent ₹6,500 · got back ₹2,000" (green), or once
 * everything is back "KIRAN HAS PAID YOU BACK" "₹3,000" "1 loan · nothing still out" (grey); LOANS, newest first, one
 * Loan Row each, which opens the loan; and "Remind Rahul" at the bottom while something is still out, which opens the
 * reminder sheet (C 72). While the sheet is open, Back closes it and screen readers see only the sheet.
 *
 * 1.0.0 part E3 (S13a; build/keep/v1.0.0/spec-E.md E 133 to E 135): someone only borrowed from has the pink card "STILL
 * TO GIVE BACK TO SNEHA" (or, all given back, the grey "YOU HAVE PAID VIKRAM BACK") and no footer; someone lent to and
 * borrowed from has the tiles TO COME BACK and TO GIVE BACK in place of the card, the overall line while both are out,
 * then LENT TO RAHUL and BORROWED FROM RAHUL. "Remind Rahul" shows while something lent is out.
 *
 * @param state what to show.
 * @param onEvent what the person did.
 * @param modifier layout changes from the caller.
 */
@Composable
fun LentPersonScreen(state: LentPersonUiState, onEvent: (LentPersonEvent) -> Unit, modifier: Modifier = Modifier) {
    // Gone: keep drawing the last shown page while the screen leaves, instead of sliding out an empty frame.
    val last = remember { KeptPage<LentPersonUiState.Shown>() }
    if (state is LentPersonUiState.Shown) last.value = state
    val drawn = if (state == LentPersonUiState.Gone) last.value ?: state else state
    FadeThroughContent(targetState = drawn, contentKey = { it::class }, isLoading = { it is LentPersonUiState.Loading }) { shown ->
        when (shown) {
            is LentPersonUiState.Shown -> Box(modifier = modifier.fillMaxSize()) {
                PersonPage(shown, onEvent, if (shown.reminding) Modifier.clearAndSetSemantics {} else Modifier)
                if (shown.reminding) BackHandler { onEvent(LentPersonEvent.CloseRemind) }
                AnimatedOverlay(shown.reminder?.takeIf { shown.reminding }) { reminder ->
                    RemindSheet(
                        reminder = reminder,
                        onShare = { onEvent(LentPersonEvent.ShareReminder(it)) },
                        onDismiss = { onEvent(LentPersonEvent.CloseRemind) },
                        overlay = this,
                    )
                }
            }
            else -> PageFrame(title = "", onBack = { onEvent(LentPersonEvent.Back) }, modifier = modifier) {
                if (shown == LentPersonUiState.Loading) {
                    PlaceholderCard(description = stringResource(R.string.lend_person_loading))
                    repeat(PlaceholderRowCount) { PlaceholderRow() }
                }
            }
        }
    }
}

@Composable
private fun PersonPage(state: LentPersonUiState.Shown, onEvent: (LentPersonEvent) -> Unit, modifier: Modifier) {
    PageFrame(
        title = state.fullName,
        onBack = { onEvent(LentPersonEvent.Back) },
        modifier = modifier,
        actionLabel = stringResource(R.string.lend_lent_add),
        onAction = { onEvent(LentPersonEvent.AddLoan) },
        footer = if (state.canRemind) {
            {
                AppButton(
                    label = stringResource(R.string.lend_person_remind, state.shortName),
                    onClick = { onEvent(LentPersonEvent.Remind) },
                    modifier = Modifier.fillMaxWidth(),
                    style = ButtonStyle.Primary,
                    size = ButtonSize.Large,
                )
            }
        } else {
            null
        },
    ) {
        val lent = state.lent
        val borrowed = state.borrowed
        if (lent != null && borrowed != null) {
            // 1.0.0 (E 134): lent to and borrowed from. Two tiles, the overall line, then both lists, each under its label.
            BothWaysTiles(lent, borrowed, state.currency)
            state.overall?.let { OverallLine(it, state.shortName, state.currency) }
            SectionLabel(text = stringResource(R.string.lend_person_lent_to, state.shortName))
            PersonLoans(lent, LoanDirection.LENT, state, onEvent)
            SectionLabel(text = stringResource(R.string.lend_person_borrowed_from, state.shortName))
            PersonLoans(borrowed, LoanDirection.BORROWED, state, onEvent)
        } else {
            val side = lent ?: borrowed ?: return@PageFrame
            val direction = if (lent != null) LoanDirection.LENT else LoanDirection.BORROWED
            PersonCard(side, direction, state.shortName, state.currency)
            SectionLabel(text = stringResource(R.string.lend_person_loans))
            PersonLoans(side, direction, state, onEvent)
        }
    }
}

/** One Loan Row a loan of [side], 8dp apart. */
@Composable
private fun PersonLoans(side: PersonSide, direction: LoanDirection, state: LentPersonUiState.Shown, onEvent: (LentPersonEvent) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s8)) {
        side.loans.forEach { loan ->
            key(loan.loanId) {
                PersonLoanRow(loan, direction, state.today, state.currency, onClick = { onEvent(LentPersonEvent.OpenLoan(loan.loanId)) })
            }
        }
    }
}

/**
 * What the person still owes (green), or that they paid everything back (grey). 1.0.0, borrowed only (E 133, E 135):
 * "STILL TO GIVE BACK TO SNEHA" (pink), or "YOU HAVE PAID VIKRAM BACK" (grey).
 */
@Composable
private fun PersonCard(side: PersonSide, direction: LoanDirection, shortName: String, currency: String) {
    val borrowed = direction == LoanDirection.BORROWED
    val total = formatMoney(side.totalMinor, currency)
    if (side.outMinor > 0) {
        BalanceCard(
            label = stringResource(if (borrowed) R.string.lend_person_to_give_back_to else R.string.lend_person_owes, shortName),
            amount = formatMoney(side.outMinor, currency),
            caption = when {
                !borrowed -> stringResource(R.string.lend_person_owes_caption, total, formatMoney(side.backMinor, currency))
                side.backMinor > 0 -> stringResource(R.string.lend_person_borrowed_back, total, formatMoney(side.backMinor, currency))
                else -> stringResource(R.string.lend_person_borrowed_nothing_back, total)
            },
            tone = if (borrowed) BalanceCardTone.Negative else BalanceCardTone.Positive,
        )
    } else {
        val loans = pluralStringResource(R.plurals.lend_lent_loans, side.loans.size, side.loans.size)
        BalanceCard(
            label = stringResource(if (borrowed) R.string.lend_person_paid_them_back else R.string.lend_person_paid_back, shortName),
            amount = total,
            caption = stringResource(if (borrowed) R.string.lend_person_paid_them_back_caption else R.string.lend_person_paid_back_caption, loans),
            tone = BalanceCardTone.Neutral,
        )
    }
}

/**
 * 1.0.0 (E 134): TO COME BACK (green while above 0) and TO GIVE BACK (red while above 0), each neutral at ₹0. Screen
 * readers hear "To come back, ₹4,500".
 */
@Composable
private fun BothWaysTiles(lent: PersonSide, borrowed: PersonSide, currency: String) {
    StatTilePair(
        first = {
            StatTile(
                label = stringResource(R.string.lend_person_tile_to_come_back),
                value = formatMoney(lent.outMinor, currency),
                tone = if (lent.outMinor > 0) StatTileTone.Positive else StatTileTone.Neutral,
            )
        },
        second = {
            StatTile(
                label = stringResource(R.string.lend_person_tile_to_give_back),
                value = formatMoney(borrowed.outMinor, currency),
                tone = if (borrowed.outMinor > 0) StatTileTone.Negative else StatTileTone.Neutral,
            )
        },
    )
}

/**
 * 1.0.0 (E 134): "Overall, Rahul owes you ₹3,500", "Overall, ₹500 to give back to Rahul" or "Overall, you and Rahul are
 * even" (Body/M, `color/text/primary`). Display only: nothing is netted.
 */
@Composable
private fun OverallLine(overall: Overall, shortName: String, currency: String) {
    AppText(
        text = when (overall) {
            is Overall.TheyOwe -> stringResource(R.string.lend_person_overall_owes_you, shortName, formatMoney(overall.amountMinor, currency))
            is Overall.ToGiveBack -> stringResource(R.string.lend_person_overall_to_give_back, formatMoney(overall.amountMinor, currency), shortName)
            Overall.Even -> stringResource(R.string.lend_person_overall_even, shortName)
        },
        style = AppTheme.type.bodyM,
        modifier = Modifier.fillMaxWidth(),
        color = AppTheme.colors.textPrimary,
    )
}

/**
 * "Concert tickets" / "14 Nov · by hand" / "₹1,500" / Not repaid; a part repaid loan says what is still out ("12 Nov ·
 * ₹3,000 still out", C3; 1.0.0, borrowed: "₹1,000 still to give back"); one from a payment names its account ("16 Nov ·
 * HDFC ••4521"). Read as "Bike repair, 12 Nov, ₹5,000, ₹3,000 still out".
 */
@Composable
private fun PersonLoanRow(loan: PersonLoan, direction: LoanDirection, today: LocalDate, currency: String, onClick: () -> Unit) {
    val title = loan.note ?: stringResource(R.string.lend_person_untitled)
    val day = shortDate(loan.lentOn, today)
    val out = formatMoney(loan.outMinor, currency)
    val stillOut = if (direction == LoanDirection.BORROWED) {
        stringResource(R.string.lend_borrow_still_out, out)
    } else {
        stringResource(R.string.lend_person_still_out, out)
    }
    val subtitle = when {
        loan.status == LoanStatus.PART_REPAID -> stringResource(R.string.lend_lent_row_detail, day, stillOut)
        else -> loanDayAndSource(day, loan.source)
    }
    val amount = formatMoney(loan.amountMinor, currency)
    val stateWords = if (loan.status == LoanStatus.PART_REPAID) stillOut else stringResource(loan.status.words)
    LoanRow(
        title = title,
        subtitle = subtitle,
        amount = amount,
        status = loan.status,
        description = stringResource(R.string.lend_person_read_loan, title, day, amount, stateWords),
        onClick = onClick,
    )
}

/** "14 Nov · by hand", "16 Nov · HDFC ••4521" (or how it was paid when no account is known), or the day alone. */
@Composable
internal fun loanDayAndSource(day: String, source: LoanSource): String = when (source) {
    LoanSource.ByHand -> stringResource(R.string.lend_person_by_hand, day)
    is LoanSource.Payment -> stringResource(R.string.lend_lent_row_detail, day, sourceText(source.account, source.paidWith, source.app))
    is LoanSource.PaidBackRest -> loanDayAndSource(day, source.payment)
    LoanSource.PaymentGone -> day
}

/** The words of each state, as the Loan Status pill writes them. */
internal val LoanStatus.words: Int
    get() = when (this) {
        LoanStatus.NOT_REPAID -> R.string.lend_status_not_repaid
        LoanStatus.PART_REPAID -> R.string.lend_status_part_repaid
        LoanStatus.REPAID -> R.string.lend_status_repaid
    }

/** The last value of [T] a screen showed, kept while it leaves. */
internal class KeptPage<T> {
    var value: T? = null
}
