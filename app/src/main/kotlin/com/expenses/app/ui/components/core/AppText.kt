package com.expenses.app.ui.components.core

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import com.expenses.app.ui.format.spokenMoneyOrNull
import com.expenses.app.ui.theme.AppTheme
import kotlin.math.ceil

/**
 * Text in one of the app's text styles. Always pass a style from `AppTheme.type` and a colour from `AppTheme.colors`.
 * Text scales with the phone's font size setting, so never put it in a fixed-height box.
 * Each line takes exactly the style's line height, as in the design (see [designLineHeight]).
 *
 * An amount in it that is not in rupees is read by its currency's name ("JP¥4,500" as "4,500 Japanese yen", 1.0.0
 * spec-G.md "Accessibility names"; [spokenMoneyOrNull]): in the open currency, or in the one a row or a page provides
 * ([com.expenses.app.ui.format.ReadAmountsIn]). Rupees are read as written.
 *
 * @param onTextLayout called while the text is measured, with its lines, for a caller that sizes itself by them.
 */
@Composable
fun AppText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = AppTheme.colors.textPrimary,
    textAlign: TextAlign = TextAlign.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Ellipsis,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
) {
    BasicText(
        text = text,
        modifier = modifier.spokenAs(spokenMoneyOrNull(text)).designLineHeight(style),
        style = style.copy(color = color, textAlign = textAlign),
        onTextLayout = onTextLayout,
        maxLines = maxLines,
        overflow = overflow,
    )
}

/** Same as [AppText] for text with mixed colours or weights inside one paragraph. */
@Composable
fun AppText(
    text: AnnotatedString,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = AppTheme.colors.textPrimary,
    textAlign: TextAlign = TextAlign.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Ellipsis,
) {
    BasicText(
        text = text,
        modifier = modifier.spokenAs(spokenMoneyOrNull(text.text)).designLineHeight(style),
        style = style.copy(color = color, textAlign = textAlign),
        maxLines = maxLines,
        overflow = overflow,
    )
}

/** What a screen reader says for the text in place of what it shows, when [spoken] is not null. */
private fun Modifier.spokenAs(spoken: String?): Modifier =
    if (spoken == null) this else semantics { contentDescription = spoken }

/**
 * Makes a text box exactly as tall as the design draws it: the line height of [style] for each line.
 *
 * Compose never makes a line shorter than the font's own height, so a style whose line height is smaller than
 * the font (Label is 14sp text on a 16sp line) measures taller than in the design: one line of Label is about
 * 18.7dp instead of 16. Figma keeps the line box and lets the glyphs reach past it. This does the same: the box
 * becomes the number of lines times the line height, the text is centred in it and nothing is clipped. Styles
 * whose line height is already taller than the font are left as they are.
 *
 * At a larger text size the line is as high as it is drawn ([drawnLineHeight]), so a text of many lines keeps its last one.
 *
 * [AppText] applies it to all text, so components and screens never call it themselves.
 *
 * @param style the text style the text is drawn in; only its font size and line height are used.
 */
internal fun Modifier.designLineHeight(style: TextStyle): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val lineHeight = drawnLineHeight(style)
    // The font only adds a few dp to the first and the last line, far less than a whole line, so the number of
    // whole lines that fit is the number of lines of text.
    val lines = if (lineHeight > 0) placeable.height / lineHeight else 0
    val height = if (lines > 0) {
        (lines * lineHeight).coerceIn(constraints.minHeight, constraints.maxHeight)
    } else {
        placeable.height
    }
    layout(placeable.width, height) {
        placeable.place(0, (height - placeable.height) / 2)
    }
}

/** Up to this text size setting Compose draws a line as high as the style's own `sp`; above it, in proportion to the font. */
private const val LinearFontScale = 1.05f

/**
 * How high a line of [style] is drawn, in whole pixels: what [designLineHeight] counts a line as. From Android 14 a large text size setting makes large `sp` values grow less
 * than small ones, so a 20sp line would grow less than its 14sp text; Compose keeps the two in proportion instead and draws
 * each line in whole pixels, rounded up.
 */
internal fun Density.drawnLineHeight(style: TextStyle): Int {
    if (fontScale <= LinearFontScale || !style.fontSize.isSp || !style.lineHeight.isSp) return style.lineHeight.roundToPx()
    // In Compose's own steps, so that a value just over a whole pixel is rounded up here when it is there.
    val font = style.fontSize.toPx()
    return ceil(style.lineHeight.value / font.toSp().value * font).toInt()
}
