package com.expenses.app.ui.screens.lend

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.expenses.app.R
import com.expenses.app.lend.LoanDirection
import com.expenses.app.ui.components.AppInput
import com.expenses.app.ui.components.OptionCard
import com.expenses.app.ui.components.PersonChoice
import com.expenses.app.ui.components.SectionLabel
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.icons.LineIcon
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space

/**
 * "Who did you lend it to?" (design/spec/screens/02-everyday 254, 256 to 258): the heading, the Name field, and under
 * it either the line "Type the name of the person you lent it to." (nobody known yet, A 08) or the PEOPLE label with
 * one Person Choice per person, "Add “Sneha”" first for a typed name nobody has (A 07). With [showError], "Choose who
 * you lent it to." follows the list in `color/status/negative` with the alert icon (A 09). Placed in a column 12dp
 * apart, as the design lays out the form; used by Lent to a friend, and again by Add a loan and Edit loan (C 73 to C
 * 77).
 *
 * @param state the field and the people.
 * @param showError true to show that nobody is chosen.
 * @param onQueryChange called with the Name field's new text.
 * @param onPick called with the key of the person tapped.
 * @param onPickNew called when "Add “Sneha”" is tapped.
 * @param nameInput false leaves the Name field out: Edit loan of a loan from a payment lists the people only (C 76).
 * @param compactError true draws the error as Add a loan does (C 75): the 16dp icon and Caption.
 * @param direction 1.0.0 (spec-E.md b5): the Borrowed side asks "Who did you borrow it from?" (E 102 to E 106), and its
 * line, new person's row and error say so.
 * @param nameNote 1.0.0: a Caption under the Name field ("The bank showed only a UPI ID. Type who it was from.", E 104),
 * or null.
 * @param peopleNote 1.0.0: a Caption under the PEOPLE label ("2 people match. Choose who it was from.", E 105), or null.
 */
@Composable
internal fun PersonPicker(
    state: PersonPickerState,
    showError: Boolean,
    onQueryChange: (String) -> Unit,
    onPick: (String) -> Unit,
    onPickNew: () -> Unit,
    nameInput: Boolean = true,
    compactError: Boolean = false,
    direction: LoanDirection = LoanDirection.LENT,
    nameNote: String? = null,
    peopleNote: String? = null,
) {
    val colors = AppTheme.colors
    val borrowed = direction == LoanDirection.BORROWED
    AppText(
        text = stringResource(if (borrowed) R.string.lend_borrow_heading else R.string.lend_pick_heading),
        style = AppTheme.type.headingM,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { heading() },
    )
    if (nameInput) {
        AppInput(
            value = state.query,
            onValueChange = onQueryChange,
            label = stringResource(R.string.lend_pick_name),
            modifier = Modifier.fillMaxWidth(),
            placeholder = stringResource(R.string.lend_pick_name_hint),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        )
    }
    nameNote?.let { PickerNote(it) }
    if (state.nobodyYet) {
        AppText(
            text = stringResource(if (borrowed) R.string.lend_borrow_nobody_yet else R.string.lend_pick_nobody_yet),
            style = AppTheme.type.bodyM,
            color = colors.textSecondary,
            modifier = Modifier.fillMaxWidth(),
        )
    } else if (state.rows.isNotEmpty() || state.newName != null) {
        SectionLabel(text = stringResource(R.string.lend_pick_people))
        peopleNote?.let { PickerNote(it) }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(Space.s8),
        ) {
            state.newName?.let { name ->
                OptionCard(
                    title = stringResource(R.string.lend_pick_add_new, name),
                    subtitle = stringResource(
                        if (state.newFromMoneyIn) R.string.lend_borrow_name_on_money_in else R.string.lend_pick_new_person,
                    ),
                    icon = AppIcon.UserPlus,
                    selected = state.newChosen,
                    onClick = onPickNew,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            state.rows.forEach { row ->
                PersonChoice(
                    name = row.name,
                    subtitle = row.line.text(),
                    initial = row.initial,
                    avatarColor = row.avatarColor,
                    selected = row.chosen,
                    onClick = { onPick(row.key) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
    if (showError) {
        LendErrorLine(
            stringResource(if (borrowed) R.string.lend_borrow_choose_someone else R.string.lend_pick_choose_someone),
            compact = compactError,
        )
    }
}

/** A Caption in `color/text/secondary` across the picker's width: what to do next (E 104, E 105). */
@Composable
private fun PickerNote(text: String) {
    AppText(
        text = text,
        style = AppTheme.type.caption,
        color = AppTheme.colors.textSecondary,
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * An error of the lending screens: the 20dp alert icon and [text] (Body/M) in `color/status/negative`, 8dp apart ("Choose
 * who you lent it to.", A 09; "Choose a loan.", B 38, [centred]); [compact], the 16dp icon and Caption, as the forms of
 * part D draw it (C 69, C 75). Read out when it appears. The words carry the state.
 */
@Composable
internal fun LendErrorLine(text: String, centred: Boolean = false, compact: Boolean = false) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(Space.s8, if (centred) Alignment.CenterHorizontally else Alignment.Start),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineIcon(icon = AppIcon.Alert, size = if (compact) Space.s16 else Space.s20, tint = colors.statusNegative)
        AppText(
            text = text,
            style = if (compact) AppTheme.type.caption else AppTheme.type.bodyM,
            modifier = Modifier.weight(1f, fill = false),
            color = colors.statusNegative,
        )
    }
}

/** The line under a person's name. */
@Composable
private fun PickerLine.text(): String = when (this) {
    PickerLine.MatchesPayment -> stringResource(R.string.lend_pick_matches)
    is PickerLine.StillOut -> stringResource(R.string.lend_pick_still_out, formatMoney(outMinor, currency))
    PickerLine.PaidBack -> stringResource(R.string.lend_pick_paid_back)
    PickerLine.FromGroups -> stringResource(R.string.lend_pick_from_groups)
    PickerLine.MatchesMoneyIn -> stringResource(R.string.lend_borrow_matches)
    is PickerLine.StillToGiveBack -> stringResource(R.string.lend_borrow_still_out, formatMoney(outMinor, currency))
    PickerLine.GaveBack -> stringResource(R.string.lend_borrow_gave_back)
    PickerLine.LentBefore -> stringResource(R.string.lend_borrow_lent_before)
    PickerLine.BorrowedBefore -> stringResource(R.string.lend_pick_borrowed_before)
}
