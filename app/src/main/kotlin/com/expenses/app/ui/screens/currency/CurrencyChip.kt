package com.expenses.app.ui.screens.currency

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.components.core.drawnLineHeight
import com.expenses.app.ui.components.touchOverhang
import com.expenses.app.ui.format.CurrencyInfo
import com.expenses.app.ui.motion.fadingAlpha
import com.expenses.app.ui.motion.fadingColor
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.LocalAppHaptics
import com.expenses.app.ui.theme.Radius
import com.expenses.app.ui.theme.Space

/** The Currency Tile, Size=Small: 32 by 32 (Currency Chip, G 216). */
private val SmallTileSize = 32.dp

/** The Currency Chip is 40 high (DG13): 4 + the 32 tile + 4. */
private val ChipHeight = 40.dp

/** Its touch area reaches 4 past it above and below: 48 in all, as the Chip's 6 + 36 + 6 (DG13). */
private val ChipTouchOverhang = 4.dp

/** The outline of a chip not chosen, inside the pill, as the Chip's. */
private val UnselectedStrokeWidth = 1.5.dp

/** A sign of up to this many characters ("₹", "A$") is Body/M Strong in a circle; a longer one ("CA$") Label in a pill. */
private const val LargeMarkLength = 2

/** A drawn sign's height in the small circle, of Body/M Strong's 14: 12, the least the UAE's guide allows for its own. */
private const val DrawnSignHeight = 12f / 14f

/**
 * The Currency Chip (1.0.0 part G, S18; design/spec/v1.0.0 Group/01 `1199:118952`, G 216, G 217, G 219): one currency
 * of Add expense's chip row, which chooses the currency of this payment only (spec-G.md b5). A pill with a Small Currency
 * Tile and the code, "₹ INR"; chosen, it is green, as the app's other chips. Fill, outline and text fade as the Chip's do;
 * choosing it plays `haptic/selection` once.
 *
 * The owner, 23 Dec 2026 (build/keep/v1.0.0/brief.md), after the first design: "the currency icon should be inside a
 * circle" and "no need for the tick mark for the selected chip". So the small tile is a circle and there is no tick, and
 * the chip is as wide chosen as not. The choice is still not shown by colour alone: the amount's label ("AMOUNT IN
 * RUPEES") and its prefix name the currency, and screen readers hear "selected".
 *
 * The UAE dirham, the Saudi riyal and the Omani rial show their new signs as pictures ([DrawnCurrencySign]). A currency
 * with no sign of its own is the code alone, "CHF", with no tile, never "CHF CHF" (owner, the same day: "Show it once").
 *
 * Screen readers hear the currency's name for many and whether it is chosen: "US dollars, selected" / "Rupees"
 * ([Role.RadioButton]; put `Modifier.selectableGroup()` on the row).
 *
 * @param code the currency's ISO 4217 code.
 * @param name what screen readers say for it (the currency's name for many).
 * @param selected true when it is the payment's currency.
 * @param onClick called when it is tapped.
 */
@Composable
fun CurrencyChip(
    code: String,
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    val haptics = LocalAppHaptics.current
    val hasSign = hasCurrencySign(code)
    val shape = RoundedCornerShape(Radius.full)
    val interactionSource = remember { MutableInteractionSource() }
    val fill by fadingColor(if (selected) colors.brandPrimary else colors.bgSurfaceRaised, label = "currencyChipFill")
    val outline by fadingAlpha(if (selected) 0f else 1f, label = "currencyChipOutline")
    val codeColor by fadingColor(if (selected) colors.textOnBrand else colors.textPrimary, label = "currencyChipCode")
    val outlineColor = colors.borderSubtle
    Row(
        modifier = modifier
            .touchOverhang(horizontal = Space.s0, vertical = ChipTouchOverhang)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.RadioButton,
                onClick = {
                    if (!selected) haptics.selection()
                    onClick()
                },
            )
            .semantics(mergeDescendants = true) { contentDescription = name }
            .padding(vertical = ChipTouchOverhang)
            .heightIn(min = ChipHeight)
            .clip(shape)
            .indication(interactionSource, LocalIndication.current)
            .drawBehind {
                drawRect(fill)
                if (outline > 0f) {
                    val w = UnselectedStrokeWidth.toPx()
                    val r = (size.minDimension - w) / 2f
                    drawRoundRect(
                        color = outlineColor,
                        topLeft = Offset(w / 2f, w / 2f),
                        size = Size(size.width - w, size.height - w),
                        cornerRadius = CornerRadius(r, r),
                        style = Stroke(w),
                        alpha = outline,
                    )
                }
            }
            // Chosen or not, so its width never changes: the circle sits 4 inside the pill's round end; with no circle, the
            // code sits as in the Chip, 16 at each side.
            .padding(start = if (hasSign) Space.s4 else Space.s16, end = Space.s16, top = Space.s4, bottom = Space.s4)
            // With no circle the pill is still 4, the circle's 32 and 4, so it is as high as its neighbours to the pixel.
            .heightIn(min = SmallTileSize),
        horizontalArrangement = Arrangement.spacedBy(Space.s8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (hasSign) SmallCurrencyTile(code = code, onBrand = selected)
        AppText(
            text = code,
            style = AppTheme.type.bodyMStrong,
            color = codeColor,
            maxLines = 1,
            modifier = Modifier.clearAndSetSemantics { },
        )
    }
}

/**
 * The Currency Tile, Size=Small: the sign of the currency [code] in a circle, 32 by 32, on `color/bg/on-raised` (On=Raised) or, in a
 * chosen chip, on `color/brand/soft` (On=Brand). It grows with the text size and stays a circle; a sign of three or more
 * characters ("CA$", "JP¥") sits in a small pill of the same height, so it never touches the edge. Hidden from screen
 * readers: the chip says the currency's name.
 */
@Composable
private fun SmallCurrencyTile(code: String, onBrand: Boolean) {
    val drawn = DrawnCurrencySign.of(code)
    val mark = CurrencyInfo.of(code).mark.trim()
    val long = drawn == null && mark.length > LargeMarkLength
    val colors = AppTheme.colors
    val fill by fadingColor(if (onBrand) colors.brandSoft else colors.bgOnRaised, label = "currencyTileFill")
    Box(
        modifier = Modifier
            .background(fill, RoundedCornerShape(Radius.full))
            .clearAndSetSemantics { }
            .layout { measurable, _ ->
                val content = measurable.measure(Constraints())
                val height = maxOf(SmallTileSize.roundToPx(), content.height)
                val sides = if (long) Space.s8.roundToPx() * 2 else 0
                val width = maxOf(height, content.width + sides)
                layout(width, height) { content.place((width - content.width) / 2, (height - content.height) / 2) }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (drawn != null) {
            // As high as a line of the typed signs' text, so the circle grows with the text size just as theirs does.
            val style = AppTheme.type.bodyMStrong
            val line = with(LocalDensity.current) { drawnLineHeight(style).toDp() }
            Box(modifier = Modifier.height(line), contentAlignment = Alignment.Center) {
                CurrencySignImage(drawn, style = style, heightInText = DrawnSignHeight, container = maxOf(SmallTileSize, line))
            }
        } else {
            AppText(
                text = mark,
                style = if (long) AppTheme.type.label else AppTheme.type.bodyMStrong,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}
