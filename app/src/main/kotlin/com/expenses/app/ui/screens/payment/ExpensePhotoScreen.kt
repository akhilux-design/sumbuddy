package com.expenses.app.ui.screens.payment

import androidx.compose.animation.core.animate
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.toSize
import com.expenses.app.R
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.ChoiceDialog
import com.expenses.app.ui.components.TopBar
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.format.LocalOpenCurrency
import com.expenses.app.ui.format.ReadAmountsIn
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.format.spokenMoneyText
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.motion.AnimatedOverlay
import com.expenses.app.ui.motion.keptWhileLeaving
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.LocalReducedMotion
import com.expenses.app.ui.theme.Motion
import com.expenses.app.ui.theme.Space
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The photo kept with an expense (1.0.0 part F, build/keep/v1.0.0/spec-F.md b10, F 177, F 178): the Top Bar "Photo" with
 * Back, the whole photo fitted in the body on `color/bg/canvas` (pinch to zoom up to 4x, double tap for 2x and back),
 * and the footer's Ghost Medium "Remove photo", which asks "Remove this photo?" (the confirm dialog of 02-everyday/60:
 * "Remove photo", "Keep it"). Screen readers read the photo as "Photo of Apollo Pharmacy, ₹612.40", the amount in the
 * expense's own currency.
 *
 * Not drawn: a photo whose file is gone or cannot be decoded says "This photo cannot be shown." in the body, and
 * Remove photo still clears it. [ExpensePhotoUiState.Gone] and [ExpensePhotoUiState.Removed] keep the last page drawn,
 * without acting on taps, while the caller goes back.
 *
 * Built ahead (W5 lane 2): only its route `ExpensePhoto` opens it until Expense detail's Photo section (S15, F 176).
 *
 * @param state what to show.
 * @param onEvent called with what the person did.
 * @param modifier outer modifier; the screen fills the space it is given and keeps clear of the system bars.
 */
@Composable
fun ExpensePhotoScreen(state: ExpensePhotoUiState, onEvent: (ExpensePhotoEvent) -> Unit, modifier: Modifier = Modifier) {
    val leaving = state == ExpensePhotoUiState.Gone || state == ExpensePhotoUiState.Removed
    val events: (ExpensePhotoEvent) -> Unit = if (leaving) ({ }) else onEvent
    val drawn = keptWhileLeaving(state, leaving) { it is ExpensePhotoUiState.Shown }
    val shown = drawn as? ExpensePhotoUiState.Shown
    ReadAmountsIn(shown?.currency ?: LocalOpenCurrency.current) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(AppTheme.colors.bgCanvas)
                .safeDrawingPadding(),
        ) {
            TopBar(title = stringResource(R.string.photo_viewer_title), onBack = { events(ExpensePhotoEvent.Back) })
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds(),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    shown == null -> Unit
                    shown.photo != null -> ZoomablePhoto(
                        photo = shown.photo,
                        description = spokenMoneyText(photoDescription(shown)),
                        modifier = Modifier.fillMaxSize(),
                    )
                    else -> AppText(
                        text = stringResource(R.string.photo_viewer_cannot_show),
                        style = AppTheme.type.bodyM,
                        color = AppTheme.colors.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = Space.s16),
                    )
                }
            }
            // The footer of a payment screen (PaymentPage): 16 above, 8 below, on the canvas.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AppTheme.colors.bgCanvas)
                    .padding(start = Space.s16, top = Space.s16, end = Space.s16, bottom = Space.s8),
                verticalArrangement = Arrangement.spacedBy(Space.s12),
            ) {
                AppButton(
                    label = stringResource(R.string.photo_viewer_remove),
                    onClick = { events(ExpensePhotoEvent.Remove) },
                    modifier = Modifier.fillMaxWidth(),
                    style = ButtonStyle.Ghost,
                    size = ButtonSize.Medium,
                )
            }
        }
        // Outside the page, so the question leaves with motion also when the photo is removed.
        AnimatedOverlay((state as? ExpensePhotoUiState.Shown)?.takeIf { it.confirmingRemove }) {
            ChoiceDialog(
                icon = AppIcon.Trash,
                title = stringResource(R.string.photo_remove_title),
                body = stringResource(R.string.photo_remove_body),
                confirmLabel = stringResource(R.string.photo_viewer_remove),
                dismissLabel = stringResource(R.string.photo_remove_keep),
                onConfirm = { onEvent(ExpensePhotoEvent.ConfirmRemove) },
                onDismiss = { onEvent(ExpensePhotoEvent.KeepPhoto) },
                overlay = this,
            )
        }
    }
}

/** "Photo of Apollo Pharmacy, ₹612.40", or "Photo of this expense, ₹612.40" when the person typed no payee. */
@Composable
private fun photoDescription(shown: ExpensePhotoUiState.Shown): String {
    val amount = formatMoney(shown.amountMinor, shown.currency)
    val payee = shown.payee?.takeIf { it.isNotBlank() }
    return if (payee != null) {
        stringResource(R.string.photo_viewer_description, payee, amount)
    } else {
        stringResource(R.string.photo_viewer_description_no_payee, amount)
    }
}

/**
 * [photo] fitted whole in the space given, centred, with zoom ([PhotoZoom]): pinch zooms about the fingers (1x to 4x)
 * and a drag moves a zoomed photo, both following the fingers; a double tap springs to 2x about the tap, or back to the
 * fitted photo (`motion/spring/default`; it jumps with Remove animations on). Read by screen readers as [description].
 */
@Composable
private fun ZoomablePhoto(photo: ImageBitmap, description: String, modifier: Modifier = Modifier) {
    val reduced by rememberUpdatedState(LocalReducedMotion.current)
    val scope = rememberCoroutineScope()
    var box by remember { mutableStateOf(Size.Zero) }
    var zoom by remember(photo) { mutableStateOf(PhotoZoom()) }
    val settle = remember { SettleJob() }
    val photoSize = Size(photo.width.toFloat(), photo.height.toFloat())
    Box(
        modifier = modifier
            .onSizeChanged { box = it.toSize() }
            .pointerInput(photo) {
                detectTapGestures(
                    onDoubleTap = { tap ->
                        val from = zoom
                        val to = from.doubleTapped(tap, box, PhotoZoom.fitted(photoSize, box))
                        settle.job?.cancel()
                        settle.job = scope.launch {
                            if (reduced) {
                                zoom = to
                            } else {
                                animate(0f, 1f, animationSpec = Motion.Spring.Default.spec()) { fraction, _ ->
                                    zoom = from.towards(to, fraction)
                                }
                            }
                        }
                    },
                )
            }
            .pointerInput(photo) {
                detectTransformGestures { centroid, pan, zoomChange, _ ->
                    settle.job?.cancel()
                    zoom = zoom.transformed(centroid, pan, zoomChange, box, PhotoZoom.fitted(photoSize, box))
                }
            },
    ) {
        Image(
            bitmap = photo,
            contentDescription = description,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = zoom.scale
                    scaleY = zoom.scale
                    translationX = zoom.offset.x
                    translationY = zoom.offset.y
                },
        )
    }
}

/** The double tap's spring, cancelled when a finger takes over. */
private class SettleJob {
    var job: Job? = null
}
