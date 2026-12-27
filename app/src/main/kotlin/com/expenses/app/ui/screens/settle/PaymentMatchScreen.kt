package com.expenses.app.ui.screens.settle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.expenses.app.R
import com.expenses.app.data.model.Expense
import com.expenses.app.notify.PaymentApp
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.BalanceRow
import com.expenses.app.ui.components.BalanceRowDirection
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.EmptyState
import com.expenses.app.ui.components.InfoRow
import com.expenses.app.ui.components.PageFrame
import com.expenses.app.ui.components.Tag
import com.expenses.app.ui.components.TagTone
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.format.formatRupees
import com.expenses.app.ui.format.readAs
import com.expenses.app.ui.format.upiIdLineBreaks
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.motion.buttonsWork
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space
import com.expenses.parser.AppKind

/** Under an hour, "N min ago"; under this many minutes, "just now". */
private const val JUST_NOW_MINUTES = 2L
private const val MINUTES_PER_HOUR = 60L

/** A space a line never breaks at. */
private const val NO_BREAK_SPACE = '\u00A0'

/**
 * Money received (design 03-getting-paid-back/02-payment-match): the money in ("From SMS", "+₹1,200", "HDFC Bank
 * ••4521 · just now"), "Was this Rahul paying you back?", the friend's Balance Row ("owes you for Flat 302"), "Same
 * amount", and "Yes, clear it" / "No, something else". Money read from a notification says so and names the app; when
 * the message named the friend clearly (asked because a loan is open with them, or because it came by email), the
 * reason row is "Same name" (1.0.0 W4 review, questions.md BW4-1, BW4-2; not drawn).
 *
 * @param state what to show; [PaymentMatchUiState.Gone] says there is nothing to clear any more.
 * @param onEvent called with what the person did.
 * @param modifier outer modifier.
 */
@Composable
fun PaymentMatchScreen(state: PaymentMatchUiState, onEvent: (PaymentMatchEvent) -> Unit, modifier: Modifier = Modifier) {
    val title = stringResource(R.string.settle_match_title)
    val back = { onEvent(PaymentMatchEvent.Back) }
    when (state) {
        PaymentMatchUiState.Loading, is PaymentMatchUiState.Cleared -> PageFrame(title = title, onBack = back, modifier = modifier) {}
        PaymentMatchUiState.Gone -> PageFrame(title = title, onBack = back, modifier = modifier) {
            // Design 03-getting-paid-back/11: the Body's top padding is 24, PageFrame gives 8 of it.
            EmptyState(
                icon = AppIcon.Search,
                title = stringResource(R.string.settle_match_gone_title),
                body = stringResource(R.string.settle_match_gone_body),
                modifier = Modifier.padding(top = Space.s16),
            ) {
                AppButton(
                    label = stringResource(R.string.settle_match_gone_back),
                    onClick = back,
                    style = ButtonStyle.Secondary,
                    size = ButtonSize.Medium,
                )
            }
        }
        is PaymentMatchUiState.Shown -> PaymentMatchContent(state, title, onEvent, modifier)
    }
}

@Composable
private fun PaymentMatchContent(state: PaymentMatchUiState.Shown, title: String, onEvent: (PaymentMatchEvent) -> Unit, modifier: Modifier) {
    val buttonsWork = buttonsWork(page = Unit)
    PageFrame(
        title = title,
        onBack = { onEvent(PaymentMatchEvent.Back) },
        modifier = modifier,
        footer = {
            AppButton(
                label = stringResource(R.string.settle_match_yes),
                onClick = { if (buttonsWork) onEvent(PaymentMatchEvent.Yes) },
                modifier = Modifier.fillMaxWidth(),
            )
            AppButton(
                label = stringResource(R.string.settle_match_no),
                onClick = { if (buttonsWork) onEvent(PaymentMatchEvent.No) },
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.Secondary,
            )
        },
    ) {
        MoneyReceivedHeader(state.amountMinor, state.accountName, state.accountLast4, state.minutesAgo, app = state.app)
        AppText(
            text = stringResource(R.string.settle_match_question, state.friendName),
            style = AppTheme.type.headingL,
            modifier = Modifier.fillMaxWidth().semantics { heading() },
        )
        BalanceRow(
            name = state.friendName,
            detail = when (val owed = state.owedFor) {
                is OwedFor.Group -> stringResource(R.string.settle_match_owes_for, owed.name)
                OwedFor.Direct -> stringResource(R.string.settle_match_owes)
                is OwedFor.Several -> pluralStringResource(R.plurals.settle_match_owes_for_groups, owed.count, owed.count)
            },
            amount = stringResource(R.string.settle_match_amount, formatRupees(state.owedMinor)),
            initial = state.friendInitial,
            direction = BalanceRowDirection.OwesYou,
            avatarColor = state.friendAvatar,
        )
        val payer = state.payerName
        if (payer != null) {
            InfoRow(
                title = stringResource(R.string.lend_repaid_same_name),
                subtitle = sameNameText(state.app, payer, askEmail = true),
                icon = AppIcon.User,
            )
        } else {
            InfoRow(
                title = stringResource(R.string.settle_match_same_title),
                subtitle = stringResource(
                    if (state.app != null) R.string.paynotif_settle_same_amount_body else R.string.settle_match_same_body,
                    state.friendName,
                ),
                icon = AppIcon.Target,
            )
        }
    }
}

/**
 * The "Same name" row's words: "The SMS says it came from Rahul Menon." (B 31), or for money read from a notification
 * "The Google Pay notification says it came from Rahul Menon." (1.0.0 W4 review, BW4-1). With [askEmail], money read
 * from an email app adds why it is asked about although the name is clear (BW3-6).
 *
 * @param app the listed app the money was read from, or null for an SMS.
 * @param payer the name (else the UPI ID) the message printed.
 */
@Composable
internal fun sameNameText(app: PaymentApp?, payer: String, askEmail: Boolean = false): String = when {
    app == null -> stringResource(R.string.lend_repaid_same_name_body, payer)
    askEmail && app.kind == AppKind.EMAIL -> stringResource(R.string.paynotif_same_name_body_email, stringResource(app.name), payer)
    else -> stringResource(R.string.paynotif_same_name_body, stringResource(app.name), payer)
}

/**
 * The money in at the top of Money received (design 03-getting-paid-back/02; design/spec/screens/03-getting-paid-back
 * 77, 81 to 84, 87, 89, 90): the Blue Tag "From SMS", "+₹1,200" in `color/status/positive` and "HDFC Bank ••4521 · just
 * now". Read as one by screen readers. Money read from a notification (1.0.0 W4 review, BW4-1; not drawn) has the
 * Purple Tag "From a notification" and names the app at the end of the line, "HDFC Bank ••4521 · just now · Google
 * Pay", as A 16 does; with no account the app takes the account's place, "Google Pay · just now" (BS8-5).
 *
 * @param amountMinor what arrived, in paise.
 * @param accountName the account it arrived in (its name, else its bank), or null.
 * @param accountLast4 the account's last digits, or null.
 * @param minutesAgo how long ago it arrived, in whole minutes.
 * @param day for money in older than a day, the day it arrived ("12 Nov"), said in place of "N hours ago"; else null.
 * @param currency 1.0.0: the money in's currency; rupees for settling up (groups are in rupees only), the money in's own
 * on the lending screens.
 * @param app 1.0.0 part A: the listed app whose notification the money was read from, or null for an SMS.
 */
@Composable
internal fun MoneyReceivedHeader(
    amountMinor: Long,
    accountName: String?,
    accountLast4: String?,
    minutesAgo: Long,
    day: String? = null,
    currency: String = Expense.INR,
    app: PaymentApp? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(vertical = Space.s8),
        verticalArrangement = Arrangement.spacedBy(Space.s8),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (app != null) {
            Tag(label = stringResource(R.string.paynotif_tag), tone = TagTone.Purple, maxLines = 2)
        } else {
            Tag(label = stringResource(R.string.settle_match_tag), tone = TagTone.Blue)
        }
        AppText(
            text = stringResource(R.string.settle_match_amount, formatMoney(amountMinor, currency)),
            style = AppTheme.type.amountXL,
            color = AppTheme.colors.statusPositive,
            maxLines = 1,
        )
        // Never cut off: a long caption wraps, an account known only by its UPI ID breaks only after its "@", and
        // "· 12 min ago" stays whole. Screen readers read it without the line break marks.
        val appName = app?.let { stringResource(it.name) }
        val source = sourceText(minutesAgo, day, accountLast4, shownName = accountName, appName)
        val shownSource = sourceText(minutesAgo, day, accountLast4, shownName = accountName?.let(::upiIdLineBreaks), appName)
        AppText(
            text = shownSource,
            style = AppTheme.type.caption,
            modifier = if (shownSource != source) Modifier.readAs(source) else Modifier,
            color = AppTheme.colors.textSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * "HDFC Bank ••4521 · just now"; only the time when the account is not known. The time never breaks inside ("12 min
 * ago" has no-break spaces, as has "· " before it in settle_match_source), so a long caption moves it whole to the
 * next line.
 *
 * @param day said in place of the time when given ("12 Nov").
 * @param shownName the account's name as it is shown, with a UPI ID's line break marks ([upiIdLineBreaks]) for the
 * text drawn, without them for screen readers.
 * @param appName the app a notification's money was read from: at the end ("HDFC Bank ••4521 · just now · Google
 * Pay"), or in the account's place when there is none ("Google Pay · just now"); kept whole on one line.
 */
@Composable
private fun sourceText(minutesAgo: Long, day: String?, accountLast4: String?, shownName: String?, appName: String? = null): String {
    val time = when {
        day != null -> day
        minutesAgo < JUST_NOW_MINUTES -> stringResource(R.string.settle_match_just_now)
        minutesAgo < MINUTES_PER_HOUR -> pluralStringResource(R.plurals.settle_match_minutes_ago, minutesAgo.toInt(), minutesAgo.toInt())
        else -> {
            val hours = (minutesAgo / MINUTES_PER_HOUR).toInt()
            pluralStringResource(R.plurals.settle_match_hours_ago, hours, hours)
        }
    }.replace(' ', NO_BREAK_SPACE)
    val account = when {
        shownName != null && accountLast4 != null -> stringResource(R.string.settle_match_account, shownName, accountLast4)
        else -> shownName
    }
    val app = appName?.replace(' ', NO_BREAK_SPACE)
    return when {
        account != null && app != null ->
            stringResource(R.string.settle_match_source, stringResource(R.string.settle_match_source, account, time), app)
        account != null -> stringResource(R.string.settle_match_source, account, time)
        app != null -> stringResource(R.string.settle_match_source, app, time)
        else -> time
    }
}
