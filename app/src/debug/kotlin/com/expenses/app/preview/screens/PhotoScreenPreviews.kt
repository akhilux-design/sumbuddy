package com.expenses.app.preview.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.preview.PreviewEntry
import com.expenses.app.ui.format.formatMoney
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.lend.LoanStatus
import com.expenses.app.ui.format.PayeeWording
import com.expenses.app.ui.screens.payment.AddExpenseScreen
import com.expenses.app.ui.screens.payment.ExpenseAddedScreen
import com.expenses.app.ui.screens.payment.ExpenseAddedUiState
import com.expenses.app.ui.screens.payment.ExpenseDetailScreen
import com.expenses.app.ui.screens.payment.ExpenseDetailUiState
import com.expenses.app.ui.screens.payment.ExpenseDetails
import com.expenses.app.ui.screens.payment.LentInfo
import com.expenses.app.ui.screens.payment.PaymentTime
import com.expenses.app.ui.screens.payment.AddExpenseUiState
import com.expenses.app.ui.screens.payment.FilledNote
import com.expenses.app.ui.screens.payment.PhotoField
import com.expenses.app.ui.screens.payment.PhotoUi
import com.expenses.app.ui.screens.payment.ExpensePhotoScreen
import com.expenses.app.ui.screens.payment.ExpensePhotoUiState
import com.expenses.app.ui.screens.payment.PhotoSheetKind
import com.expenses.app.ui.theme.AppTheme
import com.expenses.parser.Direction
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import kotlin.math.roundToInt

/**
 * 1.0.0 part F: the photo sheets and the photo viewer (W5 lane 2; design/spec/README.md F 160, F 161, F 169, F 177,
 * F 178) and Add expense's photo row, Keep row and filled fields (S14; F 158, F 163 to F 175), one entry per state,
 * named after the design's number. The sheets are drawn by Add expense over its form. The photo is a drawing of the
 * design's Sample Photo (Apollo Pharmacy, Grand Total ₹612.40), the thumbnails drawings of its other kinds: no real
 * bill or photo. The keyboard of F 158, F 167, F 170, F 172 and F 173 is the phone's own, so previews show those forms
 * without it, unscrolled; F 159, F 166, F 168, F 174, F 175 and J 304 are scrolled as they are drawn. Since part J (S26) the
 * form is drawn in the Add tab ([AddTabForm]), but for the one from a Group page. Not drawn:
 * "photo-f169-change-the-photo-no-camera" (a phone without a camera after a photo), "photo-f177-the-photo-cannot-be-shown"
 * (the kept file is gone or cannot be decoded), "photo-f163-getting-the-photo-reader-ready-no-percent" and
 * "photo-f171-could-not-set-up-offline" (both in words in their design notes only).
 *
 * Keep this photo is on in every form with a photo (owner, 23 Dec, questions.md OW-6; F 163 to F 173, G 219); F 175,
 * a split, has the row without a switch, and J 304 is the same form scrolled to that row. F 165b is the person's own Off.
 *
 * S15 (part F4, kept photos): Expense detail with its photo (F 176; the design draws it scrolled 46, so scroll the
 * preview to compare), and, not drawn, the same section on a lent row ("photo-f176-lent-with-a-photo"), the Delete
 * question of a row with a photo ("photo-f176-delete-with-a-photo", 02-everyday/60's dialog), a photo whose file cannot be
 * decoded ("photo-f176-the-photo-cannot-be-shown"), and Expense added (02-everyday/07) after Keep this photo: kept
 * ("photo-07-expense-added-with-a-kept-photo", no change), the phone full ("photo-07-expense-added-phone-full") and
 * any other reason ("photo-07-expense-added-photo-not-kept").
 */
val photoScreenPreviews: List<PreviewEntry> = listOf(
    // S14: Add expense with its photo row (F 158 to F 175).
    PreviewEntry(name = "photo-f158-add-expense-the-photo-row", fullScreen = true) { Form(EmptyForm) },
    PreviewEntry(name = "photo-f159-add-expense-from-the-family-side", fullScreen = true) {
        Form(EmptyForm.copy(scope = ExpenseScope.FAMILY), scrolled = FormEnd)
    },
    PreviewEntry(name = "photo-f163-getting-the-photo-reader-ready", fullScreen = true) {
        Form(WithPhoto.copy(photo = PhotoUi.GettingReady(42)), Thumb.Bill)
    },
    PreviewEntry(name = "photo-f163-getting-the-photo-reader-ready-no-percent", fullScreen = true) {
        Form(WithPhoto.copy(photo = PhotoUi.GettingReady(null)), Thumb.Bill)
    },
    PreviewEntry(name = "photo-f164-reading-your-photo", fullScreen = true) { Form(WithPhoto, Thumb.Bill) },
    PreviewEntry(name = "photo-f165-filled-from-a-bill", fullScreen = true) { Form(FilledForm, Thumb.Bill) },
    // OW-6: the person turned Keep this photo off; it stays off for this form.
    PreviewEntry(name = "photo-f165b-keep-this-photo-turned-off", fullScreen = true) {
        Form(FilledForm.copy(keepPhotoChoice = false), Thumb.Bill)
    },
    PreviewEntry(name = "photo-f166-filled-scrolled", fullScreen = true) { Form(FilledForm, Thumb.Bill, FormEnd) },
    PreviewEntry(name = "photo-f167-filled-from-an-item", fullScreen = true) { Form(CoffeeForm, Thumb.Cup) },
    PreviewEntry(name = "photo-f168-filled-from-a-price-tag", fullScreen = true) { Form(PriceTagForm, Thumb.PriceTag, 4.dp) },
    PreviewEntry(name = "photo-f170-could-not-read", fullScreen = true) {
        Form(WithPhoto.copy(photo = PhotoUi.CouldNotRead), Thumb.Sky)
    },
    PreviewEntry(name = "photo-f171-could-not-set-up", fullScreen = true) {
        Form(WithPhoto.copy(photo = PhotoUi.SetupFailed), Thumb.Bill)
    },
    PreviewEntry(name = "photo-f171-could-not-set-up-offline", fullScreen = true) {
        Form(WithPhoto.copy(photo = PhotoUi.Offline), Thumb.Bill)
    },
    PreviewEntry(name = "photo-f172-needs-google-play-services", fullScreen = true) {
        Form(EmptyForm.copy(photo = PhotoUi.NeedsPlayServices))
    },
    PreviewEntry(name = "photo-f173-a-bill-in-another-currency", fullScreen = true) { Form(DollarForm, Thumb.CafeBill) },
    PreviewEntry(name = "photo-f174-a-bill-from-another-month", fullScreen = true) {
        Form(FilledForm.copy(date = LocalDate.of(2026, 10, 30)), Thumb.Bill, FormEnd)
    },
    PreviewEntry(name = "photo-f175-split-this-on", fullScreen = true) { Form(FilledForm.copy(splitThis = true), Thumb.Bill, 256.dp) },
    PreviewEntry(name = "add-j304-keep-this-photo-with-a-split", fullScreen = true) {
        Form(FilledForm.copy(splitThis = true), Thumb.Bill, 136.dp)
    },
    // S22: F 165 at the largest text, with the Expense | Income switch.
    PreviewEntry(name = "photo-f179-add-expense-at-the-largest-text", fullScreen = true) {
        FontScale(LARGEST_FONT_SCALE) { Form(FilledForm, Thumb.Bill) }
    },
    // W5: the sheets and the photo viewer.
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
    // S15: the kept photo on Expense detail (F 176) and Expense added after Keep this photo.
    PreviewEntry(name = "photo-f176-expense-detail-with-a-photo", fullScreen = true) {
        ExpenseDetailScreen(state = ApolloDetail, onEvent = {}, photo = rememberSampleBill())
    },
    PreviewEntry(name = "photo-f176-lent-with-a-photo", fullScreen = true) {
        ExpenseDetailScreen(state = ApolloLent, onEvent = {}, photo = rememberSampleBill())
    },
    PreviewEntry(name = "photo-f176-delete-with-a-photo", fullScreen = true) {
        ExpenseDetailScreen(state = ApolloDetail.copy(confirmingDelete = true), onEvent = {}, photo = rememberSampleBill())
    },
    PreviewEntry(name = "photo-f176-the-photo-cannot-be-shown", fullScreen = true) {
        ExpenseDetailScreen(state = ApolloDetail, onEvent = {}, photo = null)
    },
    PreviewEntry(name = "photo-07-expense-added-with-a-kept-photo", fullScreen = true) {
        ExpenseAddedScreen(state = ApolloAdded, onEvent = {})
    },
    PreviewEntry(name = "photo-07-expense-added-phone-full", fullScreen = true) {
        ExpenseAddedScreen(state = ApolloAdded.copy(photoNotKept = true, phoneFull = true), onEvent = {})
    },
    PreviewEntry(name = "photo-07-expense-added-photo-not-kept", fullScreen = true) {
        ExpenseAddedScreen(state = ApolloAdded.copy(photoNotKept = true), onEvent = {})
    },
    // 1.0.0 part G (S18): F 173 with US dollars added (G 219), and F 176 with "Moved to US dollars" and "Lent or paid
    // back" (H 245, everything on one payment; scroll the preview as the design is scrolled).
    PreviewEntry(name = "payment-g219-photo-fill-a-bill-in-another-currency", fullScreen = true) {
        Form(DollarForm.copy(currencies = listOf(Expense.INR, "USD")), Thumb.CafeBill)
    },
    // W9 review (BW9-13), not drawn: from a Group page (rupees only, no chips) a dollar bill is "not in rupees".
    PreviewEntry(name = "payment-g219-from-a-group", fullScreen = true) {
        AddExpenseScreen(
            state = DollarForm.copy(fromGroup = true, splitThis = true),
            onEvent = {},
            focusAmount = false,
            thumbnail = rememberSampleThumb(Thumb.CafeBill),
        )
    },
    PreviewEntry(name = "payment-h245-expense-detail-everything-on-one-payment", fullScreen = true) {
        ExpenseDetailScreen(state = ApolloDetail.copy(moveTo = listOf("USD"), payBackable = true), onEvent = {}, photo = rememberSampleBill())
    },
)

/** F 176: ₹612.40 at Apollo Pharmacy, added by hand yesterday in cash, Medical, Just me, no note, with its photo. */
private val ApolloDetail: ExpenseDetailUiState.Shown = ExpenseDetailUiState.Shown(
    details = ExpenseDetails(
        source = ExpenseSource.MANUAL,
        status = ExpenseStatus.ADDED,
        direction = Direction.DEBIT,
        merchant = "Apollo Pharmacy",
        amountMinor = 61_240,
        currency = Expense.INR,
        category = Category.MEDICAL,
        scope = ExpenseScope.ME,
        note = null,
        time = PaymentTime(at = LocalDateTime.of(2026, 11, 15, 18, 40), today = LocalDate.of(2026, 11, 16)),
        account = null,
        paidWith = PaidWith.CASH,
        originalMessage = null,
        month = YearMonth.of(2026, 11),
    ),
    edit = null,
    confirmingDelete = false,
    lendable = true,
    // A stand-in name: the previews draw the photo itself.
    photo = File("preview.jpg"),
)

/** Not drawn: the same expense lent to Priya (A 14's page), with its photo after the list card. */
private val ApolloLent: ExpenseDetailUiState.Shown = ApolloDetail.copy(
    details = ApolloDetail.details.copy(status = ExpenseStatus.LENT),
    lendable = false,
    lent = LentInfo(
        loanId = 1,
        friend = "Priya",
        status = LoanStatus.NOT_REPAID,
        amountMinor = 61_240,
        outMinor = 61_240,
        before = ExpenseStatus.ADDED,
        repayments = 0,
    ),
)

/** Expense added for F 176's expense: November at ₹18,852.40 with it. */
private val ApolloAdded: ExpenseAddedUiState.Shown = ExpenseAddedUiState.Shown(
    expenseId = 1,
    merchant = "Apollo Pharmacy",
    payeeWording = PayeeWording.FOR,
    amountMinor = 61_240,
    category = Category.MEDICAL,
    account = null,
    paidWith = PaidWith.CASH,
    scope = ExpenseScope.ME,
    month = YearMonth.of(2026, 11),
    monthTotalMinor = 1_885_240,
)

/** The sample day, Monday 16 Nov 2026. */
private val Today: LocalDate = LocalDate.of(2026, 11, 16)

/** F 158, and under F 160 and F 161: the empty form, "₹0", on a phone with a camera. */
private val EmptyForm: AddExpenseUiState = AddExpenseUiState.empty(Today).copy(canTakePhoto = true)

/**
 * A photo in, nothing filled yet: F 164 "Reading your photo…" (F 163, F 170, F 171 change the row). Keep this photo is
 * on, as with every photo (OW-6).
 */
private val WithPhoto: AddExpenseUiState = EmptyForm.copy(photo = PhotoUi.Reading, photoName = "preview.jpg")

/** F 165 (and under F 169): filled from the bill, ₹612.40 at Apollo Pharmacy, Medical, 15 Nov (Yesterday). */
private val FilledForm: AddExpenseUiState = WithPhoto.copy(
    photo = PhotoUi.Filled(FilledNote.ALL),
    amountText = "612.40",
    whatFor = "Apollo Pharmacy",
    category = Category.MEDICAL,
    date = Today.minusDays(1),
    photoFilled = PhotoField.entries.toSet(),
)

/** F 167: a coffee cup, no price: "Coffee" and Food. */
private val CoffeeForm: AddExpenseUiState = WithPhoto.copy(
    photo = PhotoUi.Filled(FilledNote.NO_AMOUNT),
    whatFor = "Coffee",
    category = Category.FOOD,
    photoFilled = setOf(PhotoField.WHAT_FOR, PhotoField.CATEGORY),
)

/** F 168: a clothing tag, its printed price ₹1,299, "Zudio" and Shopping. */
private val PriceTagForm: AddExpenseUiState = WithPhoto.copy(
    photo = PhotoUi.Filled(FilledNote.ALL),
    amountText = "1299",
    whatFor = "Zudio",
    category = Category.SHOPPING,
    printedPrice = true,
    photoFilled = setOf(PhotoField.AMOUNT, PhotoField.WHAT_FOR, PhotoField.CATEGORY),
)

/** F 173: a cafe bill in US dollars: the amount left empty, "Harbour Cafe" and Food. */
private val DollarForm: AddExpenseUiState = WithPhoto.copy(
    photo = PhotoUi.Filled(FilledNote.ALL),
    whatFor = "Harbour Cafe",
    category = Category.FOOD,
    billCurrency = "USD",
    photoFilled = setOf(PhotoField.WHAT_FOR, PhotoField.CATEGORY),
)

/** Add expense in the Add tab in [state], its photo's thumbnail drawn as [thumb], its form scrolled as the frame is. */
@Composable
private fun Form(state: AddExpenseUiState, thumb: Thumb? = null, scrolled: Dp = 0.dp) {
    AddTabForm(state = state, thumbnail = thumb?.let { rememberSampleThumb(it) }, scrolled = scrolled)
}

/** The expense of F 176 to F 178: ₹612.40 at Apollo Pharmacy, with its photo. */
private fun apollo(photo: ImageBitmap?) =
    ExpensePhotoUiState.Shown(photo = photo, payee = "Apollo Pharmacy", amountMinor = 61_240, currency = Expense.INR)

/** The photo sheet [kind] over Add expense in [form] and the bottom navigation, as the form shows it in the Add tab. */
@Composable
private fun SheetOverForm(kind: PhotoSheetKind, canTakePhoto: Boolean, form: AddExpenseUiState) {
    val thumbnail = if (form.photoName != null) rememberSampleThumb(Thumb.Bill) else null
    AddTabForm(state = form.copy(sheet = kind, canTakePhoto = canTakePhoto), thumbnail = thumbnail)
}

/** The kinds of the design's Sample Photo thumbnails (Group/01 `Sample Photo`, Size=Thumb). */
private enum class Thumb { Bill, Cup, PriceTag, Sky, CafeBill }

/** A thumbnail's drawing size: the row shows it at 44 by 44, centre crop. */
private val ThumbDrawing: Dp = 88.dp

/**
 * A drawing that stands in for the photo of [kind] in the photo row, made like the design's thumbnails: the bill is
 * [rememberSampleBill]; the others a light shape on an accent: a cup on orange, a tag with its barcode on blue, the sky
 * with a cloud on blue, a cafe bill on yellow.
 */
@Composable
private fun rememberSampleThumb(kind: Thumb): ImageBitmap {
    if (kind == Thumb.Bill) return rememberSampleBill()
    val density = LocalDensity.current
    val colors = AppTheme.colors
    return remember(kind, density, colors) {
        val side = with(density) { ThumbDrawing.toPx() }
        val bitmap = ImageBitmap(side.roundToInt(), side.roundToInt())
        CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(bitmap), Size(side, side)) {
            when (kind) {
                Thumb.Cup -> {
                    drawRect(colors.accentOrangeSoft)
                    box(24, 30, 36, 40, colors.bgSurface, radius = 8)
                    box(58, 38, 10, 18, colors.bgSurface, radius = 5)
                    box(30, 22, 24, 4, colors.textTertiary, radius = 2)
                }
                Thumb.PriceTag -> {
                    drawRect(colors.accentBlueSoft)
                    box(24, 12, 40, 64, colors.bgSurface, radius = 6)
                    box(34, 32, 20, 4, colors.textPrimary, radius = 2)
                    repeat(6) { bar -> box(30 + bar * 5, 46, 3, 18, colors.textPrimary) }
                }
                Thumb.Sky -> {
                    drawRect(colors.accentBlueSoft)
                    box(16, 40, 44, 16, colors.bgSurface, radius = 8)
                    box(30, 30, 24, 20, colors.bgSurface, radius = 10)
                }
                Thumb.CafeBill -> {
                    drawRect(colors.accentYellowSoft)
                    box(22, 8, 44, 72, colors.bgSurface, radius = 4)
                    listOf(30, 40, 50).forEach { top -> box(28, top, 32, 4, colors.textTertiary, radius = 2) }
                    box(28, 64, 32, 5, colors.textPrimary, radius = 2)
                }
                Thumb.Bill -> Unit
            }
        }
        bitmap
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
