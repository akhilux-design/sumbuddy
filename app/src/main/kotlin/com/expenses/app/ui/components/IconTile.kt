package com.expenses.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.icons.ArtIcon
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Radius

/** The tile: 56 square (five fill the 328 column with 12 between them), above the 48 touch size. */
private val TileSize = 56.dp

/** The 3D icon inside the tile. */
private val TileIconSize = 32.dp

/** The ring of the chosen tile (Figma 2, `color/brand/primary`). */
private val SelectedRingWidth = 2.dp

/** The check badge on the chosen tile: 20 round, its top right corner 4 past the tile's. */
private val BadgeSize = 20.dp
private val BadgeOverhang = 4.dp
private val BadgeRingWidth = 2.dp

/** The tick inside the badge: drawn on a 14 square with a 1.75 stroke, as the design's check. */
private val CheckSize = 14.dp
private val CheckStroke = 1.75.dp

/**
 * One icon a category of your own can take, in the icon grid of New category and Edit category (v0.3.3 component
 * Icon Tile, `components/Icon-Tile.json`): a 56 square, radius 16, with a 32 3D icon in the middle. At rest it sits on
 * `color/bg/surface`. The chosen one ([selected]) sits on `color/bg/surface-raised` with a 2 `color/brand/primary`
 * ring and a 20 check badge (`color/brand/primary` with a 2 `color/bg/canvas` ring and an `color/text/on-brand`
 * tick) over its top right corner, so the choice never shows by colour alone. The tiles of a grid are one choice:
 * each is a radio button for screen readers, named by [label], and shows the flat pressed overlay while held.
 *
 * @param icon the 3D icon.
 * @param label what the icon is called for screen readers ("Heart").
 * @param selected true for the chosen icon.
 * @param onClick called when the tile is tapped.
 * @param modifier outer modifier.
 */
@Composable
fun IconTile(
    icon: AppIcon,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    val shape = RoundedCornerShape(Radius.lg)
    val interactions = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(TileSize)
            .selectable(
                selected = selected,
                interactionSource = interactions,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics { contentDescription = label },
    ) {
        Box(
            modifier = Modifier
                .size(TileSize)
                .clip(shape)
                .background(if (selected) colors.bgSurfaceRaised else colors.bgSurface)
                .then(if (selected) Modifier.border(SelectedRingWidth, colors.brandPrimary, shape) else Modifier)
                .indication(interactions, LocalIndication.current),
            contentAlignment = Alignment.Center,
        ) {
            ArtIcon(icon = icon, size = TileIconSize)
        }
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = BadgeOverhang, y = -BadgeOverhang)
                    .size(BadgeSize)
                    .clip(CircleShape)
                    .background(colors.brandPrimary)
                    .border(BadgeRingWidth, colors.bgCanvas, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                val tick = colors.textOnBrand
                Canvas(modifier = Modifier.size(CheckSize)) {
                    // Feather's check (20 6, 9 17, 4 12 on 24) on the 14 square.
                    val scale = size.width / 24f
                    val path = Path().apply {
                        moveTo(20f * scale, 6f * scale)
                        lineTo(9f * scale, 17f * scale)
                        lineTo(4f * scale, 12f * scale)
                    }
                    drawPath(
                        path = path,
                        color = tick,
                        style = Stroke(width = CheckStroke.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }
        }
    }
}
