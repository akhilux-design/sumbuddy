package com.expenses.app.ui.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.expenses.app.R
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.BottomSheet
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.InfoRow
import com.expenses.app.ui.components.NoticeBanner
import com.expenses.app.ui.components.Tag
import com.expenses.app.ui.components.TagTone
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.motion.OverlayScope
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

// Home's note about the banks' SMS for small payments (build/keep/v1.0.0/spec.md b9; design/spec/v1.0.0 D 70 to D 80).

/** The banks' rule is India's: the date the words change on is read in India, whatever the phone's time zone. */
internal val IndiaZone: ZoneId = ZoneId.of("Asia/Kolkata")

/** The day many banks stop sending an SMS for payments of ₹500 or less (ICICI a week later; spec b9). */
internal val SmsCutStart: LocalDate = LocalDate.of(2027, 1, 1)

/** Which words the note uses at [now]: "from January" before 1 Jan 2027 in India, "since January" from then on (D 75). */
fun noteDateAt(now: Instant): NoteDate =
    if (now.atZone(IndiaZone).toLocalDate() < SmsCutStart) NoteDate.FromJanuary else NoteDate.SinceJanuary

/**
 * The note's banner on Home (D 70, D 71, D 74, D 75, D 77): the 3D message icon, "Fewer SMS for small payments" /
 * "₹500 or less, from January" ("since January" from 1 Jan 2027) and a chevron; one button that opens the note.
 * Screen readers read "Heads up. Fewer SMS for small payments. ₹500 or less, from January.".
 */
@Composable
internal fun SmsCutNoteBanner(note: SmsCutNote, onOpen: () -> Unit) {
    val title = stringResource(R.string.home_note_title)
    val subtitle = stringResource(
        when (note.date) {
            NoteDate.FromJanuary -> R.string.home_note_banner_from_january
            NoteDate.SinceJanuary -> R.string.home_note_banner_since_january
        },
    )
    NoticeBanner(
        title = title,
        subtitle = subtitle,
        icon = AppIcon.Message,
        description = stringResource(
            R.string.home_note_banner_description,
            stringResource(R.string.home_note_tag),
            title,
            subtitle,
        ),
        onClick = onOpen,
    )
}

/**
 * The note as a sheet over Home (D 78; D 79 manual mode, D 72 tile added, D 73 both done, D 75 from 1 Jan, D 80 the
 * largest text): Tag "Heads up" (Yellow), "Fewer SMS for small payments" in Heading/L and the words for the date and the
 * mode, 8 apart; then the rows, 16 apart: the Quick add tile ("Add an expense in two taps", or its tick once added) and,
 * when payment notifications are in this build, "Try payment notifications" (or its tick while on); then a Primary
 * Large "Got it", pinned at the bottom while the rest scrolls (D 80).
 *
 * "Got it" ends the note; Back (handled by the caller), a tap above the sheet and a swipe down only close the sheet.
 * The tick rows read "Done: ..." to screen readers, so the state is said in words.
 *
 * @param note what the note says.
 * @param onEvent gets [HomeEvent.NoteAddTile], [HomeEvent.TryPaymentNotifications], [HomeEvent.NoteGotIt] or
 * [HomeEvent.CloseNote].
 * @param overlay the [com.expenses.app.ui.motion.AnimatedOverlay] scope the sheet is shown in.
 */
@Composable
internal fun SmsCutNoteSheet(note: SmsCutNote, onEvent: (HomeEvent) -> Unit, overlay: OverlayScope) {
    val title = stringResource(R.string.home_note_title)
    val action = stringResource(R.string.quickadd_action_label)
    BottomSheet(
        title = title,
        onDismiss = { onEvent(HomeEvent.CloseNote) },
        overlay = overlay,
        bottomPadding = Space.s40,
        header = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s8)) {
                Tag(label = stringResource(R.string.home_note_tag), tone = TagTone.Yellow)
                AppText(
                    text = title,
                    style = AppTheme.type.headingL,
                    modifier = Modifier.fillMaxWidth().semantics { heading() },
                    color = AppTheme.colors.textPrimary,
                )
                AppText(
                    text = noteBody(note),
                    style = AppTheme.type.bodyM,
                    modifier = Modifier.fillMaxWidth(),
                    color = AppTheme.colors.textSecondary,
                )
            }
        },
        footer = {
            AppButton(
                label = stringResource(R.string.home_note_got_it),
                onClick = overlay.guard { onEvent(HomeEvent.NoteGotIt) },
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.Primary,
                size = ButtonSize.Large,
            )
        },
    ) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s16)) {
            if (note.tileAdded) {
                DoneRow(
                    title = stringResource(R.string.home_note_tile_added_title),
                    subtitle = stringResource(R.string.home_note_tile_added_body, action),
                )
            } else {
                InfoRow(
                    title = stringResource(R.string.home_note_tile_title),
                    subtitle = stringResource(R.string.home_note_tile_body, action),
                    icon = AppIcon.Plus,
                    onClick = overlay.guard { onEvent(HomeEvent.NoteAddTile) },
                    opens = true,
                )
            }
            when (val notifications = note.notifications) {
                null -> Unit
                PaymentNotificationsNote.Off -> InfoRow(
                    title = stringResource(R.string.home_note_notifications_title),
                    subtitle = stringResource(R.string.home_note_notifications_body),
                    icon = AppIcon.Bell,
                    onClick = overlay.guard { onEvent(HomeEvent.TryPaymentNotifications) },
                    opens = true,
                )
                is PaymentNotificationsNote.On -> DoneRow(
                    title = stringResource(R.string.home_note_notifications_on_title),
                    subtitle = pluralStringResource(
                        R.plurals.home_note_notifications_on_body,
                        notifications.apps,
                        notifications.apps,
                    ),
                    onClick = overlay.guard { onEvent(HomeEvent.TryPaymentNotifications) },
                )
            }
        }
    }
}

/** The note's words for its date and the tracking mode (D 78, D 79, D 75). */
@Composable
private fun noteBody(note: SmsCutNote): String = when {
    note.manual && note.date == NoteDate.FromJanuary -> stringResource(R.string.home_note_body_manual_from_january)
    note.manual -> stringResource(R.string.home_note_body_manual_since_january)
    note.date == NoteDate.FromJanuary ->
        stringResource(R.string.home_note_body_sms_from_january, stringResource(R.string.app_name))
    else -> stringResource(R.string.home_note_body_sms_since_january, stringResource(R.string.app_name))
}

/**
 * A row of the note whose offer is done (D 72, D 73): the 3D tick, what is done and a line under it. With [onClick] it
 * still opens its screen and ends in a chevron (D 73's payment notifications); without, it only informs (D 72's tile).
 * Screen readers read "Done: <title>. <subtitle>", so the state does not hang on the icon.
 */
@Composable
private fun DoneRow(title: String, subtitle: String, onClick: (() -> Unit)? = null) {
    val description = stringResource(R.string.home_note_done_description, title, subtitle)
    InfoRow(
        title = title,
        subtitle = subtitle,
        icon = AppIcon.CheckCircle,
        onClick = onClick,
        opens = onClick != null,
        modifier = Modifier.clearAndSetSemantics {
            contentDescription = description
            if (onClick != null) {
                role = Role.Button
                onClick {
                    onClick()
                    true
                }
            }
        },
    )
}
