package com.expenses.app.ui.screens.currency

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import com.expenses.app.ui.components.AppButton
import com.expenses.app.ui.components.ButtonSize
import com.expenses.app.ui.components.ButtonStyle
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.components.core.breaksAWord
import com.expenses.app.ui.format.CurrencyInfo
import com.expenses.app.ui.format.ReadAmountsIn
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Radius
import com.expenses.app.ui.theme.Space

/** The Currency Tile: 40 by 40 (design/spec/README.md Group/01, Size=Regular). */
private val TileSize = 40.dp

/** A mark of up to this many characters is drawn in Heading/M ("₹", "$", "A$"); a longer one in Label ("CHF", "CA$"). */
private const val LargeMarkLength = 2

/** A drawn sign's height on the tile, of Heading/M's 20: 14, as high as the letters and digits beside it. */
private const val DrawnSignHeight = 14f / 20f

/**
 * The tile does not grow with the text, so a typed mark stops growing at 4 from its sides. A drawn sign stops sooner,
 * where its own clear space ends ([CurrencySignImage]).
 */
private val MarkMaxWidth = TileSize - Space.s4 * 2

/** A row of the Currency sheet: 64 high (G 182 to G 186), as the Theme sheet's. */
private val SheetRowHeight = 64.dp

/** A row of Add a currency: 68 high (G 188, G 189). */
private val CardRowHeight = 68.dp

/** Where a [CurrencyRow] is drawn, which sets its size and text styles (DG14: one row, two looks). */
enum class CurrencyRowLook {
    /** On the Currency sheet (G 182 to G 186): 64 high, 16 between the parts, Body/L and Body/M, no fill of its own. */
    Sheet,

    /** On a page (Add a currency, G 188, G 189): 68 high on `color/bg/surface`, 12 between the parts, Title and Caption. */
    Card,
}

/**
 * The Currency Tile (design/spec/README.md Group/01; DG13): the currency's mark centred in a 40 by 40 rounded square,
 * radius md. The sign when it is one or two characters ("₹", "$", "A$") in Heading/M; a longer mark ("CHF", "CA$",
 * "JP¥") in Label, each growing with the phone's text size until it is 4 from the tile's sides; the new signs of the UAE dirham, the Saudi riyal and the Omani rial, which no font has, as pictures
 * ([DrawnCurrencySign]; owner, 23 Dec 2026). Never a flag. Hidden from screen readers: the row says the currency's name.
 *
 * @param code the currency's ISO 4217 code.
 * @param onRaised true on a raised surface (the sheet, On=Raised: `color/bg/on-raised`); false on a card
 * (`color/bg/surface`, On=Card: `color/bg/surface-raised`).
 */
@Composable
fun CurrencyTile(code: String, onRaised: Boolean, modifier: Modifier = Modifier) {
    val drawn = DrawnCurrencySign.of(code)
    val mark = CurrencyInfo.of(code).mark.trim()
    val colors = AppTheme.colors
    Box(
        modifier = modifier
            .size(TileSize)
            .background(if (onRaised) colors.bgOnRaised else colors.bgSurfaceRaised, RoundedCornerShape(Radius.md))
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        if (drawn != null) {
            CurrencySignImage(drawn, style = AppTheme.type.headingM, heightInText = DrawnSignHeight, container = TileSize)
        } else {
            val style = if (mark.length <= LargeMarkLength) AppTheme.type.headingM else AppTheme.type.label
            CompositionLocalProvider(LocalDensity provides typedMarkDensity(mark, style)) {
                AppText(text = mark, style = style, color = colors.textPrimary, textAlign = TextAlign.Center, maxLines = 1)
            }
        }
    }
}

/**
 * The density a typed [mark] is drawn at on the tile: the phone's, with the text size held where the mark is
 * [MarkMaxWidth] wide, so "CHF" at the largest text sizes is whole and never "C…". Never below the design's own size, so
 * at 100% it is drawn as the design has it.
 */
@Composable
private fun typedMarkDensity(mark: String, style: TextStyle): Density {
    val density = LocalDensity.current
    if (density.fontScale <= 1f) return density
    val measurer = rememberTextMeasurer()
    return remember(mark, style, density) {
        val unscaled = Density(density.density, fontScale = 1f)
        val width = measurer.measure(mark, style, softWrap = false, maxLines = 1, density = unscaled).size.width
        val fits = if (width > 0) with(density) { MarkMaxWidth.toPx() } / width else density.fontScale
        Density(density.density, fontScale = fits.coerceIn(1f, density.fontScale))
    }
}

/**
 * One currency in a list (DG14): its [CurrencyTile], its [title] and [subtitle] one above the other, and [trailing]
 * at the end (the tick, Remove, the Tag "ADDED"). Amounts in [subtitle] are read in [code]'s currency by name.
 *
 * Where a word or an amount of the two texts would break beside [trailing] ("IDR 12,450,000 in November" beside Remove on a
 * narrow phone, a large text size), [trailing] goes under them, at their start, as the amount of an Expense Row does (W14
 * review, BW14-14; not drawn in the design).
 *
 * @param code the currency's ISO 4217 code.
 * @param title the currency's name, "US dollar".
 * @param subtitle "$412.50 in November" on the sheet, "USD · $1,234.50" on Add a currency.
 * @param look where it is drawn ([CurrencyRowLook]).
 * @param interaction what a tap does, applied inside the row's rounded shape (a radio button on the sheet, a button on
 * Add a currency); [Modifier] for a row that opens nothing.
 * @param trailingMayGoUnder false for a [trailing] that stays at the end whatever breaks: the tick, which is too small to help.
 * @param trailing what sits at the end, if anything.
 */
@Composable
fun CurrencyRow(
    code: String,
    title: String,
    subtitle: String,
    look: CurrencyRowLook,
    modifier: Modifier = Modifier,
    interaction: Modifier = Modifier,
    trailingMayGoUnder: Boolean = true,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val sheet = look == CurrencyRowLook.Sheet
    val shape = RoundedCornerShape(Radius.lg)
    val titleStyle = if (sheet) AppTheme.type.bodyL else AppTheme.type.title
    val subtitleStyle = if (sheet) AppTheme.type.bodyM else AppTheme.type.caption
    val measurer = rememberTextMeasurer()
    ReadAmountsIn(code) {
        Layout(
            contents = listOf(
                { CurrencyTile(code = code, onRaised = sheet) },
                {
                    Column(verticalArrangement = Arrangement.spacedBy(Space.s2)) {
                        AppText(text = title, style = titleStyle, color = AppTheme.colors.textPrimary)
                        AppText(text = subtitle, style = subtitleStyle, color = AppTheme.colors.textSecondary)
                    }
                },
                { if (trailing != null) Row(content = trailing) },
            ),
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = if (sheet) SheetRowHeight else CardRowHeight)
                .clip(shape)
                .then(if (sheet) Modifier else Modifier.background(AppTheme.colors.bgSurface, shape))
                .then(interaction)
                // The sheet's row is 64 high with a 49 high Ghost button in it (G 183): 4 above and below at least, so the
                // parts sit centred where the design draws them (the tile 12 down, the texts 9) and the row grows only
                // with larger text.
                .padding(horizontal = Space.s12, vertical = if (sheet) Space.s4 else Space.s12),
        ) { (tiles, texts, ends), constraints ->
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val gap = (if (sheet) Space.s16 else Space.s12).roundToPx()
            val tile = tiles.single().measure(loose)
            val textStart = tile.width + gap
            val textWidth = (constraints.maxWidth - textStart).coerceAtLeast(0)
            val end = ends.firstOrNull()?.measure(loose.copy(maxWidth = textWidth))?.takeIf { it.width > 0 }
            val besideEnd = if (end == null) textWidth else (textWidth - gap - end.width).coerceAtLeast(0)
            fun breaks(text: String, style: TextStyle) =
                measurer.measure(text, style, constraints = Constraints(maxWidth = besideEnd)).breaksAWord()
            val under = end != null && trailingMayGoUnder && (breaks(title, titleStyle) || breaks(subtitle, subtitleStyle))
            val words = texts.single().measure(loose.copy(maxWidth = if (under) textWidth else besideEnd))
            // Remove has 12 of its own above its word and 16 beside it, so the word starts where the texts do.
            val endTop = words.height + if (sheet) 0 else Space.s8.roundToPx()
            val endInset = if (sheet) Space.s16.roundToPx() else 0
            val wordsHeight = if (under && end != null) endTop + end.height else words.height
            val height = constraints.constrainHeight(maxOf(tile.height, wordsHeight, end?.height ?: 0))
            fun middle(of: Int) = Alignment.CenterVertically.align(of, height)
            layout(constraints.maxWidth, height) {
                tile.placeRelative(0, middle(tile.height))
                words.placeRelative(textStart, middle(wordsHeight))
                when {
                    end == null -> Unit
                    under -> end.placeRelative(textStart - endInset, middle(wordsHeight) + endTop)
                    else -> end.placeRelative(constraints.maxWidth - end.width, middle(end.height))
                }
            }
        }
    }
}

/**
 * The in-place line a currency's row turns into on the Currency sheet (G 186, the look of `02-everyday/155`): 64 high,
 * [text] in Body/L ("UAE dirham removed") and, when [undoLabel] is given, a Ghost Medium button. Screen readers read it
 * out when it appears.
 *
 * @param text what happened.
 * @param undoLabel "Undo", or null for a line without one ("US dollars deleted").
 * @param onUndo what Undo does.
 */
@Composable
fun CurrencyLine(text: String, undoLabel: String?, onUndo: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = SheetRowHeight)
            .padding(start = Space.s16, top = Space.s4, end = Space.s12, bottom = Space.s4),
        horizontalArrangement = Arrangement.spacedBy(Space.s16),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppText(
            text = text,
            style = AppTheme.type.bodyL,
            color = AppTheme.colors.textPrimary,
            modifier = Modifier
                .weight(1f)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (undoLabel != null) {
            AppButton(label = undoLabel, onClick = onUndo, style = ButtonStyle.Ghost, size = ButtonSize.Medium)
        }
    }
}
