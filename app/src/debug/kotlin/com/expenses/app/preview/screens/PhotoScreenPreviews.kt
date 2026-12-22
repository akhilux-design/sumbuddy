package com.expenses.app.preview.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.preview.PreviewEntry
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.ui.screens.payment.AddExpenseScreen
import com.expenses.app.ui.screens.payment.AddExpenseUiState
import com.expenses.app.ui.screens.payment.ExpensePhotoScreen
import com.expenses.app.ui.screens.payment.ExpensePhotoUiState
import com.expenses.app.ui.screens.payment.PhotoSheet
import com.expenses.app.ui.screens.payment.PhotoSheetKind
import com.expenses.app.ui.theme.AppTheme
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * 1.0.0 part F prepared (W5 lane 2): the photo sheets and the photo viewer (design/spec/v1.0.0 F 160, F 161, F 169,
 * F 177, F 178), one entry per state, named after the design's number. The sheets are drawn over today's Add expense,
 * which gets its photo row with S14 (W6), so the form under the scrim has no photo row yet. The photo is a drawing of the
 * design's Sample Photo (Apollo Pharmacy, Grand Total ₹612.40): no real bill or photo. Not drawn:
 * "photo-f169-change-the-photo-no-camera" (a phone without a camera after a photo) and "photo-f177-the-photo-cannot-be-shown"
 * (the kept file is gone or cannot be decoded).
 */
val photoScreenPreviews: List<PreviewEntry> = listOf(
    PreviewEntry(name = "photo-f160-the-photo-sheet", fullScreen = true) {
        SheetOverForm(PhotoSheetKind.Choose, canTakePhoto = true, form = EmptyForm)
    },
    PreviewEntry(name = "photo-f161-the-photo-sheet-no-camera", fullScreen = true) {
        SheetOverForm(PhotoSheetKind.Choose, canTakePhoto = false, form = EmptyForm)
    },
    PreviewEntry(name = "photo-f169-change-the-photo", fullScreen = true) {
        SheetOverForm(PhotoSheetKind.AfterPhoto, canTakePhoto = true, form = FilledForm)
    },
    PreviewEntry(name = "photo-f169-change-the-photo-no-camera", fullScreen = true) {
        SheetOverForm(PhotoSheetKind.AfterPhoto, canTakePhoto = false, form = FilledForm)
    },
    PreviewEntry(name = "photo-f177-the-photo", fullScreen = true) {
        ExpensePhotoScreen(state = apollo(rememberSampleBill()), onEvent = {})
    },
    PreviewEntry(name = "photo-f177-the-photo-cannot-be-shown", fullScreen = true) {
        ExpensePhotoScreen(state = apollo(photo = null), onEvent = {})
    },
    PreviewEntry(name = "photo-f178-remove-this-photo", fullScreen = true) {
        ExpensePhotoScreen(state = apollo(rememberSampleBill()).copy(confirmingRemove = true), onEvent = {})
    },
)

/** The sample day, Monday 16 Nov 2026. */
private val Today: LocalDate = LocalDate.of(2026, 11, 16)

/** F 158 under F 160 and F 161: the empty form, "₹0". */
private val EmptyForm: AddExpenseUiState = AddExpenseUiState.empty(Today)

/** F 165 under F 169: filled from the bill, ₹612.40 at Apollo Pharmacy, Medical. */
private val FilledForm: AddExpenseUiState =
    AddExpenseUiState.empty(Today).copy(amountText = "612.40", whatFor = "Apollo Pharmacy", category = Category.MEDICAL)

/** The expense of F 176 to F 178: ₹612.40 at Apollo Pharmacy, with its photo. */
private fun apollo(photo: ImageBitmap?) =
    ExpensePhotoUiState.Shown(photo = photo, payee = "Apollo Pharmacy", amountMinor = 61_240, currency = Expense.INR)

@Composable
private fun SheetOverForm(kind: PhotoSheetKind, canTakePhoto: Boolean, form: AddExpenseUiState) {
    Box(modifier = Modifier.fillMaxSize()) {
        AddExpenseScreen(state = form, onEvent = {}, focusAmount = false)
        PhotoSheet(kind = kind, canTakePhoto = canTakePhoto, onChoice = {}, onDismiss = {}, overlay = null)
    }
}

/** The Sample Photo's size (Kind=Bill, Size=Full): 360 by 480. */
private val BillWidth: Dp = 360.dp
private val BillHeight: Dp = 480.dp

/**
 * The design's Sample Photo of the bill (Group/01 `1199:121164`), drawn in the theme's colours at the screen's density, as
 * a photo would arrive: a receipt on `color/accent/orange-soft`, the shop, the bill's number and date, five item lines,
 * Grand Total ₹612.40 and "Thank you". Positions measured from F 177's export.
 */
@Composable
private fun rememberSampleBill(): ImageBitmap {
    val density = LocalDensity.current
    val colors = AppTheme.colors
    val type = AppTheme.type
    val measurer = rememberTextMeasurer()
    return remember(density, colors, type, measurer) {
        val width = with(density) { BillWidth.toPx() }
        val height = with(density) { BillHeight.toPx() }
        val bitmap = ImageBitmap(width.roundToInt(), height.roundToInt())
        CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(bitmap), Size(width, height)) {
            val shop = type.bodyMStrong.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = colors.textPrimary)
            drawRect(colors.accentOrangeSoft)
            box(56, 24, 248, 439, colors.bgSurface, radius = 4)
            centred(measurer, "APOLLO PHARMACY", shop, top = 46)
            centred(measurer, "Bill 0482 · 15/11/26", type.bodyM.copy(color = colors.textSecondary), top = 75)
            box(76, 107, 208, 1, colors.borderSubtle)
            listOf(120 to 36, 96 to 44, 136 to 36, 84 to 28, 110 to 40).forEachIndexed { row, (left, right) ->
                val top = 120 + row * 20
                box(76, top, left, 8, colors.textTertiary, radius = 4)
                box(284 - right, top, right, 8, colors.textTertiary, radius = 4)
            }
            box(76, 220, 208, 1, colors.borderSubtle)
            val strong = type.bodyMStrong.copy(color = colors.textPrimary)
            drawText(measurer, "Grand Total", topLeft = at(76, 234), style = strong)
            val total = measurer.measure(formatMoney(61_240, Expense.INR), strong)
            drawText(total, topLeft = Offset(at(284, 234).x - total.size.width, at(284, 234).y))
            box(76, 266, 64, 8, colors.borderSubtle, radius = 4)
            box(252, 266, 32, 8, colors.borderSubtle, radius = 4)
            centred(measurer, "Thank you", type.caption.copy(color = colors.textSecondary), top = 285)
        }
        bitmap
    }
}

/** The point ([x], [y]) of the 360 by 480 drawing, in pixels. */
private fun DrawScope.at(x: Int, y: Int): Offset = Offset(x.dp.toPx(), y.dp.toPx())

/** A rectangle of the drawing at ([x], [y]), [w] by [h], with corners rounded [radius]. */
private fun DrawScope.box(x: Int, y: Int, w: Int, h: Int, color: Color, radius: Int = 0) {
    drawRoundRect(color, topLeft = at(x, y), size = Size(w.dp.toPx(), h.dp.toPx()), cornerRadius = CornerRadius(radius.dp.toPx()))
}

/** [text] centred across the drawing, its line's top at [top]. */
private fun DrawScope.centred(measurer: TextMeasurer, text: String, style: TextStyle, top: Int) {
    val laid = measurer.measure(text, style)
    drawText(laid, topLeft = Offset((size.width - laid.size.width) / 2f, top.dp.toPx()))
}
