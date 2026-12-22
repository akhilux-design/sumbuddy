package com.expenses.app.ui.screens.payment

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.expenses.app.R
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.BottomSheet
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.components.core.IconBubble
import com.expenses.app.ui.components.flatRowSurface
import com.expenses.app.ui.components.rowClick
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.icons.TintedIcon
import com.expenses.app.ui.motion.OverlayScope
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space

/** Which photo sheet Add expense shows (1.0.0 part F, build/keep/v1.0.0/spec-F.md (c) `sheet`). */
enum class PhotoSheetKind {
    /** "Fill in from a photo" (F 160, F 161): no photo yet, or one that could not be read. */
    Choose,

    /** "Change the photo" (F 169): after a photo, with "Clear what the photo filled". */
    AfterPhoto,
}

/** One choice of a photo sheet, top to bottom. */
enum class PhotoSheetChoice {
    /** "Take a photo" or "Take another photo": the phone's camera app. Only on a phone with a camera. */
    TakePhoto,

    /** "Choose from your photos" or "Choose another photo": Android's photo picker. */
    ChoosePhoto,

    /** "Clear what the photo filled": only after a photo. */
    ClearPhoto,
}

/**
 * The choices a photo sheet of [kind] offers, top to bottom (spec-F.md b4, (d) "The photo sheet"): taking a photo only
 * when the phone has a camera ([canTakePhoto], `PackageManager.FEATURE_CAMERA_ANY`; F 161 has only the picker), choosing
 * one always, and clearing what the photo filled only after a photo (F 169).
 */
fun photoSheetChoices(kind: PhotoSheetKind, canTakePhoto: Boolean): List<PhotoSheetChoice> = buildList {
    if (canTakePhoto) add(PhotoSheetChoice.TakePhoto)
    add(PhotoSheetChoice.ChoosePhoto)
    if (kind == PhotoSheetKind.AfterPhoto) add(PhotoSheetChoice.ClearPhoto)
}

/**
 * The photo sheet over Add expense (1.0.0 part F, build/keep/v1.0.0/spec-F.md b4, (d); design/spec/v1.0.0 F 160, F 161,
 * F 169): the bottom sheet of 04-you/18 (B 35's), its title, a card for each choice of [photoSheetChoices] (on
 * `color/bg/on-raised`, radius 16, padding 12: the 3D icon in its bubble, the title, the line under it and a chevron;
 * the whole card is one button, 68 high or more), then the privacy words (Body/M) with the ML Kit line under them
 * (Caption, `color/text/secondary`), then Ghost "Cancel".
 * - [PhotoSheetKind.Choose] (F 160): "Fill in from a photo"; "Take a photo" / "Opens your camera app", "Choose from your
 *   photos" / "SumBuddy sees only the one you pick". Without a camera (F 161) only the second.
 * - [PhotoSheetKind.AfterPhoto] (F 169): "Change the photo"; "Take another photo", "Choose another photo", and "Clear
 *   what the photo filled" / "What you typed stays". Without a camera, not drawn: the last two.
 *
 * A choice calls [onChoice] and the caller closes the sheet (b4: "The sheet closes"). Cancel, a tap on the scrim and a
 * drag down call [onDismiss], which changes nothing; the caller handles Back with a `BackHandler` that calls it too.
 * Opening the sheet plays no haptic, nor do its choices or Cancel (they open Android's screens or close the sheet).
 * The app's name comes from `app_name`.
 *
 * Built ahead of the form (W5 lane 2): Add expense shows it from its photo row in S14 (spec-F.md F3).
 *
 * @param kind which sheet.
 * @param canTakePhoto true when the phone has a camera.
 * @param onChoice called with the choice tapped.
 * @param onDismiss called by Cancel, a tap on the scrim or a drag down.
 * @param overlay the [com.expenses.app.ui.motion.AnimatedOverlay] scope the sheet is shown in, or null for a sheet that
 * only arrives (previews).
 */
@Composable
fun PhotoSheet(
    kind: PhotoSheetKind,
    canTakePhoto: Boolean,
    onChoice: (PhotoSheetChoice) -> Unit,
    onDismiss: () -> Unit,
    overlay: OverlayScope?,
) {
    val appName = stringResource(R.string.app_name)
    val close = overlay?.guard(onDismiss) ?: onDismiss
    val after = kind == PhotoSheetKind.AfterPhoto
    BottomSheet(
        title = stringResource(if (after) R.string.photo_sheet_change_title else R.string.photo_sheet_title),
        onDismiss = close,
        overlay = overlay,
    ) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s12)) {
            photoSheetChoices(kind, canTakePhoto).forEach { choice ->
                val face = faceOf(choice, after, appName)
                val pick = { onChoice(choice) }
                SheetChoiceCard(face = face, onClick = overlay?.guard(pick) ?: pick)
            }
        }
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s4)) {
            AppText(
                text = stringResource(R.string.photo_sheet_privacy),
                style = AppTheme.type.bodyM,
                color = AppTheme.colors.textPrimary,
                modifier = Modifier.fillMaxWidth(),
            )
            AppText(
                text = stringResource(R.string.photo_sheet_ml_kit),
                style = AppTheme.type.caption,
                color = AppTheme.colors.textSecondary,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        AppButton(
            label = stringResource(R.string.photo_sheet_cancel),
            onClick = close,
            modifier = Modifier.fillMaxWidth(),
            style = ButtonStyle.Ghost,
            size = ButtonSize.Medium,
        )
    }
}

/** What one choice's card shows. */
@Immutable
private class ChoiceFace(val icon: AppIcon, val title: String, val subtitle: String)

/** The icon and words of [choice]: "Take a photo" or, [after] a photo, "Take another photo", and so on. */
@Composable
private fun faceOf(choice: PhotoSheetChoice, after: Boolean, appName: String): ChoiceFace = when (choice) {
    PhotoSheetChoice.TakePhoto -> ChoiceFace(
        icon = AppIcon.Camera,
        title = stringResource(if (after) R.string.photo_sheet_take_another else R.string.photo_sheet_take),
        subtitle = stringResource(R.string.photo_sheet_take_body),
    )
    PhotoSheetChoice.ChoosePhoto -> ChoiceFace(
        icon = AppIcon.Folder,
        title = stringResource(if (after) R.string.photo_sheet_choose_another else R.string.photo_sheet_choose),
        subtitle = stringResource(R.string.photo_sheet_choose_body, appName),
    )
    PhotoSheetChoice.ClearPhoto -> ChoiceFace(
        icon = AppIcon.Trash,
        title = stringResource(R.string.photo_sheet_clear),
        subtitle = stringResource(R.string.photo_sheet_clear_body),
    )
}

/** The chevron at the end of a choice (24, line, `color/text/secondary`), as the Info Row that opens something. */
private val ChevronSize = 24.dp

/**
 * One choice of the sheet as drawn (F 160): a card on `color/bg/on-raised` (radius 16, padding 12) holding the Info
 * Row's look (the 3D icon in its 44 bubble, 12, then the title in Title and the line under it in Body/M, 2 apart) and,
 * 8 after it, the chevron. The whole card is one button, read "Take a photo, Opens your camera app"; it shows the flat
 * pressed overlay inside its rounded shape.
 */
@Composable
private fun SheetChoiceCard(face: ChoiceFace, onClick: () -> Unit) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier
            .flatRowSurface(colors.bgOnRaised)
            .rowClick(onClick)
            .padding(Space.s12),
        horizontalArrangement = Arrangement.spacedBy(Space.s8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(Space.s12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconBubble(icon = face.icon)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.s2)) {
                AppText(text = face.title, style = AppTheme.type.title, color = colors.textPrimary)
                AppText(text = face.subtitle, style = AppTheme.type.bodyM, color = colors.textSecondary)
            }
        }
        TintedIcon(id = R.drawable.ic_chevron_end, size = ChevronSize, tint = colors.textSecondary)
    }
}
