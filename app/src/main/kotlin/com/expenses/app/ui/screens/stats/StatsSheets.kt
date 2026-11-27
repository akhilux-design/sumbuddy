package com.expenses.app.ui.screens.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.expenses.app.R
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.AppInputButton
import com.expenses.app.ui.components.AppInputState
import com.expenses.app.ui.components.Avatar
import com.expenses.app.ui.components.AvatarColor
import com.expenses.app.ui.components.BottomSheet
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.icons.ArtIcon
import com.expenses.app.ui.icons.LineIcon
import com.expenses.app.ui.motion.OverlayScope
import com.expenses.app.ui.screens.payment.SystemDatePicker
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.LocalAppHaptics
import com.expenses.app.ui.theme.Radius
import com.expenses.app.ui.theme.Space

/** A choice of "Show statistics for": 64 high (v0.3.3 69). */
private val ChoiceHeight = 64.dp

/** The 3D icon or avatar at the start of a choice. */
private val ChoiceLeadingSize = 40.dp

/** The tick at the end of the chosen line. */
private val ChoiceTickSize = 24.dp

/**
 * "Show statistics for" (v0.3.3 69): Me and Family with their 3D icons, then each group and friend with the initial of
 * its name, 4 apart; a tick on the chosen one (it is also read as selected, so the choice is not shown by the tick
 * alone). A tap chooses and closes the sheet; the dates and the view stay.
 */
@Composable
internal fun ScopeSheet(state: StatsUiState, onEvent: (StatsEvent) -> Unit, overlay: OverlayScope) {
    val haptics = LocalAppHaptics.current
    BottomSheet(
        title = stringResource(R.string.stats_scope_sheet_title),
        onDismiss = { onEvent(StatsEvent.CloseSheet) },
        overlay = overlay,
    ) {
        Column(modifier = Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(Space.s4)) {
            state.choices.forEach { choice ->
                val chosen = choice.scope == state.scope
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(ChoiceHeight)
                        .clip(RoundedCornerShape(Radius.lg))
                        .then(if (chosen) Modifier.background(AppTheme.colors.bgSurfaceRaised) else Modifier)
                        .selectable(
                            selected = chosen,
                            role = Role.RadioButton,
                            onClick = overlay.guard {
                                if (!chosen) haptics.selection()
                                onEvent(if (chosen) StatsEvent.CloseSheet else StatsEvent.ScopeChosen(choice.scope))
                            },
                        )
                        .padding(horizontal = Space.s12, vertical = Space.s8),
                    horizontalArrangement = Arrangement.spacedBy(Space.s16),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val name = when (choice.scope) {
                        StatsScope.Me -> stringResource(R.string.stats_scope_me)
                        StatsScope.Family -> stringResource(R.string.stats_scope_family)
                        is StatsScope.Group -> choice.name.orEmpty()
                    }
                    when (choice.scope) {
                        StatsScope.Me -> ArtIcon(icon = AppIcon.User, size = ChoiceLeadingSize)
                        StatsScope.Family -> ArtIcon(icon = AppIcon.Users, size = ChoiceLeadingSize)
                        is StatsScope.Group -> Avatar(
                            initial = initialOf(name),
                            color = choice.avatar ?: AvatarColor.Green,
                            size = ChoiceLeadingSize,
                        )
                    }
                    AppText(
                        text = name,
                        style = AppTheme.type.bodyL,
                        color = AppTheme.colors.textPrimary,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                    )
                    if (chosen) LineIcon(icon = AppIcon.Check, size = ChoiceTickSize, tint = AppTheme.colors.textPrimary)
                }
            }
        }
    }
}

/** Which field of Choose dates has the phone's date picker open. */
private enum class DateField { From, To }

/**
 * "Choose dates" (v0.3.3 48, 49): From and To, each a field with the calendar icon that opens the phone's date picker
 * (days after today and before the scope's first expense are not offered), "15 days in all", then Show and Cancel.
 * Show with To before From marks To with "The last day is before the first day." in place of the count.
 */
@Composable
internal fun DatesSheet(dates: StatsSheet.Dates, state: StatsUiState, onEvent: (StatsEvent) -> Unit, overlay: OverlayScope) {
    val formats = rememberStatsDates()
    var picking by remember { mutableStateOf<DateField?>(null) }
    BottomSheet(
        title = stringResource(R.string.stats_dates_title),
        onDismiss = { onEvent(StatsEvent.CloseSheet) },
        overlay = overlay,
        subtitle = stringResource(R.string.stats_dates_hint),
    ) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s12)) {
            AppInputButton(
                value = dates.from.format(formats.full),
                label = stringResource(R.string.stats_dates_from),
                icon = AppIcon.Calendar,
                onClick = overlay.guard { picking = DateField.From },
                modifier = Modifier.fillMaxWidth(),
            )
            AppInputButton(
                value = dates.to.format(formats.full),
                label = stringResource(R.string.stats_dates_to),
                icon = AppIcon.Calendar,
                onClick = overlay.guard { picking = DateField.To },
                modifier = Modifier.fillMaxWidth(),
                helper = stringResource(R.string.stats_dates_wrong_order),
                state = if (dates.wrongOrder) AppInputState.Error else AppInputState.Default,
            )
            if (!dates.wrongOrder && dates.to >= dates.from) {
                val days = StatsMath.daysIn(dates.from, dates.to).toInt()
                AppText(
                    text = pluralStringResource(R.plurals.stats_dates_days, days, days),
                    style = AppTheme.type.bodyM,
                    color = AppTheme.colors.textSecondary,
                )
            }
        }
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s12)) {
            AppButton(
                label = stringResource(R.string.stats_dates_show),
                onClick = overlay.guard { onEvent(StatsEvent.ShowDates) },
                modifier = Modifier.fillMaxWidth(),
            )
            AppButton(
                label = stringResource(R.string.stats_dates_cancel),
                onClick = overlay.guard { onEvent(StatsEvent.CloseSheet) },
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.Ghost,
                size = ButtonSize.Medium,
            )
        }
    }
    when (picking) {
        DateField.From -> SystemDatePicker(
            initial = dates.from,
            latest = state.today,
            earliest = state.earliest,
            onPicked = { onEvent(StatsEvent.FromPicked(it)) },
            onDismiss = { picking = null },
        )
        DateField.To -> SystemDatePicker(
            initial = dates.to,
            latest = state.today,
            earliest = state.earliest,
            onPicked = { onEvent(StatsEvent.ToPicked(it)) },
            onDismiss = { picking = null },
        )
        null -> Unit
    }
}
