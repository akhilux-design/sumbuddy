package com.expenses.app.ui.screens.update

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.expenses.app.R
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.AppSwitch
import com.expenses.app.ui.components.Banner
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.InfoRow
import com.expenses.app.ui.components.PageFrame
import com.expenses.app.ui.components.ProgressBar
import com.expenses.app.ui.components.SectionLabel
import com.expenses.app.ui.components.SettingRow
import com.expenses.app.ui.components.StickerTile
import com.expenses.app.ui.components.StickerTone
import com.expenses.app.ui.components.SurfaceCard
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Radius
import com.expenses.app.ui.theme.Space
import com.expenses.app.update.UpdateProblem
import com.expenses.app.update.megabytes
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Space between the lines of the notes card (design: 10, not a spacing token). */
private val NoteGap = 10.dp

/** The note's dot: 6 round, in a 6 x 20 frame so it sits in the middle of the first line. */
private val NoteDot = 6.dp
private val NoteDotTop = 7.dp

/**
 * App update (v0.3.3 group 09, 60 to 68): a card with the version (up to date, not checking, available, downloading
 * with its bar, or downloaded and checked), WHAT'S NEW with the release's notes, the "Check for updates" switch row and
 * two lines of fine print about what the check sends; a problem shows in a yellow banner above the card. The buttons
 * follow the state ([UpdateFooter]). [UpdateUiState.allowStep] shows the one-time Android step instead (63): a sticker,
 * "Allow SumBuddy to install updates", three rows and "Open settings".
 *
 * @param state what to show.
 * @param onEvent what the person tapped.
 */
@Composable
fun UpdateScreen(state: UpdateUiState, onEvent: (UpdateEvent) -> Unit) {
    if (state.allowStep) {
        AllowStep(onEvent)
        return
    }
    val appName = stringResource(R.string.app_name)
    PageFrame(
        title = stringResource(R.string.update_title),
        onBack = { onEvent(UpdateEvent.Back) },
        footer = { Footer(state.footer, onEvent) },
    ) {
        state.problem?.let { ProblemBanner(it) }
        UpdateCardView(state, appName)
        if (state.notes.isNotEmpty()) {
            SectionLabel(text = stringResource(R.string.update_whats_new))
            Notes(state.notes)
        }
        val checkTitle = stringResource(R.string.update_check_title)
        SettingRow(
            title = checkTitle,
            subtitle = checkedText(state.checked),
            icon = AppIcon.Search,
            checked = state.checksOn,
            onCheckedChange = { onEvent(UpdateEvent.SetChecks(it)) },
            trailing = { AppSwitch(checked = state.checksOn, onCheckedChange = null) },
        )
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s8)) {
            FinePrint(stringResource(R.string.update_fine_print_sent))
            FinePrint(
                if (state.otherStoreOff) {
                    stringResource(R.string.update_fine_print_other_store, appName)
                } else {
                    stringResource(R.string.update_fine_print_stores)
                },
            )
        }
    }
}

/** The card at the top: an Info Row with the version, plus the bar while downloading and a hint when it helps. */
@Composable
private fun UpdateCardView(state: UpdateUiState, appName: String) {
    SurfaceCard {
        when (val card = state.card) {
            UpdateCard.UpToDate -> InfoRow(
                title = stringResource(R.string.update_app_version, appName, state.installedName),
                subtitle = stringResource(R.string.update_up_to_date),
                icon = AppIcon.CheckCircle,
            )
            UpdateCard.NotChecking -> InfoRow(
                title = stringResource(R.string.update_app_version, appName, state.installedName),
                subtitle = stringResource(R.string.update_not_checking),
                icon = AppIcon.Download,
            )
            UpdateCard.NotCheckedYet -> InfoRow(
                title = stringResource(R.string.update_app_version, appName, state.installedName),
                subtitle = stringResource(R.string.update_not_checked_yet),
                icon = AppIcon.Download,
            )
            is UpdateCard.Available -> InfoRow(
                title = stringResource(R.string.update_app_version, appName, card.versionName),
                subtitle = if (card.sizeBytes > 0) {
                    stringResource(
                        R.string.update_size_and_installed,
                        stringResource(R.string.update_megabytes, megabytes(card.sizeBytes)),
                        state.installedName,
                    )
                } else {
                    stringResource(R.string.update_installed_only, state.installedName)
                },
                icon = AppIcon.Download,
            )
            is UpdateCard.Downloading -> {
                InfoRow(
                    title = stringResource(R.string.update_app_version, appName, card.versionName),
                    subtitle = stringResource(R.string.update_downloading),
                    icon = AppIcon.Download,
                )
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s8)) {
                    ProgressBar(done = card.done, total = card.total)
                    AppText(
                        text = progressText(card.done, card.total),
                        style = AppTheme.type.caption,
                        color = AppTheme.colors.textSecondary,
                    )
                }
                Hint(stringResource(R.string.update_downloading_hint))
            }
            is UpdateCard.Ready -> {
                InfoRow(
                    title = stringResource(R.string.update_app_version, appName, card.versionName),
                    subtitle = stringResource(R.string.update_ready),
                    icon = AppIcon.CheckCircle,
                )
                Hint(stringResource(R.string.update_ready_hint, appName, card.versionName))
            }
        }
    }
}

/** "2.6 of 4.2 MB · 62%": the bar in words, so progress never shows by colour alone. */
@Composable
private fun progressText(done: Long, total: Long): String {
    val whole = maxOf(total, done)
    val percent = if (whole <= 0) 0 else ((done * PERCENT) / whole).toInt()
    return stringResource(R.string.update_progress, megabytes(done), megabytes(whole), percent)
}

/** The notes card (radius 16, 16 padding, 10 between lines): one line per note, each after a 6dp brand dot. */
@Composable
private fun Notes(notes: List<String>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppTheme.colors.bgSurface, RoundedCornerShape(Radius.lg))
            .padding(Space.s16)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(NoteGap),
    ) {
        notes.forEach { note ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(NoteGap)) {
                Box(
                    Modifier
                        .padding(top = NoteDotTop)
                        .size(NoteDot)
                        .background(AppTheme.colors.brandPrimary, CircleShape),
                )
                AppText(text = note, style = AppTheme.type.bodyM, modifier = Modifier.weight(1f))
            }
        }
    }
}

/** A short explanation inside the card, in Body/M secondary. */
@Composable
private fun Hint(text: String) {
    AppText(text = text, style = AppTheme.type.bodyM, color = AppTheme.colors.textSecondary, modifier = Modifier.fillMaxWidth())
}

/** A line of fine print under the switch, in Caption secondary. */
@Composable
private fun FinePrint(text: String) {
    AppText(text = text, style = AppTheme.type.caption, color = AppTheme.colors.textSecondary, modifier = Modifier.fillMaxWidth())
}

/** The yellow banner above the card (64 to 66): what went wrong and that nothing was changed. */
@Composable
private fun ProblemBanner(problem: UpdateProblem) {
    val (title, body, icon) = when (problem) {
        UpdateProblem.OFFLINE -> Triple(R.string.update_problem_offline_title, R.string.update_problem_offline_body, AppIcon.WifiOff)
        UpdateProblem.DOWNLOAD_FAILED ->
            Triple(R.string.update_problem_download_title, R.string.update_problem_download_body, AppIcon.Alert)
        UpdateProblem.MISMATCH -> Triple(R.string.update_problem_mismatch_title, R.string.update_problem_mismatch_body, AppIcon.Alert)
        UpdateProblem.INSTALL_FAILED ->
            Triple(R.string.update_problem_install_title, R.string.update_problem_install_body, AppIcon.Alert)
        UpdateProblem.CHECK_FAILED -> Triple(R.string.update_problem_check_title, R.string.update_problem_check_body, AppIcon.Alert)
    }
    Banner(title = stringResource(title), subtitle = stringResource(body), icon = icon)
}

/** "Checked today, 9:12 am", "Checked yesterday, …", "Checked 25 Nov, …", "On" (no answer yet) or "Off". */
@Composable
private fun checkedText(line: CheckedLine): String = when (line) {
    CheckedLine.Off -> stringResource(R.string.update_check_off)
    CheckedLine.On -> stringResource(R.string.update_check_on)
    is CheckedLine.At -> {
        val locale = LocalConfiguration.current.locales[0]
        val time = remember(locale) { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale) }
        val day = remember(locale) { DateTimeFormatter.ofPattern("d MMM", locale) }
        val clock = line.at.toLocalTime().format(time)
        when (line.at.toLocalDate()) {
            line.today -> stringResource(R.string.update_checked_today, clock)
            line.today.minusDays(1) -> stringResource(R.string.update_checked_yesterday, clock)
            else -> stringResource(R.string.update_checked_on, line.at.toLocalDate().format(day), clock)
        }
    }
}

/** The buttons for [footer]: a full-width Primary with a Ghost "Not now" under it, or one Secondary. */
@Composable
private fun ColumnScope.Footer(footer: UpdateFooter, onEvent: (UpdateEvent) -> Unit) {
    val primary = when (footer) {
        UpdateFooter.DOWNLOAD -> R.string.update_download_and_install
        UpdateFooter.TRY_AGAIN -> R.string.update_try_again
        UpdateFooter.INSTALL -> R.string.update_install
        else -> null
    }
    if (primary != null) {
        AppButton(
            label = stringResource(primary),
            onClick = { onEvent(UpdateEvent.Footer(footer)) },
            modifier = Modifier.fillMaxWidth(),
        )
        AppButton(
            label = stringResource(R.string.update_not_now),
            onClick = { onEvent(UpdateEvent.Back) },
            modifier = Modifier.fillMaxWidth(),
            style = ButtonStyle.Ghost,
            size = ButtonSize.Medium,
        )
        return
    }
    val label = when (footer) {
        UpdateFooter.CANCEL -> R.string.update_cancel
        UpdateFooter.CHECKING -> R.string.update_checking
        else -> R.string.update_check_now
    }
    AppButton(
        label = stringResource(label),
        onClick = { onEvent(UpdateEvent.Footer(footer)) },
        modifier = Modifier.fillMaxWidth(),
        style = ButtonStyle.Secondary,
        enabled = footer != UpdateFooter.CHECKING,
    )
}

/**
 * The one-time Android step (63), in the look of Allow notifications: the download sticker, "Allow SumBuddy to install
 * updates", why Android asks, three rows (Open settings, Allow from this source, Checked first), then "Open settings"
 * and "Not now". The top bar stays, so Back works.
 */
@Composable
private fun AllowStep(onEvent: (UpdateEvent) -> Unit) {
    val appName = stringResource(R.string.app_name)
    PageFrame(
        title = stringResource(R.string.update_title),
        onBack = { onEvent(UpdateEvent.CloseAllowStep) },
        footer = {
            AppButton(
                label = stringResource(R.string.update_open_settings),
                onClick = { onEvent(UpdateEvent.OpenSettings) },
                modifier = Modifier.fillMaxWidth(),
            )
            AppButton(
                label = stringResource(R.string.update_not_now),
                onClick = { onEvent(UpdateEvent.CloseAllowStep) },
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.Ghost,
                size = ButtonSize.Medium,
            )
        },
    ) {
        StickerTile(icon = AppIcon.Download, tone = StickerTone.Brand)
        AppText(
            text = stringResource(R.string.update_allow_title, appName),
            style = AppTheme.type.displayL,
            modifier = Modifier.fillMaxWidth().semantics { heading() },
        )
        AppText(
            text = stringResource(R.string.update_allow_body, appName),
            style = AppTheme.type.bodyM,
            color = AppTheme.colors.textSecondary,
            modifier = Modifier.fillMaxWidth(),
        )
        InfoRow(
            title = stringResource(R.string.update_allow_settings_title),
            subtitle = stringResource(R.string.update_allow_settings_body, appName),
            icon = AppIcon.Pointer,
        )
        InfoRow(
            title = stringResource(R.string.update_allow_source_title),
            subtitle = stringResource(R.string.update_allow_source_body),
            icon = AppIcon.CheckCircle,
        )
        InfoRow(
            title = stringResource(R.string.update_allow_checked_title),
            subtitle = stringResource(R.string.update_allow_checked_body),
            icon = AppIcon.Lock,
        )
    }
}

private const val PERCENT = 100
