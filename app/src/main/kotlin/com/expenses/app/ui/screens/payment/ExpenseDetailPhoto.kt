package com.expenses.app.ui.screens.payment

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.expenses.app.R
import com.expenses.app.groups.auth.BitmapPhotoDecoder
import com.expenses.app.ui.components.SectionLabel
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Radius
import com.expenses.app.ui.theme.Space
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * The Photo section of Expense detail (1.0.0 part F4, build/keep/v1.0.0/spec-F.md b10, F 176; step S15), after the list
 * card on every page of a row with a kept photo: the label PHOTO (the section label of ORIGINAL MESSAGE), 8 below it a
 * card 184 high across the page, radius 16, on `color/bg/surface`, with the photo as a centre crop, and 8 below that the
 * Caption "Kept on this phone only. Never sent to groups or Family." The section starts 16 under the list card (the page's
 * 12 and 4 of its own). A tap on the card opens the photo (F 177); screen readers read it as "Photo of this expense,
 * button. Double-tap to open."
 *
 * Nothing when [state] has no photo (none kept, or its file is gone).
 *
 * @param image the photo decoded for the card ([rememberKeptPhoto]); null while it is decoded, or when it cannot be,
 * which leaves the card empty and still opens the photo, where "This photo cannot be shown." says why and Remove photo
 * clears it.
 */
@Composable
internal fun PhotoSection(state: ExpenseDetailUiState.Shown, image: ImageBitmap?, onEvent: (ExpenseDetailEvent) -> Unit) {
    if (state.photo == null) return
    val description = stringResource(R.string.photo_detail_card)
    val open = stringResource(R.string.photo_detail_open)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Space.s4),
        verticalArrangement = Arrangement.spacedBy(Space.s8),
    ) {
        SectionLabel(text = stringResource(R.string.photo_detail_label))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(PhotoCardHeight)
                .clip(RoundedCornerShape(Radius.lg))
                .background(AppTheme.colors.bgSurface)
                .clickable(onClickLabel = open, role = Role.Button) { onEvent(ExpenseDetailEvent.OpenPhoto) }
                .semantics { contentDescription = description },
        ) {
            if (image != null) {
                Image(
                    bitmap = image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        AppText(
            text = stringResource(R.string.photo_detail_privacy),
            style = AppTheme.type.caption,
            color = AppTheme.colors.textSecondary,
        )
    }
}

/** The card's height (F 176: 328 x 184 at 360 wide). */
private val PhotoCardHeight: Dp = 184.dp

/**
 * The kept photo [file] decoded for the Photo section's card, off the main thread on [io]: scaled down by powers of two
 * while it still covers the card's width at this screen's density, so a photo of at most 1,600 pixels stays sharp in the
 * crop. Null while decoding, without a file, or when it cannot be decoded. Nothing of it is logged.
 */
@Composable
internal fun rememberKeptPhoto(file: File?, io: CoroutineDispatcher): ImageBitmap? {
    val density = LocalDensity.current
    val widthPx = with(density) { LocalConfiguration.current.screenWidthDp.dp.roundToPx() }
    val photo by produceState<ImageBitmap?>(initialValue = null, file, widthPx) {
        value = null
        if (file == null) return@produceState
        value = withContext(io) { BitmapPhotoDecoder(shortSidePx = widthPx).decode(file) }
    }
    return photo
}
