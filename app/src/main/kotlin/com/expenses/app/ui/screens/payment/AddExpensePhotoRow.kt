package com.expenses.app.ui.screens.payment

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.unit.dp
import com.expenses.app.R
import com.expenses.app.photo.ReceiptRules
import com.expenses.app.ui.components.AppSwitch
import com.expenses.app.ui.components.ProgressBar
import com.expenses.app.ui.components.SettingRow
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.components.core.IconBubble
import com.expenses.app.ui.components.flatRowSurface
import com.expenses.app.ui.components.rowClick
import com.expenses.app.ui.format.CurrencyInfo
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.icons.TintedIcon
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Radius
import com.expenses.app.ui.theme.Space

/** The thumbnail of the form's photo and the camera bubble: 44 by 44 (`Photo Row (F)`, DF4). */
private val ThumbSize = 44.dp

/** The chevron at the end of a photo row that can be tapped (24, line, `color/text/secondary`). */
private val ChevronSize = 24.dp

/** The whole of a percentage, for the Progress bar under "Getting the photo reader ready…". */
private const val WHOLE_PERCENT = 100

/**
 * The photo row of Add expense, first in the form (1.0.0 part F, build/keep/v1.0.0/spec-F.md (d); design/spec/v1.0.0
 * `Photo Row (F)`, F 158, F 163 to F 172): A 00's card on `color/bg/surface` (radius 16, padding 12, 8 between its parts)
 * holding the 3D camera in its bubble, or the photo's 44 x 44 thumbnail (radius 12, centre crop) once a photo is in;
 * the title (Title) and the line under it (Body/M, `color/text/secondary`) that say the state in words; and, while the
 * row can be tapped, the chevron. While the reader gets ready with a known percentage, the Progress bar of
 * 02-everyday/138 sits 8 under the row (F 163).
 *
 * Screen readers read the row as one: "Fill in from a photo, best with a bill or price tag, button". While the reader
 * works it is a polite live region that says only what it does ("Getting the photo reader ready, 42 percent", "Reading
 * your photo").
 *
 * @param photo the row's state.
 * @param photoIn true while the form holds a photo: the thumbnail shows in place of the camera.
 * @param thumbnail the photo, decoded small, or null while it is being decoded (the camera shows meanwhile).
 * @param onClick called when the row is tapped; only while [PhotoUi.canTap].
 */
@Composable
internal fun PhotoRow(photo: PhotoUi, photoIn: Boolean, thumbnail: ImageBitmap?, onClick: () -> Unit) {
    val colors = AppTheme.colors
    val words = photoRowWords(photo)
    val tappable = PhotoUi.canTap(photo)
    val percent = (photo as? PhotoUi.GettingReady)?.percent
    val spoken = when (photo) {
        is PhotoUi.GettingReady -> photo.percent?.let { stringResource(R.string.photo_row_getting_ready_spoken, it) } ?: words.title
        PhotoUi.Reading -> stringResource(R.string.photo_row_reading_spoken)
        else -> null
    }
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s8)) {
        Row(
            modifier = Modifier
                .flatRowSurface(colors.bgSurface)
                .then(
                    if (spoken != null) {
                        Modifier.clearAndSetSemantics {
                            contentDescription = spoken
                            liveRegion = LiveRegionMode.Polite
                        }
                    } else {
                        Modifier.rowClick(onClick.takeIf { tappable })
                    },
                )
                .padding(Space.s12),
            horizontalArrangement = Arrangement.spacedBy(Space.s8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(Space.s12),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (photoIn && thumbnail != null) {
                    Image(
                        bitmap = thumbnail,
                        contentDescription = null,
                        modifier = Modifier
                            .size(ThumbSize)
                            .clip(RoundedCornerShape(Radius.md)),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    IconBubble(icon = AppIcon.Camera)
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.s2)) {
                    AppText(text = words.title, style = AppTheme.type.title, color = colors.textPrimary)
                    AppText(text = words.subtitle, style = AppTheme.type.bodyM, color = colors.textSecondary)
                }
            }
            if (tappable) TintedIcon(id = R.drawable.ic_chevron_end, size = ChevronSize, tint = colors.textSecondary)
        }
        if (percent != null) ProgressBar(done = percent, total = WHOLE_PERCENT, modifier = Modifier.fillMaxWidth())
    }
}

/** The two lines of the photo row. */
private class RowWords(val title: String, val subtitle: String)

/** The words of the photo row in [photo] (spec-F.md (d), "The photo row's states"). */
@Composable
private fun photoRowWords(photo: PhotoUi): RowWords = when (photo) {
    PhotoUi.Idle -> RowWords(stringResource(R.string.photo_row_title), stringResource(R.string.photo_row_body))
    is PhotoUi.GettingReady -> RowWords(
        stringResource(R.string.photo_row_getting_ready_title),
        photo.percent?.let { stringResource(R.string.photo_row_getting_ready_percent, it) }
            ?: stringResource(R.string.photo_row_getting_ready_body),
    )
    PhotoUi.Reading -> RowWords(stringResource(R.string.photo_row_reading_title), stringResource(R.string.photo_row_reading_body))
    is PhotoUi.Filled -> RowWords(
        stringResource(R.string.photo_row_filled_title),
        stringResource(if (photo.note == FilledNote.NO_AMOUNT) R.string.photo_row_no_price_body else R.string.photo_row_filled_body),
    )
    PhotoUi.CouldNotRead -> RowWords(
        stringResource(R.string.photo_row_could_not_read_title),
        stringResource(R.string.photo_row_could_not_read_body),
    )
    PhotoUi.SetupFailed -> RowWords(
        stringResource(R.string.photo_row_setup_failed_title),
        stringResource(R.string.photo_row_setup_failed_body),
    )
    PhotoUi.Offline -> RowWords(stringResource(R.string.photo_row_offline_title), stringResource(R.string.photo_row_offline_body))
    PhotoUi.NeedsPlayServices -> RowWords(
        stringResource(R.string.photo_row_needs_play_title),
        stringResource(R.string.photo_row_needs_play_body),
    )
}

/**
 * Keep this photo (spec-F.md b9; F 165, F 175): the Setting Row with the 3D lock, 12 under the photo row while a photo
 * is in the form. Its switch is on whenever a photo is in, unless the person turned it off in this form (owner, 23 Dec,
 * questions.md OW-6). With Split this on the row has no switch and says why: "Not kept for a split. Turn off Split this
 * to keep it." (a split never keeps the photo); Split this off gives the switch back as the person left it.
 *
 * @param keep whether the photo is kept with the expense.
 * @param splitThis true while Split this is on.
 * @param onChange called with the new value when the row is tapped.
 */
@Composable
internal fun KeepPhotoRow(keep: Boolean, splitThis: Boolean, onChange: (Boolean) -> Unit) {
    val title = stringResource(R.string.photo_keep_title)
    if (splitThis) {
        SettingRow(title = title, subtitle = stringResource(R.string.photo_keep_split_body), icon = AppIcon.Lock)
    } else {
        SettingRow(
            title = title,
            subtitle = stringResource(R.string.photo_keep_body),
            icon = AppIcon.Lock,
            checked = keep,
            onCheckedChange = onChange,
            trailing = { AppSwitch(checked = keep, onCheckedChange = null) },
        )
    }
}

/**
 * The Caption under the amount after a photo (spec-F.md b7, b8), or null: the printed-price line while the amount still
 * holds a printed price the photo filled (F 168), or, while the amount is empty, the line that names the bill's other
 * currency (F 173). With part G (S18, spec-G.md G 219, edge case 16): "This bill looks like US dollars." when the
 * currency is added ("Use US dollars" follows, [billCurrencyAction]), "This bill looks like Japanese yen. Add Japanese
 * yen in You to keep it apart." when it is not; one the app cannot name: "This bill is not in rupees. Type the amount in
 * rupees." in rupees, "This bill is not in US dollars." in another currency. From a Group page any other currency is
 * "not in rupees" ([billLineOf]).
 */
@Composable
@ReadOnlyComposable
internal fun amountPhotoLine(state: AddExpenseUiState): String? = when (val line = billLineOf(state)) {
    AmountPhotoLine.PrintedPrice -> stringResource(R.string.photo_printed_price)
    AmountPhotoLine.NotInRupees -> stringResource(R.string.photo_currency_unknown)
    is AmountPhotoLine.NotIn -> stringResource(R.string.photo_currency_unknown_in, currencyWords(line.currency))
    is AmountPhotoLine.LooksLike -> stringResource(R.string.photo_currency_looks_like, currencyWords(line.bill))
    is AmountPhotoLine.AddInYou -> stringResource(R.string.photo_currency_named, CurrencyInfo.of(line.bill).namePlural)
    null -> null
}

/** Which Caption [amountPhotoLine] writes under the amount. */
internal sealed interface AmountPhotoLine {
    /** "Printed price (MRP)…" (F 168). */
    data object PrintedPrice : AmountPhotoLine

    /** "This bill is not in rupees. Type the amount in rupees." */
    data object NotInRupees : AmountPhotoLine

    /** "This bill is not in US dollars." for the payment's [currency]. */
    data class NotIn(val currency: String) : AmountPhotoLine

    /** "This bill looks like US dollars.", with "Use US dollars" under it. */
    data class LooksLike(val bill: String) : AmountPhotoLine

    /** "This bill looks like Japanese yen. Add Japanese yen in You to keep it apart." */
    data class AddInYou(val bill: String) : AmountPhotoLine
}

/**
 * The line [amountPhotoLine] writes, or null. From a Group page the payment is rupees only and has no chips (spec-G.md b5),
 * so a bill in any other currency is not in rupees, as one the app cannot name is: "Add US dollars in You" would ask for
 * what may already be done, and would not help here (W9 review, BW9-13).
 */
internal fun billLineOf(state: AddExpenseUiState): AmountPhotoLine? {
    val bill = state.otherBillCurrency
    return when {
        state.showsPrintedPrice -> AmountPhotoLine.PrintedPrice
        bill == null || !state.amountIsEmpty -> null
        bill == ReceiptRules.UNKNOWN_CURRENCY || state.fromGroup ->
            if (state.inRupees) AmountPhotoLine.NotInRupees else AmountPhotoLine.NotIn(state.currency)
        state.canUseBillCurrency -> AmountPhotoLine.LooksLike(bill)
        else -> AmountPhotoLine.AddInYou(bill)
    }
}

/**
 * 1.0.0 part G (S18, G 219): "Use US dollars" (or "Use rupees") under the bill's line while the bill's currency is one
 * of the chips and the amount is empty, or null.
 */
@Composable
@ReadOnlyComposable
internal fun billCurrencyAction(state: AddExpenseUiState): String? {
    val bill = state.otherBillCurrency ?: return null
    if (!state.canUseBillCurrency || !state.amountIsEmpty || state.showsPrintedPrice) return null
    return stringResource(R.string.photo_currency_use, currencyWords(bill))
}

/** The Date row's line (spec-F.md b7; F 166, F 174): it says when the photo gave the date, and the month it counts in. */
@Composable
@ReadOnlyComposable
internal fun dateRowLine(state: AddExpenseUiState): String {
    val other = state.otherMonth
    return when {
        other != null -> stringResource(R.string.photo_date_other_month, monthName(other))
        PhotoField.DATE in state.photoFilled -> stringResource(R.string.photo_date_from_photo)
        else -> stringResource(R.string.payment_manual_date_change)
    }
}

/**
 * What screen readers are told once after a read (spec-F.md b7): "Filled in from your photo: amount, what it was for,
 * category and date. Check them." naming only the fields filled, or "Could not read this photo.".
 */
@Composable
@ReadOnlyComposable
internal fun photoNewsText(news: PhotoNews): String {
    val fields = news.fields ?: return stringResource(R.string.photo_announce_could_not_read)
    val names = PhotoField.entries.filter { it in fields }.map {
        stringResource(
            when (it) {
                PhotoField.AMOUNT -> R.string.photo_announce_amount
                PhotoField.WHAT_FOR -> R.string.photo_announce_what_for
                PhotoField.CATEGORY -> R.string.photo_announce_category
                PhotoField.DATE -> R.string.photo_announce_date
            },
        )
    }
    if (names.isEmpty()) return stringResource(R.string.photo_announce_filled_none)
    var list = names.last()
    if (names.size > 1) {
        list = stringResource(R.string.photo_announce_and, names[names.size - 2], list)
        for (i in names.size - 3 downTo 0) list = stringResource(R.string.photo_announce_list, names[i], list)
    }
    return stringResource(R.string.photo_announce_filled, list)
}
