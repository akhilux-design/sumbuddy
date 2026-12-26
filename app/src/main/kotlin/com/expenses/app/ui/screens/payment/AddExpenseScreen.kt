package com.expenses.app.ui.screens.payment

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import com.expenses.app.R
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CategoryChoice
import com.expenses.app.data.model.Expense
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.AppChip
import com.expenses.app.ui.components.AppInput
import com.expenses.app.ui.components.AppSwitch
import com.expenses.app.ui.components.FieldHeight
import com.expenses.app.ui.components.followWhileGrowing
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.SectionLabel
import com.expenses.app.ui.components.SettingRow
import com.expenses.app.ui.components.Tag
import com.expenses.app.ui.components.TagTone
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.components.core.designLineHeight
import com.expenses.app.ui.format.CurrencyInfo
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.icons.LineIcon
import com.expenses.app.ui.motion.AnimatedOverlay
import com.expenses.app.ui.motion.Reveal
import com.expenses.app.ui.motion.RevealValue
import com.expenses.app.ui.motion.shakeOn
import com.expenses.app.ui.screens.currency.CurrencyChip
import com.expenses.app.ui.shell.TabOverlay
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space
import kotlinx.coroutines.delay

/**
 * Add expense (design 02-everyday/15-add-expense): the amount in large type with the number keyboard, what it was
 * for, who paid, how it was paid and "Split this", as drawn; then the category (guessed from what it was for), the
 * day (system date picker) and Just me or Family. "Add to <month>" stores it; with "Split this" on, "Next: choose
 * split" opens Split it.
 *
 * The category, the day and Just me or Family below "Split this" are drawn since 1.0.0 (design/spec/README.md F 159,
 * F 166). Just me or Family is left out while "Split this" is on (a split counts the person's share in their own month),
 * and "Paid with" while someone else paid (not designed).
 *
 * 1.0.0 part F (spec-F.md b4 to b9; design/spec/README.md F 158 to F 175): the photo row comes first
 * ([PhotoRow]) and opens the photo sheet ([PhotoSheet]); while a photo is in, Keep this photo ([KeepPhotoRow]) sits under
 * it, on unless the person turned it off (OW-6). A field a photo filled says so in words: the Blue Tag "FROM PHOTO"
 * under the amount (and the printed-price line, F 168), the helper "From your photo" under What was it for?, the Tag at
 * the end of the CATEGORY line and the Date row's line "From your photo · tap to change"; screen readers hear "from your
 * photo" with the field instead of the Tags. A bill in another currency leaves the amount empty and names its currency
 * under it (F 173). After a read without an amount the amount is focused with the keyboard up and the form scrolls the
 * least so What was it for? shows above the keyboard (F 167, F 170, F 173). The outcome of a read is told to screen
 * readers once. While Split this is on with a photo in, its row also says the photo is not kept (F 175).
 *
 * 1.0.0 part I (S22; spec-I.md b5; design/spec/README.md I 266 to I 273): the Expense | Income switch comes
 * before everything, on every way in but a group's form. On Income the same page is Add income: who it came from, its
 * category, Came in as and the date; the photo row, Keep this photo, Paid by, Paid with, Split this and Count it in are
 * not there. The switch changes it in place: what is on one side only closes and opens (Reveal), and the amount keeps
 * its focus. An income like it that is counted already is told under the amount (I 270).
 *
 * 1.0.0 part J (S26; spec-J.md R14 to R25; design/spec/README.md J 300 to J 304): in the Add tab ([tab])
 * the same form sits above the bottom navigation: a top bar with the title alone and no Back, the button right above the
 * bar or, while the keyboard covers it, right above the keyboard, and the photo sheets over the bar too ([TabOverlay]).
 * While Count it in is Family on the Expense side, screen readers hear so with the title, as the chips are at the form's
 * end (R25).
 *
 * @param state what to show; see [AddExpenseUiState].
 * @param onEvent called with what the person did; see [AddExpenseEvent].
 * @param modifier outer modifier. The screen fills the space it is given and keeps clear of the system bars.
 * @param focusAmount true opens the screen with the amount field focused and the keyboard up; previews pass false.
 * @param thumbnail 1.0.0 part F: the form's photo decoded small for the photo row, or null.
 * @param tab 1.0.0 part J: the padding `MainScaffold` gives the Add tab's page, or null for the form as a page of its own.
 * @param scrollState where the form is scrolled to, for a caller that keeps it (the Add tab) or sets it (a preview).
 */
@Composable
fun AddExpenseScreen(
    state: AddExpenseUiState,
    onEvent: (AddExpenseEvent) -> Unit,
    modifier: Modifier = Modifier,
    focusAmount: Boolean = true,
    thumbnail: ImageBitmap? = null,
    tab: PaddingValues? = null,
    scrollState: ScrollState = rememberScrollState(),
) {
    val focusManager = LocalFocusManager.current
    val amountFocus = remember { FocusRequester() }
    val whatFor = remember { BringIntoViewRequester() }
    PhotoFocus(
        focusAmount = state.focusAmount,
        amountFocus = amountFocus,
        whatFor = whatFor,
        onFocused = { onEvent(AddExpenseEvent.AmountFocused) },
    )
    // Part J (R17): the Add tab opened with the amount empty: the keyboard comes up on it, and the form stays at its place.
    LaunchedEffect(state.focusOnOpen) {
        if (state.focusOnOpen) {
            amountFocus.requestFocus()
            onEvent(AddExpenseEvent.OpenFocused)
        }
    }
    PhotoNewsAnnouncer(state.news, onTold = { onEvent(AddExpenseEvent.NewsTold) })
    Box(modifier = modifier.fillMaxSize()) {
        PaymentPage(
            title = stringResource(if (state.income) R.string.income_add_title else R.string.payment_manual_title),
            onBack = { onEvent(AddExpenseEvent.Back) },
            // While the photo sheet is open, screen readers see only the sheet (in the Add tab the scaffold sees to it too).
            modifier = if (state.sheet != null) Modifier.clearAndSetSemantics {} else Modifier,
            tab = tab,
            titleSpoken = stringResource(R.string.payment_manual_title_family).takeIf { state.countsInFamily },
            scrollState = scrollState,
            footer = {
                if (state.splits) {
                    AppButton(
                        label = stringResource(R.string.payment_manual_next),
                        onClick = { onEvent(AddExpenseEvent.Next) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !state.saving,
                    )
                } else {
                    AppButton(
                        label = if (state.income) {
                            stringResource(R.string.income_add_button)
                        } else {
                            stringResource(R.string.payment_add_to_month, monthName(state.month))
                        },
                        onClick = { onEvent(AddExpenseEvent.Add) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !state.saving,
                    )
                }
            },
        ) {
            // 1.0.0 part I: the switch before everything, 8 under the top bar (I 266).
            if (state.showsSides) {
                ExpenseOrIncomeSwitch(income = state.income, onIncome = { onEvent(AddExpenseEvent.SideChosen(it)) })
            }
            // 1.0.0 part F: the photo row, then Keep this photo while a photo is in (F 158, F 165).
            Reveal(visible = !state.income) {
                PhotoRow(
                    photo = state.photo,
                    photoIn = state.photoName != null,
                    thumbnail = thumbnail,
                    onClick = {
                        // The sheet comes up over the form: the keyboard goes down first.
                        focusManager.clearFocus()
                        onEvent(AddExpenseEvent.PhotoRowTapped)
                    },
                )
            }
            Reveal(visible = !state.income && state.photoName != null) {
                KeepPhotoRow(
                    keep = state.keepPhoto,
                    splitThis = state.splitThis,
                    onChange = { onEvent(AddExpenseEvent.KeepPhotoChanged(it)) },
                )
            }
            val fromPhoto = stringResource(R.string.photo_spoken_from_photo)
            AmountField(
                text = state.amountText,
                // 1.0.0 part G (spec-G.md b5): the error line also says when a chip cut decimals.
                showError = state.amountError || state.decimalsCut,
                refusedSubmits = state.refusedSubmits,
                onChange = { onEvent(AddExpenseEvent.AmountChanged(it)) },
                focusOnStart = focusAmount,
                error = if (!state.amountError && state.decimalsCut) decimalsText(state.currency) else null,
                currency = state.currency,
                photoTag = stringResource(R.string.photo_tag).takeIf { PhotoField.AMOUNT in state.photoFilled },
                photoLine = amountPhotoLine(state),
                spokenState = fromPhoto.takeIf { PhotoField.AMOUNT in state.photoFilled },
                focusRequester = amountFocus,
                // "AMOUNT IN US DOLLARS" / "AMOUNT IN RUPEES" while there are chips (G 216, G 217).
                label = if (state.showsCurrencies) {
                    stringResource(R.string.payment_manual_amount_in, currencyWords(state.currency))
                } else {
                    null
                },
                // G 219: "Use US dollars" under the bill's line.
                lineAction = billCurrencyAction(state),
                onLineAction = { onEvent(AddExpenseEvent.UseBillCurrency) },
                // Add income's frames draw it grouped as it is typed (I 268, I 270, I 271); an amount a photo filled is
                // drawn grouped until it is changed (F 168).
                grouped = state.income || PhotoField.AMOUNT in state.photoFilled,
            )
            AlreadyIncomeLine(state.alreadyIncome, today = state.today)
            // 1.0.0 part G (S18, G 216, G 217): the payment's currency, with two or more added.
            if (state.showsCurrencies) {
                CurrencyChips(
                    codes = state.currencies,
                    selected = state.currency,
                    onSelect = { onEvent(AddExpenseEvent.CurrencyChosen(it)) },
                )
            }
            // "Input (F)": the Input with its helper "From your photo" 8 under it (Caption, color/text/info).
            Column(
                modifier = Modifier.bringIntoViewRequester(whatFor),
                verticalArrangement = Arrangement.spacedBy(Space.s8),
            ) {
                AppInput(
                    value = state.whatFor,
                    onValueChange = { onEvent(AddExpenseEvent.WhatForChanged(it)) },
                    label = stringResource(if (state.income) R.string.income_from_label else R.string.payment_manual_what_for),
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = stringResource(if (state.income) R.string.income_from_hint else R.string.payment_manual_what_for_placeholder),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done,
                    ),
                )
                Reveal(visible = PhotoField.WHAT_FOR in state.photoFilled) {
                    AppText(
                        text = stringResource(R.string.photo_helper),
                        style = AppTheme.type.caption,
                        color = AppTheme.colors.textInfo,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            // Paid by, Split this and Count it in are rupees only (G 216): the payment is then the person's own. An income
            // has none of them, nor Paid with (I 267).
            Reveal(visible = state.inRupees && !state.income) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.s12)) {
                    SectionLabel(text = stringResource(R.string.payment_manual_paid_by))
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(Space.s8),
                        verticalArrangement = Arrangement.spacedBy(Space.s12),
                    ) {
                        AppChip(
                            label = stringResource(R.string.payment_manual_you),
                            selected = state.paidBy == null,
                            onClick = { onEvent(AddExpenseEvent.PaidByChosen(null)) },
                        )
                        state.payers.forEach { payer ->
                            AppChip(
                                label = payer.name,
                                selected = payer.memberId == state.paidBy,
                                onClick = { onEvent(AddExpenseEvent.PaidByChosen(payer.memberId)) },
                            )
                        }
                    }
                }
            }
            // Sections that come and go with a choice open and close in place (Reveal); one there at first just shows.
            Reveal(visible = !state.someoneElsePaid && !state.income) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.s12)) {
                    SectionLabel(text = stringResource(R.string.payment_manual_paid_with))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(Space.s8),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        manualPaidWith(state.currency).forEach { paidWith ->
                            AppChip(
                                label = stringResource(paidWith.label),
                                selected = paidWith == state.paidWith,
                                onClick = { onEvent(AddExpenseEvent.PaidWithChosen(paidWith)) },
                            )
                        }
                    }
                }
            }
            Reveal(visible = state.inRupees && !state.income) {
                SettingRow(
                    title = stringResource(R.string.payment_manual_split_title),
                    // A split never keeps its photo; the Keep row that says so may be scrolled away (F 175).
                    subtitle = stringResource(
                        if (state.splitThis && state.photoName != null) {
                            R.string.payment_manual_split_subtitle_photo
                        } else {
                            R.string.payment_manual_split_subtitle
                        },
                    ),
                    icon = AppIcon.Users,
                    checked = state.splitThis,
                    onCheckedChange = { onEvent(AddExpenseEvent.SplitThisChanged(it)) },
                    trailing = { AppSwitch(checked = state.splitThis, onCheckedChange = null) },
                )
            }
            // The category, the day and who it counts for, as 1.0.0 draws them (F 159, F 166): CATEGORY carries the
            // "FROM PHOTO" Tag at the end of its line while the photo's category is chosen.
            val categoryFromPhoto = PhotoField.CATEGORY in state.photoFilled
            if (state.income) {
                // The five income categories, never one of the person's own (I 267).
                CategoryPicker(
                    selected = CategoryChoice(state.incomeCategory),
                    onSelect = { onEvent(AddExpenseEvent.CategoryChosen(it.category)) },
                    onMore = null,
                    choices = Category.income,
                )
            } else {
                CategoryPicker(
                    selected = state.choice,
                    onSelect = { onEvent(AddExpenseEvent.CategoryChosen(it.category, it.customId)) },
                    onMore = null,
                    customCategories = state.customCategories,
                    tag = stringResource(R.string.photo_tag).takeIf { categoryFromPhoto },
                    selectedState = stringResource(R.string.photo_spoken_category_selected).takeIf { categoryFromPhoto },
                )
            }
            Reveal(visible = state.income) {
                CameInAsPicker(
                    selected = state.cameInAs,
                    currency = state.currency,
                    onSelect = { onEvent(AddExpenseEvent.CameInAsChosen(it)) },
                )
            }
            SectionLabel(text = stringResource(R.string.payment_manual_date))
            SettingRow(
                title = dayText(state.date, state.today),
                subtitle = dateRowLine(state),
                icon = AppIcon.Calendar,
                onClick = { onEvent(AddExpenseEvent.PickDate) },
            )
            // Its label and chips in one Column, as Paid with's: Reveal draws its children one over the other (F 159).
            Reveal(visible = !state.splitThis && state.inRupees && !state.income) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.s12)) {
                    ScopePicker(selected = state.scope, onSelect = { onEvent(AddExpenseEvent.ScopeChosen(it)) })
                }
            }
        }
        // The photo sheet over the form (F 160, F 161, F 169). Back closes it and changes nothing.
        if (state.sheet != null) BackHandler { onEvent(AddExpenseEvent.SheetClosed) }
        // In the Add tab it covers the bottom navigation too, so a tap on its scrim never reaches a tab (part J, R24).
        TabOverlay(modal = state.sheet != null) {
            AnimatedOverlay(state.sheet) { kind ->
                PhotoSheet(
                    kind = kind,
                    canTakePhoto = state.canTakePhoto,
                    onChoice = { choice ->
                        onEvent(
                            when (choice) {
                                PhotoSheetChoice.TakePhoto -> AddExpenseEvent.TakePhoto
                                PhotoSheetChoice.ChoosePhoto -> AddExpenseEvent.ChoosePhoto
                                PhotoSheetChoice.ClearPhoto -> AddExpenseEvent.ClearPhoto
                            },
                        )
                    },
                    onDismiss = { onEvent(AddExpenseEvent.SheetClosed) },
                    overlay = this,
                )
            }
        }
    }
    if (state.pickingDate) {
        SystemDatePicker(
            initial = state.date,
            latest = state.today,
            onPicked = { onEvent(AddExpenseEvent.DatePicked(it)) },
            onDismiss = { onEvent(AddExpenseEvent.DatePickerClosed) },
        )
    }
}

/**
 * The AMOUNT label and the amount in `Amount/XL`, centred, typed with the number keyboard. When the amount is wrong
 * an alert mark and "That does not look right." show under it, so the error is not shown by colour alone. The message
 * opens down (Reveal), and each refused Add shakes the amount and plays the reject haptic ([shakeOn]). Add a loan and
 * Edit loan use it too (design/spec/screens/03-getting-paid-back 65, 66, 68, 71, 74), with their own words and the 16dp
 * mark 8dp from them ([compactError], C 75).
 *
 * 1.0.0 part F (S14, F 165, F 168, F 173): under the amount, a photo's Blue Tag "FROM PHOTO" 8 under it and the
 * Caption line after it, both centred.
 *
 * @param error what is wrong, or null for "That does not look right.".
 * @param currency 1.0.0: the amount's currency (an ISO 4217 code), whose mark is drawn before it ("₹", "$", "CHF").
 * @param photoTag the Tag's words while the amount came from a photo, or null. Screen readers hear [spokenState] instead.
 * @param photoLine the Caption under the amount after a photo (the printed price, a bill's other currency), or null.
 * @param spokenState what screen readers add after the amount ("from your photo"), or null.
 * @param focusRequester focuses the amount from outside (a read without an amount), or null.
 * @param label 1.0.0 part G (G 216): the label's words ("Amount in US dollars", shown in capitals), or null for
 * "Amount".
 * @param lineAction 1.0.0 part G (G 219): a Ghost Medium button under [photoLine] ("Use US dollars"), or null.
 * @param onLineAction called when [lineAction] is tapped.
 * @param grouped 1.0.0 part I (S22, I 268): true draws the digits grouped while they are typed, "₹85,000"
 * ([GroupedAmountTransformation]); false draws them as typed.
 *
 * An amount set from outside (a photo's, or the form coming back) puts the cursor after it, so a focused amount is
 * typed on at its end; what the person types keeps their cursor where it is.
 *
 * An amount that is refused ([refusedSubmits] grows) is scrolled into view with its error, as [AppInput] does: the button
 * that refused it stays in place under a form scrolled down, and the shake and the error were out of sight (W12 review,
 * questions.md BW12-10). A form that comes back with an old refusal keeps its place.
 */
@Composable
internal fun AmountField(
    text: String,
    showError: Boolean,
    refusedSubmits: Int,
    onChange: (String) -> Unit,
    focusOnStart: Boolean,
    error: String? = null,
    compactError: Boolean = false,
    currency: String = Expense.INR,
    photoTag: String? = null,
    photoLine: String? = null,
    spokenState: String? = null,
    focusRequester: FocusRequester? = null,
    label: String? = null,
    lineAction: String? = null,
    onLineAction: () -> Unit = {},
    grouped: Boolean = false,
) {
    val ownFocus = remember { FocusRequester() }
    val focusRequester = focusRequester ?: ownFocus
    val focusManager = LocalFocusManager.current
    val label = label ?: stringResource(R.string.payment_manual_amount_label)
    val errorText = error ?: stringResource(R.string.payment_error_amount)
    val colors = AppTheme.colors
    val amountStyle = AppTheme.type.amountXL.copy(color = colors.textPrimary, textAlign = TextAlign.Center)
    val mark = CurrencyInfo.of(currency).mark
    val placeholder = mark + stringResource(R.string.payment_manual_amount_placeholder)
    if (focusOnStart) {
        LaunchedEffect(focusRequester) { focusRequester.requestFocus() }
    }
    // What the person typed, with their cursor, and the last amount that matched it.
    var typed by remember { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }
    var matched by remember { mutableStateOf(text) }
    val fromOutside = typed.text != text && text != matched
    val shown = when {
        typed.text == text -> typed
        fromOutside -> TextFieldValue(text, TextRange(text.length))
        else -> typed.copy(text = text) // their change is on its way to the form, or was refused: the cursor stays
    }
    SideEffect {
        if (fromOutside) typed = shown
        if (typed.text == text) matched = text
    }
    val bring = remember { BringIntoViewRequester() }
    val height = remember { FieldHeight() }
    var told by remember { mutableIntStateOf(refusedSubmits) }
    LaunchedEffect(refusedSubmits) {
        val refused = refusedSubmits > told
        told = refusedSubmits
        if (refused) bring.followWhileGrowing(height)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { height.px = it.height }
            .bringIntoViewRequester(bring)
            .padding(vertical = Space.s8),
        verticalArrangement = Arrangement.spacedBy(Space.s4),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SectionLabel(text = label)
        BasicTextField(
            value = shown,
            onValueChange = {
                typed = it
                if (it.text != text) onChange(it.text)
            },
            modifier = Modifier
                .fillMaxWidth()
                .shakeOn(refusedSubmits)
                .focusRequester(focusRequester)
                .semantics {
                    contentDescription = label
                    if (spokenState != null) stateDescription = spokenState
                    if (showError) error(errorText)
                },
            textStyle = amountStyle,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
            visualTransformation = when {
                text.isEmpty() -> VisualTransformation.None
                grouped -> GroupedAmountTransformation(currency)
                else -> PrefixTransformation(mark)
            },
            cursorBrush = SolidColor(colors.brandPrimary),
            decorationBox = { inner ->
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (text.isEmpty()) {
                        AppText(text = placeholder, style = amountStyle, color = colors.textTertiary)
                    }
                    // As tall as the placeholder, so the form does not move down as the first digit is typed.
                    Box(modifier = Modifier.designLineHeight(amountStyle)) { inner() }
                }
            },
        )
        RevealValue(photoTag) { tag ->
            Tag(label = tag, tone = TagTone.Blue, modifier = Modifier.padding(top = Space.s4).clearAndSetSemantics {})
        }
        RevealValue(photoLine) { line ->
            AppText(
                text = line,
                style = AppTheme.type.caption,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        RevealValue(lineAction) { action ->
            AppButton(label = action, onClick = onLineAction, style = ButtonStyle.Ghost, size = ButtonSize.Medium)
        }
        Reveal(visible = showError) {
            Row(
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                horizontalArrangement = Arrangement.spacedBy(if (compactError) Space.s8 else Space.s4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LineIcon(icon = AppIcon.Alert, size = if (compactError) Space.s16 else Space.s20, tint = colors.statusNegative)
                AppText(text = errorText, style = AppTheme.type.caption, color = colors.statusNegative)
            }
        }
    }
}

/**
 * 1.0.0 part G (S18; spec-G.md b5, G 216, G 217): the chip row under the amount, one [CurrencyChip] per added
 * currency, centred. At the largest text sizes it scrolls sideways rather than wrap (edge case 28).
 */
@Composable
private fun CurrencyChips(codes: List<String>, selected: String, onSelect: (String) -> Unit) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .widthIn(min = maxWidth)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(Space.s8, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val locale = LocalConfiguration.current.locales[0]
            codes.forEach { code ->
                CurrencyChip(
                    code = code,
                    // The app's own words for the currency, as the amount's label has them: "Rupees", "US dollars" (W9
                    // review, BW9-9; spec-G.md "Accessibility names" keeps "Indian rupees" for the Tag only).
                    name = currencyWords(code).replaceFirstChar { it.titlecase(locale) },
                    selected = code == selected,
                    onClick = { onSelect(code) },
                )
            }
        }
    }
}

/** Draws [prefix] before the typed text without making it part of the value, so "600" shows as "₹600". */
internal class PrefixTransformation(private val prefix: String) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText = TransformedText(
        text = AnnotatedString(prefix) + text,
        offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int = offset + prefix.length
            override fun transformedToOriginal(offset: Int): Int = (offset - prefix.length).coerceIn(0, text.length)
        },
    )
}

/**
 * After a read without an amount (spec-F.md b7; F 167, F 170, F 173): the amount is focused, the keyboard comes up and,
 * as it does, the form scrolls the least so What was it for? shows above it ([whatFor]). [onFocused] tells the form it
 * was done, so it is done once.
 */
@Composable
private fun PhotoFocus(focusAmount: Boolean, amountFocus: FocusRequester, whatFor: BringIntoViewRequester, onFocused: () -> Unit) {
    var following by remember { mutableStateOf(false) }
    val keyboardController = LocalSoftwareKeyboardController.current
    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current)
    LaunchedEffect(focusAmount) {
        if (!focusAmount) return@LaunchedEffect
        amountFocus.requestFocus()
        keyboardController?.show()
        following = true
        onFocused()
    }
    LaunchedEffect(following, keyboard) {
        if (!following) return@LaunchedEffect
        withFrameNanos { } // the page has its new height first
        whatFor.bringIntoView()
    }
    // Once the keyboard is up, the person scrolls as they like.
    LaunchedEffect(following) {
        if (!following) return@LaunchedEffect
        delay(KEYBOARD_FOLLOW_MILLIS)
        following = false
    }
}

/** How long the form follows the keyboard as it comes up after a read: longer than the keyboard's own motion. */
private const val KEYBOARD_FOLLOW_MILLIS = 1_000L

/** Tells screen readers the outcome of a read once (spec-F.md b7): the fields filled, or that it could not be read. */
@Composable
private fun PhotoNewsAnnouncer(news: PhotoNews?, onTold: () -> Unit) {
    val view = LocalView.current
    val text = news?.let { photoNewsText(it) }
    LaunchedEffect(news?.id) {
        if (text == null) return@LaunchedEffect
        // View.announceForAccessibility is deprecated from Android 16 in favour of live regions; the photo row is one,
        // but it says only the row's words, not which fields were filled.
        @Suppress("DEPRECATION")
        view.announceForAccessibility(text)
        onTold()
    }
}
