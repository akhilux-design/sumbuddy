package com.expenses.app.ui.screens.payment

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import com.expenses.app.R
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CustomCategory
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.repository.ExpenseRepository
import com.expenses.app.lend.LoanStatus
import com.expenses.app.notify.PaymentApp
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.AppInput
import com.expenses.app.ui.components.AppInputState
import com.expenses.app.ui.components.AppSwitch
import com.expenses.app.ui.components.Banner
import com.expenses.app.ui.components.BottomSheet
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.ChoiceDialog
import com.expenses.app.ui.components.GhostButtonPair
import com.expenses.app.ui.components.InfoRow
import com.expenses.app.ui.components.SectionLabel
import com.expenses.app.ui.components.SurfaceCard
import com.expenses.app.ui.components.SurfaceCardStyle
import com.expenses.app.ui.components.TagTone
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.format.categoryIcon
import com.expenses.app.ui.format.CurrencyInfo
import com.expenses.app.ui.format.categoryName
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.format.LocalOpenCurrency
import com.expenses.app.ui.format.ReadAmountsIn
import com.expenses.app.ui.format.spokenMoneyText
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.motion.AnimatedOverlay
import com.expenses.app.ui.screens.lend.NotBorrowedDialog
import com.expenses.app.ui.screens.lend.NotLentDialog
import com.expenses.app.ui.motion.FadeThroughContent
import com.expenses.app.ui.motion.OverlayScope
import com.expenses.app.ui.motion.RevealValue
import com.expenses.app.ui.motion.keptWhileLeaving
import com.expenses.app.ui.motion.shakeOn
import com.expenses.app.ui.screens.cardbill.dayMonth
import com.expenses.app.ui.screens.currency.CurrencyChoiceRow
import com.expenses.app.ui.screens.currency.KeepApartDialog
import com.expenses.app.ui.theme.LocalReducedMotion
import com.expenses.app.ui.theme.Motion
import com.expenses.app.ui.theme.Space
import java.time.LocalDate
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.LocalAppHaptics
import com.expenses.parser.Direction
import com.expenses.splits.SplitMethod
import java.time.LocalDateTime

/**
 * Expense detail (design 02-everyday/08-expense-detail): the amount with where it came from, then who was paid,
 * the category, who it counts for and the note, and the bank's original message when there is one (shown on this
 * phone only). "Edit" in the top bar turns the rows into fields; the amount can be changed only for an expense
 * typed in by hand. "Delete expense" asks first and then stops the expense counting in its month.
 *
 * A split (47-expense-detail-delete-split) shows its group and the person's share ("Flat 302" / "Split equally · your
 * share ₹150") in place of who it counts for, and no "Split this expense"; its delete question names the group.
 * A card bill payment (v0.3.3 18-expense-detail-card-bill-payment) says "Not counted: pays a card bill" in place of who
 * it counts for, shows its note only when it has one, and cannot be split.
 *
 * After a category change, "Change the others too?" (v0.3.3 76, 78) may ask about the payee's older payments; "Move
 * all" then shows "5 payments moved" / "Now in Medical" with Undo at the top of the page (77).
 *
 * A payment that can be lent offers "Lent to a friend" (design/spec/screens/02-everyday 08, 62). A lent one (A 14)
 * shows "Not counted: lent to a friend" and its loan in place of the category and who it counts for, has no Edit, and
 * offers "Not lent", which asks first (A 15).
 *
 * @param state what to show; see [ExpenseDetailUiState]. [ExpenseDetailUiState.Removed] keeps the last page drawn,
 * without acting on taps, as the caller goes back.
 * @param onEvent called with what the person did; see [ExpenseDetailEvent].
 * @param modifier outer modifier. The screen fills the space it is given and keeps clear of the system bars.
 * Money in that may be a friend paying back a loan offers "Mark as repaid" (design/spec/screens/02-everyday 269). Money
 * in that is a repayment (B 42, B 46) shows "Rahul paid you back" after who it counts for, and "Not a repayment" beside
 * "Delete expense", which asks first (B 43).
 *
 * 1.0.0 (build/keep/v1.0.0/spec-E.md E 100, E 101, E 109, E 110): money in that can be marked as borrowed offers
 * "Borrowed from a friend" and "Delete expense" as two full-width Ghosts, under "Mark as repaid" when that shows. Money in
 * marked as borrowed shows "Borrowed from Sneha" after who it counts for, and "Not borrowed" beside "Delete expense",
 * which asks first (E 110).
 *
 * @param canOpenLoan true when the loan page is in the app: the "Lent to Priya" row of a lent payment, the "Rahul
 * paid you back" row of money in that repaid one loan and the "Borrowed from Sneha" row of money in marked as borrowed
 * then open it and end in a chevron; otherwise they only inform.
 * @param canOpenPerson true when a person's page is in the app: the "Rahul paid you back" row of money in that repaid
 * several loans then opens it and ends in a chevron; otherwise it only informs.
 *
 * 1.0.0 part F4 (build/keep/v1.0.0/spec-F.md b10, F 176; S15): a row with a kept photo shows the Photo section after the
 * list card on each of its pages ([PhotoSection]), and its Delete question adds "Its photo is deleted from this phone."
 *
 * @param photo the kept photo ([ExpenseDetailUiState.Shown.photo]) decoded for its card, or null while it is decoded.
 *
 * 1.0.0 part I (build/keep/v1.0.0/spec-I.md b4; I 283, I 288 to I 294; S21): plain money in that can be counted shows the
 * "Count as income" card after the rows. Money in that counts as income is the income page: the title "Income", the
 * INCOME Tag, "+₹12,000", the "Counted in November's income" row in place of who it counts for, and "Not income" beside
 * "Delete income" (a typed one: "Delete income" alone); "Not income?" asks first, with its switch (I 292). After
 * "Count as income" or "Not income" a bar at the top says so, with Undo.
 *
 * @param scrollState the scroll position of the page of an added, waiting or ignored payment, for a caller that sets
 * it (a preview drawn at the end of the page, as E 101 and H 246 are).
 */
@Composable
fun ExpenseDetailScreen(
    state: ExpenseDetailUiState,
    onEvent: (ExpenseDetailEvent) -> Unit,
    modifier: Modifier = Modifier,
    canOpenLoan: Boolean = false,
    canOpenPerson: Boolean = false,
    photo: ImageBitmap? = null,
    scrollState: ScrollState = rememberScrollState(),
) {
    val leaving = state == ExpenseDetailUiState.Removed
    val events: (ExpenseDetailEvent) -> Unit = if (leaving) ({ }) else onEvent
    val drawn = keptWhileLeaving(state, leaving) { it is ExpenseDetailUiState.Shown }
    // The page and its questions are read in the payment's own currency, which may not be the open one (spec-G.md
    // "Accessibility names").
    ReadAmountsIn((drawn as? ExpenseDetailUiState.Shown)?.details?.currency ?: LocalOpenCurrency.current) {
        when (drawn) {
            ExpenseDetailUiState.Loading, ExpenseDetailUiState.Removed -> PaymentLoading()
            ExpenseDetailUiState.Gone -> PaymentGone(onBack = { onEvent(ExpenseDetailEvent.Back) })
            // Viewing and editing swap with a fade-through, keyed by the mode (never by typed text).
            is ExpenseDetailUiState.Shown -> FadeThroughContent(targetState = drawn, contentKey = { it.edit == null }) { shown ->
                val edit = shown.edit
                if (edit == null) {
                    when (shown.details.status) {
                        ExpenseStatus.LENT -> LentView(shown, events, modifier, canOpenLoan, photo)
                        // 1.0.0 part E2 (S12, E 121): a payment paying back money borrowed has its own page too.
                        ExpenseStatus.GAVE_BACK -> GaveBackView(shown, events, modifier, canOpenLoan, canOpenPerson, photo)
                        else -> DetailView(
                            shown,
                            events,
                            // While "Moved to which currency?" is open, screen readers see only the sheet.
                            if (shown.choosingMoveTo) modifier.clearAndSetSemantics {} else modifier,
                            canOpenLoan,
                            canOpenPerson,
                            photo,
                            scrollState,
                        )
                    }
                } else {
                    val current = transition.targetState == EnterExitState.Visible
                    DetailEdit(
                        shown.details, shown.split, edit, events, modifier,
                        backEnabled = current,
                        customCategories = shown.customCategories,
                        income = shown.income != null,
                    )
                }
            }
        }
        // Outside the state's branches, so the question leaves with motion also when the expense is removed.
        AnimatedOverlay((state as? ExpenseDetailUiState.Shown)?.takeIf { it.confirmingDelete }) { shown ->
            DeleteQuestion(shown.details, shown.split, onEvent, overlay = this, hasPhoto = shown.photo != null, income = shown.income != null)
        }
        // 1.0.0 part I (I 292): "Not income?" with its switch.
        AnimatedOverlay((state as? ExpenseDetailUiState.Shown)?.takeIf { it.notIncome != null }) { shown ->
            shown.notIncome?.let { NotIncomeQuestion(it, shown.details, onEvent, overlay = this) }
        }
        AnimatedOverlay((state as? ExpenseDetailUiState.Shown)?.takeIf { it.edit == null }?.samePayee) { offer ->
            SamePayeeQuestion(offer, onEvent, overlay = this)
        }
        AnimatedOverlay((state as? ExpenseDetailUiState.Shown)?.takeIf { it.confirmingNotLent }) { shown ->
            shown.lent?.let { NotLentQuestion(it, shown.details, onEvent, overlay = this) }
        }
        AnimatedOverlay((state as? ExpenseDetailUiState.Shown)?.takeIf { it.confirmingNotRepayment }) { shown ->
            shown.paidBack?.let { NotRepaymentQuestion(it, onEvent, overlay = this) }
        }
        // 1.0.0 part E2 (E 122): "Not a repayment?" for a payment paying back money borrowed.
        AnimatedOverlay((state as? ExpenseDetailUiState.Shown)?.takeIf { it.confirmingNotGaveBack }) { shown ->
            shown.gaveBack?.let { NotGaveBackQuestion(it, shown.details, onEvent, overlay = this) }
        }
        // 1.0.0 part G (S18, G 227): "Moved to which currency?". Back closes it, as a tap on the scrim does.
        if ((state as? ExpenseDetailUiState.Shown)?.choosingMoveTo == true) BackHandler { onEvent(ExpenseDetailEvent.DismissMoveTo) }
        AnimatedOverlay((state as? ExpenseDetailUiState.Shown)?.takeIf { it.choosingMoveTo }?.moveTo) { codes ->
            MovedToSheet(codes, onEvent, overlay = this)
        }
        // 1.0.0 part G (S18, G 221): "Keep US dollars apart?" before "Add US dollars".
        AnimatedOverlay((state as? ExpenseDetailUiState.Shown)?.addingCurrency) { ask ->
            KeepApartDialog(
                ask,
                onConfirm = { onEvent(ExpenseDetailEvent.ConfirmAddCurrency) },
                onDismiss = { onEvent(ExpenseDetailEvent.DismissAddCurrency) },
                overlay = this,
            )
        }
        AnimatedOverlay((state as? ExpenseDetailUiState.Shown)?.takeIf { it.confirmingNotBorrowed }) { shown ->
            shown.borrowed?.let { borrowed ->
                NotBorrowedDialog(
                    friend = borrowed.friend,
                    amountMinor = borrowed.amountMinor,
                    repayments = borrowed.repayments,
                    payments = borrowed.payments,
                    onConfirm = { onEvent(ExpenseDetailEvent.ConfirmNotBorrowed) },
                    onDismiss = { onEvent(ExpenseDetailEvent.DismissNotBorrowed) },
                    overlay = this,
                    currency = borrowed.currency,
                )
            }
        }
    }
}

/**
 * "Rahul paid you back" (design/spec/screens/02-everyday 270, 271): "₹2,000 of the ₹5,000 lent on 12 Nov", which opens
 * that loan, or "₹6,000 for 2 loans", which opens the friend's page; each only once that page is in the app.
 */
@Composable
private fun PaidBackRow(paidBack: PaidBackInfo, today: LocalDate, onEvent: (ExpenseDetailEvent) -> Unit, canOpenLoan: Boolean, canOpenPerson: Boolean) {
    val placed = formatMoney(paidBack.placedMinor, paidBack.currency)
    val one = paidBack.loans == 1
    val opens = if (one) canOpenLoan else canOpenPerson
    InfoRow(
        title = stringResource(R.string.lend_detail_paid_back, paidBack.friend),
        subtitle = if (one) {
            stringResource(R.string.lend_detail_paid_back_one, placed, formatMoney(paidBack.loanMinor, paidBack.currency), shortDate(paidBack.lentOn, today))
        } else {
            pluralStringResource(R.plurals.lend_detail_paid_back_several, paidBack.loans, placed, paidBack.loans)
        },
        icon = AppIcon.CheckCircle,
        onClick = when {
            !opens -> null
            one -> ({ onEvent(ExpenseDetailEvent.OpenLoan(paidBack.loanId)) })
            else -> ({ onEvent(ExpenseDetailEvent.OpenPerson(paidBack.personId)) })
        },
        opens = opens,
    )
}

/**
 * "Not a repayment?" (design/spec/screens/02-everyday 272): what it no longer counts as; "Not a repayment" and "Keep
 * it".
 */
@Composable
private fun NotRepaymentQuestion(paidBack: PaidBackInfo, onEvent: (ExpenseDetailEvent) -> Unit, overlay: OverlayScope) {
    ChoiceDialog(
        icon = AppIcon.Cash,
        title = stringResource(R.string.lend_detail_not_repayment_title),
        body = stringResource(R.string.lend_detail_not_repayment_body, formatMoney(paidBack.placedMinor, paidBack.currency), paidBack.friend),
        confirmLabel = stringResource(R.string.lend_detail_not_repayment),
        dismissLabel = stringResource(R.string.lend_detail_not_repayment_keep),
        onConfirm = { onEvent(ExpenseDetailEvent.ConfirmNotRepayment) },
        onDismiss = { onEvent(ExpenseDetailEvent.DismissNotRepayment) },
        overlay = overlay,
    )
}

/**
 * A payment marked as lent (design/spec/screens/02-everyday 263): no Edit; who was paid, "Not counted: lent to a
 * friend", the loan ("Lent to Priya" / "₹2,500 · not repaid", which opens the loan when [canOpenLoan]) and the note;
 * the original message; and "Not lent".
 */
@Composable
private fun LentView(
    state: ExpenseDetailUiState.Shown,
    onEvent: (ExpenseDetailEvent) -> Unit,
    modifier: Modifier,
    canOpenLoan: Boolean,
    photo: ImageBitmap?,
) {
    val details = state.details
    val lent = state.lent
    PaymentPage(
        title = stringResource(R.string.payment_detail_title),
        onBack = { onEvent(ExpenseDetailEvent.Back) },
        modifier = modifier,
        footer = {
            AppButton(
                label = stringResource(R.string.lend_detail_not_lent),
                onClick = { onEvent(ExpenseDetailEvent.NotLent) },
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.Ghost,
                size = ButtonSize.Medium,
                enabled = lent != null,
            )
        },
    ) {
        DetailHeader(details, state.split)
        SurfaceCard {
            InfoRow(
                title = merchantText(details.merchant),
                subtitle = stringResource(R.string.payment_detail_paid_to),
                icon = categoryIcon(details.category, details.custom),
            )
            InfoRow(
                title = stringResource(R.string.lend_detail_not_counted),
                subtitle = stringResource(R.string.lend_detail_not_counted_why),
                icon = AppIcon.Calculator,
            )
            if (lent != null) {
                InfoRow(
                    title = stringResource(R.string.lend_detail_lent_to, lent.friend),
                    subtitle = loanLine(lent),
                    icon = AppIcon.Cash,
                    onClick = if (canOpenLoan) ({ onEvent(ExpenseDetailEvent.OpenLoan(lent.loanId)) }) else null,
                    opens = canOpenLoan,
                )
            }
            NoteRow(details, hasPhoto = state.photo != null)
        }
        // 1.0.0 part F4 (S15): a kept photo on a lent row (not drawn; F 176's section).
        PhotoSection(state, photo, onEvent)
        SourceSection(details)
    }
}

/** "₹2,500 · not repaid", "₹3,000 of ₹5,000 still out" or "₹5,000 · repaid": where the loan stands, in words. */
@Composable
private fun loanLine(lent: LentInfo): String = loanLine(lent.status, lent.amountMinor, lent.outMinor, lent.currency)

/** Where a loan of [amountMinor] with [outMinor] still out stands, in words (A 14; 1.0.0 E 109 for a borrowed one). */
@Composable
internal fun loanLine(status: LoanStatus, amountMinor: Long, outMinor: Long, currency: String): String {
    val amount = formatMoney(amountMinor, currency)
    return when (status) {
        LoanStatus.NOT_REPAID -> stringResource(R.string.lend_detail_not_repaid, amount)
        LoanStatus.PART_REPAID -> stringResource(R.string.lend_detail_part_repaid, formatMoney(outMinor, currency), amount)
        LoanStatus.REPAID -> stringResource(R.string.lend_detail_repaid, amount)
    }
}

/**
 * "Borrowed from Sneha" / "₹3,000 · not repaid" (1.0.0, spec-E.md E 109): the loan of money in marked as borrowed, which
 * opens the loan when [canOpenLoan]; its line follows the loan ("₹1,000 of ₹3,000 still out", "₹3,000 · repaid").
 */
@Composable
private fun BorrowedRow(borrowed: BorrowedInfo, onEvent: (ExpenseDetailEvent) -> Unit, canOpenLoan: Boolean) {
    InfoRow(
        title = stringResource(R.string.lend_detail_borrowed_from, borrowed.friend),
        subtitle = loanLine(borrowed.status, borrowed.amountMinor, borrowed.outMinor, borrowed.currency),
        icon = AppIcon.Cash,
        onClick = if (canOpenLoan) ({ onEvent(ExpenseDetailEvent.OpenLoan(borrowed.loanId)) }) else null,
        opens = canOpenLoan,
    )
}

/**
 * "Not lent after all?" (design/spec/screens/02-everyday 266): what happens to the payment, by what it was before it
 * was lent, and to the repayments; "Not lent" and "Keep it".
 */
@Composable
private fun NotLentQuestion(lent: LentInfo, details: ExpenseDetails, onEvent: (ExpenseDetailEvent) -> Unit, overlay: OverlayScope) {
    NotLentDialog(
        friend = lent.friend,
        amountMinor = details.amountMinor,
        month = details.month,
        before = lent.before,
        repayments = lent.repayments,
        onConfirm = { onEvent(ExpenseDetailEvent.ConfirmNotLent) },
        onDismiss = { onEvent(ExpenseDetailEvent.DismissNotLent) },
        overlay = overlay,
        currency = details.currency,
    )
}

/** The expense as rows, with the actions that fit its status at the bottom. */
@Composable
private fun DetailView(
    state: ExpenseDetailUiState.Shown,
    onEvent: (ExpenseDetailEvent) -> Unit,
    modifier: Modifier,
    canOpenLoan: Boolean = false,
    canOpenPerson: Boolean = false,
    photo: ImageBitmap? = null,
    scrollState: ScrollState = rememberScrollState(),
) {
    val details = state.details
    val income = state.income
    // The buttons that show a bar sit in the footer and the bar at the top of the body: bring the top back into view, so
    // Undo is seen while its time runs (as a card bill's page does; W10 review, BW10-12).
    val reduced = LocalReducedMotion.current
    LaunchedEffect(state.incomeBar, state.moved) {
        if (state.incomeBar != null || state.moved != null) {
            if (reduced) scrollState.scrollTo(0) else scrollState.animateScrollTo(0, Motion.Spring.Default.spec())
        }
    }
    PaymentPage(
        title = stringResource(if (income != null) R.string.income_page_title else R.string.payment_detail_title),
        onBack = { onEvent(ExpenseDetailEvent.Back) },
        modifier = modifier,
        actionLabel = stringResource(R.string.payment_detail_edit),
        onAction = { onEvent(ExpenseDetailEvent.Edit) },
        footer = { DetailActions(state, onEvent) },
        scrollState = scrollState,
    ) {
        RevealValue(state.moved) { moved -> MovedBanner(moved, onUndo = { onEvent(ExpenseDetailEvent.UndoMove) }) }
        // 1.0.0 part I (I 288, I 292): "Counted as income" or "Not counted as income", first in the body.
        RevealValue(state.incomeBar) { bar -> IncomeBanner(bar, details, onUndo = { onEvent(ExpenseDetailEvent.UndoIncome) }) }
        DetailHeader(details, state.split, income = income != null, countable = state.countable)
        // 1.0.0 part G (S18): why it is not counted, above the rows: moved (G 225), or in a currency not added (G 221;
        // money in too, in place of "Borrowed from a friend", W9 review BW9-7, not drawn).
        val movedTo = details.movedTo
        val notAdded = state.notAddedCurrency
        when {
            movedTo != null -> CurrencyBlock(
                line = stringResource(R.string.payment_moved_line, currencyWords(movedTo), monthName(details.month)),
                text = null,
                action = stringResource(R.string.payment_moved_undo),
                onAction = { onEvent(ExpenseDetailEvent.NotMoved) },
            )
            notAdded != null -> {
                val name = CurrencyInfo.of(notAdded).namePlural
                CurrencyBlock(
                    line = stringResource(R.string.payment_detail_foreign_not_added, name, monthName(details.month)),
                    text = stringResource(
                        when {
                            details.direction != Direction.CREDIT -> R.string.payment_detail_foreign_add_body
                            state.borrowableOnceAdded -> R.string.payment_detail_foreign_add_body_money_in
                            else -> R.string.payment_detail_foreign_add_body_refund
                        },
                        name,
                    ),
                    action = stringResource(R.string.payment_currency_add, name),
                    onAction = { onEvent(ExpenseDetailEvent.AddCurrency) },
                )
            }
        }
        val category = categoryName(details.category, details.custom)
        val icon = categoryIcon(details.category, details.custom)
        SurfaceCard {
            // Who it came from, "No name" when nobody is named (I 291c), or who was paid.
            val moneyIn = details.direction == Direction.CREDIT
            InfoRow(
                title = if (moneyIn) payerText(details.merchant) else merchantText(details.merchant),
                subtitle = stringResource(if (moneyIn) R.string.payment_detail_from else R.string.payment_detail_paid_to),
                icon = icon,
            )
            InfoRow(
                title = category,
                subtitle = stringResource(R.string.payment_detail_category),
                icon = icon,
                onClick = { onEvent(ExpenseDetailEvent.ChangeCategory) },
                // I 288 draws the chevron on an income's Category row (it opens I 296).
                opens = income != null,
            )
            val split = state.split
            val note = details.note?.takeIf(String::isNotBlank)
            when {
                // 1.0.0 part I (I 288 to I 291): why it counts, in place of who it counts for; in any added currency.
                income != null -> IncomeCountedRow(income, details)
                // I 294, after: a deleted income (not drawn as a frame; the words are the spec's).
                details.isDeletedIncome -> InfoRow(
                    title = stringResource(R.string.income_deleted_title),
                    subtitle = stringResource(R.string.income_deleted_body),
                    icon = AppIcon.Calculator,
                )
                split != null -> SplitRow(split, onOpenRule = { onEvent(ExpenseDetailEvent.OpenSplitRule) })
                details.paysCardBill -> InfoRow(
                    title = stringResource(R.string.payment_detail_card_bill),
                    subtitle = stringResource(R.string.payment_detail_card_bill_why),
                    icon = AppIcon.Calculator,
                )
                // 1.0.0 part G (S18): no Counted in for a payment in another currency (G 220, G 221) or a moved one
                // (G 225): the block above says why it is not counted.
                details.currency != Expense.INR || details.status == ExpenseStatus.MOVED -> Unit
                else -> InfoRow(
                    title = stringResource(details.scope.label),
                    subtitle = countedText(details),
                    icon = details.scope.icon,
                )
            }
            state.cardBill?.let { bill -> CardBillRow(bill, onOpen = { onEvent(ExpenseDetailEvent.OpenCardBill(it)) }) }
            state.paidBack?.let { PaidBackRow(it, details.time.today, onEvent, canOpenLoan, canOpenPerson) }
            state.borrowed?.let { BorrowedRow(it, onEvent, canOpenLoan) }
            // A card bill payment shows its note only when it has one (v0.3.3 18 draws no "No note" row); nor does a row
            // with a kept photo (1.0.0, F 176 and H 245 draw no Note row above the Photo section).
            if (note != null || (!details.paysCardBill || split != null) && state.photo == null) {
                InfoRow(
                    title = note ?: stringResource(R.string.payment_detail_no_note),
                    subtitle = stringResource(R.string.payment_detail_note),
                    icon = AppIcon.Edit,
                )
            }
        }
        // 1.0.0 part G (S18, G 224, H 245): "Moved to US dollars" as its own card after the rows (PL6).
        if (state.moveTo.isNotEmpty()) MoveToCard(state.moveTo, onClick = { onEvent(ExpenseDetailEvent.MoveTo) })
        // 1.0.0 part I (I 283; A 15, E 100, E 101, H 246): "Count as income" in the same place; the two never meet (G's
        // is for payments).
        if (state.countable) CountAsIncomeCard(details, onClick = { onEvent(ExpenseDetailEvent.CountAsIncome) })
        // 1.0.0 part F4 (S15, F 176): the photo kept with a typed expense.
        PhotoSection(state, photo, onEvent)
        SourceSection(details)
    }
}

/**
 * 1.0.0 part G (S18; G 221, G 225): the card above the rows that says why the payment is not counted, in Body/M Strong
 * ("Moved to US dollars, so not counted in November."), with [text] under it in Body/M and the Secondary Medium
 * [action] ("Not moved", "Add US dollars").
 */
@Composable
private fun CurrencyBlock(line: String, text: String?, action: String, onAction: () -> Unit) {
    SurfaceCard(style = SurfaceCardStyle.Note) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.s8)) {
            AppText(text = line, style = AppTheme.type.bodyMStrong, color = AppTheme.colors.textPrimary)
            text?.let { AppText(text = it, style = AppTheme.type.bodyM, color = AppTheme.colors.textSecondary) }
            AppButton(label = action, onClick = onAction, style = ButtonStyle.Secondary, size = ButtonSize.Medium)
        }
    }
}

/**
 * 1.0.0 part G (S18; spec-G.md b9, G 224): the coins row "Moved to US dollars" / "A forex card load or cash for a trip.
 * Not counted as spending.", ending in a chevron; with more than one other currency, "Moved to another currency", which
 * opens "Moved to which currency?" (G 227).
 */
@Composable
private fun MoveToCard(moveTo: List<String>, onClick: () -> Unit) {
    SurfaceCard {
        InfoRow(
            title = if (moveTo.size == 1) {
                stringResource(R.string.payment_moved_offer_title, CurrencyInfo.of(moveTo.single()).namePlural)
            } else {
                stringResource(R.string.payment_moved_offer_title_any)
            },
            subtitle = stringResource(R.string.payment_moved_offer_body),
            icon = AppIcon.Coins,
            onClick = onClick,
            opens = true,
        )
    }
}

/**
 * 1.0.0 part G (S18; G 227): "Moved to which currency?", the look of the Currency sheet (G 182): a row per added
 * currency but rupees, its tile and its name; a tap marks the payment moved to it and closes.
 */
@Composable
private fun MovedToSheet(codes: List<String>, onEvent: (ExpenseDetailEvent) -> Unit, overlay: OverlayScope) {
    BottomSheet(
        title = stringResource(R.string.payment_moved_sheet_title),
        onDismiss = { onEvent(ExpenseDetailEvent.DismissMoveTo) },
        overlay = overlay,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.s4)) {
            codes.forEach { code ->
                CurrencyChoiceRow(code = code, onClick = overlay.guard { onEvent(ExpenseDetailEvent.MovedToChosen(code)) })
            }
        }
    }
}

/**
 * The bill a Card bill payment pays (v0.3.3 18): "Pays the HDFC Millennia bill" / "₹24,300 due 21 Nov · now paid",
 * which opens the bill and so ends in a chevron; or, when no bill could be told (19), "Not matched to a card bill" / "If it paid one, open that
 * bill and tap Mark as paid."
 */
@Composable
private fun CardBillRow(bill: PaysCardBill, onOpen: (Long) -> Unit) {
    when (bill) {
        is PaysCardBill.Bill -> {
            // Card bills are in rupees only (spec-G.md decision 7).
            val amount = formatMoney(bill.totalMinor, Expense.INR)
            val due = bill.dueDate?.let { stringResource(R.string.payment_detail_pays_bill_due, amount, dayMonth(it)) }
                ?: stringResource(R.string.cardbill_home_no_date, amount)
            InfoRow(
                title = stringResource(
                    R.string.payment_detail_pays_bill,
                    bill.cardName ?: stringResource(R.string.onboarding_account_credit_card),
                ),
                subtitle = if (bill.paid) stringResource(R.string.payment_detail_pays_bill_paid, due) else due,
                icon = AppIcon.CheckCircle,
                onClick = { onOpen(bill.billId) },
                opens = true,
            )
        }
        PaysCardBill.NotMatched -> InfoRow(
            title = stringResource(R.string.payment_detail_not_matched),
            subtitle = stringResource(R.string.payment_detail_not_matched_why),
            icon = AppIcon.Help,
        )
    }
}

/**
 * The tag, the amount and when and how it was paid, above the rows. A friend's expense mirrored here (not designed)
 * reads "From Flat 302" and "12 Nov · Rahul paid": it has no time of day and no account of the person's.
 *
 * @param countable 1.0.0 part I: money in the page offers to count as income, whose amount has a plus too (I 283).
 */
@Composable
internal fun DetailHeader(
    details: ExpenseDetails,
    split: ExpenseSplit?,
    income: Boolean = false,
    countable: Boolean = false,
) {
    val friendPaid = details.source == ExpenseSource.GROUP && split != null
    val (tag, tone) = when {
        // 1.0.0 part I (I 288 to I 291; PL7): one Tag, INCOME wins over "From a notification" and "Added by hand".
        income -> stringResource(R.string.income_tag) to TagTone.Blue
        // 1.0.0 part G (S18, G 225; PL7): one Tag, MOVED wins; the source still shows under ORIGINAL MESSAGE.
        details.status == ExpenseStatus.MOVED -> stringResource(R.string.payment_moved_tag) to TagTone.Blue
        details.status == ExpenseStatus.IGNORED -> stringResource(R.string.payment_tag_not_counted) to TagTone.Neutral
        // 1.0.0 part A (A 14, A 15; DA9): read from a notification, in place of "From SMS" and "Money in"; the "+" on
        // the amount and the rows still say money in is money in.
        details.app != null -> stringResource(R.string.paynotif_tag) to TagTone.Purple
        details.direction == Direction.CREDIT -> stringResource(R.string.payment_tag_money_in) to TagTone.Brand
        details.source == ExpenseSource.SMS -> stringResource(R.string.payment_tag_from_sms) to TagTone.Blue
        friendPaid -> stringResource(R.string.payment_tag_from_group, split.groupName) to TagTone.Neutral
        else -> stringResource(R.string.payment_tag_by_hand) to TagTone.Purple
    }
    val payer = split?.paidByName
    val plain = amountText(details.amountMinor, details.currency)
    AmountHeader(
        tag = tag,
        tagTone = tone,
        amount = when {
            // 1.0.0 part I: income, and money in that can be counted as income, have a plus ("+₹12,000"; I 283, I 288).
            income || countable -> stringResource(R.string.income_amount_plus, plain)
            // A 15: with the notification's Tag in place of "Money in", the plus says it.
            details.app != null && details.direction == Direction.CREDIT -> stringResource(R.string.paynotif_money_in_amount, plain)
            else -> plain
        },
        // "plus ₹12,000", never "plus sign" (spec-I.md, accessibility names).
        amountSpoken = if (income || countable) stringResource(R.string.income_amount_spoken, spokenMoneyText(plain)) else null,
        caption = if (friendPaid && payer != null) {
            stringResource(
                R.string.payment_when_with_source,
                dayText(details.time.at.toLocalDate(), details.time.today),
                stringResource(R.string.payment_detail_someone_paid, payer),
            )
        } else {
            whenAndSourceText(details.time, details.account, details.paidWith, details.app)
        },
    )
}

/**
 * The split row (design 02-everyday/47): the group and "Split equally · your share ₹150". When the payment's merchant
 * splits itself with this group the line ends "· splits itself" and a tap opens Same split?, where that can be turned
 * off (not designed). Otherwise it only informs.
 */
@Composable
private fun SplitRow(split: ExpenseSplit, onOpenRule: () -> Unit) {
    // Splits are in rupees only (spec-G.md decision 7).
    val share = formatMoney(split.myShareMinor, Expense.INR)
    val how = stringResource(
        when (split.method) {
            SplitMethod.EQUAL -> R.string.payment_detail_split_equally
            SplitMethod.AMOUNTS -> R.string.payment_detail_split_amounts
            SplitMethod.PERCENT -> R.string.payment_detail_split_percent
            SplitMethod.SHARES -> R.string.payment_detail_split_shares
        },
        share,
    )
    InfoRow(
        title = split.groupName,
        subtitle = if (split.splitsItself) stringResource(R.string.payment_detail_splits_itself, how) else how,
        icon = AppIcon.Users,
        onClick = if (split.splitsItself) onOpenRule else null,
    )
}

/**
 * The buttons at the bottom: what can be done depends on whether the expense counts, waits or was deleted. A split
 * cannot be split again.
 */
@Composable
private fun ColumnScope.DetailActions(state: ExpenseDetailUiState.Shown, onEvent: (ExpenseDetailEvent) -> Unit) {
    when (state.details.status) {
        ExpenseStatus.DETECTED -> AppButton(
            label = stringResource(R.string.payment_detail_review),
            onClick = { onEvent(ExpenseDetailEvent.Review) },
            modifier = Modifier.fillMaxWidth(),
        )
        ExpenseStatus.IGNORED -> {
            AppButton(
                label = stringResource(R.string.payment_detail_add_back),
                onClick = { onEvent(ExpenseDetailEvent.CountAgain) },
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.Secondary,
            )
            // An old ignored payment may have been a loan (design/spec/screens/02-everyday 62); 1.0.0 part E2: or paid
            // one back.
            if (state.lendable) {
                AppButton(
                    label = stringResource(friendLabel(state)),
                    onClick = { onEvent(friendEvent(state)) },
                    modifier = Modifier.fillMaxWidth(),
                    style = ButtonStyle.Ghost,
                    size = ButtonSize.Medium,
                )
            }
        }
        // A lent payment has its own page (LentView); 1.0.0, so has one paying back money borrowed (GaveBackView).
        ExpenseStatus.LENT, ExpenseStatus.GAVE_BACK -> Unit
        // 1.0.0 part G (S18, G 225; plan-1.0.md 2.4): a moved payment is not spending: only "Delete expense"; "Not
        // moved" is in the block above the rows.
        ExpenseStatus.MOVED -> AppButton(
            label = stringResource(R.string.payment_detail_delete),
            onClick = { onEvent(ExpenseDetailEvent.Delete) },
            modifier = Modifier.fillMaxWidth(),
            style = ButtonStyle.Ghost,
            size = ButtonSize.Medium,
        )
        ExpenseStatus.ADDED -> when {
            // 1.0.0 part I (I 288 to I 291): an income. Read: "Not income" beside "Delete income"; typed: "Delete income".
            state.income != null -> IncomeActions(state.details, onEvent)
            // Money in marked as borrowed: "Not borrowed" beside "Delete expense" (1.0.0, spec-E.md E 109).
            state.borrowed != null -> GhostButtonPair(
                first = stringResource(R.string.lend_detail_not_borrowed),
                onFirst = { onEvent(ExpenseDetailEvent.NotBorrowed) },
                second = stringResource(R.string.payment_detail_delete),
                onSecond = { onEvent(ExpenseDetailEvent.Delete) },
            )
            // Money in that is a repayment: "Not a repayment" beside "Delete expense" (design/spec/screens/02-everyday
            // 270).
            state.paidBack != null -> GhostButtonPair(
                first = stringResource(R.string.lend_detail_not_repayment),
                onFirst = { onEvent(ExpenseDetailEvent.NotRepayment) },
                second = stringResource(R.string.payment_detail_delete),
                onSecond = { onEvent(ExpenseDetailEvent.Delete) },
            )
            else -> AddedActions(state, onEvent)
        }
    }
}

/**
 * The buttons of a counted expense: Mark as repaid (money in, B 41), Split, Lent to a friend and Delete; 1.0.0, money in
 * that can be borrowed: "Borrowed from a friend" over "Delete expense", both full width (E 100, E 101: side by side the
 * first label does not fit).
 */
@Composable
private fun ColumnScope.AddedActions(state: ExpenseDetailUiState.Shown, onEvent: (ExpenseDetailEvent) -> Unit) {
    // Money in that may be a friend paying back a loan (B 41).
    if (state.canMarkRepaid) {
        AppButton(
            label = stringResource(R.string.lend_detail_mark_repaid),
            onClick = { onEvent(ExpenseDetailEvent.MarkRepaid) },
            modifier = Modifier.fillMaxWidth(),
            style = ButtonStyle.Secondary,
        )
    }
    if (state.canSplit) {
        AppButton(
            label = stringResource(R.string.payment_detail_split),
            onClick = { onEvent(ExpenseDetailEvent.Split) },
            modifier = Modifier.fillMaxWidth(),
            style = ButtonStyle.Secondary,
        )
    }
    if (state.lendable) {
        // "Lent to a friend" and "Delete expense" side by side (design/spec/screens/02-everyday 08); 1.0.0 part E2: "Lent
        // or paid back" for a payment that can be paying back money borrowed (plan-1.0.md 2.4).
        GhostButtonPair(
            first = stringResource(friendLabel(state)),
            onFirst = { onEvent(friendEvent(state)) },
            second = stringResource(R.string.payment_detail_delete),
            onSecond = { onEvent(ExpenseDetailEvent.Delete) },
        )
    } else {
        if (state.borrowable) {
            AppButton(
                label = stringResource(R.string.lend_borrow_action),
                onClick = { onEvent(ExpenseDetailEvent.Borrow) },
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.Ghost,
                size = ButtonSize.Medium,
            )
        }
        AppButton(
            label = stringResource(R.string.payment_detail_delete),
            onClick = { onEvent(ExpenseDetailEvent.Delete) },
            modifier = Modifier.fillMaxWidth(),
            style = ButtonStyle.Ghost,
            size = ButtonSize.Medium,
        )
    }
}

/**
 * 1.0.0 part I (I 288 to I 291): the buttons of an income. One that was read offers "Not income" (back to plain money
 * in, after "Not income?") beside "Delete income"; one typed by hand has nothing to go back to, so "Delete income" alone.
 */
@Composable
private fun ColumnScope.IncomeActions(details: ExpenseDetails, onEvent: (ExpenseDetailEvent) -> Unit) {
    if (details.source == ExpenseSource.MANUAL) {
        AppButton(
            label = stringResource(R.string.income_delete),
            onClick = { onEvent(ExpenseDetailEvent.Delete) },
            modifier = Modifier.fillMaxWidth(),
            style = ButtonStyle.Ghost,
            size = ButtonSize.Medium,
        )
    } else {
        GhostButtonPair(
            first = stringResource(R.string.income_not_income),
            onFirst = { onEvent(ExpenseDetailEvent.NotIncome) },
            second = stringResource(R.string.income_delete),
            onSecond = { onEvent(ExpenseDetailEvent.Delete) },
        )
    }
}

/**
 * 1.0.0 part I (I 288 to I 291): "Counted in November's income" with why it counts ([IncomeReason]), each ending "Never
 * counted as spending." The month is the money in's own.
 */
@Composable
private fun IncomeCountedRow(income: IncomeInfo, details: ExpenseDetails) {
    InfoRow(
        title = stringResource(R.string.income_counted_title, monthName(details.month)),
        subtitle = when (income.reason) {
            IncomeReason.TYPED -> stringResource(R.string.income_reason_typed)
            IncomeReason.SALARY_WORDS -> stringResource(R.string.income_reason_salary)
            IncomeReason.PAYER_RULE -> details.merchant?.takeIf(String::isNotBlank)
                ?.let { stringResource(R.string.income_reason_rule, it) }
                ?: stringResource(R.string.income_reason_counted)
            IncomeReason.COUNTED -> stringResource(R.string.income_reason_counted)
        },
        icon = AppIcon.Sprout,
    )
}

/**
 * 1.0.0 part I (I 283): the card after the rows of plain money in, one Info Row ending in a chevron: "Count as income" /
 * "Salary, pocket money or a gift? Count it in November's income." It opens the Count as income sheet. Screen readers
 * read the title and the line as one button.
 */
@Composable
private fun CountAsIncomeCard(details: ExpenseDetails, onClick: () -> Unit) {
    SurfaceCard {
        InfoRow(
            title = stringResource(R.string.income_count_title),
            subtitle = stringResource(R.string.income_count_body, monthName(details.month)),
            icon = AppIcon.Sprout,
            onClick = onClick,
            opens = true,
        )
    }
}

/**
 * 1.0.0 part I (I 288, I 292): the bar after an income action, the Banner with the 3D sprout on
 * `color/accent/yellow-soft` and a Secondary Medium "Undo", as "5 payments moved". "Counted as income" / "Later money
 * from Lumen Design Studio LLP counts by itself." (with Every time) or "+₹12,000 is in November's income."; "Not counted
 * as income" / "It no longer counts in November's income." Screen readers read it out once when it appears, the signed
 * amount as "plus ₹12,000".
 */
@Composable
private fun IncomeBanner(bar: IncomeBar, details: ExpenseDetails, onUndo: () -> Unit) {
    val month = monthName(details.month)
    val amount = amountText(details.amountMinor, details.currency)
    val payer = details.merchant?.takeIf(String::isNotBlank)
    val title = stringResource(if (bar.counted) R.string.income_bar_counted_title else R.string.income_bar_not_counted_title)
    val signed = bar.counted && !(bar.everyTime && payer != null)
    val subtitle = when {
        !bar.counted -> stringResource(R.string.income_bar_not_counted_body, month)
        bar.everyTime && payer != null -> stringResource(R.string.income_bar_counted_every_time, payer)
        else -> stringResource(R.string.income_bar_counted_once, stringResource(R.string.income_amount_plus, amount), month)
    }
    val spokenAmount = stringResource(R.string.income_amount_spoken, spokenMoneyText(amount))
    Banner(
        title = title,
        subtitle = subtitle,
        icon = AppIcon.Sprout,
        spoken = if (signed) {
            stringResource(R.string.income_bar_spoken, title, stringResource(R.string.income_bar_counted_once, spokenAmount, month))
        } else {
            null
        },
    ) {
        AppButton(
            label = stringResource(R.string.income_bar_undo),
            onClick = onUndo,
            style = ButtonStyle.Secondary,
            size = ButtonSize.Medium,
        )
    }
}

/**
 * 1.0.0 part I (I 292): "Not income?" with the 3D sprout: "₹85,000 from Bluepeak Software Pvt Ltd goes back to plain
 * money in. It no longer counts in November's income."; under it, for a read income with a payer, the switch "Don't
 * count money from Bluepeak Software Pvt Ltd by itself", off at the start; then "Not income" and "Keep it".
 */
@Composable
private fun NotIncomeQuestion(ask: NotIncomeAsk, details: ExpenseDetails, onEvent: (ExpenseDetailEvent) -> Unit, overlay: OverlayScope) {
    val amount = amountText(details.amountMinor, details.currency)
    val month = monthName(details.month)
    val payer = details.merchant?.takeIf(String::isNotBlank)
    ChoiceDialog(
        icon = AppIcon.Sprout,
        title = stringResource(R.string.income_not_income_title),
        body = if (payer != null) {
            stringResource(R.string.income_not_income_body, amount, payer, month)
        } else {
            stringResource(R.string.income_not_income_body_no_payer, amount, month)
        },
        confirmLabel = stringResource(R.string.income_not_income_confirm),
        dismissLabel = stringResource(R.string.income_not_income_keep),
        onConfirm = { onEvent(ExpenseDetailEvent.ConfirmNotIncome) },
        onDismiss = { onEvent(ExpenseDetailEvent.DismissNotIncome) },
        overlay = overlay,
        extra = if (ask.canStop && payer != null) {
            {
                DialogSwitchRow(
                    title = stringResource(R.string.income_not_income_stop, payer),
                    checked = ask.stop,
                    onCheckedChange = overlay.guard2 { onEvent(ExpenseDetailEvent.NotIncomeStop(it)) },
                )
            }
        } else {
            null
        },
    )
}

/** [action], except while the overlay is leaving ([OverlayScope.guard], for an action that takes a value). */
private fun <T> OverlayScope.guard2(action: (T) -> Unit): (T) -> Unit = { value -> if (!isLeaving) action(value) }

/**
 * The switch row inside a confirm dialog (I 292, a Setting Row without icon, fill or second line): the [title] in Title
 * with the switch at the end, 12 above and below, the card's full inner width. The whole row is one switch for a tap
 * and for screen readers ("…, switch, off"); it plays the toggle haptic.
 */
@Composable
private fun DialogSwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val haptics = LocalAppHaptics.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Space.s48)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = { on ->
                    haptics.toggle(on)
                    onCheckedChange(on)
                },
            )
            .padding(vertical = Space.s12),
        horizontalArrangement = Arrangement.spacedBy(Space.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppText(text = title, style = AppTheme.type.title, modifier = Modifier.weight(1f))
        // The row says "switch, on/off"; the drawn switch must not say it twice.
        Box(modifier = Modifier.clearAndSetSemantics {}) { AppSwitch(checked = checked, onCheckedChange = null) }
    }
}

/** 1.0.0 part E2 (spec-E.md b6): the friend button's word, "Lent or paid back" for a payment that can be paying back. */
private fun friendLabel(state: ExpenseDetailUiState.Shown): Int =
    if (state.payBackable) R.string.lend_payback_title else R.string.lend_action

/** What the friend button opens: Lent or paid back for a payment that can be paying back, else Lent to a friend. */
private fun friendEvent(state: ExpenseDetailUiState.Shown): ExpenseDetailEvent =
    if (state.payBackable) ExpenseDetailEvent.PayBack else ExpenseDetailEvent.Lend

/**
 * Where the payment was read: the notification it came from (1.0.0 part A), else the bank's message, each with the
 * promise that it stays on this phone; nothing for a payment typed in by hand.
 */
@Composable
internal fun SourceSection(details: ExpenseDetails) {
    val app = details.app
    if (app != null) {
        WhereItCameFrom(app, details.readAt)
    } else {
        details.originalMessage?.takeIf(String::isNotBlank)?.let { OriginalMessage(it) }
    }
}

/**
 * 1.0.0 part A (design/spec/v1.0.0 A 14, A 15): in place of ORIGINAL MESSAGE for a payment read from a notification,
 * whose text was never kept: "WHERE IT CAME FROM", the bell, "A Gmail notification" / "Read at 9:12. The notification's
 * text was not kept.", and the same caption.
 */
@Composable
private fun WhereItCameFrom(app: PaymentApp, readAt: LocalDateTime?) {
    SectionLabel(text = stringResource(R.string.paynotif_where_label))
    SurfaceCard {
        InfoRow(
            title = notificationTitle(app),
            // The post time is always kept with the app; "" only for a row written before it was.
            subtitle = stringResource(R.string.paynotif_where_body, readAt?.let(::clockTimeText).orEmpty()),
            icon = AppIcon.Bell,
        )
    }
    AppText(
        text = stringResource(R.string.payment_detail_original_message_privacy),
        style = AppTheme.type.caption,
        color = AppTheme.colors.textSecondary,
    )
}

/** The bank's message the payment was read from, with the promise that it stays on this phone. */
@Composable
private fun OriginalMessage(message: String) {
    SectionLabel(text = stringResource(R.string.payment_detail_original_message))
    SurfaceCard(style = SurfaceCardStyle.Note) {
        AppText(
            text = stringResource(R.string.payment_review_quote, message),
            style = AppTheme.type.bodyM,
            color = AppTheme.colors.textPrimary,
        )
    }
    AppText(
        text = stringResource(R.string.payment_detail_original_message_privacy),
        style = AppTheme.type.caption,
        color = AppTheme.colors.textSecondary,
    )
}

/** The edit form: fields in place of the rows, and "Save changes". */
@Composable
private fun DetailEdit(
    details: ExpenseDetails,
    split: ExpenseSplit?,
    edit: ExpenseEdit,
    onEvent: (ExpenseDetailEvent) -> Unit,
    modifier: Modifier,
    backEnabled: Boolean = true,
    customCategories: List<CustomCategory> = emptyList(),
    income: Boolean = false,
) {
    // Back while editing leaves the edit, not the screen, so typed changes are never dropped silently with the page.
    // Not while this edit is leaving (fading out after Save or Cancel).
    BackHandler(enabled = backEnabled) { onEvent(ExpenseDetailEvent.CancelEdit) }
    // 1.0.0 part I (I 293): money in with an income category edits as an income, counted or not (a deleted one too):
    // "Where did it come from?" and the five income chips, no spending category and no Count it in.
    val incomeFields = details.hasIncomeCategory
    PaymentPage(
        title = stringResource(if (income) R.string.income_page_title else R.string.payment_detail_title),
        onBack = { onEvent(ExpenseDetailEvent.CancelEdit) },
        modifier = modifier,
        actionLabel = stringResource(R.string.payment_detail_cancel),
        onAction = { onEvent(ExpenseDetailEvent.CancelEdit) },
        footer = {
            AppButton(
                label = stringResource(R.string.payment_detail_save),
                onClick = { onEvent(ExpenseDetailEvent.SaveEdit) },
                modifier = Modifier.fillMaxWidth(),
                enabled = !edit.saving,
            )
        },
    ) {
        if (edit.amountText == null) {
            DetailHeader(details, split, income = income)
        } else {
            AppInput(
                value = edit.amountText,
                onValueChange = { onEvent(ExpenseDetailEvent.AmountChanged(it)) },
                label = stringResource(R.string.payment_input_amount),
                modifier = Modifier
                    .fillMaxWidth()
                    .shakeOn(edit.refusedSubmits),
                helper = stringResource(R.string.payment_error_amount),
                state = if (edit.amountError) AppInputState.Error else AppInputState.Default,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                // I 293: an income's amount has its mark before it and is grouped, "₹2,000"; neither is part of what is
                // typed (W11 review, BW11-10).
                visualTransformation = if (!incomeFields || edit.amountText.isEmpty()) {
                    VisualTransformation.None
                } else {
                    GroupedAmountTransformation(details.currency)
                },
            )
        }
        AppInput(
            value = edit.payee,
            onValueChange = { onEvent(ExpenseDetailEvent.PayeeChanged(it)) },
            label = stringResource(
                when {
                    incomeFields -> R.string.income_from_label
                    details.direction == Direction.CREDIT -> R.string.payment_detail_from
                    else -> R.string.payment_input_paid_to
                },
            ),
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next,
            ),
        )
        if (incomeFields) {
            CategoryPicker(
                selected = edit.choice,
                onSelect = { onEvent(ExpenseDetailEvent.CategoryChosen(it.category, it.customId)) },
                onMore = null,
                choices = Category.income,
            )
        } else {
            CategoryPicker(
                selected = edit.choice,
                onSelect = { onEvent(ExpenseDetailEvent.CategoryChosen(it.category, it.customId)) },
                onMore = { onEvent(ExpenseDetailEvent.ChangeCategory) },
                customCategories = customCategories,
            )
        }
        // A split counts the person's share in their own month; who it counts for is not chosen here. A card bill
        // payment counts for nobody: it is not spending, and never goes to the family month. Family is rupees only: a
        // payment in another currency, or moved to one, has no Count it in (W9 review, BW9-2).
        if (details.choosesScope(edit.category)) {
            ScopePicker(selected = edit.scope, onSelect = { onEvent(ExpenseDetailEvent.ScopeChosen(it)) })
        }
        AppInput(
            value = edit.note,
            onValueChange = { onEvent(ExpenseDetailEvent.NoteChanged(it)) },
            label = stringResource(R.string.payment_input_note),
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
        )
    }
}

/**
 * The delete question, as the design's confirm dialog (47): for a split, "Delete Swiggy from Flat 302?" with "Delete
 * for everyone" and "Keep it"; otherwise "Delete this expense?" with "Delete" and "Keep it" in the same dialog.
 *
 * 1.0.0 part F4 (spec-F.md b10): with a kept photo ([hasPhoto]) the body ends "Its photo is deleted from this phone."
 * A typed payment in the family month no longer says "The bank message stays on your phone.": it has none, and neither has
 * one read from a notification (its text is never kept), nor an income of either kind. Only a bank's SMS stays.
 */
@Composable
private fun DeleteQuestion(
    details: ExpenseDetails,
    split: ExpenseSplit?,
    onEvent: (ExpenseDetailEvent) -> Unit,
    overlay: OverlayScope,
    hasPhoto: Boolean = false,
    income: Boolean = false,
) {
    val month = monthName(details.month)
    // Only a bank SMS has a bank message that stays on the phone.
    val fromBankSms = details.source == ExpenseSource.SMS && details.app == null
    if (income) {
        // 1.0.0 part I (I 294): "Delete this income?".
        ChoiceDialog(
            icon = AppIcon.Trash,
            title = stringResource(R.string.income_delete_title),
            body = stringResource(if (fromBankSms) R.string.income_delete_body_read else R.string.income_delete_body, month),
            confirmLabel = stringResource(R.string.income_delete_confirm),
            dismissLabel = stringResource(R.string.income_delete_keep),
            onConfirm = { onEvent(ExpenseDetailEvent.ConfirmDelete) },
            onDismiss = { onEvent(ExpenseDetailEvent.DismissDelete) },
            overlay = overlay,
        )
        return
    }
    if (split != null) {
        ChoiceDialog(
            icon = AppIcon.Trash,
            title = stringResource(R.string.payment_detail_confirm_split_title, merchantText(details.merchant), split.groupName),
            body = withPhotoSentence(
                if (split.myShareMinor > 0) {
                    stringResource(R.string.payment_detail_confirm_split_body, formatMoney(split.myShareMinor, Expense.INR), month)
                } else {
                    stringResource(R.string.payment_detail_confirm_split_body_no_share)
                },
                hasPhoto,
            ),
            confirmLabel = stringResource(R.string.payment_detail_confirm_split_delete),
            dismissLabel = stringResource(R.string.payment_detail_confirm_keep),
            onConfirm = { onEvent(ExpenseDetailEvent.ConfirmDelete) },
            onDismiss = { onEvent(ExpenseDetailEvent.DismissDelete) },
            overlay = overlay,
        )
        return
    }
    ChoiceDialog(
        icon = AppIcon.Trash,
        title = stringResource(R.string.payment_detail_confirm_title),
        body = withPhotoSentence(
            stringResource(
                when {
                    // Shared in the family month: it leaves that too (06-family/26).
                    details.inFamilyMonth && fromBankSms -> R.string.payment_detail_delete_family_body
                    // 1.0.0 (S15): a typed one has no bank message to keep (not drawn).
                    details.inFamilyMonth -> R.string.payment_detail_delete_family_body_typed
                    fromBankSms -> R.string.payment_detail_confirm_body
                    else -> R.string.payment_detail_confirm_body_manual
                },
                month,
            ),
            hasPhoto,
        ),
        confirmLabel = stringResource(R.string.payment_detail_confirm_delete),
        dismissLabel = stringResource(R.string.payment_detail_confirm_keep),
        onConfirm = { onEvent(ExpenseDetailEvent.ConfirmDelete) },
        onDismiss = { onEvent(ExpenseDetailEvent.DismissDelete) },
        overlay = overlay,
    )
}

/**
 * The note, or "No note"; with a kept photo and no note, nothing (1.0.0, F 176: no Note row above the Photo section).
 */
@Composable
internal fun NoteRow(details: ExpenseDetails, hasPhoto: Boolean) {
    val note = details.note?.takeIf(String::isNotBlank)
    if (note == null && hasPhoto) return
    InfoRow(
        title = note ?: stringResource(R.string.payment_detail_no_note),
        subtitle = stringResource(R.string.payment_detail_note),
        icon = AppIcon.Edit,
    )
}

/** [body], and with a kept photo "Its photo is deleted from this phone." after it (1.0.0, spec-F.md b10). */
@Composable
private fun withPhotoSentence(body: String, hasPhoto: Boolean): String =
    if (hasPhoto) stringResource(R.string.photo_delete_sentence, body) else body

/**
 * "Change the others too?" (v0.3.3 76, 78): the new category's 3D icon, the question, how many older payments to the
 * payee are in which category, and "Move all 5 to Medical" (for one, "Move it to Medical") over "Only this one". Back
 * and a tap on the scrim are "Only this one".
 */
@Composable
private fun SamePayeeQuestion(offer: SamePayeeOffer, onEvent: (ExpenseDetailEvent) -> Unit, overlay: OverlayScope) {
    val target = categoryName(offer.target.category, offer.targetCustom)
    val now = offer.now
    val body = when {
        now == null -> stringResource(R.string.payment_detail_others_in_several, offer.count, offer.payee)
        else -> pluralStringResource(
            if (offer.still) R.plurals.payment_detail_others_still_in else R.plurals.payment_detail_others_in,
            offer.count,
            offer.count,
            offer.payee,
            categoryName(now.category, offer.nowCustom),
        )
    }
    val one = offer.count == 1
    ChoiceDialog(
        icon = categoryIcon(offer.target.category, offer.targetCustom),
        title = stringResource(if (one) R.string.payment_detail_others_title_one else R.string.payment_detail_others_title),
        body = body,
        confirmLabel = if (one) {
            stringResource(R.string.payment_detail_others_move_it, target)
        } else {
            stringResource(R.string.payment_detail_others_move_all, offer.count, target)
        },
        dismissLabel = stringResource(R.string.payment_detail_others_only_this),
        onConfirm = { onEvent(ExpenseDetailEvent.MoveOthers) },
        onDismiss = { onEvent(ExpenseDetailEvent.OnlyThisOne) },
        overlay = overlay,
    )
}

/**
 * "5 payments moved" / "Now in Medical" with a Secondary Medium "Undo" (v0.3.3 77): the Banner with the 3D
 * check-circle icon on `color/accent/yellow-soft`. Screen readers read it out when it appears.
 */
@Composable
private fun MovedBanner(moved: MovedOthers, onUndo: () -> Unit) {
    Banner(
        title = pluralStringResource(R.plurals.payment_detail_others_moved, moved.count, moved.count),
        subtitle = stringResource(R.string.payment_detail_others_now_in, categoryName(moved.target.category, moved.targetCustom)),
        icon = AppIcon.CheckCircle,
    ) {
        AppButton(
            label = stringResource(R.string.payment_detail_others_undo),
            onClick = onUndo,
            style = ButtonStyle.Secondary,
            size = ButtonSize.Medium,
        )
    }
}

/** The line under "Just me" or "Family": whether and where the expense counts. */
@Composable
private fun countedText(details: ExpenseDetails): String {
    val month = monthName(details.month)
    return when {
        details.direction == Direction.CREDIT -> stringResource(R.string.payment_detail_money_in)
        details.status == ExpenseStatus.DETECTED -> stringResource(R.string.payment_detail_waiting)
        // Ignored, or set aside (paying back, moved; plan-1.0.md 1.4): never "Counted in".
        details.status == ExpenseStatus.IGNORED || details.status in ExpenseRepository.SET_ASIDE ->
            stringResource(R.string.payment_detail_not_counted, month)
        details.currency != Expense.INR -> stringResource(R.string.payment_detail_foreign, month)
        details.scope == ExpenseScope.FAMILY -> stringResource(R.string.payment_detail_counted_family, month)
        else -> stringResource(R.string.payment_detail_counted_in, month)
    }
}

/** The 3D icon for Just me or Family. */
private val ExpenseScope.icon: AppIcon
    get() = when (this) {
        ExpenseScope.ME -> AppIcon.User
        ExpenseScope.FAMILY -> AppIcon.Users
    }

/**
 * The amount with its own currency's mark: "₹450", "$12.50", "JP¥4,500" (1.0.0, spec-G.md decision 14: was "USD 12.50",
 * and a yen amount read as hundredths, "JPY 45").
 */
private fun amountText(amountMinor: Long, currency: String): String = formatMoney(amountMinor, currency)
