package com.expenses.app.ui.screens.currency

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import com.expenses.app.R
import com.expenses.app.ui.format.CurrencyInfo
import com.expenses.app.ui.theme.AppTheme

/**
 * The currencies whose official sign no font has yet, on the phone or in the app, so it is drawn as a picture: the UAE
 * dirham (Unicode U+20C3), the Saudi riyal (U+20C1) and the Omani rial (U+20C4). Typed as text it would be an empty box.
 *
 * Shown only on currency tiles, in the Currency Chip and the lists. Amounts stay "AED 1,240", as notifications, the CSV
 * and shared text, which Android and other apps draw, must (owner, 23 Dec 2026: "Chips and lists only";
 * build/keep/v1.0.0/questions.md OW-4).
 *
 * @param code the ISO 4217 code.
 * @param drawable the sign, in one colour, made by design/tools/gen_currency_signs.py.
 * @param scale its height beside the others': the Omani rial is nearly twice as wide as it is high, so it is drawn lower.
 */
internal enum class DrawnCurrencySign(val code: String, @DrawableRes val drawable: Int, val scale: Float = 1f) {
    UaeDirham("AED", R.drawable.ic_currency_aed),
    SaudiRiyal("SAR", R.drawable.ic_currency_sar),
    OmaniRial("OMR", R.drawable.ic_currency_omr, scale = 0.75f),
    ;

    companion object {
        /**
         * The drawn sign of the currency [code], in any case as [CurrencyInfo.of] reads it, or null when its mark is text
         * ("₹", "CA$", "CHF").
         */
        fun of(code: String): DrawnCurrencySign? {
            val asked = code.trim()
            return entries.firstOrNull { it.code.equals(asked, ignoreCase = true) }
        }
    }
}

/**
 * True when the currency [code] has a sign apart from its code, drawn ([DrawnCurrencySign]) or typed ("₹", "CA$"); false
 * for one like "CHF", whose mark is its code.
 */
internal fun hasCurrencySign(code: String): Boolean =
    DrawnCurrencySign.of(code) != null || CurrencyInfo.of(code).let { it.mark.trim() != it.code }

/**
 * [sign] in `color/text/primary`, as high as [heightInText] of [style]'s text size, so it grows with the phone's text size
 * as the typed signs beside it do, but never wider than [maxWidth]. Says nothing to screen readers: the chip or row names
 * the currency.
 */
@Composable
internal fun CurrencySignImage(
    sign: DrawnCurrencySign,
    style: TextStyle,
    heightInText: Float,
    modifier: Modifier = Modifier,
    maxWidth: Dp = Dp.Infinity,
) {
    val painter = painterResource(sign.drawable)
    val widthInHeight = painter.intrinsicSize.width / painter.intrinsicSize.height
    val height = with(LocalDensity.current) { style.fontSize.toDp() } * heightInText * sign.scale
    val width = minOf(height * widthInHeight, maxWidth)
    Image(
        painter = painter,
        contentDescription = null,
        colorFilter = ColorFilter.tint(AppTheme.colors.textPrimary),
        modifier = modifier.size(width = width, height = width / widthInHeight),
    )
}
